package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CommandLogEntity
import com.example.data.ExecutionSource
import com.example.data.MemoryCategory
import com.example.data.MemoryEntryEntity
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.HudCard
import com.example.ui.components.HudSectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.JarvisVoid
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.OfflineEmerald
import com.example.ui.theme.TungstenAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MemoryScreen(
    memoryEntries: List<MemoryEntryEntity>,
    commandLogs: List<CommandLogEntity>,
    onAddMemory: (keyLabel: String, valueText: String, category: String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Smart Memory, 1 = Logs
    var logFilter by rememberSaveable { mutableStateOf("ALL") }
    var showAddDialog by rememberSaveable { mutableStateOf(false) }

    val filteredLogs = when (logFilter) {
        "OFFLINE" -> commandLogs.filter { it.executionSource == ExecutionSource.OFFLINE }
        "AI" -> commandLogs.filter { it.executionSource != ExecutionSource.OFFLINE }
        else -> commandLogs
    }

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
                title = "Memory & Logs",
                subtitle = "Contacts, preferences & local execution history",
                trailing = if (selectedTab == 1 && commandLogs.isNotEmpty()) {
                    {
                        TextButton(
                            onClick = onClearLogs,
                            modifier = Modifier.testTag("clear_logs_button")
                        ) {
                            Text("Clear", color = AlertCoral)
                        }
                    }
                } else null
            )

            Spacer(Modifier.height(14.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    modifier = Modifier.testTag("memory_tab_bank")
                ) {
                    Text("Memory (${memoryEntries.size})")
                }
                SegmentedButton(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    modifier = Modifier.testTag("memory_tab_logs")
                ) {
                    Text("Logs (${commandLogs.size})")
                }
            }

            Spacer(Modifier.height(12.dp))

            if (selectedTab == 0) {
                if (memoryEntries.isEmpty()) {
                    EmptyStatePanel(
                        icon = Icons.Rounded.Memory,
                        title = stringResource(R.string.empty_memory_title),
                        tip = stringResource(R.string.empty_memory_tip)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(memoryEntries, key = { it.id }) { entry ->
                            val badgeColor = when (entry.category) {
                                MemoryCategory.CONTACT -> OfflineEmerald
                                MemoryCategory.FAVORITE -> TungstenAmber
                                MemoryCategory.ROUTINE -> ArcCyan
                                else -> ArcCyan
                            }
                            HudCard(borderColor = badgeColor.copy(alpha = 0.35f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        StatusPill(label = entry.category.uppercase(Locale.ROOT), color = badgeColor)
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = entry.keyLabel,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        Text(
                                            text = entry.valueText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onDeleteMemory(entry.id) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = stringResource(R.string.cd_delete_item),
                                            tint = MutedSlate
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("ALL" to "All", "OFFLINE" to "Offline Only", "AI" to "Gemini AI").forEach { (key, label) ->
                        FilterChip(
                            selected = logFilter == key,
                            onClick = { logFilter = key },
                            label = { Text(label) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (filteredLogs.isEmpty()) {
                    EmptyStatePanel(
                        icon = Icons.Rounded.History,
                        title = stringResource(R.string.empty_logs_title),
                        tip = stringResource(R.string.empty_logs_tip)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredLogs, key = { it.id }) { log ->
                            val isOffline = log.executionSource == ExecutionSource.OFFLINE
                            val stamp = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
                                .format(Date(log.timestamp))
                            HudCard(borderColor = if (isOffline) OfflineEmerald.copy(alpha = 0.35f) else ArcCyan.copy(alpha = 0.35f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusPill(
                                        label = "${log.executionSource} • ${log.latencyMs}ms",
                                        color = if (isOffline) OfflineEmerald else ArcCyan
                                    )
                                    Text(
                                        text = stamp,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MutedSlate
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "\"${log.userUtterance}\"",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = log.assistantReply,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        if (selectedTab == 0) {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = OfflineEmerald,
                contentColor = JarvisVoid,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
                    .testTag("memory_add_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.cd_add_item))
            }
        }
    }

    if (showAddDialog) {
        AddMemoryDialog(
            onDismiss = { showAddDialog = false },
            onSave = { k, v, cat ->
                onAddMemory(k, v, cat)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun AddMemoryDialog(
    onDismiss: () -> Unit,
    onSave: (keyLabel: String, valueText: String, category: String) -> Unit,
) {
    var key by rememberSaveable { mutableStateOf("") }
    var value by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf(MemoryCategory.CONTACT) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to Smart Memory") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MemoryCategory.ALL.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = {
                        Text(if (category == MemoryCategory.CONTACT) "Name (e.g. Mom)" else "Title / Key")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = {
                        Text(if (category == MemoryCategory.CONTACT) "Phone Number (+91…)" else "Detail / Value")
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(key, value, category) },
                enabled = key.isNotBlank() && value.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = OfflineEmerald)
            ) {
                Text("Save", color = JarvisVoid)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
