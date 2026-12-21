package com.example

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.ReaViewModel
import com.example.ui.components.AiCopilotSheet
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.LogcatScreen
import com.example.ui.screens.PluginsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.DeepSlate
import com.example.ui.theme.MidnightSlate
import com.example.ui.theme.ReaStudioTheme
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SoftViolet
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.serialization.Serializable

@Serializable object DashboardRoute
@Serializable object EditorRoute
@Serializable object PluginsRoute
@Serializable object LogcatRoute
@Serializable object SettingsRoute

private data class NavTab(
  val route: Any,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val tag: String,
)

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#0B0F17")),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#131A26")),
    )
    setContent {
      ReaStudioTheme {
        ReaStudioApp()
      }
    }
  }
}

@Composable
fun ReaStudioApp(vm: ReaViewModel = viewModel()) {
  val navController = rememberNavController()
  val snackbarHostState = remember { SnackbarHostState() }

  val projects by vm.projects.collectAsStateWithLifecycle()
  val activeProject by vm.activeProject.collectAsStateWithLifecycle()
  val diagnostics by vm.diagnostics.collectAsStateWithLifecycle()
  val plugins by vm.plugins.collectAsStateWithLifecycle()
  val signingKeys by vm.signingKeys.collectAsStateWithLifecycle()
  val activeProvider by vm.activeAiProvider.collectAsStateWithLifecycle()
  val aiConfigs by vm.aiConfigs.collectAsStateWithLifecycle()
  val pipelineProgress by vm.pipelineProgress.collectAsStateWithLifecycle()
  val verification by vm.lastVerification.collectAsStateWithLifecycle()

  val workspaceFiles by vm.workspaceFiles.collectAsStateWithLifecycle()
  val selectedFilePath by vm.selectedFilePath.collectAsStateWithLifecycle()
  val editorText by vm.editorText.collectAsStateWithLifecycle()
  val editorLanguage by vm.editorLanguage.collectAsStateWithLifecycle()
  val isEditorDirty by vm.isEditorDirty.collectAsStateWithLifecycle()
  val highlightLine by vm.highlightLine.collectAsStateWithLifecycle()

  val isAiSheetOpen by vm.isAiSheetOpen.collectAsStateWithLifecycle()
  val aiLoading by vm.aiLoading.collectAsStateWithLifecycle()
  val aiProposal by vm.aiProposal.collectAsStateWithLifecycle()
  val aiError by vm.aiError.collectAsStateWithLifecycle()
  val aiContextSeed by vm.aiContextSeed.collectAsStateWithLifecycle()
  val aiAgentMode by vm.aiAgentMode.collectAsStateWithLifecycle()
  val aiAgentSteps by vm.aiAgentSteps.collectAsStateWithLifecycle()
  val aiStatusText by vm.aiStatusText.collectAsStateWithLifecycle()

  val lastPluginRun by vm.lastPluginRun.collectAsStateWithLifecycle()
  val logcatEntries by vm.logcatEngine.entries.collectAsStateWithLifecycle()
  val logcatPaused by vm.logcatEngine.isPaused.collectAsStateWithLifecycle()

  var pendingKeystoreUri by remember { mutableStateOf<Uri?>(null) }

  val importApkLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    uri?.let { vm.importApk(it) }
  }

  val exportApkLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive"),
  ) { uri ->
    uri?.let { vm.exportSignedApk(it) }
  }

  val importKeystoreLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    pendingKeystoreUri = uri
  }

  LaunchedEffect(Unit) {
    vm.toastEvents.collect { msg ->
      snackbarHostState.showSnackbar(msg)
    }
  }

  LaunchedEffect(Unit) {
    vm.navigateToEditorSignal.collect {
      navController.navigate(EditorRoute) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
      }
    }
  }

  val tabs = remember {
    listOf(
      NavTab(DashboardRoute, "Dashboard", Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
      NavTab(EditorRoute, "Editor", Icons.Filled.Code, Icons.Outlined.Code, "nav_editor"),
      NavTab(PluginsRoute, "Plugins", Icons.Filled.Extension, Icons.Outlined.Extension, "nav_plugins"),
      NavTab(LogcatRoute, "Logcat", Icons.Filled.Terminal, Icons.Outlined.Terminal, "nav_logcat"),
      NavTab(SettingsRoute, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings"),
    )
  }

  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentDest = backStackEntry?.destination

  fun navigateToTab(route: Any) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 720.dp

    Scaffold(
      containerColor = DeepSlate,
      snackbarHost = { SnackbarHost(snackbarHostState) },
      bottomBar = {
        if (!useRail) {
          NavigationBar(
            containerColor = MidnightSlate,
            windowInsets = WindowInsets.navigationBars,
          ) {
            tabs.forEach { tab ->
              val selected = currentDest?.hasRoute(tab.route::class) == true
              NavigationBarItem(
                selected = selected,
                onClick = { navigateToTab(tab.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.label,
                  )
                },
                label = { Text(tab.label, maxLines = 1) },
                modifier = Modifier.testTag(tab.tag),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (useRail) {
          NavigationRail(
            containerColor = MidnightSlate,
            modifier = Modifier.fillMaxHeight(),
          ) {
            tabs.forEach { tab ->
              val selected = currentDest?.hasRoute(tab.route::class) == true
              NavigationRailItem(
                selected = selected,
                onClick = { navigateToTab(tab.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.label,
                  )
                },
                label = { Text(tab.label) },
                modifier = Modifier.testTag(tab.tag),
              )
            }
          }
        }

        Column(modifier = Modifier.weight(1f).fillMaxSize()) {
          // Persistent Top Workbench Bar with prominent "Edit with AI" action
          Surface(
            color = MidnightSlate,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = activeProject?.name ?: "REA Studio",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = selectedFilePath.substringAfterLast('/').ifBlank {
                      activeProject?.packageName ?: "On-device APK & Java IDE"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Spacer(Modifier.width(12.dp))
                Button(
                  onClick = { vm.openAiSheet() },
                  shape = RoundedCornerShape(12.dp),
                  colors = ButtonDefaults.buttonColors(
                    containerColor = SoftViolet,
                    contentColor = MidnightSlate,
                  ),
                  modifier = Modifier.testTag("top_edit_with_ai_button"),
                ) {
                  Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = "Edit with AI",
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(Modifier.width(6.dp))
                  Text(
                    text = "Edit with AI",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                  )
                }
              }
              HorizontalDivider(color = SlateBorder)
            }
          }

          Box(modifier = Modifier.weight(1f).fillMaxSize()) {
            NavHost(navController = navController, startDestination = DashboardRoute) {
              composable<DashboardRoute> {
              DashboardScreen(
                projects = projects,
                activeProject = activeProject,
                diagnostics = diagnostics,
                pipelineProgress = pipelineProgress,
                verification = verification,
                onImportApkClick = {
                  importApkLauncher.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*"))
                },
                onCreateJavaApp = { name, pkg -> vm.createNewJavaApp(name, pkg) },
                onLoadSampleApk = { vm.loadSampleDiagnosticApk() },
                onSelectProject = { vm.selectProject(it) },
                onDeleteProject = { vm.deleteProject(it) },
                onBuildAndSign = { vm.buildAndSignActiveProject() },
                onExportSignedApk = {
                  val base = activeProject?.name?.replace(" ", "_") ?: "rea_signed"
                  exportApkLauncher.launch("${base}_signed.apk")
                },
                onOpenDiagnosticLine = { issue ->
                  vm.openFile(issue.filePath, issue.lineNumber, switchToEditor = true)
                },
                onFixDiagnosticWithAi = { issue -> vm.openAiFixForDiagnostic(issue) },
                onToggleDiagnosticResolved = { issue -> vm.toggleDiagnosticResolved(issue) },
              )
            }
            composable<EditorRoute> {
              EditorScreen(
                activeProject = activeProject,
                files = workspaceFiles,
                selectedFilePath = selectedFilePath,
                editorText = editorText,
                editorLanguage = editorLanguage,
                isDirty = isEditorDirty,
                highlightLine = highlightLine,
                onSelectFile = { path -> vm.openFile(path) },
                onSwitchLanguageMode = { lang -> vm.switchClassLanguageMode(lang) },
                onEditorTextChange = { vm.updateEditorText(it) },
                onSaveAndValidate = { vm.saveAndValidateCurrentFile() },
                onBuildAndSign = { vm.buildAndSignActiveProject() },
                onOpenAiCopilot = { vm.openAiSheet() },
              )
            }
            composable<PluginsRoute> {
              PluginsScreen(
                plugins = plugins,
                lastRunResult = lastPluginRun,
                hasActiveProject = activeProject != null,
                onToggleEnabled = { vm.togglePluginEnabled(it) },
                onRunPlugin = { plugin, dryRun -> vm.runPlugin(plugin, dryRun) },
                onSaveBeginnerRecipe = { name, scope, action, pattern, repl, sev ->
                  vm.saveBeginnerRecipe(name, scope, action, pattern, repl, sev)
                },
                onSaveProScript = { name, desc, cat, json ->
                  vm.saveCustomPlugin(name, desc, com.example.data.model.PluginMode.PRO_SCRIPT, cat, json)
                },
                onDeletePlugin = { vm.deleteCustomPlugin(it) },
              )
            }
            composable<LogcatRoute> {
              LogcatScreen(
                entries = logcatEntries,
                isPaused = logcatPaused,
                onTogglePause = { vm.logcatEngine.togglePause() },
                onClear = { vm.logcatEngine.clear() },
                onAnalyzeErrorsWithAi = { vm.openAiWithLogcatErrors(it) },
              )
            }
            composable<SettingsRoute> {
              SettingsScreen(
                activeProvider = activeProvider,
                aiConfigs = aiConfigs,
                signingKeys = signingKeys,
                onSelectProvider = { vm.selectAiProvider(it) },
                onSaveProviderConfig = { p, k, m, u -> vm.saveAiProviderConfig(p, k, m, u) },
                onClearProviderKey = { vm.clearAiProviderKey(it) },
                onTestProvider = { p, k, m, u -> vm.testAiProvider(p, k, m, u) },
                onGenerateKeystore = { alias, cn, org, pass -> vm.generateNewKeystore(alias, cn, org, pass) },
                onPickImportKeystore = { importKeystoreLauncher.launch(arrayOf("*/*")) },
                onActivateKey = { vm.setActiveSigningKey(it) },
              )
            }
            }
          }
        }
      }
    }
  }

  if (isAiSheetOpen) {
    AiCopilotSheet(
      activeProvider = activeProvider,
      configs = aiConfigs,
      activeFilePath = selectedFilePath,
      initialPrompt = aiContextSeed,
      isLoading = aiLoading,
      agentMode = aiAgentMode,
      agentSteps = aiAgentSteps,
      statusText = aiStatusText,
      workspaceFileCount = workspaceFiles.count { !it.isDirectory },
      diagnosticCount = diagnostics.count { !it.resolved },
      logcatCount = logcatEntries.size,
      proposal = aiProposal,
      error = aiError,
      onSelectProvider = { vm.selectAiProvider(it) },
      onToggleAgentMode = { vm.setAiAgentMode(it) },
      onClearTrace = { vm.clearAiAgentTrace() },
      onSendPrompt = { vm.runAiPrompt(it) },
      onApplyPatch = { rebuild -> vm.applyAiSuggestedCode(rebuild) },
      onOpenSettings = { navigateToTab(SettingsRoute) },
      onDismiss = { vm.closeAiSheet() },
    )
  }

  pendingKeystoreUri?.let { uri ->
    ImportKeystorePasswordDialog(
      onDismiss = { pendingKeystoreUri = null },
      onConfirm = { label, pass, alias ->
        pendingKeystoreUri = null
        vm.importKeystore(uri, label, pass, alias)
      },
    )
  }
}

@Composable
private fun ImportKeystorePasswordDialog(
  onDismiss: () -> Unit,
  onConfirm: (String, String, String) -> Unit,
) {
  var label by remember { mutableStateOf("Imported Keystore") }
  var password by remember { mutableStateOf("") }
  var alias by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = MidnightSlate,
    title = { Text("Unlock Imported Keystore") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Display Label") }, singleLine = true)
        OutlinedTextField(
          value = password,
          onValueChange = { password = it },
          label = { Text("Keystore Password") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
        )
        OutlinedTextField(
          value = alias,
          onValueChange = { alias = it },
          label = { Text("Key Alias (optional)") },
          singleLine = true,
        )
      }
    },
    confirmButton = {
      Button(onClick = { onConfirm(label, password, alias) }) { Text("Import") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
