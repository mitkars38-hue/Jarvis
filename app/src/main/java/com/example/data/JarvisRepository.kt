package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class JarvisRepository(private val dao: JarvisDao) {
    val reminders: Flow<List<ReminderEntity>> = dao.observeReminders()
    val schedule: Flow<List<ScheduleItemEntity>> = dao.observeSchedule()
    val memory: Flow<List<MemoryEntryEntity>> = dao.observeMemory()
    val commandLogs: Flow<List<CommandLogEntity>> = dao.observeCommandLogs()

    suspend fun addReminder(reminder: ReminderEntity): Long = dao.insertReminder(reminder)
    suspend fun updateReminder(reminder: ReminderEntity) = dao.updateReminder(reminder)
    suspend fun deleteReminder(id: Long) = dao.deleteReminder(id)

    suspend fun addScheduleItem(item: ScheduleItemEntity): Long = dao.insertScheduleItem(item)
    suspend fun updateScheduleItem(item: ScheduleItemEntity) = dao.updateScheduleItem(item)
    suspend fun deleteScheduleItem(id: Long) = dao.deleteScheduleItem(id)

    suspend fun addMemory(entry: MemoryEntryEntity): Long = dao.insertMemory(entry)
    suspend fun deleteMemory(id: Long) = dao.deleteMemory(id)
    suspend fun getMemorySnapshot(): List<MemoryEntryEntity> = dao.getAllMemorySnapshot()

    suspend fun logCommand(log: CommandLogEntity): Long = dao.insertLog(log)
    suspend fun clearLogs() = dao.clearLogs()

    suspend fun buildMemoryContextForAi(): String {
        val entries = dao.getAllMemorySnapshot()
        if (entries.isEmpty()) return "No saved personal preferences yet."
        return entries.take(25).joinToString(separator = "\n") {
            "- [${it.category}] ${it.keyLabel}: ${it.valueText}"
        }
    }

    suspend fun buildPlannerContextForAi(): String {
        val pendingSchedule = dao.observeSchedule().first().filter { !it.isCompleted }.take(10)
        val pendingReminders = dao.observeReminders().first().filter { !it.isCompleted }.take(10)
        val dateFmt = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())

        return buildString {
            append("Upcoming Schedule:\n")
            if (pendingSchedule.isEmpty()) {
                append("- None\n")
            } else {
                pendingSchedule.forEach {
                    append("- [${it.dayLabel}] ${it.timeLabel}: ${it.title}\n")
                }
            }
            append("Active Reminders:\n")
            if (pendingReminders.isEmpty()) {
                append("- None")
            } else {
                pendingReminders.forEach {
                    val dailyTag = if (it.repeatDaily) " (daily)" else ""
                    append("- ${it.title} @ ${dateFmt.format(Date(it.triggerAtMillis))}$dailyTag\n")
                }
            }
        }.trim()
    }

    suspend fun findContactNumberInMemory(nameQuery: String): String? {
        val clean = nameQuery.trim().lowercase()
        val entries = dao.getAllMemorySnapshot()
        return entries.firstOrNull {
            it.category == MemoryCategory.CONTACT &&
                it.keyLabel.lowercase().contains(clean)
        }?.valueText?.filter { it.isDigit() || it == '+' }?.takeIf { it.length >= 3 }
    }
}
