package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "ai_memories")
data class AiMemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val fact: String,
    val category: String = "Preference",
    val language: String = "en",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "ai_tools")
data class AiToolEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String,
    val triggerPhrase: String,
    val category: String,
    val actionType: String,
    val actionTarget: String,
    val isEnabled: Boolean = true,
    val requiresConfirmation: Boolean = false,
    val isBuiltIn: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "automation_workflows")
data class WorkflowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String,
    val triggerPhrase: String,
    val stepsSummary: String,
    val actionSequence: String,
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "task_history")
data class TaskHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val toolName: String,
    val commandSummary: String,
    val status: String,
    val details: String,
    val timestamp: Long = System.currentTimeMillis()
)
