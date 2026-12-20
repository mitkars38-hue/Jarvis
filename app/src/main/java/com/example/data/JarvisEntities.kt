package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val triggerAtMillis: Long,
    val repeatDaily: Boolean = false,
    val category: String = "General",
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "schedule_items")
data class ScheduleItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val timeLabel: String,
    val sortMinutes: Int,
    val durationMinutes: Int = 30,
    val dayLabel: String = "Today",
    val notes: String = "",
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "smart_memory")
data class MemoryEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val keyLabel: String,
    val valueText: String,
    val category: String = MemoryCategory.PREFERENCE,
    val updatedAt: Long = System.currentTimeMillis(),
)

object MemoryCategory {
    const val PREFERENCE = "Preference"
    const val CONTACT = "Contact"
    const val ROUTINE = "Routine"
    const val FAVORITE = "Favorite"
    const val NOTE = "Note"
    val ALL = listOf(PREFERENCE, CONTACT, ROUTINE, FAVORITE, NOTE)
}

@Entity(tableName = "command_logs")
data class CommandLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userUtterance: String,
    val assistantReply: String,
    val executionSource: String,
    val actionsSummary: String,
    val status: String,
    val latencyMs: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
)

object ExecutionSource {
    const val OFFLINE = "OFFLINE"
    const val AI_HYBRID = "AI + DEVICE"
    const val AI_CLOUD = "GEMINI AI"
    const val SYSTEM = "SYSTEM"
}

object CommandStatus {
    const val SUCCESS = "SUCCESS"
    const val NEEDS_CONFIRMATION = "CONFIRM"
    const val PARTIAL = "PARTIAL"
    const val ERROR = "ERROR"
}
