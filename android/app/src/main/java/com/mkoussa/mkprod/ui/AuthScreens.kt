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
import com.mkoussa.mkprod.data.Cloud
import com.mkoussa.mkprod.data.MfaRequired
import kotlinx.coroutines.launch

@Composable
fun Logo(size: Int = 56) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape((size / 4).dp)).background(Brush.linearGradient(listOf(Brand, BrandPink))),
        contentAlignment = Alignment.Center,
    ) { Text("MK", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge) }
}

@Composable
private fun AuthFrame(subtitle: String, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().imePadding(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 460.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Logo()
                Spacer(Modifier.size(14.dp))
                Column {
                    Text("MK Prod", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() } }
            Text(
                "End-to-end encrypted: your password and workspace content never reach the server in readable form.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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

    fun run(block: suspend () -> Unit) {
        busy = true; error = null
        scope.launch {
            try { block() } catch (e: MfaRequired) { mode = Mode.Mfa; code = "" } catch (e: Exception) { error = e.message ?: "Something went wrong" }
            busy = false
        }
    }

    AuthFrame(when (mode) { Mode.SignIn -> "Sign in to your team workspace."; Mode.SignUp -> "Create your account."; Mode.Recover -> "Reset your password with your recovery code."; Mode.Mfa -> "Two-step verification" }) {
        if (mode != Mode.Mfa) {
            if (mode == Mode.SignUp) OutlinedTextField(name, { name = it }, label = { Text("Your name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(email, { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
            if (mode == Mode.Recover) OutlinedTextField(code, { code = it }, label = { Text("Recovery code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(password, { password = it }, label = { Text(if (mode == Mode.Recover) "New password" else "Password") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
        } else {
            Text("Enter the 6-digit code from your authenticator app, or a backup code.")
            OutlinedTextField(code, { code = it }, label = { Text("Code") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = {
                when (mode) {
                    Mode.SignIn -> run { cloud.signIn(email, password) }
                    Mode.SignUp -> run { cloud.signUp(email, password, name.ifBlank { email.substringBefore("@") }) }
                    Mode.Recover -> run { cloud.recover(email, code, password) }
                    Mode.Mfa -> run { cloud.completeMfa(code) }
                }
            },
            enabled = !busy && (if (mode == Mode.Mfa) code.isNotBlank() else email.contains("@") && password.length >= (if (mode == Mode.SignIn) 1 else 8)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            else Text(when (mode) { Mode.SignIn -> "Sign in"; Mode.SignUp -> "Create account"; Mode.Recover -> "Reset password"; Mode.Mfa -> "Verify" })
        }
        if (busy && mode != Mode.Mfa) Text("Securing your keys… this takes a few seconds.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (mode == Mode.SignUp && password.isNotEmpty() && password.length < 8) Text("Use at least 8 characters.", style = MaterialTheme.typography.bodySmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            when (mode) {
                Mode.SignIn -> { TextButton({ mode = Mode.SignUp; error = null }) { Text("Create account") }; TextButton({ mode = Mode.Recover; error = null }) { Text("Forgot password?") } }
                else -> TextButton({ mode = Mode.SignIn; error = null }) { Text("Back to sign in") }
            }
        }
    }
}

@Composable
fun VerifyEmailScreen(cloud: Cloud) {
    var code by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AuthFrame("Confirm your email") {
        Text("We sent a 6-digit code to ${cloud.session?.email}. Enter it to finish setting up your account.")
        OutlinedTextField(code, { code = it }, label = { Text("Code") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        msg?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button({ scope.launch { try { cloud.verifyEmail(code) } catch (e: Exception) { msg = e.message } } }, Modifier.fillMaxWidth(), enabled = code.length >= 6) { Text("Confirm") }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ scope.launch { msg = try { cloud.resendVerification(); "A new code is on its way." } catch (e: Exception) { e.message } } }) { Text("Send a new code") }
            TextButton({ cloud.signOut() }) { Text("Sign out") }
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

    AuthFrame("Choose the workspace to open.") {
        if (cloud.workspaces.isEmpty()) Text("You're not in a workspace yet. Ask a teammate for an invite code, or create one.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        cloud.workspaces.forEach { ws ->
            ListItem(
                headlineContent = { Text(ws.name, fontWeight = FontWeight.SemiBold) },
                supportingContent = { Text(ws.role.replaceFirstChar { it.uppercase() }) },
                leadingContent = { Icon(Icons.Default.Business, null, tint = Brand) },
                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { cloud.open(ws) },
            )
        }
        HorizontalDivider()
        Text("Join a team", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(invite, { invite = it }, label = { Text("Invite code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button({ busy = true; scope.launch { try { cloud.acceptInvite(invite); invite = "" } catch (e: Exception) { error = e.message }; busy = false } },
            Modifier.fillMaxWidth(), enabled = invite.isNotBlank() && !busy) { Text("Join with invite code") }
        Text("Or start a new workspace", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
        OutlinedTextField(newName, { newName = it }, label = { Text("New workspace name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedButton({ busy = true; scope.launch { try { cloud.createWorkspace(newName.trim()) } catch (e: Exception) { error = e.message }; busy = false } },
            Modifier.fillMaxWidth(), enabled = newName.isNotBlank() && !busy) { Text("Create workspace") }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.height(4.dp))
        TextButton({ cloud.signOut() }) { Text("Sign out (${cloud.session?.email})") }
    }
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
