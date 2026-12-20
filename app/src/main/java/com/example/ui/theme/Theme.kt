package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val JarvisColorScheme = darkColorScheme(
    primary = ArcCyan,
    onPrimary = JarvisVoid,
    primaryContainer = ArcCyanContainer,
    onPrimaryContainer = ArcCyanSoft,
    secondary = TungstenAmber,
    onSecondary = JarvisVoid,
    secondaryContainer = TungstenAmberContainer,
    onSecondaryContainer = TungstenAmberSoft,
    tertiary = OfflineEmerald,
    onTertiary = JarvisVoid,
    tertiaryContainer = OfflineEmeraldContainer,
    onTertiaryContainer = OfflineEmerald,
    background = JarvisVoid,
    onBackground = IceWhite,
    surface = JarvisSurface,
    onSurface = IceWhite,
    surfaceVariant = JarvisSurfaceElevated,
    onSurfaceVariant = CoolSlate,
    surfaceContainerLowest = JarvisVoid,
    surfaceContainerLow = JarvisSurface,
    surfaceContainer = JarvisSurfaceElevated,
    surfaceContainerHigh = JarvisSurfaceHighest,
    surfaceContainerHighest = JarvisSurfaceHighest,
    outline = JarvisOutline,
    outlineVariant = JarvisOutlineSubtle,
    error = AlertCoral,
    onError = JarvisVoid,
    errorContainer = AlertCoralContainer,
    onErrorContainer = AlertCoral,
)

val JarvisShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun JarvisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JarvisColorScheme,
        typography = JarvisTypography,
        shapes = JarvisShapes,
        content = content
    )
}
