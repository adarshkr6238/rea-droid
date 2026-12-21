package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.LogLevel
import com.example.data.model.LogcatEntry
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.CoralError
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.MidnightSlate
import com.example.ui.theme.ObsidianInk
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SoftViolet
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun LogcatScreen(
  entries: List<LogcatEntry>,
  isPaused: Boolean,
  onTogglePause: () -> Unit,
  onClear: () -> Unit,
  onAnalyzeErrorsWithAi: (List<LogcatEntry>) -> Unit,
) {
  var minLevel by remember { mutableStateOf(LogLevel.VERBOSE) }
  var query by remember { mutableStateOf("") }

  val filtered = remember(entries, minLevel, query) {
    entries.filter { entry ->
      entry.level.priority >= minLevel.priority &&
        (query.isBlank() ||
          entry.tag.contains(query, ignoreCase = true) ||
          entry.message.contains(query, ignoreCase = true))
    }.asReversed()
  }

  Column(modifier = Modifier.fillMaxSize()) {
    Surface(color = MidnightSlate, border = BorderStroke(1.dp, SlateBorder)) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text("Live Logcat", style = MaterialTheme.typography.headlineSmall)
            Text(
              text = if (isPaused) "Paused • ${filtered.size} lines" else "Streaming (On-Device Sandbox) • ${filtered.size} lines",
              style = MaterialTheme.typography.labelSmall,
              color = if (isPaused) AmberSignal else EmeraldSignal,
            )
          }

          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onTogglePause, modifier = Modifier.testTag("logcat_pause_button")) {
              Icon(
                imageVector = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                contentDescription = if (isPaused) "Resume Logcat" else "Pause Logcat",
                tint = ElectricCyan,
              )
            }
            IconButton(onClick = onClear, modifier = Modifier.testTag("logcat_clear_button")) {
              Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear Logcat", tint = TextSecondary)
            }
            OutlinedButton(
              onClick = { onAnalyzeErrorsWithAi(entries) },
              modifier = Modifier.testTag("logcat_ai_button"),
            ) {
              Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("AI Debug", color = SoftViolet)
            }
          }
        }

        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          placeholder = { Text("Filter by tag or message...") },
          leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("logcat_filter_input"),
        )

        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf(
            LogLevel.VERBOSE to "All (V+)",
            LogLevel.DEBUG to "Debug (D+)",
            LogLevel.INFO to "Info (I+)",
            LogLevel.WARN to "Warn (W+)",
            LogLevel.ERROR to "Error (E+)",
          ).forEach { (lvl, label) ->
            FilterChip(
              selected = minLevel == lvl,
              onClick = { minLevel = lvl },
              label = { Text(label) },
            )
          }
        }
      }
    }

    if (filtered.isEmpty()) {
      Box(
        modifier = Modifier.fillMaxSize().background(ObsidianInk).padding(24.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          "No Logcat lines match your current filter.",
          style = MaterialTheme.typography.bodyMedium,
          color = TextMuted,
        )
      }
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize().background(ObsidianInk),
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        items(filtered, key = { it.id }) { entry ->
          val levelColor = when (entry.level) {
            LogLevel.VERBOSE -> TextMuted
            LogLevel.DEBUG -> ElectricCyan
            LogLevel.INFO -> EmeraldSignal
            LogLevel.WARN -> AmberSignal
            LogLevel.ERROR, LogLevel.FATAL -> CoralError
          }
          Column(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(entry.level.code, style = CodeTextStyle, color = levelColor)
              Text(entry.tag, style = CodeTextStyle, color = levelColor, maxLines = 1)
              Text(entry.timestamp, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
            Text(entry.message, style = CodeTextStyle, color = TextPrimary)
          }
          HorizontalDivider(color = SlateBorder.copy(alpha = 0.35f))
        }
      }
    }
  }
}
