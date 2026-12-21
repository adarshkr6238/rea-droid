package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ApkProjectEntity
import com.example.data.local.DiagnosticIssueEntity
import com.example.data.model.BuildStatus
import com.example.data.model.DiagnosticSeverity
import com.example.data.model.PipelineProgress
import com.example.data.model.SignatureVerificationResult
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.MidnightSlate
import com.example.ui.theme.RaisedSlate
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SoftViolet
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun DashboardScreen(
  projects: List<ApkProjectEntity>,
  activeProject: ApkProjectEntity?,
  diagnostics: List<DiagnosticIssueEntity>,
  pipelineProgress: PipelineProgress,
  verification: SignatureVerificationResult?,
  onImportApkClick: () -> Unit,
  onCreateJavaApp: (String, String) -> Unit,
  onLoadSampleApk: () -> Unit,
  onSelectProject: (Long) -> Unit,
  onDeleteProject: (ApkProjectEntity) -> Unit,
  onBuildAndSign: () -> Unit,
  onExportSignedApk: () -> Unit,
  onOpenDiagnosticLine: (DiagnosticIssueEntity) -> Unit,
  onFixDiagnosticWithAi: (DiagnosticIssueEntity) -> Unit,
  onToggleDiagnosticResolved: (DiagnosticIssueEntity) -> Unit,
) {
  var showNewJavaDialog by remember { mutableStateOf(false) }
  var severityFilter by remember { mutableStateOf<DiagnosticSeverity?>(null) }

  val filteredDiagnostics = remember(diagnostics, severityFilter) {
    if (severityFilter == null) diagnostics else diagnostics.filter { it.severity == severityFilter }
  }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 880.dp),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Header + Quick Actions
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("REA Studio", style = MaterialTheme.typography.displaySmall, color = TextPrimary)
            Text(
              "On-Device JADX • Smali • ECJ/D8 • Apksig",
              style = MaterialTheme.typography.labelMedium,
              color = ElectricCyan,
            )
          }
          Button(
            onClick = onImportApkClick,
            modifier = Modifier.testTag("dashboard_import_apk_button"),
          ) {
            Icon(Icons.Filled.FolderOpen, contentDescription = "Import APK", modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Import APK")
          }
        }
      }

      // Pipeline Progress Banner
      item {
        AnimatedVisibility(visible = pipelineProgress.isActive) {
          Card(
            colors = CardDefaults.cardColors(containerColor = CyanContainer),
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
          ) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(pipelineProgress.stage, style = MaterialTheme.typography.titleSmall, color = ElectricCyan)
                Text("${(pipelineProgress.progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
              }
              LinearProgressIndicator(
                progress = { pipelineProgress.progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = ElectricCyan,
                trackColor = MidnightSlate,
              )
              if (pipelineProgress.detail.isNotBlank()) {
                Text(pipelineProgress.detail, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
              }
            }
          }
        }
      }

      // Empty State Hero Card if no project loaded yet
      if (activeProject == null) {
        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MidnightSlate),
            border = BorderStroke(1.dp, SlateBorder),
          ) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
              Image(
                painter = painterResource(id = R.drawable.img_workbench_hero_1797828945535),
                contentDescription = "REA Studio Reverse Engineering Workbench",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .fillMaxWidth()
                  .height(170.dp)
                  .clip(MaterialTheme.shapes.medium),
              )
              Text("Start a Reverse Engineering or Java Build Session", style = MaterialTheme.typography.titleLarge)
              Text(
                "Everything runs locally on your phone: unpack APKs, decompile with JADX & Baksmali, edit Java or Smali, compile with ECJ + D8, sign with apksig, and ask BYOK AI to inspect or patch code.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Button(
                  onClick = { showNewJavaDialog = true },
                  modifier = Modifier.weight(1f).testTag("empty_new_java_button"),
                ) {
                  Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("New Java App")
                }
                OutlinedButton(
                  onClick = onLoadSampleApk,
                  modifier = Modifier.weight(1f).testTag("empty_sample_apk_button"),
                ) {
                  Icon(Icons.Filled.Science, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Sample APK")
                }
              }
            }
          }
        }
      } else {
        // Project Switcher Strip
        item {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            projects.forEach { proj ->
              FilterChip(
                selected = proj.id == activeProject.id,
                onClick = { onSelectProject(proj.id) },
                label = { Text(proj.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
              )
            }
            OutlinedButton(
              onClick = { showNewJavaDialog = true },
              modifier = Modifier.testTag("dashboard_new_java_button"),
            ) {
              Icon(Icons.Filled.Add, contentDescription = "New Java App", modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("New Java App")
            }
            OutlinedButton(
              onClick = onLoadSampleApk,
              modifier = Modifier.testTag("dashboard_sample_apk_button"),
            ) {
              Icon(Icons.Filled.Science, contentDescription = "Load Sample APK", modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Sample APK")
            }
          }
        }

        // Active Workspace Card
        item {
          ActiveProjectCard(
            project = activeProject,
            verification = verification,
            isBuilding = pipelineProgress.isActive,
            onBuildAndSign = onBuildAndSign,
            onExportSignedApk = onExportSignedApk,
            onDelete = { onDeleteProject(activeProject) },
          )
        }

        // Error & Audit Dashboard Section
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text("Error & Audit Dashboard", style = MaterialTheme.typography.titleLarge)
              Text(
                "${diagnostics.count { !it.resolved }} open",
                style = MaterialTheme.typography.labelMedium,
                color = if (diagnostics.any { it.severity == DiagnosticSeverity.ERROR && !it.resolved }) CoralError else EmeraldSignal,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              FilterChip(
                selected = severityFilter == null,
                onClick = { severityFilter = null },
                label = { Text("All (${diagnostics.size})") },
              )
              FilterChip(
                selected = severityFilter == DiagnosticSeverity.ERROR,
                onClick = { severityFilter = DiagnosticSeverity.ERROR },
                label = { Text("Errors (${diagnostics.count { it.severity == DiagnosticSeverity.ERROR }})") },
              )
              FilterChip(
                selected = severityFilter == DiagnosticSeverity.WARNING,
                onClick = { severityFilter = DiagnosticSeverity.WARNING },
                label = { Text("Warnings (${diagnostics.count { it.severity == DiagnosticSeverity.WARNING }})") },
              )
              FilterChip(
                selected = severityFilter == DiagnosticSeverity.INFO,
                onClick = { severityFilter = DiagnosticSeverity.INFO },
                label = { Text("Info (${diagnostics.count { it.severity == DiagnosticSeverity.INFO }})") },
              )
            }
          }
        }

        if (filteredDiagnostics.isEmpty()) {
          item {
            Surface(
              color = EmeraldContainer,
              shape = MaterialTheme.shapes.medium,
              border = BorderStroke(1.dp, EmeraldSignal.copy(alpha = 0.4f)),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = EmeraldSignal)
                Spacer(Modifier.width(10.dp))
                Text(
                  "No compiler, assembler, or audit issues recorded for this filter.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = TextPrimary,
                )
              }
            }
          }
        } else {
          items(filteredDiagnostics, key = { it.id }) { issue ->
            DiagnosticCard(
              issue = issue,
              onOpenLine = { onOpenDiagnosticLine(issue) },
              onFixWithAi = { onFixDiagnosticWithAi(issue) },
              onToggleResolved = { onToggleDiagnosticResolved(issue) },
            )
          }
        }
      }
    }
  }

  if (showNewJavaDialog) {
    NewJavaProjectDialog(
      onDismiss = { showNewJavaDialog = false },
      onCreate = { name, pkg ->
        showNewJavaDialog = false
        onCreateJavaApp(name, pkg)
      },
    )
  }
}

@Composable
private fun ActiveProjectCard(
  project: ApkProjectEntity,
  verification: SignatureVerificationResult?,
  isBuilding: Boolean,
  onBuildAndSign: () -> Unit,
  onExportSignedApk: () -> Unit,
  onDelete: () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MidnightSlate),
    border = BorderStroke(1.dp, SlateBorder),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(project.name, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text(project.packageName, style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
        }
        IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_project_button")) {
          Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete project", tint = TextMuted)
        }
      }

      // Metrics Grid
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MetricChip("DEX", "${project.dexCount}", ElectricCyan, Modifier.weight(1f))
        MetricChip("Smali", "${project.smaliClassCount}", TextPrimary, Modifier.weight(1f))
        MetricChip("Java", "${project.javaClassCount}", SoftViolet, Modifier.weight(1f))
        MetricChip(
          "Errors",
          "${project.errorCount}",
          if (project.errorCount > 0) CoralError else EmeraldSignal,
          Modifier.weight(1f),
        )
      }

      // SDK / ABI / Signature Badges
      Text(
        text = "v${project.versionName} (${project.versionCode}) • minSdk ${project.minSdk} / targetSdk ${project.targetSdk} • ABIs: ${project.nativeAbis}",
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
      )

      Surface(
        color = if (project.isSigned) EmeraldContainer else AmberContainer,
        shape = MaterialTheme.shapes.small,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Filled.VerifiedUser,
            contentDescription = null,
            tint = if (project.isSigned) EmeraldSignal else AmberSignal,
            modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = verification?.details ?: if (project.isSigned) "APK Signed & Verified" else "Unsigned / Modified — Build & Sign required",
            style = MaterialTheme.typography.labelMedium,
            color = if (project.isSigned) EmeraldSignal else AmberSignal,
          )
        }
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
          onClick = onBuildAndSign,
          enabled = !isBuilding,
          modifier = Modifier.weight(1f).testTag("build_and_sign_button"),
          colors = ButtonDefaults.buttonColors(
            containerColor = if (project.buildStatus == BuildStatus.ERROR) AmberSignal else ElectricCyan,
            contentColor = MidnightSlate,
          ),
        ) {
          Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Compile & Sign", fontWeight = FontWeight.SemiBold)
        }
        OutlinedButton(
          onClick = onExportSignedApk,
          enabled = !isBuilding && (project.signedApkPath != null || project.sourceApkPath.isNotBlank()),
          modifier = Modifier.weight(1f).testTag("export_apk_button"),
        ) {
          Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("Export APK")
        }
      }
    }
  }
}

@Composable
private fun MetricChip(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
  Surface(
    color = RaisedSlate,
    shape = MaterialTheme.shapes.small,
    border = BorderStroke(1.dp, SlateBorder),
    modifier = modifier,
  ) {
    Column(modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp)) {
      Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
      Text(value, style = MaterialTheme.typography.titleMedium, color = valueColor, fontWeight = FontWeight.Bold)
    }
  }
}

@Composable
private fun DiagnosticCard(
  issue: DiagnosticIssueEntity,
  onOpenLine: () -> Unit,
  onFixWithAi: () -> Unit,
  onToggleResolved: () -> Unit,
) {
  val (tint, bg, icon) = when (issue.severity) {
    DiagnosticSeverity.ERROR -> Triple(CoralError, CoralContainer, Icons.Filled.ErrorOutline)
    DiagnosticSeverity.WARNING -> Triple(AmberSignal, AmberContainer, Icons.Filled.WarningAmber)
    DiagnosticSeverity.INFO -> Triple(ElectricCyan, CyanContainer, Icons.Filled.Info)
  }

  Card(
    colors = CardDefaults.cardColors(containerColor = if (issue.resolved) MidnightSlate.copy(alpha = 0.6f) else MidnightSlate),
    border = BorderStroke(1.dp, if (issue.resolved) SlateBorder else tint.copy(alpha = 0.45f)),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Surface(color = bg, shape = MaterialTheme.shapes.extraSmall) {
            Row(modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
              Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
              Spacer(Modifier.width(4.dp))
              Text(issue.source.name, style = MaterialTheme.typography.labelSmall, color = tint)
            }
          }
          Spacer(Modifier.width(8.dp))
          Text(issue.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        TextButton(onClick = onToggleResolved) {
          Text(if (issue.resolved) "Reopen" else "Resolve", style = MaterialTheme.typography.labelMedium)
        }
      }

      Text(issue.message, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
      if (issue.filePath.isNotBlank()) {
        Text(
          text = "${issue.filePath}:${issue.lineNumber}",
          style = MaterialTheme.typography.labelMedium,
          color = TextSecondary,
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (issue.filePath.isNotBlank() && !issue.filePath.endsWith("/")) {
          OutlinedButton(onClick = onOpenLine) {
            Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text("Jump to Line")
          }
        }
        OutlinedButton(onClick = onFixWithAi) {
          Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(15.dp))
          Spacer(Modifier.width(6.dp))
          Text("Fix with AI", color = SoftViolet)
        }
      }
    }
  }
}

@Composable
private fun NewJavaProjectDialog(
  onDismiss: () -> Unit,
  onCreate: (String, String) -> Unit,
) {
  var appName by remember { mutableStateOf("My Java Tool") }
  var pkgName by remember { mutableStateOf("com.rea.javatool") }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = MidnightSlate,
    title = { Text("New On-Device Java App") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          "Creates a compilable Java Android project built on-device using ECJ + D8 + Apksig.",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )
        OutlinedTextField(
          value = appName,
          onValueChange = { appName = it },
          label = { Text("App Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("new_java_app_name_input"),
        )
        OutlinedTextField(
          value = pkgName,
          onValueChange = { pkgName = it },
          label = { Text("Package Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("new_java_package_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onCreate(appName.trim().ifBlank { "My Java App" }, pkgName.trim()) },
        modifier = Modifier.testTag("confirm_create_java_button"),
      ) {
        Text("Create & Compile")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
