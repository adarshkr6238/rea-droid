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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.SigningKeyEntity
import com.example.data.model.AiProvider
import com.example.data.model.AiProviderConfig
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.MidnightSlate
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SoftViolet
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
  activeProvider: AiProvider,
  aiConfigs: Map<AiProvider, AiProviderConfig>,
  signingKeys: List<SigningKeyEntity>,
  onSelectProvider: (AiProvider) -> Unit,
  onSaveProviderConfig: (AiProvider, String, String, String) -> Unit,
  onClearProviderKey: (AiProvider) -> Unit,
  onTestProvider: (AiProvider, String, String, String) -> Unit,
  onGenerateKeystore: (String, String, String, String) -> Unit,
  onPickImportKeystore: () -> Unit,
  onActivateKey: (SigningKeyEntity) -> Unit,
) {
  val currentCfg = aiConfigs[activeProvider] ?: AiProviderConfig(activeProvider)
  var apiKeyInput by remember(activeProvider, currentCfg.apiKey) { mutableStateOf(currentCfg.apiKey) }
  var modelInput by remember(activeProvider, currentCfg.model) { mutableStateOf(currentCfg.model) }
  var baseUrlInput by remember(activeProvider, currentCfg.baseUrl) { mutableStateOf(currentCfg.baseUrl) }
  var showApiKey by remember { mutableStateOf(false) }

  var showGenKeyDialog by remember { mutableStateOf(false) }

  LaunchedEffect(activeProvider, currentCfg) {
    apiKeyInput = currentCfg.apiKey
    modelInput = currentCfg.model
    baseUrlInput = currentCfg.baseUrl
  }

  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 880.dp),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Text("AI Keys & APK Signer Vault", style = MaterialTheme.typography.headlineMedium)
        Text(
          "All BYOK API keys and keystore passphrases are encrypted locally using Android KeyStore AES-256.",
          style = MaterialTheme.typography.bodySmall,
          color = TextSecondary,
        )
      }

      // BYOK AI Provider Vault
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MidnightSlate),
          border = BorderStroke(1.dp, SlateBorder),
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Filled.Key, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(20.dp))
              Spacer(Modifier.width(8.dp))
              Text("Bring Your Own AI Key (BYOK)", style = MaterialTheme.typography.titleLarge)
            }

            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              AiProvider.entries.forEach { provider ->
                val isConfigured = aiConfigs[provider]?.isConfigured == true
                FilterChip(
                  selected = provider == activeProvider,
                  onClick = { onSelectProvider(provider) },
                  label = {
                    Text(if (isConfigured) "${provider.displayName} ✓" else provider.displayName)
                  },
                  modifier = Modifier.testTag("settings_provider_${provider.name.lowercase()}"),
                )
              }
            }

            OutlinedTextField(
              value = apiKeyInput,
              onValueChange = { apiKeyInput = it },
              label = { Text("${activeProvider.displayName} API Key") },
              placeholder = { Text("Paste your personal API key...") },
              singleLine = true,
              visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                IconButton(onClick = { showApiKey = !showApiKey }) {
                  Icon(
                    imageVector = if (showApiKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = "Toggle API key visibility",
                  )
                }
              },
              modifier = Modifier.fillMaxWidth().testTag("settings_api_key_input"),
            )

            Text(
              text = "Latest Model Presets (${activeProvider.displayName})",
              style = MaterialTheme.typography.labelMedium,
              color = TextSecondary,
            )
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              activeProvider.hintModels.forEach { m ->
                FilterChip(
                  selected = modelInput == m,
                  onClick = { modelInput = m },
                  label = { Text(m, style = MaterialTheme.typography.labelSmall) },
                )
              }
            }

            OutlinedTextField(
              value = modelInput,
              onValueChange = { modelInput = it },
              label = { Text("Model ID") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("settings_model_input"),
            )

            OutlinedTextField(
              value = baseUrlInput,
              onValueChange = { baseUrlInput = it },
              label = { Text("Endpoint Base URL") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("settings_base_url_input"),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = { onSaveProviderConfig(activeProvider, apiKeyInput, modelInput, baseUrlInput) },
                modifier = Modifier.weight(1f).testTag("settings_save_ai_button"),
              ) {
                Text("Save & Encrypt")
              }
              OutlinedButton(
                onClick = { onTestProvider(activeProvider, apiKeyInput, modelInput, baseUrlInput) },
                modifier = Modifier.weight(1f).testTag("settings_test_ai_button"),
              ) {
                Text("Test Key")
              }
            }

            if (currentCfg.isConfigured) {
              TextButton(
                onClick = {
                  apiKeyInput = ""
                  onClearProviderKey(activeProvider)
                },
              ) {
                Text("Remove ${activeProvider.displayName} Key", color = TextMuted)
              }
            }
          }
        }
      }

      // On-Device Keystore Manager
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Security, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("APK Signing Keystores", style = MaterialTheme.typography.titleLarge)
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = onPickImportKeystore,
              modifier = Modifier.testTag("import_keystore_button"),
            ) {
              Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Import")
            }
            Button(
              onClick = { showGenKeyDialog = true },
              modifier = Modifier.testTag("generate_keystore_button"),
            ) {
              Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("New Key")
            }
          }
        }
      }

      items(signingKeys, key = { it.id }) { key ->
        Card(
          colors = CardDefaults.cardColors(containerColor = if (key.isActive) CyanContainer else MidnightSlate),
          border = BorderStroke(1.dp, if (key.isActive) ElectricCyan else SlateBorder),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(key.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
              Text("${key.alias} • ${key.algorithm}", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
              Text(key.subjectDn, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            if (key.isActive) {
              Surface(color = EmeraldContainer, shape = MaterialTheme.shapes.small) {
                Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                  Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = EmeraldSignal, modifier = Modifier.size(14.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Active", style = MaterialTheme.typography.labelMedium, color = EmeraldSignal)
                }
              }
            } else {
              OutlinedButton(onClick = { onActivateKey(key) }) {
                Text("Use Key")
              }
            }
          }
        }
      }
    }
  }

  if (showGenKeyDialog) {
    GenerateKeystoreDialog(
      onDismiss = { showGenKeyDialog = false },
      onGenerate = { alias, cn, org, pass ->
        showGenKeyDialog = false
        onGenerateKeystore(alias, cn, org, pass)
      },
    )
  }
}

@Composable
private fun GenerateKeystoreDialog(
  onDismiss: () -> Unit,
  onGenerate: (String, String, String, String) -> Unit,
) {
  var alias by remember { mutableStateOf("releasekey") }
  var commonName by remember { mutableStateOf("REA Developer") }
  var org by remember { mutableStateOf("REA Studio") }
  var pass by remember { mutableStateOf("reastudio123") }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = MidnightSlate,
    title = { Text("Generate RSA-2048 Keystore") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = alias, onValueChange = { alias = it }, label = { Text("Key Alias") }, singleLine = true)
        OutlinedTextField(value = commonName, onValueChange = { commonName = it }, label = { Text("Common Name (CN)") }, singleLine = true)
        OutlinedTextField(value = org, onValueChange = { org = it }, label = { Text("Organization (O)") }, singleLine = true)
        OutlinedTextField(
          value = pass,
          onValueChange = { pass = it },
          label = { Text("Keystore Password") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
        )
      }
    },
    confirmButton = {
      Button(onClick = { onGenerate(alias, commonName, org, pass.ifBlank { "reastudio" }) }) {
        Text("Generate PKCS#12")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
