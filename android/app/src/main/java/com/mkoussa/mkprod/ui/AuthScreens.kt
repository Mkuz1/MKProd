package com.mkoussa.mkprod.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Business
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Verified
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.mkoussa.mkprod.data.Cloud
import com.mkoussa.mkprod.data.MfaRequired
import kotlinx.coroutines.launch

@Composable
fun Logo(size: Int = 56) {
    Box(
        Modifier.size(size.dp)
            .shadow((size / 4).dp, RoundedCornerShape((size * 0.27).dp), ambientColor = Brand, spotColor = Brand)
            .clip(RoundedCornerShape((size * 0.27).dp))
            .background(Brush.linearGradient(listOf(Brand, BrandPink))),
        contentAlignment = Alignment.Center,
    ) { Text("MK", color = Color.White, fontWeight = FontWeight.Black, fontSize = (size * 0.36).sp) }
}

/** Shared frame for the signed-out screens: aurora background, hero, one glass card. */
@Composable
private fun AuthFrame(subtitle: String, chips: Boolean = false, footer: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val logoScale by animateFloatAsState(if (appeared) 1f else 0.7f, spring(dampingRatio = 0.55f, stiffness = 200f), label = "logo")
    Box(Modifier.fillMaxSize()) {
        AuroraBackground()
        Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 460.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Box(Modifier.padding(top = 12.dp).scale(logoScale)) { Logo(76) }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("MK Prod", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                    Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
                }
                if (chips) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassChip("Tasks", Icons.Default.Checklist)
                    GlassChip("Approvals", Icons.Default.Verified)
                    GlassChip("Encrypted", Icons.Default.Lock)
                }
                GlassCard(Modifier.fillMaxWidth().animateContentSize(spring(dampingRatio = 0.85f, stiffness = 400f)), content = content)
                footer()
            }
        }
    }
}

@Composable
private fun ErrorNote(text: String?) {
    AnimatedVisibility(text != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.error.copy(alpha = 0.10f)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.ErrorOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
            Text("  " + (text ?: ""), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun StepHeader(icon: ImageVector, title: String, detail: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(Brush.linearGradient(listOf(Brand, BrandPink))), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White)
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private enum class Mode { SignIn, SignUp, Recover, Mfa }

@Composable
fun SignInScreen(cloud: Cloud) {
    var mode by remember { mutableStateOf(Mode.SignIn) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    fun run(block: suspend () -> Unit) {
        busy = true; error = null
        scope.launch {
            try { block() } catch (e: MfaRequired) { mode = Mode.Mfa; code = "" } catch (e: Exception) {
                error = e.message ?: "Something went wrong"; haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
            busy = false
        }
    }
    val canSubmit = !busy && (if (mode == Mode.Mfa) code.isNotBlank() else email.contains("@") && password.length >= (if (mode == Mode.SignIn) 1 else 10) && (mode != Mode.Recover || code.length >= 20))
    fun submit() {
        if (!canSubmit) return
        when (mode) {
            Mode.SignIn -> run { cloud.signIn(email.trim(), password) }
            Mode.SignUp -> run { cloud.signUp(email.trim(), password, name.ifBlank { email.substringBefore("@") }) }
            Mode.Recover -> run { cloud.recover(email.trim(), code.trim(), password) }
            Mode.Mfa -> run { cloud.completeMfa(code.trim()) }
        }
    }

    AuthFrame(
        when (mode) {
            Mode.SignIn, Mode.SignUp -> "Projects, purchasing and budgets for your team, end-to-end encrypted."
            Mode.Recover -> "Reset your password with your recovery code."
            Mode.Mfa -> "One more step to keep your account safe."
        },
        chips = mode == Mode.SignIn || mode == Mode.SignUp,
        footer = {
            Text("No ads. No tracking. Your data is encrypted before it leaves this phone.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        },
    ) {
        AnimatedContent(
            mode,
            transitionSpec = {
                val forward = targetState.ordinal > initialState.ordinal
                (slideInHorizontally { if (forward) it / 3 else -it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { if (forward) -it / 3 else it / 3 } + fadeOut()) using SizeTransform(clip = false)
            },
            label = "mode",
        ) { m ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (m) {
                    Mode.SignIn, Mode.SignUp -> {
                        PillToggle(listOf("Sign in", "Create account"), if (m == Mode.SignIn) 0 else 1, { mode = if (it == 0) Mode.SignIn else Mode.SignUp; error = null })
                        AnimatedVisibility(m == Mode.SignUp) { GlassField(name, { name = it }, "Your name", Icons.Default.Person) }
                        GlassField(email, { email = it }, "Email", Icons.Default.Email, keyboardType = KeyboardType.Email)
                        GlassField(password, { password = it }, if (m == Mode.SignUp) "Password (10+ characters)" else "Password", Icons.Default.Lock, password = true, onDone = ::submit)
                    }
                    Mode.Recover -> {
                        StepHeader(Icons.Default.Key, "Reset your password", "Use the recovery code you saved when you created your account.")
                        GlassField(email, { email = it }, "Email", Icons.Default.Email, keyboardType = KeyboardType.Email)
                        GlassField(code, { code = it }, "Recovery code", Icons.Default.Key)
                        GlassField(password, { password = it }, "New password (10+ characters)", Icons.Default.Lock, password = true, onDone = ::submit)
                    }
                    Mode.Mfa -> {
                        StepHeader(Icons.Default.Security, "Two-step verification", "Enter the 6-digit code from your authenticator app, or a backup code.")
                        GlassField(code, { code = it }, "Code", Icons.Default.Pin, keyboardType = KeyboardType.Number, onDone = ::submit)
                    }
                }
            }
        }
        ErrorNote(error)
        PillButton(
            when (mode) { Mode.SignIn -> "Sign in"; Mode.SignUp -> "Create account"; Mode.Recover -> "Reset password"; Mode.Mfa -> "Verify" },
            ::submit, enabled = canSubmit, busy = busy,
        )
        AnimatedVisibility(busy && mode != Mode.Mfa) {
            Text("Securing your keys… this takes a few seconds.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            when (mode) {
                Mode.SignIn -> {
                    TextButton({ mode = Mode.Recover; error = null }) { Text("Forgot password?", fontWeight = FontWeight.SemiBold) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Shield, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(" Stays on this phone", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Mode.SignUp -> {}
                else -> TextButton({ mode = Mode.SignIn; error = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null, Modifier.size(16.dp)); Text(" Back to sign in", fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
fun VerifyEmailScreen(cloud: Cloud) {
    var code by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AuthFrame("Confirm your email to start working with your team.") {
        StepHeader(Icons.Default.MarkEmailUnread, "Check your inbox", "We sent a 6-digit code to ${cloud.session?.email}.")
        GlassField(code, { code = it }, "6-digit code", Icons.Default.Pin, keyboardType = KeyboardType.Number)
        ErrorNote(msg)
        PillButton("Confirm email", { busy = true; scope.launch { try { cloud.verifyEmail(code.trim()) } catch (e: Exception) { msg = e.message }; busy = false } },
            enabled = code.trim().length >= 6, busy = busy)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ scope.launch { msg = try { cloud.resendVerification(); "A new code is on its way." } catch (e: Exception) { e.message } } }) { Text("Send a new code", fontWeight = FontWeight.SemiBold) }
            TextButton({ cloud.signOut() }) { Text("Sign out", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
fun WorkspacePicker(cloud: Cloud) {
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var invite by remember { mutableStateOf("") }
    var newName by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { try { cloud.refreshWorkspaces() } catch (e: Exception) { error = e.message } }

    AuthFrame(if (cloud.workspaces.isEmpty()) "You're in. Create your first workspace or join your team." else "Welcome back. Choose a workspace to open.") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(cloud.session?.name?.ifBlank { null } ?: cloud.session?.email ?: "?", null, 36)
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text("Signed in", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(cloud.session?.email ?: "", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton({ cloud.signOut() }) { Text("Sign out", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold) }
        }
        if (cloud.workspaces.isNotEmpty()) {
            SectionLabel("Your workspaces")
            cloud.workspaces.forEach { ws ->
                val source = remember { MutableInteractionSource() }
                val pressed by source.collectIsPressedAsState()
                val scale by animateFloatAsState(if (pressed) 0.97f else 1f, label = "row")
                Row(
                    Modifier.fillMaxWidth().scale(scale).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
                        .clickable(source, indication = null) { cloud.open(ws) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(Brush.linearGradient(listOf(Brand, BrandPink))), contentAlignment = Alignment.Center) {
                        Text(ws.name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(ws.name, fontWeight = FontWeight.SemiBold)
                        Text(ws.role.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        SectionLabel(if (cloud.workspaces.isEmpty()) "Start a workspace" else "Or start a new one")
        GlassField(newName, { newName = it }, "Workspace name", Icons.Default.Business)
        PillButton("Create workspace", { busy = true; scope.launch { try { cloud.createWorkspace(newName.trim().ifEmpty { "My workspace" }) } catch (e: Exception) { error = e.message }; busy = false } },
            enabled = !busy, busy = busy, prominent = cloud.workspaces.isEmpty())
        SectionLabel("Have an invite code?")
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassField(invite, { invite = it }, "XXXX-XXXX-XXXX", Icons.Default.ConfirmationNumber, Modifier.weight(1f))
            Spacer(Modifier.width(10.dp))
            PillButton("Join", { busy = true; scope.launch { try { cloud.acceptInvite(invite); invite = "" } catch (e: Exception) { error = e.message }; busy = false } },
                Modifier.width(96.dp), enabled = invite.isNotBlank() && !busy, prominent = false)
        }
        ErrorNote(error)
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun RecoveryCodeDialog(cloud: Cloud) {
    val code = cloud.newRecoveryCode ?: return
    val clipboard = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Save your recovery code") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("If you forget your password, this code is the only way to reset it without losing your encrypted data. It is shown once.")
                Text(code, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            }
        },
        confirmButton = { Button({ cloud.newRecoveryCode = null }) { Text("I saved it") } },
        dismissButton = { TextButton({ clipboard.setText(AnnotatedString(code)) }) { Text("Copy") } },
    )
}
