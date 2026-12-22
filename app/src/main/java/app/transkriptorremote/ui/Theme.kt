package app.transkriptorremote.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Blau und Violett des App-Symbols von Transkriptor
private val Light = lightColorScheme(
    primary = Color(0xFF4256DB), onPrimary = Color.White, primaryContainer = Color(0xFFE0E2FF), onPrimaryContainer = Color(0xFF101A6E),
    secondary = Color(0xFF6A46D8), onSecondary = Color.White, secondaryContainer = Color(0xFFE9DFFF), onSecondaryContainer = Color(0xFF25105F),
    tertiary = Color(0xFF6A46D8), background = Color(0xFFF7F8FC), surface = Color(0xFFF7F8FC), onSurface = Color(0xFF1A1C22),
    onSurfaceVariant = Color(0xFF50556A), surfaceVariant = Color(0xFFE3E6F1), outline = Color(0xFF7A8096), outlineVariant = Color(0xFFD0D4E3),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color(0xFFEFF1F8),
    surfaceContainerHigh = Color(0xFFE9ECF5), surfaceContainerHighest = Color(0xFFE2E6F1),
)
private val Dark = darkColorScheme(
    primary = Color(0xFFBAC3FF), onPrimary = Color(0xFF101A6E), primaryContainer = Color(0xFF313FA6), onPrimaryContainer = Color(0xFFE0E2FF),
    secondary = Color(0xFFCDBDFF), onSecondary = Color(0xFF36187F), secondaryContainer = Color(0xFF4A3199), onSecondaryContainer = Color(0xFFE9DFFF),
    tertiary = Color(0xFFCDBDFF), background = Color(0xFF111318), surface = Color(0xFF111318), onSurface = Color(0xFFE4E6EE),
    onSurfaceVariant = Color(0xFFB9BFD1), surfaceVariant = Color(0xFF343947), outline = Color(0xFF8B91A5), outlineVariant = Color(0xFF3B4050),
    surfaceContainerLowest = Color(0xFF0C0E12), surfaceContainerLow = Color(0xFF1B1E25), surfaceContainer = Color(0xFF1F222A),
    surfaceContainerHigh = Color(0xFF292D37), surfaceContainerHighest = Color(0xFF343843),
)

@Composable
fun RemoteTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
