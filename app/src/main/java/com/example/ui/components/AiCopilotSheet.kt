package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AiAgentStep
import com.example.data.model.AiPatchProposal
import com.example.data.model.AiProvider
import com.example.data.model.AiProviderConfig
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.MidnightSlate
import com.example.ui.theme.ObsidianInk
import com.example.ui.theme.RaisedSlate
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SoftViolet
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiCopilotSheet(
  activeProvider: AiProvider,
  configs: Map<AiProvider, AiProviderConfig>,
  activeFilePath: String,
  initialPrompt: String,
  isLoading: Boolean,
  agentMode: Boolean,
  agentSteps: List<AiAgentStep>,
  statusText: String,
  workspaceFileCount: Int,
  diagnosticCount: Int,
  logcatCount: Int,
  proposal: AiPatchProposal?,
  error: String?,
  onSelectProvider: (AiProvider) -> Unit,
  onToggleAgentMode: (Boolean) -> Unit,
  onClearTrace: () -> Unit,
  onSendPrompt: (String) -> Unit,
  onApplyPatch: (Boolean) -> Unit,
  onOpenSettings: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var promptText by remember(initialPrompt) { mutableStateOf(initialPrompt) }
  val activeCfg = configs[activeProvider] ?: AiProviderConfig(activeProvider)

  LaunchedEffect(initialPrompt) {
    if (initialPrompt.isNotBlank()) promptText = initialPrompt
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MidnightSlate,
    contentColor = TextPrimary,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 24.dp)
        .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Sheet Header
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
          Surface(
            color = VioletContainer,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, SoftViolet.copy(alpha = 0.45f)),
            modifier = Modifier.size(38.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = "Edit with AI",
                tint = SoftViolet,
                modifier = Modifier.size(20.dp),
              )
            }
          }
          Spacer(Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text("Edit with AI", style = MaterialTheme.typography.titleLarge)
            Text(
              text = if (activeFilePath.isNotBlank()) "Open: $activeFilePath" else "Full project workspace access",
              style = MaterialTheme.typography.labelMedium,
              color = TextSecondary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Spacer(Modifier.width(8.dp))
        OutlinedButton(
          onClick = {
            onDismiss()
            onOpenSettings()
          },
          modifier = Modifier.testTag("ai_sheet_settings_button"),
        ) {
          Icon(Icons.Filled.Settings, contentDescription = "Configure API Keys", modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Keys")
        }
      }

      // Full-Access Context Strip
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        ContextPill(Icons.Filled.Description, "Files ($workspaceFileCount)", ElectricCyan, CyanContainer)
        ContextPill(
          Icons.Filled.BugReport,
          "Diag ($diagnosticCount)",
          if (diagnosticCount > 0) CoralError else EmeraldSignal,
          if (diagnosticCount > 0) CoralContainer else EmeraldContainer,
        )
        ContextPill(Icons.Filled.Terminal, "Logcat ($logcatCount)", SoftViolet, VioletContainer)
        ContextPill(Icons.Filled.Build, "JADX · Smali · ECJ/D8 · Sign", EmeraldSignal, EmeraldContainer)
      }

      // Agent Mode Toggle + Clear Trace
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          FilterChip(
            selected = agentMode,
            onClick = { onToggleAgentMode(true) },
            label = { Text("Auto Agent", style = MaterialTheme.typography.labelMedium) },
            leadingIcon = if (agentMode) {
              { Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp)) }
            } else null,
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = VioletContainer,
              selectedLabelColor = SoftViolet,
              selectedLeadingIconColor = SoftViolet,
            ),
            modifier = Modifier.testTag("ai_mode_agent_chip"),
          )
          FilterChip(
            selected = !agentMode,
            onClick = { onToggleAgentMode(false) },
            label = { Text("Single Patch", style = MaterialTheme.typography.labelMedium) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = CyanContainer,
              selectedLabelColor = ElectricCyan,
            ),
            modifier = Modifier.testTag("ai_mode_patch_chip"),
          )
        }
        if (agentSteps.isNotEmpty() && !isLoading) {
          IconButton(
            onClick = onClearTrace,
            modifier = Modifier.testTag("ai_clear_trace_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.DeleteSweep,
              contentDescription = "Clear AI activity trace",
              tint = TextSecondary,
            )
          }
        }
      }

      Text(
        text = if (agentMode) {
          "Can read/edit any decompiled file, search code, decompile (JADX), disassemble (Baksmali), validate, compile & sign APKs, run plugins, and inspect live Logcat."
        } else {
          "Single-turn analysis with full project, diagnostics, and Logcat context to propose an edited version of the active file."
        },
        style = MaterialTheme.typography.bodySmall,
        color = TextMuted,
      )

      // Provider Selector Chips
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        AiProvider.entries.forEach { provider ->
          val cfg = configs[provider]
          val configured = cfg?.isConfigured == true
          FilterChip(
            selected = provider == activeProvider,
            onClick = { onSelectProvider(provider) },
            label = {
              Text(
                text = if (configured) provider.displayName else "${provider.displayName} (No Key)",
                style = MaterialTheme.typography.labelMedium,
              )
            },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = VioletContainer,
              selectedLabelColor = SoftViolet,
            ),
            modifier = Modifier.testTag("ai_sheet_provider_${provider.name.lowercase()}"),
          )
        }
      }

      if (!activeCfg.isConfigured) {
        Surface(
          color = CoralContainer,
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, CoralError.copy(alpha = 0.5f)),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = CoralError, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text(
                text = "Add your ${activeProvider.displayName} API key in Settings to use the AI agent.",
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
              )
            }
            Spacer(Modifier.width(8.dp))
            Button(
              onClick = {
                onDismiss()
                onOpenSettings()
              },
              colors = ButtonDefaults.buttonColors(containerColor = CoralError),
            ) {
              Text("Add Key")
            }
          }
        }
      }

      // 1-Tap Quick Actions
      val quickActions = remember(agentMode) {
        if (agentMode) {
          listOf(
            "Auto-Fix & Compile" to "Inspect diagnostics, open files, and Logcat errors. Fix every issue you find, then run compile_and_sign to verify a clean signed APK build.",
            "Audit Files & Logs" to "Read AndroidManifest.xml, search decompiled code for security risks or hardcoded secrets, inspect Logcat warnings/errors, and summarize findings.",
            "Decompile Main Class" to "Find the launcher/main Activity from AndroidManifest.xml, decompile it to Java with JADX, and explain what it does.",
            "Debug Logcat Errors" to "Read the latest Logcat warnings/errors and compiler diagnostics, trace the root cause in workspace files, and fix or report the exact issue.",
            "Add Trace Logs & Build" to "Add safe android.util.Log.d trace statements to the active class, validate it, and run compile_and_sign.",
          )
        } else {
          listOf(
            "Explain Class" to "Explain what this class and its key methods do clearly.",
            "Smali -> Java" to "Translate this Smali code into clean, readable Java and explain the logic.",
            "Security Audit" to "Audit this file for security flaws, hardcoded secrets, or unsafe APIs, and propose a patched version.",
            "Add Debug Log" to "Inject safe android.util.Log.d trace calls at method entry and return the updated file.",
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        quickActions.forEach { (label, prompt) ->
          OutlinedButton(
            onClick = {
              promptText = prompt
              onSendPrompt(prompt)
            },
            enabled = !isLoading,
          ) {
            Text(label, style = MaterialTheme.typography.labelLarge)
          }
        }
      }

      OutlinedTextField(
        value = promptText,
        onValueChange = { promptText = it },
        label = { Text("Ask ${activeProvider.displayName} (${activeCfg.model})") },
        placeholder = {
          Text(
            if (agentMode) {
              "e.g., Inspect manifest & logs, edit MainActivity.java, and compile & sign..."
            } else {
              "e.g., Fix register mismatch or convert this logic to safe HTTPS..."
            }
          )
        },
        minLines = 2,
        maxLines = 5,
        modifier = Modifier.fillMaxWidth().testTag("ai_prompt_input"),
      )

      Button(
        onClick = { if (promptText.isNotBlank()) onSendPrompt(promptText) },
        enabled = !isLoading && promptText.isNotBlank(),
        modifier = Modifier.fillMaxWidth().testTag("ai_send_button"),
        colors = ButtonDefaults.buttonColors(containerColor = SoftViolet, contentColor = MidnightSlate),
      ) {
        if (isLoading) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MidnightSlate)
          Spacer(Modifier.width(8.dp))
          Text(
            text = statusText.ifBlank { "Working with ${activeProvider.displayName}..." },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        } else {
          Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text(
            text = if (agentMode) "Run AI Agent" else "Run AI Analysis",
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      if (error != null) {
        Surface(
          color = CoralContainer,
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, CoralError),
        ) {
          Text(
            text = error,
            style = MaterialTheme.typography.bodySmall,
            color = CoralError,
            modifier = Modifier.fillMaxWidth().padding(12.dp),
          )
        }
      }

      // Live Agent Activity Trace
      if (agentSteps.isNotEmpty()) {
        Surface(
          color = RaisedSlate,
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, SlateBorder),
          modifier = Modifier.fillMaxWidth().testTag("ai_agent_trace_card"),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Agent Activity (${agentSteps.size} ${if (agentSteps.size == 1) "step" else "steps"})",
                style = MaterialTheme.typography.labelLarge,
                color = ElectricCyan,
              )
              if (isLoading) {
                Text(
                  text = "Live",
                  style = MaterialTheme.typography.labelSmall,
                  color = EmeraldSignal,
                )
              }
            }
            agentSteps.forEachIndexed { idx, step ->
              val badgeColor = when {
                step.isError -> CoralError
                step.action == "done" || step.action == "compile_and_sign" || step.action == "write_file" -> EmeraldSignal
                else -> ElectricCyan
              }
              val badgeBg = when {
                step.isError -> CoralContainer
                step.action == "done" || step.action == "compile_and_sign" || step.action == "write_file" -> EmeraldContainer
                else -> CyanContainer
              }
              if (idx > 0) HorizontalDivider(color = SlateBorder.copy(alpha = 0.5f))
              Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Box(
                    modifier = Modifier
                      .background(badgeBg, RoundedCornerShape(6.dp))
                      .padding(horizontal = 6.dp, vertical = 2.dp),
                  ) {
                    Text(
                      text = step.action.uppercase(),
                      style = MaterialTheme.typography.labelSmall,
                      color = badgeColor,
                      fontWeight = FontWeight.SemiBold,
                    )
                  }
                  Text(
                    text = step.target,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                  Icon(
                    imageVector = if (step.isError) Icons.Filled.ErrorOutline else Icons.Filled.CheckCircle,
                    contentDescription = if (step.isError) "Step error" else "Step succeeded",
                    tint = if (step.isError) CoralError else EmeraldSignal,
                    modifier = Modifier.size(14.dp),
                  )
                }
                Text(
                  text = step.resultSummary,
                  style = CodeTextStyle,
                  color = TextSecondary,
                  maxLines = 3,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }

      // Proposal / Summary Card
      if (proposal != null) {
        Surface(
          color = RaisedSlate,
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, SlateBorder),
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "${proposal.provider.displayName} • ${proposal.model}",
              style = MaterialTheme.typography.labelMedium,
              color = SoftViolet,
            )
            Text(
              text = proposal.explanation,
              style = MaterialTheme.typography.bodyMedium,
              color = TextPrimary,
            )

            if (proposal.suggestedCode != null) {
              Surface(
                color = ObsidianInk,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, SlateBorder),
                modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
              ) {
                Text(
                  text = proposal.suggestedCode,
                  style = CodeTextStyle,
                  color = EmeraldSignal,
                  modifier = Modifier
                    .padding(10.dp)
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState()),
                )
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(
                  onClick = { onApplyPatch(false) },
                  modifier = Modifier.weight(1f).testTag("ai_apply_patch_button"),
                ) {
                  Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Apply Patch")
                }
                Button(
                  onClick = { onApplyPatch(true) },
                  modifier = Modifier.weight(1f).testTag("ai_apply_rebuild_button"),
                  colors = ButtonDefaults.buttonColors(containerColor = EmeraldSignal, contentColor = MidnightSlate),
                ) {
                  Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Apply & Build")
                }
              }
            }
          }
        }
      }
      Spacer(Modifier.height(12.dp))
    }
  }
}

@Composable
private fun ContextPill(
  icon: ImageVector,
  label: String,
  tint: Color,
  background: Color,
) {
  Surface(
    color = background,
    shape = RoundedCornerShape(8.dp),
    border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(12.dp))
      Text(text = label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
    }
  }
}
