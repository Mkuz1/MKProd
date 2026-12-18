package com.mkoussa.mkprod.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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

/*
 * Formal Liquid Glass for Android, matching the iPhone app: a plain grouped background (light
 * grey / black), solid white cards and rows for content, and translucent glass only on floating
 * chrome (bottom bar, navigation rail, toolbar). One accent colour: blue.
 */

object GlassTokens {
    val CardRadius = 24.dp
    val FieldRadius = 22.dp
}

/** Page background colour (iOS system grouped background). */
@Composable
fun groupedBackground(): Color = if (isSystemInDarkTheme()) Color(0xFF000000) else Color(0xFFF2F2F7)

/** Solid card colour on the grouped background. */
@Composable
fun cardColor(): Color = if (isSystemInDarkTheme()) Color(0xFF1C1C1E) else Color.White

@Composable
fun glassFill(): Color = if (isSystemInDarkTheme()) Color(0xFF1C1C1E).copy(alpha = 0.78f) else Color.White.copy(alpha = 0.78f)

@Composable
private fun glassRim(): Brush = if (isSystemInDarkTheme())
    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.04f)))
else Brush.verticalGradient(listOf(Color.White, Color.Black.copy(alpha = 0.06f)))

/** Translucent glass surface for floating chrome: light rim, neutral soft shadow. */
@Composable
fun Modifier.glass(shape: Shape = RoundedCornerShape(GlassTokens.CardRadius), elevation: Dp = 10.dp, tint: Color? = null): Modifier =
    this
        .shadow(elevation, shape, ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = 0.14f))
        .clip(shape)
        .background(glassFill())
        .then(if (tint != null) Modifier.background(tint) else Modifier)
        .border(0.5.dp, glassRim(), shape)

/** Solid white content card (grouped style). */
@Composable
fun Modifier.card(shape: Shape = RoundedCornerShape(GlassTokens.CardRadius)): Modifier =
    this.clip(shape).background(cardColor())

@Composable
fun GlassCard(modifier: Modifier = Modifier, padding: Dp = 20.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.card().padding(padding), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
}

/** Plain grouped page background. */
@Composable
fun AppBackground(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(groupedBackground()))
}

/** White grouped card holding rows, with inset hairlines between them. */
@Composable
fun FieldGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().card(RoundedCornerShape(GlassTokens.FieldRadius)), content = content)
}

@Composable
fun RowDivider(inset: Dp = 52.dp) {
    Box(Modifier.padding(start = inset).fillMaxWidth().height(0.5.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)))
}

/** Primary action: full-width accent capsule with a glass sheen, scales down a touch while pressed. */
@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, busy: Boolean = false, prominent: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(dampingRatio = 0.6f, stiffness = 600f), label = "press")
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(50)
    val alpha by animateFloatAsState(if (enabled) 1f else 0.45f, label = "enabled")
    val accent = MaterialTheme.colorScheme.primary
    val bg = if (prominent) Modifier.background(accent, shape).background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.18f), Color.Transparent)), shape)
        .border(0.5.dp, Color.White.copy(alpha = 0.35f), shape) else Modifier.glass(shape, elevation = 4.dp)
    Box(
        modifier.fillMaxWidth().heightIn(min = 54.dp).scale(scale)
            .then(if (prominent && enabled) Modifier.shadow(8.dp, shape, ambientColor = accent.copy(alpha = 0.4f), spotColor = accent.copy(alpha = 0.4f)) else Modifier)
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

/** Segmented control with a sliding white thumb (Sign in / Create account). */
@Composable
fun PillToggle(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    BoxWithConstraints(modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(50)).background(Color(0x1F767680)).padding(3.dp)) {
        val segment = maxWidth / options.size
        val x by animateDpAsState(segment * selected, spring(dampingRatio = 0.75f, stiffness = 500f), label = "thumb")
        Box(Modifier.offset(x = x).width(segment).fillMaxHeight().shadow(2.dp, RoundedCornerShape(50)).clip(RoundedCornerShape(50)).background(if (isSystemInDarkTheme()) Color(0xFF636366) else Color.White))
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

/** Field row with a leading icon, for use inside a `FieldGroup`; `password` adds a show/hide eye. */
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
        shape = RoundedCornerShape(0.dp),
        visualTransformation = if (password && !visible) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboardType),
        keyboardActions = KeyboardActions(onDone = onDone?.let { { it() } }, onGo = onDone?.let { { it() } }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, disabledContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
        ),
    )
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
        Box(Modifier.offset(x = x).width(segment).fillMaxHeight().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)))
        Row(Modifier.fillMaxSize()) { repeat(count) { i -> item(i, i == selected) } }
    }
}
