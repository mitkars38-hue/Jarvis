package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ReminderEntity
import com.example.data.ScheduleItemEntity
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.HudCard
import com.example.ui.components.HudSectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.JarvisOutline
import com.example.ui.theme.JarvisSurfaceElevated
import com.example.ui.theme.JarvisVoid
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.OfflineEmerald
import com.example.ui.theme.TungstenAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PlannerScreen(
    scheduleItems: List<ScheduleItemEntity>,
    reminders: List<ReminderEntity>,
    onAddSchedule: (title: String, timeLabel: String, sortMinutes: Int, dayLabel: String, notes: String) -> Unit,
    onToggleSchedule: (ScheduleItemEntity) -> Unit,
    onDeleteSchedule: (ScheduleItemEntity) -> Unit,
    onAddReminder: (title: String, triggerAtMillis: Long, repeatDaily: Boolean) -> Unit,
    onToggleReminder: (ReminderEntity) -> Unit,
    onDeleteReminder: (ReminderEntity) -> Unit,
    onAskAiForPlan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Schedule, 1 = Reminders
    var showAddDialog by rememberSaveable { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(JarvisVoid)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.Center)
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(14.dp))
            HudSectionHeader(
                title = "Daily Planner",
                subtitle = "100% private on-device schedule & notifications",
                trailing = {
                    FilterChip(
                        selected = false,
                        onClick = onAskAiForPlan,
                        label = { Text("AI Plan") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = TungstenAmber,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = JarvisSurfaceElevated,
                            labelColor = TungstenAmber
                        ),
                        border = BorderStroke(1.dp, TungstenAmber.copy(alpha = 0.45f)),
                        modifier = Modifier.testTag("planner_ai_button")
                    )
                }
            )

            Spacer(Modifier.height(14.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    modifier = Modifier.testTag("planner_tab_schedule")
                ) {
                    Text("Schedule (${scheduleItems.count { !it.isCompleted }})")
                }
                SegmentedButton(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    modifier = Modifier.testTag("planner_tab_reminders")
                ) {
                    Text("Reminders (${reminders.count { !it.isCompleted }})")
                }
            }

            Spacer(Modifier.height(12.dp))

            if (selectedTab == 0) {
                if (scheduleItems.isEmpty()) {
                    EmptyStatePanel(
                        icon = Icons.Rounded.CalendarMonth,
                        title = stringResource(R.string.empty_schedule_title),
                        tip = stringResource(R.string.empty_schedule_tip)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(scheduleItems, key = { it.id }) { item ->
                            ScheduleCard(
                                item = item,
                                onToggle = { onToggleSchedule(item) },
                                onDelete = { onDeleteSchedule(item) }
                            )
                        }
                    }
                }
            } else {
                if (reminders.isEmpty()) {
                    EmptyStatePanel(
                        icon = Icons.Rounded.Alarm,
                        title = stringResource(R.string.empty_reminders_title),
                        tip = stringResource(R.string.empty_reminders_tip)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(reminders, key = { it.id }) { item ->
                            ReminderCard(
                                item = item,
                                onToggle = { onToggleReminder(item) },
                                onDelete = { onDeleteReminder(item) }
                            )
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            containerColor = ArcCyan,
            contentColor = JarvisVoid,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("planner_add_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.cd_add_item))
        }
    }

    if (showAddDialog) {
        if (selectedTab == 0) {
            AddScheduleDialog(
                onDismiss = { showAddDialog = false },
                onSave = { title, timeLabel, sortMins, day, notes ->
                    onAddSchedule(title, timeLabel, sortMins, day, notes)
                    showAddDialog = false
                }
            )
        } else {
            AddReminderDialog(
                onDismiss = { showAddDialog = false },
                onSave = { title, triggerMs, repeat ->
                    onAddReminder(title, triggerMs, repeat)
                    showAddDialog = false
                }
            )
        }
    }
}

@Composable
private fun ScheduleCard(
    item: ScheduleItemEntity,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    HudCard(
        borderColor = if (item.isCompleted) JarvisOutline.copy(alpha = 0.45f) else ArcCyan.copy(alpha = 0.35f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onToggle) {
                Icon(
                    imageVector = if (item.isCompleted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = stringResource(R.string.cd_complete_item),
                    tint = if (item.isCompleted) OfflineEmerald else ArcCyan
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPill(label = item.timeLabel, color = ArcCyan)
                    Text(
                        text = item.dayLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSlate
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (item.isCompleted) MutedSlate else MaterialTheme.colorScheme.onBackground,
                    textDecoration = if (item.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                )
                if (item.notes.isNotBlank()) {
                    Text(
                        text = item.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete_item),
                    tint = MutedSlate
                )
            }
        }
    }
}

@Composable
private fun ReminderCard(
    item: ReminderEntity,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    val timeText = SimpleDateFormat("dd MMM • hh:mm a", Locale.getDefault())
        .format(Date(item.triggerAtMillis))
    HudCard(
        borderColor = if (item.isCompleted) JarvisOutline.copy(alpha = 0.45f) else TungstenAmber.copy(alpha = 0.4f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onToggle) {
                Icon(
                    imageVector = if (item.isCompleted) Icons.Rounded.CheckCircle else Icons.Rounded.Alarm,
                    contentDescription = stringResource(R.string.cd_complete_item),
                    tint = if (item.isCompleted) OfflineEmerald else TungstenAmber
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (item.isCompleted) MutedSlate else MaterialTheme.colorScheme.onBackground,
                    textDecoration = if (item.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = TungstenAmber
                    )
                    if (item.repeatDaily) {
                        StatusPill(label = "DAILY", color = OfflineEmerald)
                    }
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete_item),
                    tint = MutedSlate
                )
            }
        }
    }
}

@Composable
private fun AddScheduleDialog(
    onDismiss: () -> Unit,
    onSave: (title: String, timeLabel: String, sortMinutes: Int, dayLabel: String, notes: String) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf("") }
    var timeLabel by rememberSaveable { mutableStateOf("09:00 AM") }
    var dayLabel by rememberSaveable { mutableStateOf("Today") }
    var notes by rememberSaveable { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Schedule Block") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Activity (e.g. Gym, Study)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = timeLabel,
                    onValueChange = { timeLabel = it },
                    label = { Text("Time (e.g. 06:30 PM)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Today", "Tomorrow", "Daily").forEach { d ->
                        FilterChip(
                            selected = dayLabel == d,
                            onClick = { dayLabel = d },
                            label = { Text(d) }
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val mins = parseDisplayTimeToMinutes(timeLabel)
                    onSave(title, timeLabel.uppercase(Locale.ROOT), mins, dayLabel, notes)
                },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = ArcCyan)
            ) {
                Text("Save", color = JarvisVoid)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AddReminderDialog(
    onDismiss: () -> Unit,
    onSave: (title: String, triggerAtMillis: Long, repeatDaily: Boolean) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf("") }
    var selectedMinutesAhead by rememberSaveable { mutableIntStateOf(30) }
    var repeatDaily by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set Voice Reminder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("What should I remind you?") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Notify in:", style = MaterialTheme.typography.labelMedium, color = MutedSlate)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(10 to "10m", 30 to "30m", 60 to "1h", 180 to "3h").forEach { (mins, label) ->
                        FilterChip(
                            selected = selectedMinutesAhead == mins,
                            onClick = { selectedMinutesAhead = mins },
                            label = { Text(label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Repeat daily", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = repeatDaily, onCheckedChange = { repeatDaily = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trigger = System.currentTimeMillis() + selectedMinutesAhead * 60_000L
                    onSave(title, trigger, repeatDaily)
                },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = TungstenAmber)
            ) {
                Text("Set Reminder", color = JarvisVoid)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun parseDisplayTimeToMinutes(label: String): Int {
    val match = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(AM|PM)?", RegexOption.IGNORE_CASE).find(label)
        ?: return 540
    var hour = match.groupValues[1].toIntOrNull() ?: 9
    val min = match.groupValues[2].toIntOrNull() ?: 0
    val ampm = match.groupValues[3].uppercase(Locale.ROOT)
    if (ampm == "PM" && hour < 12) hour += 12
    if (ampm == "AM" && hour == 12) hour = 0
    return (hour.coerceIn(0, 23) * 60) + min.coerceIn(0, 59)
}
