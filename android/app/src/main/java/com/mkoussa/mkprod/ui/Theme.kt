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

val Brand = Color(0xFF7B68EE)
val BrandPink = Color(0xFFD6409F)

private val Light = lightColorScheme(
    primary = Brand, onPrimary = Color.White, primaryContainer = Color(0xFFE6E1FF), onPrimaryContainer = Color(0xFF22175E),
    secondary = BrandPink, background = Color(0xFFF4F5FA), surface = Color(0xFFFFFFFF), surfaceVariant = Color(0xFFECEDF5),
    // Cards and filled fields are translucent "glass" over the aurora background.
    surfaceContainerHighest = Color.White.copy(alpha = 0.70f), surfaceContainerLow = Color.White.copy(alpha = 0.60f),
)
private val Dark = darkColorScheme(
    primary = Color(0xFFA99BFF), onPrimary = Color(0xFF22175E), primaryContainer = Color(0xFF3B2F8F), onPrimaryContainer = Color(0xFFE6E1FF),
    secondary = Color(0xFFFF8AC8), background = Color(0xFF14151B), surface = Color(0xFF1B1C24), surfaceVariant = Color(0xFF262833),
    surfaceContainerHighest = Color(0xFF262833).copy(alpha = 0.66f), surfaceContainerLow = Color(0xFF1E1F2A).copy(alpha = 0.60f),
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

