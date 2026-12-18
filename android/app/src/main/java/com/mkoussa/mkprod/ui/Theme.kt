package com.mkoussa.mkprod.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The one accent colour (formal blue), shared with the iPhone/Mac apps. */
val Brand = Color(0xFF0A64D8)
/** App mark navy. */
val BrandNavy = Color(0xFF1A2438)
val NavyGradient = listOf(Color(0xFF25324F), Color(0xFF101827))

private val Light = lightColorScheme(
    primary = Brand, onPrimary = Color.White, primaryContainer = Color(0xFFDCE8FB), onPrimaryContainer = Color(0xFF062A5C),
    secondary = Color(0xFF5B6475), background = Color(0xFFF2F2F7), surface = Color(0xFFFFFFFF), surfaceVariant = Color(0xFFE9E9EF),
    // Grouped style: grey page, solid white cards and rows.
    surfaceContainerHighest = Color.White, surfaceContainerHigh = Color.White, surfaceContainer = Color.White, surfaceContainerLow = Color.White,
    error = Color(0xFFD70015),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF3B8BF5), onPrimary = Color.White, primaryContainer = Color(0xFF0B3A78), onPrimaryContainer = Color(0xFFDCE8FB),
    secondary = Color(0xFF9AA3B5), background = Color(0xFF000000), surface = Color(0xFF1C1C1E), surfaceVariant = Color(0xFF2C2C2E),
    surfaceContainerHighest = Color(0xFF1C1C1E), surfaceContainerHigh = Color(0xFF1C1C1E), surfaceContainer = Color(0xFF1C1C1E), surfaceContainerLow = Color(0xFF1C1C1E),
    error = Color(0xFFFF453A),
)

@Composable
fun MKTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}

fun parseColor(hex: String?, fallback: Color = Brand): Color = try {
    val h = (hex ?: "").trim().removePrefix("#")
    if (h.length == 6) Color(0xFF000000 or h.toLong(16)) else fallback
} catch (_: Exception) { fallback }

@Composable
fun Avatar(name: String, color: String?, size: Int = 28) {
    val initials = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
    Box(Modifier.size(size.dp).clip(CircleShape).background(parseColor(color)), contentAlignment = Alignment.Center) {
        Text(initials, color = Color.White, fontSize = (size * 0.4).sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Pill(text: String, color: Color) {
    Box(Modifier.clip(CircleShape).background(color.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 2.dp)) {
        Text(text, color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
    }
}

