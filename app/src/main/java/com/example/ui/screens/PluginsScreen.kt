package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.PluginScriptEntity
import com.example.data.model.PluginCategory
import com.example.data.model.PluginMode
import com.example.data.model.PluginRunResult
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.CyanContainer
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
fun PluginsScreen(
  plugins: List<PluginScriptEntity>,
  lastRunResult: PluginRunResult?,
  hasActiveProject: Boolean,
  onToggleEnabled: (PluginScriptEntity) -> Unit,
  onRunPlugin: (PluginScriptEntity, Boolean) -> Unit,
  onSaveBeginnerRecipe: (String, String, String, String, String, String) -> Unit,
  onSaveProScript: (String, String, PluginCategory, String) -> Unit,
  onDeletePlugin: (PluginScriptEntity) -> Unit,
) {
  var activeMode by remember { mutableStateOf(PluginMode.BEGINNER_RECIPE) }

  // Beginner Recipe Builder state
  var recName by remember { mutableStateOf("") }
  var recScope by remember { mutableStateOf("ALL") }
  var recAction by remember { mutableStateOf("AUDIT_REGEX") }
  var recPattern by remember { mutableStateOf("") }
  var recReplace by remember { mutableStateOf("") }

  // Pro Script Editor state
  var proName by remember { mutableStateOf("Custom Pro Hook") }
  var proDesc by remember { mutableStateOf("Scans or patches project files via REA DSL") }
  var proCategory by remember { mutableStateOf(PluginCategory.AUDIT) }
  var proJson by remember {
    mutableStateOf(
      """
      {
        "version": 1,
        "description": "Custom REA automation script",
        "steps": [
          {
            "actionType": "AUDIT_REGEX",
            "targetScope": "SMALI",
            "pattern": "const-string\\s+v\\d+,\\s+\"http://",
            "replacement": "",
            "severity": "WARNING",
            "message": "Plaintext HTTP string in Smali"
          }
        ]
      }
      """.trimIndent()
    )
  }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 880.dp),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("REA Plugins & Automation", style = MaterialTheme.typography.headlineMedium)
          Text(
            "Sandboxed on-device analyzers and patchers. Beginner mode builds visual rules; Pro mode writes REA automation scripts.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = activeMode == PluginMode.BEGINNER_RECIPE,
              onClick = { activeMode = PluginMode.BEGINNER_RECIPE },
              label = { Text("Beginner Mode") },
              modifier = Modifier.testTag("plugins_beginner_tab"),
            )
            FilterChip(
              selected = activeMode == PluginMode.PRO_SCRIPT,
              onClick = { activeMode = PluginMode.PRO_SCRIPT },
              label = { Text("Pro Script Mode") },
              modifier = Modifier.testTag("plugins_pro_tab"),
            )
          }
        }
      }

      if (lastRunResult != null) {
        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = CyanContainer),
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
          ) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = "${lastRunResult.pluginName} — ${lastRunResult.summary}",
                style = MaterialTheme.typography.titleSmall,
                color = ElectricCyan,
              )
              lastRunResult.matches.take(8).forEach { m ->
                Text(
                  text = "${m.filePath}:${m.lineNumber}  ${m.previewLine}",
                  style = MaterialTheme.typography.labelMedium,
                  color = TextPrimary,
                )
                if (m.proposedLine != null) {
                  Text(
                    text = "  -> ${m.proposedLine}",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldSignal,
                  )
                }
              }
            }
          }
        }
      }

      if (activeMode == PluginMode.BEGINNER_RECIPE) {
        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MidnightSlate),
            border = BorderStroke(1.dp, SlateBorder),
          ) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text("Easy Visual Rule Builder", style = MaterialTheme.typography.titleLarge)
              OutlinedTextField(
                value = recName,
                onValueChange = { recName = it },
                label = { Text("Rule Name") },
                placeholder = { Text("e.g., Find API Keys") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("beginner_rule_name_input"),
              )

              Text("1. Where to scan", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                listOf("ALL" to "All Code", "JAVA" to "Java", "SMALI" to "Smali", "MANIFEST" to "Manifest").forEach { (id, label) ->
                  FilterChip(
                    selected = recScope == id,
                    onClick = { recScope = id },
                    label = { Text(label) },
                  )
                }
              }

              Text("2. Action", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                listOf(
                  "AUDIT_REGEX" to "Flag Match",
                  "REPLACE_REGEX" to "Find & Replace",
                  "INJECT_SMALI_LOG" to "Inject Smali Log",
                ).forEach { (id, label) ->
                  FilterChip(
                    selected = recAction == id,
                    onClick = { recAction = id },
                    label = { Text(label) },
                  )
                }
              }

              OutlinedTextField(
                value = recPattern,
                onValueChange = { recPattern = it },
                label = { Text("Text or Pattern to Match") },
                placeholder = { Text("e.g., http:// or verifyLicenseToken") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("beginner_pattern_input"),
              )

              if (recAction == "REPLACE_REGEX") {
                OutlinedTextField(
                  value = recReplace,
                  onValueChange = { recReplace = it },
                  label = { Text("Replacement Text") },
                  placeholder = { Text("e.g., https://") },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                )
              }

              Button(
                onClick = {
                  onSaveBeginnerRecipe(
                    recName.trim().ifBlank { "Quick Rule" },
                    recScope,
                    recAction,
                    recPattern.trim().ifBlank { "http://" },
                    recReplace,
                    "WARNING",
                  )
                  recName = ""
                  recPattern = ""
                  recReplace = ""
                },
                modifier = Modifier.fillMaxWidth().testTag("save_beginner_recipe_button"),
              ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save Beginner Plugin")
              }
            }
          }
        }
      } else {
        // Pro Mode Script Editor
        item {
          Card(
            colors = CardDefaults.cardColors(containerColor = MidnightSlate),
            border = BorderStroke(1.dp, SlateBorder),
          ) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text("Pro REA Automation Script Editor", style = MaterialTheme.typography.titleLarge)
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(onClick = {
                  proCategory = PluginCategory.TRANSFORM
                  proJson = """{"version":1,"description":"Switch http to https in Java & Smali","steps":[{"actionType":"REPLACE_REGEX","targetScope":"ALL","pattern":"http://","replacement":"https://","severity":"INFO","message":"Upgraded cleartext URL"}]}"""
                }) { Text("Template: HTTPS Patch") }
                OutlinedButton(onClick = {
                  proCategory = PluginCategory.TRANSFORM
                  proJson = """{"version":1,"description":"Inject Log.d tracer in onCreate Smali","steps":[{"actionType":"INJECT_SMALI_LOG","targetScope":"SMALI","pattern":"\\.locals\\s+\\d+","replacement":"","severity":"INFO","message":"Injected Smali trace"}]}"""
                }) { Text("Template: Smali Trace") }
              }

              OutlinedTextField(
                value = proName,
                onValueChange = { proName = it },
                label = { Text("Script Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("pro_script_name_input"),
              )

              Surface(
                color = ObsidianInk,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, SlateBorder),
              ) {
                OutlinedTextField(
                  value = proJson,
                  onValueChange = { proJson = it },
                  textStyle = CodeTextStyle.copy(color = TextPrimary),
                  minLines = 7,
                  maxLines = 14,
                  modifier = Modifier.fillMaxWidth().testTag("pro_script_json_input"),
                )
              }

              Button(
                onClick = { onSaveProScript(proName, proDesc, proCategory, proJson) },
                modifier = Modifier.fillMaxWidth().testTag("save_pro_script_button"),
              ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save Pro Script")
              }
            }
          }
        }
      }

      item {
        Text("Installed & Custom Plugins (${plugins.size})", style = MaterialTheme.typography.titleLarge)
      }

      items(plugins, key = { it.id }) { plugin ->
        Card(
          colors = CardDefaults.cardColors(containerColor = MidnightSlate),
          border = BorderStroke(1.dp, SlateBorder),
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                  Icons.Filled.Extension,
                  contentDescription = null,
                  tint = if (plugin.mode == PluginMode.PRO_SCRIPT) SoftViolet else ElectricCyan,
                  modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column {
                  Text(plugin.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                  Text(
                    "${plugin.mode.name} • ${plugin.category.name}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                  )
                }
              }
              Row(verticalAlignment = Alignment.CenterVertically) {
                if (!plugin.builtIn) {
                  IconButton(onClick = { onDeletePlugin(plugin) }) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete custom plugin", tint = TextMuted)
                  }
                }
                Switch(
                  checked = plugin.enabled,
                  onCheckedChange = { onToggleEnabled(plugin) },
                )
              }
            }

            Text(plugin.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Text(
              "Last run: ${plugin.lastRunSummary}",
              style = MaterialTheme.typography.labelMedium,
              color = RaisedSlate.let { TextPrimary },
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = { onRunPlugin(plugin, true) },
                enabled = hasActiveProject,
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.Filled.Preview, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Dry Run")
              }
              Button(
                onClick = { onRunPlugin(plugin, false) },
                enabled = hasActiveProject,
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Execute")
              }
            }
          }
        }
      }
    }
  }
}
