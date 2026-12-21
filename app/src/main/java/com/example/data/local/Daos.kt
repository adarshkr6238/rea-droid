package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
  @Query("SELECT * FROM apk_projects ORDER BY updatedAt DESC")
  fun observeProjects(): Flow<List<ApkProjectEntity>>

  @Query("SELECT * FROM apk_projects WHERE id = :id")
  suspend fun getProjectById(id: Long): ApkProjectEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertProject(project: ApkProjectEntity): Long

  @Update
  suspend fun updateProject(project: ApkProjectEntity)

  @Query("DELETE FROM apk_projects WHERE id = :id")
  suspend fun deleteProjectById(id: Long)
}

@Dao
interface DiagnosticDao {
  @Query("SELECT * FROM diagnostic_issues WHERE projectId = :projectId ORDER BY CASE severity WHEN 'ERROR' THEN 0 WHEN 'WARNING' THEN 1 ELSE 2 END, createdAt DESC")
  fun observeByProject(projectId: Long): Flow<List<DiagnosticIssueEntity>>

  @Query("SELECT * FROM diagnostic_issues ORDER BY createdAt DESC LIMIT 100")
  fun observeRecentAll(): Flow<List<DiagnosticIssueEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(items: List<DiagnosticIssueEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(item: DiagnosticIssueEntity): Long

  @Query("UPDATE diagnostic_issues SET resolved = :resolved WHERE id = :id")
  suspend fun setResolved(id: Long, resolved: Boolean)

  @Query("DELETE FROM diagnostic_issues WHERE projectId = :projectId")
  suspend fun clearProjectDiagnostics(projectId: Long)
}

@Dao
interface PluginDao {
  @Query("SELECT * FROM plugin_scripts ORDER BY builtIn DESC, updatedAt DESC")
  fun observePlugins(): Flow<List<PluginScriptEntity>>

  @Query("SELECT * FROM plugin_scripts WHERE enabled = 1")
  suspend fun getEnabledPlugins(): List<PluginScriptEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertPlugin(plugin: PluginScriptEntity): Long

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(plugins: List<PluginScriptEntity>)

  @Update
  suspend fun updatePlugin(plugin: PluginScriptEntity)

  @Query("DELETE FROM plugin_scripts WHERE id = :id AND builtIn = 0")
  suspend fun deleteCustomPlugin(id: Long)

  @Query("SELECT COUNT(*) FROM plugin_scripts")
  suspend fun countPlugins(): Int
}

@Dao
interface SigningKeyDao {
  @Query("SELECT * FROM signing_keys ORDER BY isActive DESC, createdAt DESC")
  fun observeKeys(): Flow<List<SigningKeyEntity>>

  @Query("SELECT * FROM signing_keys WHERE isActive = 1 LIMIT 1")
  suspend fun getActiveKey(): SigningKeyEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertKey(key: SigningKeyEntity): Long

  @Query("UPDATE signing_keys SET isActive = 0")
  suspend fun clearActiveKeys()

  @Query("UPDATE signing_keys SET isActive = 1 WHERE id = :id")
  suspend fun markActive(id: Long)

  @Query("DELETE FROM signing_keys WHERE id = :id")
  suspend fun deleteKey(id: Long)

  @Query("SELECT COUNT(*) FROM signing_keys")
  suspend fun countKeys(): Int
}
