package com.example.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ApkProjectEntity
import com.example.data.local.AppDatabase
import com.example.data.local.DiagnosticIssueEntity
import com.example.data.local.KeyStoreVault
import com.example.data.local.PluginScriptEntity
import com.example.data.local.SigningKeyEntity
import com.example.data.model.AiAgentStep
import com.example.data.model.AiPatchProposal
import com.example.data.model.AiProvider
import com.example.data.model.AiProviderConfig
import com.example.data.model.BuildStatus
import com.example.data.model.CodeLanguage
import com.example.data.model.DiagnosticSeverity
import com.example.data.model.DiagnosticSource
import com.example.data.model.LogLevel
import com.example.data.model.LogcatEntry
import com.example.data.model.PipelineProgress
import com.example.data.model.PluginCategory
import com.example.data.model.PluginMode
import com.example.data.model.PluginRunResult
import com.example.data.model.ReaPluginAction
import com.example.data.model.ReaPluginScript
import com.example.data.model.SignatureVerificationResult
import com.example.data.model.WorkspaceFileItem
import com.example.engine.AiCopilotService
import com.example.engine.ApkPipelineManager
import com.example.engine.ApkSignerEngine
import com.example.engine.LogcatStreamEngine
import com.example.engine.PluginInterpreter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalCoroutinesApi::class)
class ReaViewModel(application: Application) : AndroidViewModel(application) {

  private val db = AppDatabase.getInstance(application)
  private val vault = KeyStoreVault(application)
  private val pipeline = ApkPipelineManager(application)
  private val aiService = AiCopilotService()
  val logcatEngine = LogcatStreamEngine(viewModelScope)

  private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val toastEvents = _toastEvents.asSharedFlow()

  val projects: StateFlow<List<ApkProjectEntity>> = db.projectDao().observeProjects()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _activeProjectId = MutableStateFlow<Long?>(null)
  val activeProjectId = _activeProjectId.asStateFlow()

  val activeProject: StateFlow<ApkProjectEntity?> = kotlinx.coroutines.flow.combine(projects, _activeProjectId) { list, id ->
    list.firstOrNull { it.id == id } ?: list.firstOrNull()
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  val diagnostics: StateFlow<List<DiagnosticIssueEntity>> = activeProject
    .flatMapLatest { proj ->
      if (proj == null) flowOf(emptyList()) else db.diagnosticDao().observeByProject(proj.id)
    }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val plugins: StateFlow<List<PluginScriptEntity>> = db.pluginDao().observePlugins()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val signingKeys: StateFlow<List<SigningKeyEntity>> = db.signingKeyDao().observeKeys()
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val activeAiProvider: StateFlow<AiProvider> = vault.activeProviderFlow
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AiProvider.GEMINI)

  val aiConfigs: StateFlow<Map<AiProvider, AiProviderConfig>> = vault.allConfigsFlow
    .stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      AiProvider.entries.associateWith { AiProviderConfig(it) },
    )

  private val _pipelineProgress = MutableStateFlow(PipelineProgress("Idle", 0f, "", false))
  val pipelineProgress = _pipelineProgress.asStateFlow()

  // Editor State
  private val _workspaceFiles = MutableStateFlow<List<WorkspaceFileItem>>(emptyList())
  val workspaceFiles = _workspaceFiles.asStateFlow()

  private val _selectedFilePath = MutableStateFlow("")
  val selectedFilePath = _selectedFilePath.asStateFlow()

  private val _editorText = MutableStateFlow("")
  val editorText = _editorText.asStateFlow()

  private val _editorLanguage = MutableStateFlow(CodeLanguage.TEXT)
  val editorLanguage = _editorLanguage.asStateFlow()

  private val _isEditorDirty = MutableStateFlow(false)
  val isEditorDirty = _isEditorDirty.asStateFlow()

  private val _highlightLine = MutableStateFlow<Int?>(null)
  val highlightLine = _highlightLine.asStateFlow()

  // AI Sheet State
  private val _isAiSheetOpen = MutableStateFlow(false)
  val isAiSheetOpen = _isAiSheetOpen.asStateFlow()

  private val _aiLoading = MutableStateFlow(false)
  val aiLoading = _aiLoading.asStateFlow()

  private val _aiProposal = MutableStateFlow<AiPatchProposal?>(null)
  val aiProposal = _aiProposal.asStateFlow()

  private val _aiError = MutableStateFlow<String?>(null)
  val aiError = _aiError.asStateFlow()

  private val _aiContextSeed = MutableStateFlow("")
  val aiContextSeed = _aiContextSeed.asStateFlow()

  private val _aiAgentMode = MutableStateFlow(true)
  val aiAgentMode = _aiAgentMode.asStateFlow()

  private val _aiAgentSteps = MutableStateFlow<List<AiAgentStep>>(emptyList())
  val aiAgentSteps = _aiAgentSteps.asStateFlow()

  private val _aiStatusText = MutableStateFlow("")
  val aiStatusText = _aiStatusText.asStateFlow()

  private var agentStepCounter = 1L

  // Plugin Run Preview
  private val _lastPluginRun = MutableStateFlow<PluginRunResult?>(null)
  val lastPluginRun = _lastPluginRun.asStateFlow()

  // Signature verification result
  private val _lastVerification = MutableStateFlow<SignatureVerificationResult?>(null)
  val lastVerification = _lastVerification.asStateFlow()

  // Navigation trigger to Editor from Dashboard
  private val _navigateToEditorSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
  val navigateToEditorSignal = _navigateToEditorSignal.asSharedFlow()

  init {
    viewModelScope.launch(Dispatchers.IO) {
      if (db.pluginDao().countPlugins() == 0) {
        db.pluginDao().insertAll(AppDatabase.defaultBuiltInPlugins())
      }
      val keyCount = db.signingKeyDao().countKeys()
      pipeline.ensureDefaultKeystore(keyCount)?.let { (entity, creds) ->
        val id = db.signingKeyDao().insertKey(entity)
        vault.saveKeystoreCredentials(id, creds.first, creds.second)
      }
    }
    logcatEngine.start()
  }

  fun selectProject(projectId: Long) {
    _activeProjectId.value = projectId
    viewModelScope.launch(Dispatchers.IO) {
      val proj = db.projectDao().getProjectById(projectId) ?: return@launch
      refreshWorkspaceFiles(proj)
    }
  }

  fun importApk(uri: Uri) {
    viewModelScope.launch(Dispatchers.IO) {
      val displayName = resolveDisplayName(uri) ?: "imported.apk"
      try {
        Log.i("ReaStudio", "Importing APK: $displayName")
        val res = pipeline.importApkFromUri(uri, displayName) { _pipelineProgress.value = it }
        val projId = db.projectDao().insertProject(res.project)
        val savedProj = res.project.copy(id = projId)
        val issues = res.diagnostics.map { it.copy(projectId = projId) }
        if (issues.isNotEmpty()) db.diagnosticDao().insertAll(issues)

        // Automatically run enabled audit plugins on newly imported project
        runEnabledAuditsInternal(savedProj)
        _activeProjectId.value = projId
        refreshWorkspaceFiles(savedProj)
        _lastVerification.value = ApkSignerEngine.verifyApk(File(savedProj.sourceApkPath))
        _toastEvents.tryEmit("Imported ${savedProj.name} (${savedProj.smaliClassCount} Smali, ${savedProj.javaClassCount} Java)")
      } catch (t: Throwable) {
        _pipelineProgress.value = PipelineProgress("Import Error", 1f, t.message ?: "Failed", false)
        _toastEvents.tryEmit("Import failed: ${t.message}")
      }
    }
  }

  fun createNewJavaApp(appName: String, packageName: String) {
    viewModelScope.launch(Dispatchers.IO) {
      try {
        val activeKey = getOrEnsureActiveKey()
        val creds = vault.getKeystoreCredentials(activeKey.id) ?: ("reastudio" to "reastudio")
        val res = pipeline.createNewJavaProject(appName, packageName, activeKey, creds) {
          _pipelineProgress.value = it
        }
        val projId = db.projectDao().insertProject(res.project)
        val saved = res.project.copy(id = projId)
        if (res.diagnostics.isNotEmpty()) {
          db.diagnosticDao().insertAll(res.diagnostics.map { it.copy(projectId = projId) })
        }
        _activeProjectId.value = projId
        refreshWorkspaceFiles(saved)
        openFirstEditableFile(saved)
        _lastVerification.value = saved.signedApkPath?.let { ApkSignerEngine.verifyApk(File(it)) }
        _toastEvents.tryEmit("Compiled & signed Java app '${saved.name}'")
      } catch (t: Throwable) {
        _pipelineProgress.value = PipelineProgress("Error", 1f, t.message ?: "Failed", false)
        _toastEvents.tryEmit("Failed to create Java project: ${t.message}")
      }
    }
  }

  fun loadSampleDiagnosticApk() {
    viewModelScope.launch(Dispatchers.IO) {
      try {
        val activeKey = getOrEnsureActiveKey()
        val creds = vault.getKeystoreCredentials(activeKey.id) ?: ("reastudio" to "reastudio")
        val res = pipeline.createSampleDiagnosticApk(activeKey, creds) { _pipelineProgress.value = it }
        val projId = db.projectDao().insertProject(res.project)
        val saved = res.project.copy(id = projId)
        if (res.diagnostics.isNotEmpty()) {
          db.diagnosticDao().insertAll(res.diagnostics.map { it.copy(projectId = projId) })
        }
        runEnabledAuditsInternal(saved)
        _activeProjectId.value = projId
        refreshWorkspaceFiles(saved)
        openFirstEditableFile(saved)
        _lastVerification.value = ApkSignerEngine.verifyApk(File(saved.sourceApkPath))
        _toastEvents.tryEmit("Sample APK decompiled & audited")
      } catch (t: Throwable) {
        _pipelineProgress.value = PipelineProgress("Sample Error", 1f, t.message ?: "Failed", false)
        _toastEvents.tryEmit("Failed to prepare sample APK: ${t.message}")
      }
    }
  }

  fun deleteProject(project: ApkProjectEntity) {
    viewModelScope.launch(Dispatchers.IO) {
      File(project.workspaceDir).deleteRecursively()
      db.diagnosticDao().clearProjectDiagnostics(project.id)
      db.projectDao().deleteProjectById(project.id)
      if (_activeProjectId.value == project.id) _activeProjectId.value = null
      _toastEvents.tryEmit("Deleted workspace ${project.name}")
    }
  }

  private suspend fun refreshWorkspaceFiles(proj: ApkProjectEntity) {
    val files = pipeline.listWorkspaceFiles(proj)
    _workspaceFiles.value = files
    if (_selectedFilePath.value.isBlank() || files.none { it.relativePath == _selectedFilePath.value }) {
      openFirstEditableFile(proj, files)
    }
  }

  private fun openFirstEditableFile(
    proj: ApkProjectEntity,
    files: List<WorkspaceFileItem> = _workspaceFiles.value,
  ) {
    val candidate = files.firstOrNull { !it.isDirectory && it.language == CodeLanguage.JAVA }
      ?: files.firstOrNull { !it.isDirectory && it.language == CodeLanguage.SMALI }
      ?: files.firstOrNull { !it.isDirectory }
    if (candidate != null) {
      _selectedFilePath.value = candidate.relativePath
      _editorLanguage.value = candidate.language
      _editorText.value = pipeline.readFile(proj, candidate.relativePath)
      _isEditorDirty.value = false
    }
  }

  fun openFile(relativePath: String, lineNumber: Int? = null, switchToEditor: Boolean = false) {
    val proj = activeProject.value ?: return
    viewModelScope.launch(Dispatchers.IO) {
      val content = pipeline.readFile(proj, relativePath)
      val lang = when {
        relativePath.endsWith(".java") -> CodeLanguage.JAVA
        relativePath.endsWith(".smali") -> CodeLanguage.SMALI
        relativePath.endsWith(".xml") -> CodeLanguage.XML
        else -> CodeLanguage.TEXT
      }
      _selectedFilePath.value = relativePath
      _editorLanguage.value = lang
      _editorText.value = content
      _isEditorDirty.value = false
      _highlightLine.value = lineNumber
      if (switchToEditor) _navigateToEditorSignal.tryEmit(Unit)
    }
  }

  fun switchClassLanguageMode(targetLang: CodeLanguage) {
    val proj = activeProject.value ?: return
    val current = _selectedFilePath.value
    if (current.isBlank()) return
    viewModelScope.launch(Dispatchers.IO) {
      if (targetLang == CodeLanguage.JAVA && current.endsWith(".smali")) {
        _pipelineProgress.value = PipelineProgress("JADX Decompile", 0.5f, "Decompiling class to Java...", true)
        val result = pipeline.resolveJavaCounterpart(proj, current)
        _pipelineProgress.value = PipelineProgress("Idle", 0f, "", false)
        val javaRel = "java/" + result.fullName.replace('.', '/') + ".java"
        _selectedFilePath.value = javaRel
        _editorLanguage.value = CodeLanguage.JAVA
        _editorText.value = result.javaCode
        _isEditorDirty.value = false
        refreshWorkspaceFiles(proj)
      } else if (targetLang == CodeLanguage.SMALI && current.endsWith(".java")) {
        val smaliPath = pipeline.resolveSmaliCounterpartPath(proj, current)
        if (smaliPath != null) {
          openFile(smaliPath)
        } else {
          _toastEvents.tryEmit("No Smali counterpart yet — run Build & Sign to generate DEX/Smali.")
        }
      }
    }
  }

  fun updateEditorText(newText: String) {
    _editorText.value = newText
    _isEditorDirty.value = true
  }

  fun saveAndValidateCurrentFile() {
    val proj = activeProject.value ?: return
    val path = _selectedFilePath.value
    if (path.isBlank()) return
    viewModelScope.launch(Dispatchers.IO) {
      pipeline.saveFile(proj, path, _editorText.value)
      _isEditorDirty.value = false
      val issues = pipeline.validateSingleFile(proj, path)
      updateBuildDiagnostics(proj, issues)
      if (issues.isEmpty()) {
        _toastEvents.tryEmit("Saved & validated $path")
      } else {
        _toastEvents.tryEmit("Saved with ${issues.size} diagnostic(s)")
      }
    }
  }

  fun buildAndSignActiveProject() {
    val proj = activeProject.value ?: return
    viewModelScope.launch(Dispatchers.IO) {
      if (_isEditorDirty.value && _selectedFilePath.value.isNotBlank()) {
        pipeline.saveFile(proj, _selectedFilePath.value, _editorText.value)
        _isEditorDirty.value = false
      }
      val activeKey = getOrEnsureActiveKey()
      val creds = vault.getKeystoreCredentials(activeKey.id) ?: ("reastudio" to "reastudio")
      db.projectDao().updateProject(proj.copy(buildStatus = BuildStatus.COMPILING_JAVA))

      val result = pipeline.rebuildAndSign(proj, activeKey, creds) { _pipelineProgress.value = it }
      updateBuildDiagnostics(proj, result.diagnostics)
      _lastVerification.value = result.verification

      val updatedProj = proj.copy(
        buildStatus = if (result.success) BuildStatus.READY else BuildStatus.ERROR,
        signedApkPath = result.signedApkFile?.absolutePath ?: proj.signedApkPath,
        isSigned = result.verification?.verified == true,
        updatedAt = System.currentTimeMillis(),
      )
      db.projectDao().updateProject(updatedProj)
      refreshWorkspaceFiles(updatedProj)
      _toastEvents.tryEmit(result.summary)
    }
  }

  fun exportSignedApk(destinationUri: Uri) {
    val proj = activeProject.value ?: return
    val path = proj.signedApkPath ?: proj.sourceApkPath
    viewModelScope.launch(Dispatchers.IO) {
      val ok = pipeline.exportApkToUri(path, destinationUri)
      _toastEvents.tryEmit(if (ok) "Exported signed APK successfully" else "Export failed: signed APK missing")
    }
  }

  private suspend fun updateBuildDiagnostics(proj: ApkProjectEntity, newIssues: List<DiagnosticIssueEntity>) {
    val existing = db.diagnosticDao().let { dao ->
      // Keep non-compiler plugin findings, replace compiler/assembler/signer issues
      dao.clearProjectDiagnostics(proj.id)
      newIssues
    }
    if (existing.isNotEmpty()) db.diagnosticDao().insertAll(existing)
    val errCount = existing.count { it.severity == DiagnosticSeverity.ERROR && !it.resolved }
    val warnCount = existing.count { it.severity == DiagnosticSeverity.WARNING && !it.resolved }
    db.projectDao().updateProject(proj.copy(errorCount = errCount, warningCount = warnCount, updatedAt = System.currentTimeMillis()))
  }

  fun toggleDiagnosticResolved(issue: DiagnosticIssueEntity) {
    viewModelScope.launch(Dispatchers.IO) {
      db.diagnosticDao().setResolved(issue.id, !issue.resolved)
    }
  }

  // Plugins
  fun togglePluginEnabled(plugin: PluginScriptEntity) {
    viewModelScope.launch(Dispatchers.IO) {
      db.pluginDao().updatePlugin(plugin.copy(enabled = !plugin.enabled, updatedAt = System.currentTimeMillis()))
    }
  }

  fun runPlugin(plugin: PluginScriptEntity, dryRun: Boolean) {
    val proj = activeProject.value ?: run {
      _toastEvents.tryEmit("Load or create an APK project first")
      return
    }
    viewModelScope.launch(Dispatchers.IO) {
      val (result, issues) = PluginInterpreter.executePlugin(plugin, proj, dryRun)
      _lastPluginRun.value = result
      if (!dryRun) {
        if (issues.isNotEmpty()) db.diagnosticDao().insertAll(issues)
        db.pluginDao().updatePlugin(plugin.copy(lastRunSummary = result.summary, updatedAt = System.currentTimeMillis()))
        if (result.modifiedFilesCount > 0 && _selectedFilePath.value.isNotBlank()) {
          _editorText.value = pipeline.readFile(proj, _selectedFilePath.value)
        }
      }
      _toastEvents.tryEmit(result.summary)
    }
  }

  private suspend fun runEnabledAuditsInternal(proj: ApkProjectEntity) {
    val enabled = db.pluginDao().getEnabledPlugins().filter { it.category != PluginCategory.TRANSFORM }
    val allIssues = mutableListOf<DiagnosticIssueEntity>()
    for (plugin in enabled) {
      val (res, issues) = PluginInterpreter.executePlugin(plugin, proj, dryRun = false)
      allIssues += issues
      db.pluginDao().updatePlugin(plugin.copy(lastRunSummary = res.summary, updatedAt = System.currentTimeMillis()))
    }
    if (allIssues.isNotEmpty()) {
      db.diagnosticDao().insertAll(allIssues)
      db.projectDao().updateProject(
        proj.copy(
          errorCount = proj.errorCount + allIssues.count { it.severity == DiagnosticSeverity.ERROR },
          warningCount = proj.warningCount + allIssues.count { it.severity == DiagnosticSeverity.WARNING },
        )
      )
    }
  }

  fun saveCustomPlugin(
    name: String,
    description: String,
    mode: PluginMode,
    category: PluginCategory,
    scriptJson: String,
  ) {
    viewModelScope.launch(Dispatchers.IO) {
      val parsed = PluginInterpreter.parseScript(scriptJson)
      if (parsed.isFailure) {
        _toastEvents.tryEmit("Invalid script JSON: ${parsed.exceptionOrNull()?.message}")
        return@launch
      }
      db.pluginDao().insertPlugin(
        PluginScriptEntity(
          name = name.ifBlank { "Custom REA Rule" },
          description = description.ifBlank { "User automation script" },
          mode = mode,
          category = category,
          enabled = true,
          builtIn = false,
          scriptJson = scriptJson,
        )
      )
      _toastEvents.tryEmit("Saved plugin '$name'")
    }
  }

  fun saveBeginnerRecipe(
    name: String,
    scope: String,
    actionType: String,
    pattern: String,
    replacement: String,
    severity: String,
  ) {
    val script = ReaPluginScript(
      description = "Beginner visual recipe: $actionType on $scope",
      steps = listOf(
        ReaPluginAction(
          actionType = actionType,
          targetScope = scope,
          pattern = pattern,
          replacement = replacement,
          severity = severity,
          message = name,
        )
      ),
    )
    val json = Json { prettyPrint = true }.encodeToString(script)
    val cat = if (actionType == "REPLACE_REGEX" || actionType == "INJECT_SMALI_LOG") PluginCategory.TRANSFORM else PluginCategory.AUDIT
    saveCustomPlugin(name, "Beginner recipe ($scope)", PluginMode.BEGINNER_RECIPE, cat, json)
  }

  fun deleteCustomPlugin(plugin: PluginScriptEntity) {
    viewModelScope.launch(Dispatchers.IO) {
      db.pluginDao().deleteCustomPlugin(plugin.id)
      _toastEvents.tryEmit("Deleted plugin ${plugin.name}")
    }
  }

  // AI Copilot
  fun openAiSheet(seedPrompt: String = "") {
    _aiContextSeed.value = seedPrompt
    _aiError.value = null
    _isAiSheetOpen.value = true
  }

  fun closeAiSheet() {
    _isAiSheetOpen.value = false
  }

  fun openAiFixForDiagnostic(issue: DiagnosticIssueEntity) {
    viewModelScope.launch(Dispatchers.IO) {
      val proj = activeProject.value
      if (proj != null && issue.filePath.isNotBlank() && !issue.filePath.endsWith("/")) {
        val text = pipeline.readFile(proj, issue.filePath)
        if (!text.startsWith("// File not found")) {
          _selectedFilePath.value = issue.filePath
          _editorText.value = text
          _editorLanguage.value = when {
            issue.filePath.endsWith(".java") -> CodeLanguage.JAVA
            issue.filePath.endsWith(".smali") -> CodeLanguage.SMALI
            issue.filePath.endsWith(".xml") -> CodeLanguage.XML
            else -> CodeLanguage.TEXT
          }
        }
      }
      openAiSheet("Fix this ${issue.source.name} issue at line ${issue.lineNumber} in ${issue.filePath}:\n${issue.title}: ${issue.message}\nReturn the corrected full file in a fenced code block.")
    }
  }

  fun openAiWithLogcatErrors(entries: List<LogcatEntry>) {
    val errLines = entries
      .filter { it.level == LogLevel.ERROR || it.level == LogLevel.FATAL || it.level == LogLevel.WARN }
      .takeLast(25)
      .joinToString("\n") { "${it.timestamp} ${it.level.code}/${it.tag}: ${it.message}" }
    openAiSheet("Analyze these Android Logcat errors and suggest exact root causes & fixes:\n\n$errLines")
  }

  fun setAiAgentMode(enabled: Boolean) {
    _aiAgentMode.value = enabled
  }

  fun clearAiAgentTrace() {
    _aiAgentSteps.value = emptyList()
    _aiProposal.value = null
    _aiError.value = null
    _aiStatusText.value = ""
  }

  fun runAiPrompt(userInstruction: String) {
    if (_aiAgentMode.value) {
      runAiAgent(userInstruction)
    } else {
      runAiSingleShot(userInstruction)
    }
  }

  private fun buildFullProjectContextSnapshot(): String {
    val proj = activeProject.value
    val files = _workspaceFiles.value
    val diags = diagnostics.value
    val logs = logcatEngine.entries.value
    val pluginList = plugins.value
    val activePath = _selectedFilePath.value
    val activeCode = _editorText.value.take(10_000)

    return buildString {
      if (proj != null) {
        appendLine("=== ACTIVE PROJECT ===")
        appendLine("Name: ${proj.name} | Package: ${proj.packageName} | Type: ${proj.projectType.name}")
        appendLine("Version: ${proj.versionName} (${proj.versionCode}) | minSdk=${proj.minSdk}, targetSdk=${proj.targetSdk}")
        appendLine("DEX=${proj.dexCount}, SmaliClasses=${proj.smaliClassCount}, JavaClasses=${proj.javaClassCount}, Signed=${proj.isSigned}")
        appendLine("ABIs: ${proj.nativeAbis}")
        appendLine("Permissions: ${proj.permissionsSummary.take(400)}")
        appendLine("Status: ${proj.buildStatus.name} | Errors=${proj.errorCount}, Warnings=${proj.warningCount}")
      } else {
        appendLine("=== ACTIVE PROJECT: None loaded ===")
      }

      if (files.isNotEmpty()) {
        appendLine("\n=== DECOMPILED FILE INDEX (${files.size} total, showing up to 140) ===")
        files.take(140).forEach { appendLine("- ${it.relativePath} (${it.language.name}, ${it.sizeBytes}B)") }
      }

      if (activePath.isNotBlank() && activeCode.isNotBlank()) {
        appendLine("\n=== CURRENT OPEN FILE: $activePath ===")
        appendLine(activeCode)
      }

      appendLine("\n=== DIAGNOSTICS & ERRORS (${diags.size} total) ===")
      if (diags.isEmpty()) {
        appendLine("No errors or warnings recorded.")
      } else {
        diags.take(35).forEach { d ->
          val state = if (d.resolved) "RESOLVED" else "OPEN"
          appendLine("[$state] ${d.severity.name}/${d.source.name} ${d.filePath}:${d.lineNumber} - ${d.title}: ${d.message}")
        }
      }

      appendLine("\n=== RECENT LOGCAT (${logs.size} buffered, showing latest 35) ===")
      if (logs.isEmpty()) {
        appendLine("No logcat entries yet.")
      } else {
        logs.takeLast(35).forEach { l ->
          appendLine("${l.timestamp} ${l.level.code}/${l.tag}: ${l.message.take(180)}")
        }
      }

      if (pluginList.isNotEmpty()) {
        appendLine("\n=== PLUGINS (${pluginList.size}) ===")
        pluginList.forEach { p ->
          appendLine("- ${p.name} [${p.mode.name}, enabled=${p.enabled}] (${p.lastRunSummary})")
        }
      }
    }
  }

  private fun runAiSingleShot(userInstruction: String) {
    viewModelScope.launch {
      _aiLoading.value = true
      _aiError.value = null
      _aiStatusText.value = "Sending full workspace context..."
      val provider = activeAiProvider.value
      val config = vault.getProviderConfig(provider)
      val lang = _editorLanguage.value

      val systemPrompt = """
        You are REA Studio's expert on-device Android reverse-engineering & Java/Smali engineering assistant.
        You have full visibility into the project files, decoded AndroidManifest.xml, JADX Java code, Smali code, compiler diagnostics (ECJ/D8/Smali/apksig), plugins, and live Logcat.
        When proposing edits to the currently open file, explain concisely and output the complete updated file inside a single fenced code block (```smali, ```java, or ```xml).
      """.trimIndent()

      val fullPrompt = "Task: $userInstruction\n\n${buildFullProjectContextSnapshot()}"
      val res = aiService.sendPrompt(config, systemPrompt, fullPrompt, lang)
      _aiLoading.value = false
      _aiStatusText.value = ""
      res.onSuccess { _aiProposal.value = it }
        .onFailure { _aiError.value = it.message ?: "AI request failed" }
    }
  }

  private fun runAiAgent(userInstruction: String) {
    viewModelScope.launch {
      _aiLoading.value = true
      _aiError.value = null
      _aiProposal.value = null
      _aiAgentSteps.value = emptyList()

      val provider = activeAiProvider.value
      val config = vault.getProviderConfig(provider)
      val maxSteps = 6
      val transcript = StringBuilder()
      transcript.appendLine("USER TASK: $userInstruction")
      transcript.appendLine()
      transcript.appendLine(buildFullProjectContextSnapshot())

      val systemPrompt = """
        You are REA Studio's autonomous Android Reverse-Engineering & Build Agent running directly on the user's phone.
        You have FULL ACCESS to all decompiled files, AndroidManifest.xml, Java (JADX), Smali, compiler diagnostics, plugins, live Logcat, and the on-device toolchain (JADX, Baksmali, Smali, ECJ+D8, apksig).

        On EVERY turn, respond with ONLY ONE valid JSON object (inside a ```json fenced block or raw JSON) representing your next action:
        1. Read any workspace file:
           {"action":"read_file","path":"decoded/AndroidManifest.xml"}
        2. Write/edit/create any decompiled file (.java, .smali, .xml):
           {"action":"write_file","path":"java/com/example/MainActivity.java","content":"...full file content..."}
        3. Search across all decompiled files:
           {"action":"search_code","query":"http://"}
        4. Decompile a class to Java using JADX:
           {"action":"decompile_class","class_name":"com.example.MainActivity"}
        5. Disassemble a DEX file to Smali using Baksmali:
           {"action":"disassemble_dex","dex_name":"classes2.dex"}
        6. Validate syntax/compile a single .java or .smali file:
           {"action":"validate_file","path":"java/com/example/MainActivity.java"}
        7. Compile (ECJ+D8 or Smali), repackage APK, and sign with apksig v1/v2/v3:
           {"action":"compile_and_sign"}
        8. Run an installed REA plugin ("dry_run": true or false):
           {"action":"run_plugin","plugin_name":"Manifest Security Audit","dry_run":false}
        9. Read fresh Logcat & compiler diagnostics ("level": "V"|"D"|"I"|"W"|"E"):
           {"action":"read_logs","level":"W"}
        10. Finish and report clearly to the user:
           {"action":"done","summary":"Clear explanation of what you inspected, edited, compiled, or fixed."}

        Rules:
        - Always inspect files before editing if you don't already have their full content.
        - After editing code, run "compile_and_sign" or "validate_file" to verify there are no errors, and fix any errors returned!
        - Output ONLY ONE JSON action object per response.
      """.trimIndent()

      var finished = false
      try {
        for (stepIdx in 1..maxSteps) {
          _aiStatusText.value = "Agent step $stepIdx/$maxSteps (${provider.displayName})..."
          val res = aiService.sendPrompt(
            config = config,
            systemPrompt = systemPrompt,
            userPrompt = transcript.toString().takeLast(28_000),
            targetLanguage = _editorLanguage.value,
          )
          val reply = res.getOrElse { err ->
            _aiError.value = err.message ?: "AI Agent request failed"
            break
          }

          val actionObj = aiService.extractAgentActionJson(reply.explanation)
          if (actionObj == null) {
            // Model replied with prose/code directly — surface as final proposal
            _aiProposal.value = reply
            appendAgentStep("reply", provider.displayName, "Completed with direct response", false)
            finished = true
            break
          }

          val action = actionObj.optString("action").trim()
          if (action == "done") {
            val summary = actionObj.optString("summary").ifBlank { reply.explanation }
            _aiProposal.value = AiPatchProposal(
              provider = provider,
              model = config.model,
              explanation = summary,
              suggestedCode = null,
              targetLanguage = _editorLanguage.value,
            )
            appendAgentStep("done", "Finished", summary.take(140), false)
            finished = true
            break
          }

          val (toolTarget, toolResult, isErr) = withContext(Dispatchers.IO) {
            executeAgentAction(action, actionObj)
          }
          appendAgentStep(action, toolTarget, toolResult.take(220), isErr)
          transcript.appendLine("\n--- STEP $stepIdx ACTION: $action ($toolTarget) ---")
          transcript.appendLine("TOOL RESULT:\n${toolResult.take(8_000)}")
          transcript.appendLine("Continue with the next single JSON action, or call {\"action\":\"done\",\"summary\":\"...\"} when complete.")
        }

        if (!finished && _aiError.value == null && _aiProposal.value == null) {
          _aiProposal.value = AiPatchProposal(
            provider = provider,
            model = config.model,
            explanation = "Agent reached the $maxSteps-step limit. Review the tool trace above or send a follow-up prompt to continue.",
            suggestedCode = null,
            targetLanguage = _editorLanguage.value,
          )
        }
      } finally {
        _aiLoading.value = false
        _aiStatusText.value = ""
      }
    }
  }

  private fun appendAgentStep(action: String, target: String, summary: String, isError: Boolean) {
    val step = AiAgentStep(
      id = agentStepCounter++,
      action = action,
      target = target,
      resultSummary = summary,
      isError = isError,
    )
    _aiAgentSteps.value = _aiAgentSteps.value + step
  }

  private suspend fun executeAgentAction(action: String, obj: org.json.JSONObject): Triple<String, String, Boolean> {
    val proj = activeProject.value
      ?: return Triple("workspace", "No active APK/Java project is open. Ask the user to import an APK, create a Java App, or load the Sample APK.", true)

    return try {
      when (action) {
        "read_file" -> {
          val path = obj.optString("path").trim()
          val text = pipeline.readFile(proj, path)
          val err = text.startsWith("// File not found")
          Triple(path, text.take(10_000), err)
        }
        "write_file" -> {
          val path = obj.optString("path").trim()
          val content = obj.optString("content")
          if (path.isBlank() || content.isBlank()) {
            Triple(path.ifBlank { "file" }, "Missing path or content for write_file.", true)
          } else {
            val saved = pipeline.saveFile(proj, path, content)
            if (saved) {
              _selectedFilePath.value = path
              _editorText.value = content
              _editorLanguage.value = when {
                path.endsWith(".java") -> CodeLanguage.JAVA
                path.endsWith(".smali") -> CodeLanguage.SMALI
                path.endsWith(".xml") -> CodeLanguage.XML
                else -> CodeLanguage.TEXT
              }
              _isEditorDirty.value = false
              refreshWorkspaceFiles(proj)
              Triple(path, "Successfully wrote ${content.length} chars to $path and updated Editor.", false)
            } else {
              Triple(path, "Blocked unsafe file path outside workspace.", true)
            }
          }
        }
        "search_code" -> {
          val query = obj.optString("query")
          Triple(query, pipeline.searchWorkspace(proj, query), false)
        }
        "decompile_class" -> {
          val cls = obj.optString("class_name").trim()
          val res = pipeline.resolveJavaCounterpart(proj, "smali/classes/${cls.replace('.', '/')}.smali")
          if (res.success) {
            val rel = "java/" + res.fullName.replace('.', '/') + ".java"
            _selectedFilePath.value = rel
            _editorLanguage.value = CodeLanguage.JAVA
            _editorText.value = res.javaCode
            _isEditorDirty.value = false
            refreshWorkspaceFiles(proj)
            Triple(cls, "Decompiled $cls -> $rel (${res.javaCode.length} chars):\n${res.javaCode.take(5000)}", false)
          } else {
            Triple(cls, "JADX failed: ${res.errorMessage}", true)
          }
        }
        "disassemble_dex" -> {
          val dex = obj.optString("dex_name").ifBlank { "classes.dex" }
          val msg = pipeline.disassembleDexByName(proj, dex)
          refreshWorkspaceFiles(proj)
          Triple(dex, msg, msg.contains("not found"))
        }
        "validate_file" -> {
          val path = obj.optString("path").ifBlank { _selectedFilePath.value }
          val issues = pipeline.validateSingleFile(proj, path)
          updateBuildDiagnostics(proj, issues)
          val text = if (issues.isEmpty()) "OK: No syntax/compiler errors in $path."
          else issues.joinToString("\n") { "${it.severity}/${it.source} line ${it.lineNumber}: ${it.message}" }
          Triple(path, text, issues.any { it.severity == DiagnosticSeverity.ERROR })
        }
        "compile_and_sign" -> {
          val activeKey = getOrEnsureActiveKey()
          val creds = vault.getKeystoreCredentials(activeKey.id) ?: ("reastudio" to "reastudio")
          val result = pipeline.rebuildAndSign(proj, activeKey, creds) { _pipelineProgress.value = it }
          updateBuildDiagnostics(proj, result.diagnostics)
          _lastVerification.value = result.verification
          val updatedProj = proj.copy(
            buildStatus = if (result.success) BuildStatus.READY else BuildStatus.ERROR,
            signedApkPath = result.signedApkFile?.absolutePath ?: proj.signedApkPath,
            isSigned = result.verification?.verified == true,
            updatedAt = System.currentTimeMillis(),
          )
          db.projectDao().updateProject(updatedProj)
          refreshWorkspaceFiles(updatedProj)
          val diagDump = if (result.diagnostics.isEmpty()) "" else "\nDiagnostics:\n" + result.diagnostics.joinToString("\n") {
            "${it.severity}/${it.source} ${it.filePath}:${it.lineNumber}: ${it.message}"
          }
          Triple("APK Build", result.summary + diagDump, !result.success)
        }
        "run_plugin" -> {
          val name = obj.optString("plugin_name")
          val dryRun = obj.optBoolean("dry_run", false)
          val match = plugins.value.firstOrNull { it.name.contains(name, ignoreCase = true) }
            ?: return Triple(name, "Plugin '$name' not found.", true)
          val (runRes, issues) = PluginInterpreter.executePlugin(match, proj, dryRun)
          _lastPluginRun.value = runRes
          if (!dryRun && issues.isNotEmpty()) db.diagnosticDao().insertAll(issues)
          val detail = runRes.matches.take(15).joinToString("\n") { "${it.filePath}:${it.lineNumber} ${it.previewLine}" }
          Triple(match.name, "${runRes.summary}\n$detail", false)
        }
        "read_logs" -> {
          val lvl = obj.optString("level", "W").uppercase()
          val minPrio = LogLevel.entries.firstOrNull { it.code == lvl }?.priority ?: 2
          val logLines = logcatEngine.entries.value
            .filter { it.level.priority >= minPrio }
            .takeLast(40)
            .joinToString("\n") { "${it.timestamp} ${it.level.code}/${it.tag}: ${it.message}" }
          val diagLines = diagnostics.value.take(25)
            .joinToString("\n") { "${it.severity}/${it.source} ${it.filePath}:${it.lineNumber}: ${it.message}" }
          Triple("Logs ($lvl+)", "LOGCAT:\n${logLines.ifBlank { "(none)" }}\n\nDIAGNOSTICS:\n${diagLines.ifBlank { "(none)" }}", false)
        }
        else -> Triple(action, "Unknown tool action '$action'. Use one of the documented JSON actions.", true)
      }
    } catch (t: Throwable) {
      Triple(action, "Tool error: ${t.message}", true)
    }
  }

  fun applyAiSuggestedCode(andRebuild: Boolean) {
    val code = _aiProposal.value?.suggestedCode ?: return
    val proj = activeProject.value ?: return
    val path = _selectedFilePath.value
    if (path.isBlank()) {
      _toastEvents.tryEmit("Open a file in the Editor first to apply patch")
      return
    }
    _editorText.value = code
    _isEditorDirty.value = false
    viewModelScope.launch(Dispatchers.IO) {
      pipeline.saveFile(proj, path, code)
      _isAiSheetOpen.value = false
      if (andRebuild) {
        buildAndSignActiveProject()
      } else {
        val issues = pipeline.validateSingleFile(proj, path)
        updateBuildDiagnostics(proj, issues)
        _toastEvents.tryEmit("Applied AI patch to $path")
      }
    }
  }

  // AI Provider Vault Settings
  fun selectAiProvider(provider: AiProvider) {
    viewModelScope.launch { vault.setActiveProvider(provider) }
  }

  fun saveAiProviderConfig(provider: AiProvider, apiKey: String, model: String, baseUrl: String) {
    viewModelScope.launch {
      vault.saveProviderConfig(provider, apiKey, model, baseUrl)
      vault.setActiveProvider(provider)
      _toastEvents.tryEmit("Encrypted & saved ${provider.displayName} configuration")
    }
  }

  fun clearAiProviderKey(provider: AiProvider) {
    viewModelScope.launch {
      vault.clearProviderKey(provider)
      _toastEvents.tryEmit("Removed ${provider.displayName} API key")
    }
  }

  fun testAiProvider(provider: AiProvider, apiKey: String, model: String, baseUrl: String) {
    viewModelScope.launch {
      val cfg = AiProviderConfig(
        provider = provider,
        apiKey = apiKey.trim(),
        model = model.trim().ifBlank { provider.defaultModel },
        baseUrl = baseUrl.trim().ifBlank { provider.defaultBaseUrl },
      )
      _toastEvents.tryEmit("Testing ${provider.displayName}...")
      val res = aiService.testConnection(cfg)
      res.onSuccess { _toastEvents.tryEmit(it) }
        .onFailure { _toastEvents.tryEmit("Test failed: ${it.message}") }
    }
  }

  // Keystore & Signing Management
  fun generateNewKeystore(alias: String, commonName: String, org: String, password: String) {
    viewModelScope.launch(Dispatchers.IO) {
      try {
        val safeAlias = alias.replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank { "reakey" }
        val file = File(getApplication<Application>().filesDir, "keystores/${safeAlias}_${System.currentTimeMillis()}.p12")
        val entity = ApkSignerEngine.generateKeystore(
          outputFile = file,
          alias = safeAlias,
          commonName = commonName.ifBlank { "REA User" },
          organization = org.ifBlank { "REA Studio" },
          storePassword = password,
          keyPassword = password,
        )
        db.signingKeyDao().clearActiveKeys()
        val id = db.signingKeyDao().insertKey(entity.copy(isActive = true))
        vault.saveKeystoreCredentials(id, password, password)
        _toastEvents.tryEmit("Generated & activated keystore '$safeAlias'")
      } catch (t: Throwable) {
        _toastEvents.tryEmit("Keystore generation failed: ${t.message}")
      }
    }
  }

  fun importKeystore(uri: Uri, label: String, storePassword: String, aliasOverride: String) {
    viewModelScope.launch(Dispatchers.IO) {
      try {
        val name = resolveDisplayName(uri) ?: "imported.p12"
        val dest = File(getApplication<Application>().filesDir, "keystores/imp_${System.currentTimeMillis()}_$name")
        dest.parentFile?.mkdirs()
        getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
          FileOutputStream(dest).use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("Cannot open keystore file")

        val (storeType, alias) = ApkSignerEngine.inspectImportedKeystore(dest, storePassword, aliasOverride)
        db.signingKeyDao().clearActiveKeys()
        val id = db.signingKeyDao().insertKey(
          SigningKeyEntity(
            label = label.ifBlank { "$name ($alias)" },
            alias = alias,
            algorithm = "$storeType Keystore",
            subjectDn = "Imported ($alias)",
            keystorePath = dest.absolutePath,
            storeType = storeType,
            isActive = true,
          )
        )
        vault.saveKeystoreCredentials(id, storePassword, storePassword)
        _toastEvents.tryEmit("Imported & activated keystore '$alias'")
      } catch (t: Throwable) {
        _toastEvents.tryEmit("Keystore import failed: ${t.message}")
      }
    }
  }

  fun setActiveSigningKey(key: SigningKeyEntity) {
    viewModelScope.launch(Dispatchers.IO) {
      db.signingKeyDao().clearActiveKeys()
      db.signingKeyDao().markActive(key.id)
      _toastEvents.tryEmit("Active signing key: ${key.alias}")
    }
  }

  private suspend fun getOrEnsureActiveKey(): SigningKeyEntity {
    db.signingKeyDao().getActiveKey()?.let { return it }
    val res = pipeline.ensureDefaultKeystore(0)!!
    val id = db.signingKeyDao().insertKey(res.first)
    vault.saveKeystoreCredentials(id, res.second.first, res.second.second)
    return res.first.copy(id = id)
  }

  private fun resolveDisplayName(uri: Uri): String? {
    var name: String? = null
    getApplication<Application>().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
      val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
      if (idx >= 0 && cursor.moveToFirst()) {
        name = cursor.getString(idx)
      }
    }
    return name
  }

  override fun onCleared() {
    super.onCleared()
    logcatEngine.stop()
  }
}
