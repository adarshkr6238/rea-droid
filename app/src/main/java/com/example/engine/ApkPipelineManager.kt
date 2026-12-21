package com.example.engine

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.data.local.ApkProjectEntity
import com.example.data.local.DiagnosticIssueEntity
import com.example.data.local.SigningKeyEntity
import com.example.data.model.BuildStatus
import com.example.data.model.CodeLanguage
import com.example.data.model.DiagnosticSeverity
import com.example.data.model.DiagnosticSource
import com.example.data.model.PipelineProgress
import com.example.data.model.ProjectType
import com.example.data.model.SignatureVerificationResult
import com.example.data.model.WorkspaceFileItem
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ImportProjectResult(
  val project: ApkProjectEntity,
  val diagnostics: List<DiagnosticIssueEntity>,
)

data class RebuildResult(
  val success: Boolean,
  val signedApkFile: File?,
  val verification: SignatureVerificationResult?,
  val diagnostics: List<DiagnosticIssueEntity>,
  val summary: String,
)

class ApkPipelineManager(private val context: Context) {

  companion object {
    private const val TAG = "ReaPipeline"
    const val BUNDLED_SAMPLE_APK_ASSET = "com.ansangha.drdriving_1.69-69_minAPI16_nodpi.apk"
    const val BUNDLED_SAMPLE_APK_NAME = "Dr. Driving 1.69 (Sample)"
  }

  private val projectsRoot: File
    get() = File(context.filesDir, "rea_projects").apply { mkdirs() }

  private val stubJarFile: File
    get() = File(context.filesDir, "toolchain/android_rt_stubs.jar")

  fun ensureDefaultKeystore(existingKeysCount: Int): Pair<SigningKeyEntity, Pair<String, String>>? {
    if (existingKeysCount > 0) return null
    val ksFile = File(context.filesDir, "keystores/rea_debug.p12")
    val pass = "reastudio"
    val entity = ApkSignerEngine.generateKeystore(
      outputFile = ksFile,
      alias = "readebug",
      commonName = "REA Studio Debug",
      organization = "REA On-Device Workbench",
      storePassword = pass,
      keyPassword = pass,
    ).copy(isActive = true)
    return entity to (pass to pass)
  }

  suspend fun importApkFromUri(
    uri: Uri,
    displayName: String,
    onProgress: (PipelineProgress) -> Unit,
  ): ImportProjectResult {
    val slug = "apk_${System.currentTimeMillis()}"
    val workspace = File(projectsRoot, slug).apply { mkdirs() }
    val sourceApk = File(workspace, "source.apk")

    onProgress(PipelineProgress("Importing APK", 0.1f, "Copying $displayName into workspace...", true))
    context.contentResolver.openInputStream(uri)?.use { input ->
      FileOutputStream(sourceApk).use { output -> input.copyTo(output) }
    } ?: throw IllegalStateException("Unable to read selected APK URI.")

    return processApkWorkspace(
      workspace = workspace,
      sourceApk = sourceApk,
      projectName = displayName.removeSuffix(".apk"),
      projectType = ProjectType.IMPORTED_APK,
      onProgress = onProgress,
    )
  }

  suspend fun createNewJavaProject(
    appName: String,
    packageName: String,
    activeKey: SigningKeyEntity,
    keyPassPair: Pair<String, String>,
    onProgress: (PipelineProgress) -> Unit,
  ): ImportProjectResult {
    val safePkg = packageName.lowercase().replace(Regex("[^a-z0-9.]"), "").ifBlank { "com.rea.myapp" }
    val slug = "java_${System.currentTimeMillis()}"
    val workspace = File(projectsRoot, slug).apply { mkdirs() }
    val javaDir = File(workspace, "java")
    val pkgPath = safePkg.replace('.', '/')
    val srcPkgDir = File(javaDir, pkgPath).apply { mkdirs() }
    val decodedDir = File(workspace, "decoded").apply { mkdirs() }
    val unpackedDir = File(workspace, "unpacked").apply { mkdirs() }

    onProgress(PipelineProgress("Scaffolding Java App", 0.15f, "Creating Java sources & manifest...", true))
    val mainActivityCode = """
      package $safePkg;

      import android.app.Activity;
      import android.graphics.Color;
      import android.os.Bundle;
      import android.util.Log;
      import android.view.View;
      import android.widget.Button;
      import android.widget.LinearLayout;
      import android.widget.TextView;

      public class MainActivity extends Activity {
          private static final String TAG = "ReaJavaApp";
          private int tapCount = 0;

          @Override
          protected void onCreate(Bundle savedInstanceState) {
              super.onCreate(savedInstanceState);
              Log.i(TAG, "onCreate started for $appName");

              LinearLayout root = new LinearLayout(this);
              root.setOrientation(LinearLayout.VERTICAL);
              root.setBackgroundColor(Color.parseColor("#0B0F17"));
              root.setPadding(48, 96, 48, 48);

              TextView title = new TextView(this);
              title.setText("$appName");
              title.setTextSize(24f);
              title.setTextColor(Color.parseColor("#38BDF8"));
              root.addView(title);

              final TextView status = new TextView(this);
              status.setText(BuildHelper.formatGreeting(tapCount));
              status.setTextSize(16f);
              status.setTextColor(Color.parseColor("#E6EDF7"));
              status.setPadding(0, 24, 0, 32);
              root.addView(status);

              Button btn = new Button(this);
              btn.setText("Increment Counter");
              btn.setOnClickListener(new View.OnClickListener() {
                  @Override
                  public void onClick(View v) {
                      tapCount++;
                      status.setText(BuildHelper.formatGreeting(tapCount));
                      Log.d(TAG, "Button clicked: " + tapCount);
                  }
              });
              root.addView(btn);

              setContentView(root);
          }
      }
    """.trimIndent()

    val helperCode = """
      package $safePkg;

      public class BuildHelper {
          public static String formatGreeting(int count) {
              return "Compiled on-device with ECJ + D8! Taps: " + count;
          }
      }
    """.trimIndent()

    File(srcPkgDir, "MainActivity.java").writeText(mainActivityCode)
    File(srcPkgDir, "BuildHelper.java").writeText(helperCode)

    val manifestXml = """
      <?xml version="1.0" encoding="utf-8"?>
      <manifest xmlns:android="http://schemas.android.com/apk/res/android"
          package="$safePkg"
          android:versionCode="1"
          android:versionName="1.0">
          <uses-sdk android:minSdkVersion="24" android:targetSdkVersion="35" />
          <application android:label="$appName">
              <activity android:name="$safePkg.MainActivity" android:exported="true">
                  <intent-filter>
                      <action android:name="android.intent.action.MAIN" />
                      <category android:name="android.intent.category.LAUNCHER" />
                  </intent-filter>
              </activity>
          </application>
      </manifest>
    """.trimIndent()
    File(decodedDir, "AndroidManifest.xml").writeText(manifestXml)
    File(unpackedDir, "AndroidManifest.xml").writeBytes(
      AxmlDecoder.encodeSimpleManifest(
        packageName = safePkg,
        appLabel = appName,
        activityClassName = "$safePkg.MainActivity",
      )
    )

    onProgress(PipelineProgress("Compiling Java (ECJ + D8)", 0.45f, "Compiling .java -> .class -> classes.dex...", true))
    val compileResult = JavaCompilerEngine.compileJavaToDex(
      javaSourceDir = javaDir,
      classesOutputDir = File(workspace, "build/classes"),
      dexOutputDir = unpackedDir,
      stubJarFile = stubJarFile,
      minSdk = 24,
    )

    val diagnostics = mutableListOf<DiagnosticIssueEntity>()
    compileResult.diagnostics.forEach { err ->
      diagnostics += DiagnosticIssueEntity(
        projectId = 0,
        severity = if (err.isWarning) DiagnosticSeverity.WARNING else DiagnosticSeverity.ERROR,
        source = if (err.tool == "D8") DiagnosticSource.D8 else DiagnosticSource.ECJ,
        title = "${err.tool} Diagnostic",
        message = err.message,
        filePath = "java/${err.filePath}",
        lineNumber = err.lineNumber,
      )
    }

    var smaliCount = 0
    val dexFile = File(unpackedDir, "classes.dex")
    if (dexFile.exists()) {
      onProgress(PipelineProgress("Disassembling Smali", 0.72f, "Generating editable Smali mirror...", true))
      smaliCount = SmaliToolchain.disassembleDex(dexFile, File(workspace, "smali/classes"))
    }

    onProgress(PipelineProgress("Packaging & Signing APK", 0.90f, "Building & signing APK...", true))
    val sourceApk = File(workspace, "source.apk")
    val signedApk = File(workspace, "build/signed.apk")
    var isSigned = false
    if (dexFile.exists()) {
      zipDirectoryToApk(unpackedDir, sourceApk)
      val verify = ApkSignerEngine.signApk(
        inputApk = sourceApk,
        outputApk = signedApk,
        keyEntity = activeKey,
        storePassword = keyPassPair.first,
        keyPassword = keyPassPair.second,
      )
      isSigned = verify.verified
    }

    onProgress(PipelineProgress("Ready", 1.0f, "Java project ready", false))
    val project = ApkProjectEntity(
      name = appName,
      projectType = ProjectType.JAVA_APP,
      packageName = safePkg,
      versionName = "1.0",
      versionCode = 1,
      minSdk = 24,
      targetSdk = 35,
      dexCount = if (dexFile.exists()) 1 else 0,
      smaliClassCount = smaliCount,
      javaClassCount = 2,
      workspaceDir = workspace.absolutePath,
      sourceApkPath = sourceApk.absolutePath,
      signedApkPath = signedApk.takeIf { it.exists() }?.absolutePath,
      buildStatus = if (compileResult.success) BuildStatus.READY else BuildStatus.ERROR,
      errorCount = diagnostics.count { it.severity == DiagnosticSeverity.ERROR },
      warningCount = diagnostics.count { it.severity == DiagnosticSeverity.WARNING },
      isSigned = isSigned,
      nativeAbis = "Pure DEX (No native .so)",
      permissionsSummary = "None",
    )
    return ImportProjectResult(project, diagnostics)
  }

  suspend fun createSampleDiagnosticApk(
    activeKey: SigningKeyEntity,
    keyPassPair: Pair<String, String>,
    onProgress: (PipelineProgress) -> Unit,
  ): ImportProjectResult {
    val slug = "sample_${System.currentTimeMillis()}"
    val workspace = File(projectsRoot, slug).apply { mkdirs() }
    val sourceApk = File(workspace, "source.apk")

    onProgress(PipelineProgress("Loading Bundled Sample APK", 0.15f, "Copying $BUNDLED_SAMPLE_APK_ASSET into workspace...", true))
    context.assets.open(BUNDLED_SAMPLE_APK_ASSET).use { input ->
      FileOutputStream(sourceApk).use { output -> input.copyTo(output) }
    }

    return processApkWorkspace(
      workspace = workspace,
      sourceApk = sourceApk,
      projectName = BUNDLED_SAMPLE_APK_NAME,
      projectType = ProjectType.SAMPLE_APK,
      onProgress = onProgress,
    )
  }

  private fun processApkWorkspace(
    workspace: File,
    sourceApk: File,
    projectName: String,
    projectType: ProjectType,
    onProgress: (PipelineProgress) -> Unit,
  ): ImportProjectResult {
    val unpackedDir = File(workspace, "unpacked").apply { mkdirs() }
    val decodedDir = File(workspace, "decoded").apply { mkdirs() }
    val smaliRoot = File(workspace, "smali").apply { mkdirs() }
    val javaRoot = File(workspace, "java").apply { mkdirs() }

    onProgress(PipelineProgress("Unpacking APK Archive", 0.25f, "Extracting DEX, manifest, and assets...", true))
    val dexFiles = mutableListOf<File>()
    val abis = LinkedHashSet<String>()

    ZipInputStream(FileInputStream(sourceApk)).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        if (!entry.isDirectory) {
          val outFile = File(unpackedDir, entry.name)
          // Zip-slip protection
          if (outFile.canonicalPath.startsWith(unpackedDir.canonicalPath)) {
            outFile.parentFile?.mkdirs()
            FileOutputStream(outFile).use { fos -> zis.copyTo(fos) }
            if (entry.name.matches(Regex("^classes\\d*\\.dex$"))) {
              dexFiles += outFile
            }
            if (entry.name.startsWith("lib/")) {
              entry.name.split("/").getOrNull(1)?.let { abis += it }
            }
          }
        }
        zis.closeEntry()
        entry = zis.nextEntry
      }
    }

    onProgress(PipelineProgress("Decoding Binary Manifest", 0.45f, "Parsing AXML chunks...", true))
    val rawManifest = File(unpackedDir, "AndroidManifest.xml")
    val manifestInfo = if (rawManifest.exists()) {
      AxmlDecoder.decode(rawManifest.readBytes())
    } else {
      DecodedManifestInfo("<!-- Missing AndroidManifest.xml -->", "unknown", "1.0", 1, 24, 35, emptyList(), emptyList())
    }
    File(decodedDir, "AndroidManifest.xml").writeText(manifestInfo.xmlText)

    val diagnostics = mutableListOf<DiagnosticIssueEntity>()
    val sigVerify = ApkSignerEngine.verifyApk(sourceApk)
    if (!sigVerify.verified) {
      diagnostics += DiagnosticIssueEntity(
        projectId = 0,
        severity = DiagnosticSeverity.WARNING,
        source = DiagnosticSource.SIGNER,
        title = "APK Signature Notice",
        message = sigVerify.details,
        filePath = "source.apk",
        lineNumber = 1,
      )
    }

    onProgress(PipelineProgress("Disassembling DEX → Smali", 0.65f, "Running Baksmali on ${dexFiles.size} DEX file(s)...", true))
    var totalSmaliClasses = 0
    dexFiles.sortedBy { it.name }.forEach { dex ->
      val folderName = dex.nameWithoutExtension
      try {
        totalSmaliClasses += SmaliToolchain.disassembleDex(
          dexFile = dex,
          outputSmaliDir = File(smaliRoot, folderName),
          apiLevel = manifestInfo.targetSdk.coerceIn(24, 35),
        )
      } catch (t: Throwable) {
        diagnostics += DiagnosticIssueEntity(
          projectId = 0,
          severity = DiagnosticSeverity.ERROR,
          source = DiagnosticSource.SMALI,
          title = "Baksmali Disassembly Error",
          message = "${dex.name}: ${t.message}",
          filePath = dex.name,
          lineNumber = 1,
        )
      }
    }

    onProgress(PipelineProgress("Decompiling Java (JADX)", 0.85f, "Decompiling app classes to Java...", true))
    val (javaCount, jadxWarnings) = JadxEngine.decompileProjectClasses(
      apkOrDexFile = sourceApk,
      javaOutputDir = javaRoot,
      maxClasses = 60,
      preferredPackage = manifestInfo.packageName,
    )
    jadxWarnings.forEach { warn ->
      diagnostics += DiagnosticIssueEntity(
        projectId = 0,
        severity = DiagnosticSeverity.INFO,
        source = DiagnosticSource.JADX,
        title = "JADX Decompiler Info",
        message = warn,
        filePath = "java/",
        lineNumber = 1,
      )
    }

    onProgress(PipelineProgress("Ready", 1.0f, "Workspace indexed", false))
    val project = ApkProjectEntity(
      name = projectName,
      projectType = projectType,
      packageName = manifestInfo.packageName,
      versionName = manifestInfo.versionName,
      versionCode = manifestInfo.versionCode,
      minSdk = manifestInfo.minSdk,
      targetSdk = manifestInfo.targetSdk,
      dexCount = dexFiles.size,
      smaliClassCount = totalSmaliClasses,
      javaClassCount = javaCount,
      workspaceDir = workspace.absolutePath,
      sourceApkPath = sourceApk.absolutePath,
      signedApkPath = if (sigVerify.verified) sourceApk.absolutePath else null,
      buildStatus = if (diagnostics.any { it.severity == DiagnosticSeverity.ERROR }) BuildStatus.ERROR else BuildStatus.READY,
      errorCount = diagnostics.count { it.severity == DiagnosticSeverity.ERROR },
      warningCount = diagnostics.count { it.severity == DiagnosticSeverity.WARNING },
      isSigned = sigVerify.verified,
      nativeAbis = if (abis.isEmpty()) "Pure DEX" else abis.joinToString(", "),
      permissionsSummary = if (manifestInfo.permissions.isEmpty()) "None" else manifestInfo.permissions.joinToString(", "),
    )
    return ImportProjectResult(project, diagnostics)
  }

  fun listWorkspaceFiles(project: ApkProjectEntity): List<WorkspaceFileItem> {
    val root = File(project.workspaceDir)
    val pkgPath = project.packageName.replace('.', '/')
    val items = mutableListOf<WorkspaceFileItem>()
    val interestingRoots = listOf("decoded" to 40, "java" to 160, "smali" to 260)
    for ((section, limit) in interestingRoots) {
      val dir = File(root, section)
      if (!dir.exists()) continue
      dir.walkTopDown()
        .maxDepth(16)
        .filter { it.isFile }
        .sortedWith(
          compareBy(
            { file ->
              val rel = file.absolutePath.removePrefix(root.absolutePath).trimStart('/')
              if (pkgPath.isNotBlank() && pkgPath != "unknown" && rel.contains(pkgPath)) 0 else 1
            },
            { it.absolutePath },
          )
        )
        .take(limit)
        .forEach { file ->
          val rel = file.absolutePath.removePrefix(root.absolutePath).trimStart('/')
          val depth = rel.count { it == '/' }
          val lang = when (file.extension.lowercase()) {
            "smali" -> CodeLanguage.SMALI
            "java" -> CodeLanguage.JAVA
            "xml" -> CodeLanguage.XML
            else -> CodeLanguage.TEXT
          }
          items += WorkspaceFileItem(
            relativePath = rel,
            name = file.name,
            isDirectory = false,
            language = lang,
            sizeBytes = file.length(),
            depth = depth,
          )
        }
    }
    return items
  }

  fun readFile(project: ApkProjectEntity, relativePath: String): String {
    val target = File(project.workspaceDir, relativePath)
    return if (target.exists() && target.isFile) target.readText() else "// File not found: $relativePath"
  }

  fun saveFile(project: ApkProjectEntity, relativePath: String, content: String): Boolean {
    val target = File(project.workspaceDir, relativePath)
    if (!target.canonicalPath.startsWith(File(project.workspaceDir).canonicalPath)) return false
    target.parentFile?.mkdirs()
    target.writeText(content)
    return true
  }

  /**
   * Searches across all decompiled workspace files (decoded/, java/, smali/) for the AI agent.
   */
  fun searchWorkspace(project: ApkProjectEntity, query: String, maxMatches: Int = 30): String {
    if (query.isBlank()) return "Empty search query."
    val root = File(project.workspaceDir)
    val matches = mutableListOf<String>()
    val regex = runCatching { Regex(query, RegexOption.IGNORE_CASE) }.getOrNull()
    val roots = listOf("decoded", "java", "smali").map { File(root, it) }.filter { it.exists() }
    for (dir in roots) {
      for (file in dir.walkTopDown().filter { it.isFile && it.length() < 512_000L }) {
        val rel = file.absolutePath.removePrefix(root.absolutePath).trimStart('/')
        file.useLines { seq ->
          seq.forEachIndexed { idx, line ->
            if (matches.size >= maxMatches) return@forEachIndexed
            val hit = if (regex != null) regex.containsMatchIn(line) else line.contains(query, ignoreCase = true)
            if (hit) {
              matches += "$rel:${idx + 1}: ${line.trim().take(120)}"
            }
          }
        }
        if (matches.size >= maxMatches) break
      }
      if (matches.size >= maxMatches) break
    }
    return if (matches.isEmpty()) "No matches for '$query'." else matches.joinToString("\n")
  }

  /**
   * Disassembles a specific extracted DEX file (e.g. classes.dex, classes2.dex) into smali/<name>/.
   */
  fun disassembleDexByName(project: ApkProjectEntity, dexName: String): String {
    val cleanName = dexName.trim().ifBlank { "classes.dex" }
    val root = File(project.workspaceDir)
    val dexFile = File(root, "unpacked/$cleanName")
    if (!dexFile.exists()) {
      val available = File(root, "unpacked").listFiles()
        ?.filter { it.extension == "dex" }
        ?.joinToString(", ") { it.name }
        .orEmpty()
      return "DEX '$cleanName' not found. Available: $available"
    }
    val outDir = File(root, "smali/${dexFile.nameWithoutExtension}")
    val count = SmaliToolchain.disassembleDex(dexFile, outDir, project.targetSdk.coerceIn(24, 35))
    return "Disassembled $cleanName into smali/${dexFile.nameWithoutExtension}/ ($count classes)."
  }

  /**
   * Opens the JADX Java view for any Smali class or Java class lazily on demand.
   */
  fun resolveJavaCounterpart(project: ApkProjectEntity, relativePath: String): JadxClassResult {
    val className = when {
      relativePath.startsWith("java/") && relativePath.endsWith(".java") ->
        relativePath.removePrefix("java/").removeSuffix(".java").replace('/', '.')
      relativePath.startsWith("smali/") && relativePath.endsWith(".smali") -> {
        val afterDex = relativePath.removePrefix("smali/").substringAfter('/')
        afterDex.removeSuffix(".smali").replace('/', '.')
      }
      else -> relativePath
    }
    return JadxEngine.decompileSingleClass(
      apkOrDexFile = File(project.sourceApkPath),
      targetClassName = className,
      javaOutputDir = File(project.workspaceDir, "java"),
    )
  }

  fun resolveSmaliCounterpartPath(project: ApkProjectEntity, javaRelativePath: String): String? {
    if (!javaRelativePath.startsWith("java/")) return null
    val classRel = javaRelativePath.removePrefix("java/").removeSuffix(".java") + ".smali"
    val smaliRoot = File(project.workspaceDir, "smali")
    val match = smaliRoot.listFiles()?.firstNotNullOfOrNull { dexDir ->
      val candidate = File(dexDir, classRel)
      if (candidate.exists()) candidate.absolutePath.removePrefix(project.workspaceDir).trimStart('/') else null
    }
    return match
  }

  /**
   * Validates the currently edited file immediately (Smali syntax check or ECJ Java check).
   */
  fun validateSingleFile(project: ApkProjectEntity, relativePath: String): List<DiagnosticIssueEntity> {
    val root = File(project.workspaceDir)
    val issues = mutableListOf<DiagnosticIssueEntity>()
    if (relativePath.endsWith(".smali")) {
      val folder = relativePath.split('/').take(2).joinToString("/")
      val smaliDir = File(root, folder)
      val tempDex = File(root, "build/validate_tmp.dex")
      val res = SmaliToolchain.assembleSmaliDir(smaliDir, tempDex, project.targetSdk.coerceIn(24, 35))
      tempDex.delete()
      res.errors.forEach { err ->
        issues += DiagnosticIssueEntity(
          projectId = project.id,
          severity = DiagnosticSeverity.ERROR,
          source = DiagnosticSource.SMALI,
          title = "Smali Syntax Error",
          message = err.message,
          filePath = "$folder/${err.filePath}",
          lineNumber = err.lineNumber,
        )
      }
    } else if (relativePath.endsWith(".java")) {
      val javaDir = File(root, "java")
      val compileRes = JavaCompilerEngine.compileJavaToDex(
        javaSourceDir = javaDir,
        classesOutputDir = File(root, "build/validate_classes"),
        dexOutputDir = File(root, "build/validate_dex"),
        stubJarFile = stubJarFile,
        minSdk = project.minSdk,
      )
      compileRes.diagnostics.forEach { err ->
        issues += DiagnosticIssueEntity(
          projectId = project.id,
          severity = if (err.isWarning) DiagnosticSeverity.WARNING else DiagnosticSeverity.ERROR,
          source = if (err.tool == "D8") DiagnosticSource.D8 else DiagnosticSource.ECJ,
          title = "${err.tool} Compile Error",
          message = err.message,
          filePath = "java/${err.filePath}",
          lineNumber = err.lineNumber,
        )
      }
    }
    return issues
  }

  /**
   * Full on-device rebuild pipeline:
   * - Compiles Java sources via ECJ + D8 (for JAVA_APP or edited Java patches)
   * - Assembles Smali folders via Smali -> DEX
   * - Repackages APK while preserving resources.arsc uncompressed
   * - Signs with apksig v1/v2/v3 and verifies signature
   */
  suspend fun rebuildAndSign(
    project: ApkProjectEntity,
    activeKey: SigningKeyEntity,
    keyPassPair: Pair<String, String>,
    onProgress: (PipelineProgress) -> Unit,
  ): RebuildResult {
    val root = File(project.workspaceDir)
    val unpackedDir = File(root, "unpacked").apply { mkdirs() }
    val buildDir = File(root, "build").apply { mkdirs() }
    val diagnostics = mutableListOf<DiagnosticIssueEntity>()

    // 1. If JAVA_APP or java/ was edited by user, compile Java -> DEX via ECJ + D8
    val javaDir = File(root, "java")
    if (project.projectType == ProjectType.JAVA_APP && javaDir.exists()) {
      onProgress(PipelineProgress("Compiling Java (ECJ + D8)", 0.25f, "Compiling Java sources into DEX...", true))
      val javaRes = JavaCompilerEngine.compileJavaToDex(
        javaSourceDir = javaDir,
        classesOutputDir = File(buildDir, "classes"),
        dexOutputDir = unpackedDir,
        stubJarFile = stubJarFile,
        minSdk = project.minSdk,
      )
      javaRes.diagnostics.forEach { err ->
        diagnostics += DiagnosticIssueEntity(
          projectId = project.id,
          severity = if (err.isWarning) DiagnosticSeverity.WARNING else DiagnosticSeverity.ERROR,
          source = if (err.tool == "D8") DiagnosticSource.D8 else DiagnosticSource.ECJ,
          title = "${err.tool} Diagnostic",
          message = err.message,
          filePath = "java/${err.filePath}",
          lineNumber = err.lineNumber,
        )
      }
      if (!javaRes.success) {
        onProgress(PipelineProgress("Compile Failed", 1.0f, "Java compiler reported errors", false))
        return RebuildResult(false, null, null, diagnostics, "ECJ/D8 Java compilation failed with ${diagnostics.size} diagnostic(s).")
      }
      // Refresh smali mirror from newly compiled classes.dex
      val newDex = File(unpackedDir, "classes.dex")
      if (newDex.exists()) {
        SmaliToolchain.disassembleDex(newDex, File(root, "smali/classes"))
      }
    } else {
      // 2. Assemble Smali folders -> classes*.dex
      val smaliRoot = File(root, "smali")
      val dexDirs = smaliRoot.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name }.orEmpty()
      if (dexDirs.isNotEmpty()) {
        onProgress(PipelineProgress("Assembling Smali → DEX", 0.35f, "Assembling ${dexDirs.size} DEX module(s)...", true))
        for (dexDir in dexDirs) {
          val outDex = File(unpackedDir, "${dexDir.name}.dex")
          val res = SmaliToolchain.assembleSmaliDir(dexDir, outDex, project.targetSdk.coerceIn(24, 35))
          res.errors.forEach { err ->
            diagnostics += DiagnosticIssueEntity(
              projectId = project.id,
              severity = DiagnosticSeverity.ERROR,
              source = DiagnosticSource.SMALI,
              title = "Smali Assembler Error",
              message = err.message,
              filePath = "smali/${dexDir.name}/${err.filePath}",
              lineNumber = err.lineNumber,
            )
          }
          if (!res.success) {
            onProgress(PipelineProgress("Assembly Failed", 1.0f, "Smali assembler reported errors", false))
            return RebuildResult(false, null, null, diagnostics, "Smali assembly failed in ${dexDir.name}.")
          }
        }
      }
    }

    // 3. Repackage unpackedDir into unsigned.apk
    onProgress(PipelineProgress("Packaging APK", 0.65f, "Building unsigned APK container...", true))
    val unsignedApk = File(buildDir, "unsigned.apk")
    val signedApk = File(buildDir, "signed.apk")
    zipDirectoryToApk(unpackedDir, unsignedApk)

    // 4. Sign & verify with apksig
    onProgress(PipelineProgress("Signing APK (apksig v1/v2/v3)", 0.85f, "Signing with ${activeKey.alias}...", true))
    return try {
      val verification = ApkSignerEngine.signApk(
        inputApk = unsignedApk,
        outputApk = signedApk,
        keyEntity = activeKey,
        storePassword = keyPassPair.first,
        keyPassword = keyPassPair.second,
        minSdk = project.minSdk,
      )
      onProgress(PipelineProgress("Build Complete", 1.0f, verification.details, false))
      RebuildResult(
        success = verification.verified,
        signedApkFile = signedApk,
        verification = verification,
        diagnostics = diagnostics,
        summary = "Built & signed ${signedApk.name} (${signedApk.length() / 1024} KB) • ${verification.details}",
      )
    } catch (t: Throwable) {
      diagnostics += DiagnosticIssueEntity(
        projectId = project.id,
        severity = DiagnosticSeverity.ERROR,
        source = DiagnosticSource.SIGNER,
        title = "APK Signing Error",
        message = t.message ?: "Signing failed",
        filePath = "build/unsigned.apk",
        lineNumber = 1,
      )
      onProgress(PipelineProgress("Signing Failed", 1.0f, t.message ?: "Signing error", false))
      RebuildResult(false, null, null, diagnostics, "APK signing failed: ${t.message}")
    }
  }

  private fun zipDirectoryToApk(sourceDir: File, outputApk: File) {
    outputApk.parentFile?.mkdirs()
    if (outputApk.exists()) outputApk.delete()
    ZipOutputStream(FileOutputStream(outputApk)).use { zos ->
      sourceDir.walkTopDown()
        .filter { it.isFile }
        .sortedBy { it.absolutePath }
        .forEach { file ->
          val rel = file.absolutePath.removePrefix(sourceDir.absolutePath).trimStart('/')
          // Strip old APK signature entries before re-signing
          if (rel.startsWith("META-INF/") && (
              rel.endsWith(".SF") || rel.endsWith(".RSA") || rel.endsWith(".DSA") ||
                rel.endsWith(".EC") || rel == "META-INF/MANIFEST.MF"
            )
          ) {
            return@forEach
          }
          val entry = ZipEntry(rel)
          val bytes = file.readBytes()
          // Android R+ requires resources.arsc to be STORED (uncompressed)
          if (rel == "resources.arsc") {
            entry.method = ZipEntry.STORED
            entry.size = bytes.size.toLong()
            entry.compressedSize = bytes.size.toLong()
            val crc = CRC32().apply { update(bytes) }
            entry.crc = crc.value
          }
          zos.putNextEntry(entry)
          zos.write(bytes)
          zos.closeEntry()
        }
    }
  }

  fun exportApkToUri(signedApkPath: String, destinationUri: Uri): Boolean {
    val file = File(signedApkPath)
    if (!file.exists()) return false
    context.contentResolver.openOutputStream(destinationUri)?.use { out ->
      FileInputStream(file).use { input -> input.copyTo(out) }
    } ?: return false
    return true
  }
}
