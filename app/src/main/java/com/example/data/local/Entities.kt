package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.BuildStatus
import com.example.data.model.DiagnosticSeverity
import com.example.data.model.DiagnosticSource
import com.example.data.model.PluginCategory
import com.example.data.model.PluginMode
import com.example.data.model.ProjectType

@Entity(tableName = "apk_projects")
data class ApkProjectEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val projectType: ProjectType,
  val packageName: String,
  val versionName: String,
  val versionCode: Int,
  val minSdk: Int,
  val targetSdk: Int,
  val dexCount: Int,
  val smaliClassCount: Int,
  val javaClassCount: Int,
  val workspaceDir: String,
  val sourceApkPath: String,
  val signedApkPath: String? = null,
  val buildStatus: BuildStatus = BuildStatus.READY,
  val errorCount: Int = 0,
  val warningCount: Int = 0,
  val isSigned: Boolean = false,
  val nativeAbis: String = "",
  val permissionsSummary: String = "",
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "diagnostic_issues")
data class DiagnosticIssueEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val projectId: Long,
  val severity: DiagnosticSeverity,
  val source: DiagnosticSource,
  val title: String,
  val message: String,
  val filePath: String = "",
  val lineNumber: Int = 0,
  val resolved: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "plugin_scripts")
data class PluginScriptEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val description: String,
  val mode: PluginMode,
  val category: PluginCategory,
  val enabled: Boolean = true,
  val builtIn: Boolean = false,
  val scriptJson: String,
  val lastRunSummary: String = "Not run yet",
  val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "signing_keys")
data class SigningKeyEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val label: String,
  val alias: String,
  val algorithm: String,
  val subjectDn: String,
  val keystorePath: String,
  val storeType: String = "PKCS12",
  val isActive: Boolean = false,
  val createdAt: Long = System.currentTimeMillis(),
)
