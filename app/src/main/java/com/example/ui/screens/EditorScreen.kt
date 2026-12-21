package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ApkProjectEntity
import com.example.data.model.CodeLanguage
import com.example.data.model.WorkspaceFileItem
import com.example.ui.components.SyntaxHighlighter
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.MidnightSlate
import com.example.ui.theme.ObsidianInk
import com.example.ui.theme.RaisedSlate
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SoftViolet
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun EditorScreen(
  activeProject: ApkProjectEntity?,
  files: List<WorkspaceFileItem>,
  selectedFilePath: String,
  editorText: String,
  editorLanguage: CodeLanguage,
  isDirty: Boolean,
  highlightLine: Int?,
  onSelectFile: (String) -> Unit,
  onSwitchLanguageMode: (CodeLanguage) -> Unit,
  onEditorTextChange: (String) -> Unit,
  onSaveAndValidate: () -> Unit,
  onBuildAndSign: () -> Unit,
  onOpenAiCopilot: () -> Unit,
) {
  var showFileExplorer by remember { mutableStateOf(selectedFilePath.isBlank()) }
  var fileQuery by remember { mutableStateOf("") }
  var previewSyntax by remember { mutableStateOf(false) }

  val filteredFiles = remember(files, fileQuery) {
    if (fileQuery.isBlank()) files else files.filter { it.relativePath.contains(fileQuery, ignoreCase = true) }
  }

  if (activeProject == null) {
    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
      Surface(
        color = MidnightSlate,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, SlateBorder),
      ) {
        Column(
          modifier = Modifier.padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Filled.FolderOpen, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(36.dp))
          Text("No Workspace Open", style = MaterialTheme.typography.titleLarge)
          Text(
            "Import an APK, create a Java App, or load the Sample APK on the Dashboard to inspect and edit Java, Smali, and AndroidManifest.xml.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
        }
      }
    }
    return
  }

  Column(modifier = Modifier.fillMaxSize()) {
    // Top IDE Toolbar
    Surface(color = MidnightSlate, border = BorderStroke(1.dp, SlateBorder)) {
      Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = { showFileExplorer = !showFileExplorer },
              modifier = Modifier.testTag("toggle_file_tree_button"),
            ) {
              Icon(
                imageVector = if (showFileExplorer) Icons.Filled.FolderOpen else Icons.Filled.Folder,
                contentDescription = "Toggle file tree",
                tint = ElectricCyan,
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = selectedFilePath.ifBlank { "Select a file..." },
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = buildString {
                  append(editorLanguage.name)
                  if (isDirty) append(" • Modified")
                  if (highlightLine != null) append(" • Line $highlightLine")
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (isDirty) ElectricCyan else TextSecondary,
              )
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(
              onClick = onSaveAndValidate,
              modifier = Modifier.testTag("editor_save_button"),
            ) {
              Icon(Icons.Filled.Check, contentDescription = "Save and check syntax", tint = EmeraldSignal)
            }
            IconButton(
              onClick = onBuildAndSign,
              modifier = Modifier.testTag("editor_build_button"),
            ) {
              Icon(Icons.Filled.Build, contentDescription = "Compile and sign APK", tint = ElectricCyan)
            }
            IconButton(
              onClick = onOpenAiCopilot,
              modifier = Modifier.testTag("editor_ai_button"),
            ) {
              Icon(Icons.Filled.AutoAwesome, contentDescription = "Open AI Copilot", tint = SoftViolet)
            }
          }
        }

        // Dual Decompiler Mode Switcher: Java (JADX) <-> Smali + Edit/Syntax Toggle
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (editorLanguage == CodeLanguage.SMALI || editorLanguage == CodeLanguage.JAVA) {
            FilterChip(
              selected = editorLanguage == CodeLanguage.JAVA,
              onClick = { onSwitchLanguageMode(CodeLanguage.JAVA) },
              label = { Text("Java (JADX)") },
              modifier = Modifier.testTag("mode_java_chip"),
            )
            FilterChip(
              selected = editorLanguage == CodeLanguage.SMALI,
              onClick = { onSwitchLanguageMode(CodeLanguage.SMALI) },
              label = { Text("Smali") },
              modifier = Modifier.testTag("mode_smali_chip"),
            )
          }
          FilterChip(
            selected = !previewSyntax,
            onClick = { previewSyntax = false },
            label = { Text("Edit") },
          )
          FilterChip(
            selected = previewSyntax,
            onClick = { previewSyntax = true },
            label = { Text("Syntax View") },
          )
          OutlinedButton(
            onClick = onOpenAiCopilot,
            modifier = Modifier.testTag("editor_ai_analyze_chip"),
          ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text("Edit with AI", color = SoftViolet, style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    }

    // Collapsible File Explorer Drawer
    AnimatedVisibility(visible = showFileExplorer) {
      Surface(
        color = RaisedSlate,
        modifier = Modifier.fillMaxWidth().height(230.dp),
      ) {
        Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = fileQuery,
            onValueChange = { fileQuery = it },
            placeholder = { Text("Filter classes, smali, manifest...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("editor_file_filter_input"),
          )
          LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(filteredFiles.filter { !it.isDirectory }, key = { it.relativePath }) { item ->
              val isSelected = item.relativePath == selectedFilePath
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .background(if (isSelected) ElectricCyan.copy(alpha = 0.14f) else MidnightSlate.copy(alpha = 0f))
                  .clickable {
                    onSelectFile(item.relativePath)
                    showFileExplorer = false
                  }
                  .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Filled.Description,
                  contentDescription = null,
                  tint = when (item.language) {
                    CodeLanguage.JAVA -> SoftViolet
                    CodeLanguage.SMALI -> ElectricCyan
                    CodeLanguage.XML -> EmeraldSignal
                    CodeLanguage.TEXT -> TextMuted
                  },
                  modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                  text = item.relativePath,
                  style = MaterialTheme.typography.labelMedium,
                  color = if (isSelected) ElectricCyan else TextPrimary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
              }
              HorizontalDivider(color = SlateBorder.copy(alpha = 0.5f))
            }
          }
        }
      }
    }

    // Main Code Surface with Line Numbers
    val lines = remember(editorText) { editorText.split("\n") }
    val highlighted = remember(editorText, editorLanguage, previewSyntax) {
      if (previewSyntax) SyntaxHighlighter.highlight(editorText, editorLanguage) else null
    }

    Row(
      modifier = Modifier
        .fillMaxSize()
        .background(ObsidianInk)
        .verticalScroll(rememberScrollState()),
    ) {
      // Line Number Gutter
      Column(
        modifier = Modifier
          .background(MidnightSlate.copy(alpha = 0.65f))
          .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.End,
      ) {
        for (i in 1..lines.size.coerceAtLeast(1)) {
          val isTarget = highlightLine == i
          Text(
            text = i.toString(),
            style = CodeTextStyle,
            color = if (isTarget) ElectricCyan else TextMuted,
          )
        }
      }

      // Code Body
      Box(
        modifier = Modifier
          .weight(1f)
          .horizontalScroll(rememberScrollState())
          .padding(12.dp),
      ) {
        if (previewSyntax && highlighted != null) {
          Text(
            text = highlighted,
            style = CodeTextStyle,
            color = TextPrimary,
          )
        } else {
          BasicTextField(
            value = editorText,
            onValueChange = onEditorTextChange,
            textStyle = CodeTextStyle.copy(color = TextPrimary),
            cursorBrush = SolidColor(ElectricCyan),
            modifier = Modifier.fillMaxWidth().testTag("code_editor_textfield"),
          )
        }
      }
    }
  }
}
