package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `ai agent json parser handles fenced nested braces and raw payloads`() {
    val service = com.example.engine.AiCopilotService()
    val fenced = service.extractAgentActionJson(
      """
      Let me inspect the manifest first.
      ```json
      {"action":"read_file","path":"decoded/AndroidManifest.xml"}
      ```
      """.trimIndent()
    )
    assertEquals("read_file", fenced?.optString("action"))
    assertEquals("decoded/AndroidManifest.xml", fenced?.optString("path"))

    val writeFile = service.extractAgentActionJson(
      """```json
{"action":"write_file","path":"java/com/example/Main.java","content":"class Main { void f() {} }"}
```"""
    )
    assertEquals("write_file", writeFile?.optString("action"))
    assertEquals("class Main { void f() {} }", writeFile?.optString("content"))

    val raw = service.extractAgentActionJson("""{"action":"compile_and_sign"}""")
    assertEquals("compile_and_sign", raw?.optString("action"))

    assertEquals(null, service.extractAgentActionJson("No JSON tool call here."))
  }
}
