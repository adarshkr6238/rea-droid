package com.example.engine

import com.example.data.model.LogLevel
import com.example.data.model.LogcatEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.atomic.AtomicLong

/**
 * Built-in on-device Logcat viewer capturing live process/toolchain logs directly
 * without requiring an external companion app.
 */
class LogcatStreamEngine(private val scope: CoroutineScope) {

  private val idCounter = AtomicLong(1L)
  private val _entries = MutableStateFlow<List<LogcatEntry>>(emptyList())
  val entries: StateFlow<List<LogcatEntry>> = _entries.asStateFlow()

  private val _isRunning = MutableStateFlow(false)
  val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

  private val _isPaused = MutableStateFlow(false)
  val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

  private var streamJob: Job? = null
  private var activeProcess: Process? = null

  private val threadtimeRegex = Regex(
    """^(\d{2}-\d{2}\s+\d{2}:\d{2}:\d{2}\.\d{3})\s+(\d+)\s+(\d+)\s+([VDIWEFA])\s+(.+?)\s*:\s?(.*)$"""
  )

  fun start() {
    if (streamJob?.isActive == true) return
    _isRunning.value = true
    streamJob = scope.launch(Dispatchers.IO) {
      try {
        val process = ProcessBuilder("logcat", "-v", "threadtime", "-T", "150")
          .redirectErrorStream(true)
          .start()
        activeProcess = process
        val reader = BufferedReader(InputStreamReader(process.inputStream))
        val pending = mutableListOf<LogcatEntry>()
        var lastFlush = System.currentTimeMillis()

        while (isActive) {
          val line = reader.readLine() ?: break
          if (!_isPaused.value) {
            parseLine(line)?.let { pending += it }
          }
          val now = System.currentTimeMillis()
          if (pending.isNotEmpty() && (pending.size >= 12 || now - lastFlush >= 180L)) {
            appendBatch(pending.toList())
            pending.clear()
            lastFlush = now
          } else if (pending.isEmpty()) {
            delay(20L)
          }
        }
        if (pending.isNotEmpty()) appendBatch(pending)
      } catch (t: Throwable) {
        appendBatch(
          listOf(
            LogcatEntry(
              id = idCounter.getAndIncrement(),
              timestamp = "NOW",
              pid = "-",
              tid = "-",
              level = LogLevel.WARN,
              tag = "LogcatEngine",
              message = "Logcat stream unavailable: ${t.message}",
            )
          )
        )
      } finally {
        _isRunning.value = false
      }
    }
  }

  fun togglePause() {
    _isPaused.value = !_isPaused.value
  }

  fun clear() {
    _entries.value = emptyList()
  }

  fun stop() {
    streamJob?.cancel()
    activeProcess?.destroy()
    activeProcess = null
    _isRunning.value = false
  }

  private fun appendBatch(batch: List<LogcatEntry>) {
    val updated = (_entries.value + batch).takeLast(600)
    _entries.value = updated
  }

  private fun parseLine(line: String): LogcatEntry? {
    if (line.startsWith("--------- beginning of")) return null
    val match = threadtimeRegex.find(line)
    return if (match != null) {
      val lvl = when (match.groupValues[4]) {
        "V" -> LogLevel.VERBOSE
        "D" -> LogLevel.DEBUG
        "I" -> LogLevel.INFO
        "W" -> LogLevel.WARN
        "E" -> LogLevel.ERROR
        "F", "A" -> LogLevel.FATAL
        else -> LogLevel.INFO
      }
      LogcatEntry(
        id = idCounter.getAndIncrement(),
        timestamp = match.groupValues[1],
        pid = match.groupValues[2],
        tid = match.groupValues[3],
        level = lvl,
        tag = match.groupValues[5].trim(),
        message = match.groupValues[6],
      )
    } else if (line.isNotBlank()) {
      LogcatEntry(
        id = idCounter.getAndIncrement(),
        timestamp = "-",
        pid = "-",
        tid = "-",
        level = LogLevel.INFO,
        tag = "System",
        message = line,
      )
    } else null
  }
}
