package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface JarvisDao {
    // AI Memories
    @Query("SELECT * FROM ai_memories ORDER BY createdAt DESC")
    fun observeMemories(): Flow<List<AiMemoryEntity>>

    @Query("SELECT * FROM ai_memories ORDER BY createdAt DESC")
    suspend fun getAllMemories(): List<AiMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemory(memory: AiMemoryEntity): Long

    @Query("DELETE FROM ai_memories WHERE id = :id")
    suspend fun deleteMemoryById(id: Long)

    @Query("DELETE FROM ai_memories")
    suspend fun clearAllMemories()

    // AI Tools
    @Query("SELECT * FROM ai_tools ORDER BY isBuiltIn DESC, createdAt ASC")
    fun observeTools(): Flow<List<AiToolEntity>>

    @Query("SELECT * FROM ai_tools WHERE isEnabled = 1 ORDER BY isBuiltIn DESC, createdAt ASC")
    suspend fun getEnabledTools(): List<AiToolEntity>

    @Query("SELECT COUNT(*) FROM ai_tools")
    suspend fun countTools(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTool(tool: AiToolEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTools(tools: List<AiToolEntity>)

    @Update
    suspend fun updateTool(tool: AiToolEntity)

    @Query("UPDATE ai_tools SET isEnabled = :enabled WHERE id = :id")
    suspend fun setToolEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM ai_tools WHERE id = :id")
    suspend fun deleteToolById(id: Long)

    // Automation Workflows
    @Query("SELECT * FROM automation_workflows ORDER BY createdAt DESC")
    fun observeWorkflows(): Flow<List<WorkflowEntity>>

    @Query("SELECT * FROM automation_workflows WHERE isEnabled = 1")
    suspend fun getEnabledWorkflows(): List<WorkflowEntity>

    @Query("SELECT COUNT(*) FROM automation_workflows")
    suspend fun countWorkflows(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkflow(workflow: WorkflowEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkflows(workflows: List<WorkflowEntity>)

    @Query("UPDATE automation_workflows SET isEnabled = :enabled WHERE id = :id")
    suspend fun setWorkflowEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM automation_workflows WHERE id = :id")
    suspend fun deleteWorkflowById(id: Long)

    // Task History
    @Query("SELECT * FROM task_history ORDER BY timestamp DESC LIMIT 100")
    fun observeTaskHistory(): Flow<List<TaskHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTaskHistory(entry: TaskHistoryEntity): Long

    @Query("DELETE FROM task_history")
    suspend fun clearTaskHistory()
}
