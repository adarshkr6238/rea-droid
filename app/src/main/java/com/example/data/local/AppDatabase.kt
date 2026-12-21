package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.PluginCategory
import com.example.data.model.PluginMode
import com.example.data.model.ReaPluginAction
import com.example.data.model.ReaPluginScript
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Database(
  entities = [
    ApkProjectEntity::class,
    DiagnosticIssueEntity::class,
    PluginScriptEntity::class,
    SigningKeyEntity::class,
  ],
  version = 1,
  exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
  abstract fun projectDao(): ProjectDao
  abstract fun diagnosticDao(): DiagnosticDao
  abstract fun pluginDao(): PluginDao
  abstract fun signingKeyDao(): SigningKeyDao

  companion object {
    @Volatile
    private var INSTANCE: AppDatabase? = null

    fun getInstance(context: Context): AppDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          AppDatabase::class.java,
          "rea_studio_db",
        ).build().also { INSTANCE = it }
      }
    }

    fun defaultBuiltInPlugins(): List<PluginScriptEntity> {
      val json = Json { prettyPrint = true }
      return listOf(
        PluginScriptEntity(
          name = "Manifest Security Audit",
          description = "Flags debuggable builds, cleartext traffic, and exported components without permissions.",
          mode = PluginMode.BEGINNER_RECIPE,
          category = PluginCategory.AUDIT,
          enabled = true,
          builtIn = true,
          scriptJson = json.encodeToString(
            ReaPluginScript(
              description = "Inspects decoded AndroidManifest.xml for risky configuration attributes.",
              steps = listOf(
                ReaPluginAction(
                  actionType = "AUDIT_MANIFEST",
                  targetScope = "MANIFEST",
                  pattern = "debuggable=\"true\"|usesCleartextTraffic=\"true\"|exported=\"true\"",
                  severity = "WARNING",
                  message = "Manifest security flag detected",
                )
              ),
            )
          ),
        ),
        PluginScriptEntity(
          name = "Endpoint & Secret Scanner",
          description = "Scans Smali and Java code for hardcoded HTTP URLs, tokens, and API key patterns.",
          mode = PluginMode.BEGINNER_RECIPE,
          category = PluginCategory.EXTRACTOR,
          enabled = true,
          builtIn = true,
          scriptJson = json.encodeToString(
            ReaPluginScript(
              description = "Finds hardcoded URLs and credential-like literals across Java and Smali files.",
              steps = listOf(
                ReaPluginAction(
                  actionType = "AUDIT_REGEX",
                  targetScope = "ALL",
                  pattern = "(https?://[A-Za-z0-9._:/?#=&-]+|AIza[0-9A-Za-z_-]{20,}|sk-[A-Za-z0-9]{20,})",
                  severity = "INFO",
                  message = "Hardcoded endpoint or credential literal found",
                )
              ),
            )
          ),
        ),
        PluginScriptEntity(
          name = "Insecure Crypto & WebView Check",
          description = "Detects weak MD5/SHA1/ECB ciphers, TrustAll certificates, and JavaScript-enabled WebViews.",
          mode = PluginMode.BEGINNER_RECIPE,
          category = PluginCategory.AUDIT,
          enabled = true,
          builtIn = true,
          scriptJson = json.encodeToString(
            ReaPluginScript(
              description = "Audits Smali and Java files for weak cryptographic primitives and WebView risks.",
              steps = listOf(
                ReaPluginAction(
                  actionType = "AUDIT_REGEX",
                  targetScope = "ALL",
                  pattern = "(AES/ECB|MessageDigest.*MD5|setJavaScriptEnabled\\(true\\)|TrustAllCerts|ALLOW_ALL_HOSTNAME_VERIFIER)",
                  severity = "WARNING",
                  message = "Potential insecure crypto or WebView configuration",
                )
              ),
            )
          ),
        ),
        PluginScriptEntity(
          name = "Smali Method Call Tracer",
          description = "Pro script template that locates lifecycle entry points and can inject Log.d probes.",
          mode = PluginMode.PRO_SCRIPT,
          category = PluginCategory.TRANSFORM,
          enabled = false,
          builtIn = true,
          scriptJson = json.encodeToString(
            ReaPluginScript(
              description = "Finds onCreate methods in Smali and optionally logs invocation.",
              steps = listOf(
                ReaPluginAction(
                  actionType = "AUDIT_REGEX",
                  targetScope = "SMALI",
                  pattern = "\\.method\\s+.*onCreate\\(",
                  severity = "INFO",
                  message = "Lifecycle onCreate entry point located",
                )
              ),
            )
          ),
        ),
      )
    }
  }
}
