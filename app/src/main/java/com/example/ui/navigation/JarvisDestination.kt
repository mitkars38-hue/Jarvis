package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.graphics.vector.ImageVector

enum class JarvisDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    COMMAND("command", "Command", Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq),
    PLANNER("planner", "Planner", Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth),
    MEMORY("memory", "Memory", Icons.Rounded.Memory, Icons.Outlined.Memory),
    SETUP("setup", "Setup", Icons.Rounded.Tune, Icons.Outlined.Tune),
}
