package com.mkoussa.mkprod.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/*
 * MK Glass for Android: the same look as the iPhone app's Liquid Glass. A slowly drifting colour
 * field sits behind every screen; content floats on translucent "glass" surfaces with a light
 * rim, large radii and soft shadows; primary actions are gradient pills that squish when pressed.
 */

object GlassTokens {
    val CardRadius = 26.dp
    val FieldRadius = 16.dp
}

@Composable
fun glassFill(): Color = if (isSystemInDarkTheme()) Color(0xFF1E1F2A).copy(alpha = 0.62f) else Color.White.copy(alpha = 0.68f)

@Composable
private fun glassRim(): Brush = if (isSystemInDarkTheme())
    Brush.linearGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.04f)))
else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.35f)))

/** Translucent glass surface with a light rim and a soft shadow. */
@Composable
fun Modifier.glass(shape: Shape = RoundedCornerShape(GlassTokens.CardRadius), elevation: Dp = 10.dp, tint: Color? = null): Modifier =
    this
        .shadow(elevation, shape, ambientColor = Brand.copy(alpha = 0.18f), spotColor = Brand.copy(alpha = 0.18f))
        .clip(shape)
        .background(glassFill())
        .then(if (tint != null) Modifier.background(tint) else Modifier)
        .border(1.dp, glassRim(), shape)

@Composable
fun GlassCard(modifier: Modifier = Modifier, padding: Dp = 20.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.glass().padding(padding), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
}

/** Drifting colour blobs behind the app (stand-in for what glass refracts). */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier) {
    val dark = isSystemInDarkTheme()
    val base = if (dark) Color(0xFF0E0B1F) else Color(0xFFF5F3FF)
    val blobs = if (dark) listOf(Color(0xFF4A35B8), Color(0xFF8A2771), Color(0xFF0F5E70), Color(0xFF2B3FA0))
    else listOf(Color(0xFFC9C0FF), Color(0xFFFFC6E6), Color(0xFFB8EEF5), Color(0xFFD6E2FF))
    val t by rememberInfiniteTransition(label = "aurora").animateFloat(
        0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Restart), label = "t",
    )
    Canvas(modifier.fillMaxSize().background(base)) {
        val w = size.width; val h = size.height; val r = maxOf(w, h) * 0.55f
        val centers = listOf(
            Offset(w * (0.15f + 0.08f * sin(t)), h * (0.12f + 0.05f * cos(t))),
            Offset(w * (0.95f - 0.06f * cos(t)), h * (0.25f + 0.06f * sin(t))),
            Offset(w * (0.85f + 0.05f * sin(t)), h * (0.85f - 0.05f * cos(t))),
            Offset(w * (0.10f - 0.05f * cos(t)), h * (0.80f + 0.06f * sin(t))),
        )
        centers.forEachIndexed { i, c ->
            drawCircle(Brush.radialGradient(listOf(blobs[i].copy(alpha = if (dark) 0.55f else 0.85f), Color.Transparent), c, r), r, c)
        }
    }
}

/** Primary action: full-width gradient pill, scales down a touch while pressed. */
@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, busy: Boolean = false, prominent: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(dampingRatio = 0.6f, stiffness = 600f), label = "press")
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(50)
    val alpha by animateFloatAsState(if (enabled) 1f else 0.45f, label = "enabled")
    val bg = if (prominent) Modifier.background(Brush.horizontalGradient(listOf(Brand, BrandPink)), shape) else Modifier.glass(shape, elevation = 4.dp)
    Box(
        modifier.fillMaxWidth().heightIn(min = 54.dp).scale(scale)
            .then(if (prominent && enabled) Modifier.shadow(12.dp, shape, ambientColor = Brand, spotColor = Brand) else Modifier)
            .clip(shape).then(bg)
            .clickable(source, indication = null, enabled = enabled && !busy, role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick()
            }
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        val fg = if (prominent) Color.White else MaterialTheme.colorScheme.primary
        if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = fg)
        else Text(text, color = fg.copy(alpha = alpha), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
    }
}

/** Two-option glass toggle with a sliding thumb (Sign in / Create account). */
@Composable
fun PillToggle(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    BoxWithConstraints(modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)).padding(4.dp)) {
        val segment = maxWidth / options.size
        val x by animateDpAsState(segment * selected, spring(dampingRatio = 0.75f, stiffness = 500f), label = "thumb")
        Box(Modifier.offset(x = x).width(segment).fillMaxHeight().glass(RoundedCornerShape(50), elevation = 3.dp))
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { i, label ->
                val color by animateColorAsState(if (i == selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, label = "c")
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(50))
                        .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Tab) {
                            if (i != selected) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onSelect(i) }
                        },
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = color, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

/** Text field in a soft rounded well with a leading icon; `password` adds a show/hide eye. */
@Composable
fun GlassField(
    value: String, onValueChange: (String) -> Unit, placeholder: String, icon: ImageVector, modifier: Modifier = Modifier,
    password: Boolean = false, keyboardType: KeyboardType = KeyboardType.Text, onDone: (() -> Unit)? = null,
) {
    var visible by remember { mutableStateOf(false) }
    TextField(
        value, onValueChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        trailingIcon = if (password) { { IconButton({ visible = !visible }) { Icon(if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility, if (visible) "Hide password" else "Show password") } } } else null,
        singleLine = true,
        shape = RoundedCornerShape(GlassTokens.FieldRadius),
        visualTransformation = if (password && !visible) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboardType),
        keyboardActions = KeyboardActions(onDone = onDone?.let { { it() } }, onGo = onDone?.let { { it() } }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f),
            unfocusedContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
            disabledContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f),
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
        ),
    )
}

/** Small glass chip (icon + text). */
@Composable
fun GlassChip(text: String, icon: ImageVector) {
    Row(Modifier.glass(RoundedCornerShape(50), elevation = 2.dp).padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        Text(" $text", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

/** Icon in a tinted circle, for rows and tiles. */
@Composable
fun IconBubble(icon: ImageVector, color: Color, size: Dp = 36.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = color, modifier = Modifier.size(size * 0.55f))
    }
}

/** Floating glass bottom bar with a sliding highlight under the selected item. */
@Composable
fun GlassTabBar(count: Int, selected: Int, modifier: Modifier = Modifier, item: @Composable RowScope.(Int, Boolean) -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth().height(66.dp).glass(RoundedCornerShape(33.dp), elevation = 16.dp).padding(6.dp)) {
        val segment = maxWidth / count
        val x by animateDpAsState(segment * selected, spring(dampingRatio = 0.72f, stiffness = 450f), label = "tab")
        Box(Modifier.offset(x = x).width(segment).fillMaxHeight().clip(RoundedCornerShape(28.dp)).background(Brand.copy(alpha = 0.14f)))
        Row(Modifier.fillMaxSize()) { repeat(count) { i -> item(i, i == selected) } }
    }
}
