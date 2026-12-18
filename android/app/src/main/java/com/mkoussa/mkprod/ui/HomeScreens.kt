package com.mkoussa.mkprod.ui

import androidx.compose.material3.ListItemDefaults
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.mkoussa.mkprod.crypto.E2E
import com.mkoussa.mkprod.data.Cloud
import com.mkoussa.mkprod.data.SyncStatus
import com.mkoussa.mkprod.data.Work
import com.mkoussa.mkprod.data.date
import com.mkoussa.mkprod.data.str
import java.text.DateFormat
import java.util.Date

@Composable
private fun Stat(label: String, value: String, color: Color, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, label = "stat")
    Column(
        modifier.fillMaxHeight().scale(scale).card(RoundedCornerShape(22.dp)).clickable(source, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
    }
}

@Composable
fun HomeScreen(nav: Nav, cloud: Cloud, work: Work) {
    @Suppress("UNUSED_VARIABLE") val rev = cloud.revision
    val due = work.dueTodayOrOverdue()
    val mine = work.tasks().count { work.isMine(it) && !work.isClosed(it) }
    val overdue = due.count { work.isOverdue(it) }
    val approvals = work.approvals()
    RefreshList(cloud) {
        item("hello") {
            val name = cloud.session?.name?.ifEmpty { null } ?: cloud.session?.email ?: ""
            Text("Hello, ${name.substringBefore(" ")}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }
        item("stats") {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("My tasks", "$mine", Brand, Icons.Default.Person, Modifier.weight(1f)) { nav.select(Tab.Tasks) }
                Stat("Overdue", "$overdue", Color(0xFFEF4444), Icons.Default.Warning, Modifier.weight(1f)) { nav.select(Tab.Tasks) }
                Stat("Approve", "${approvals.size}", Color(0xFFF59E0B), Icons.Default.Verified, Modifier.weight(1f)) { nav.select(Tab.Finance) }
                Stat("Unread", "${work.unreadCount()}", Color(0xFF3B82F6), Icons.Default.Inbox, Modifier.weight(1f)) { nav.select(Tab.Inbox) }
            }
        }
        header("Due today & overdue")
        if (due.isEmpty()) empty("All clear 🎉")
        due.forEach { t -> item(key = "due-" + t.str("id")) { TaskRow(t, work, showList = true) { nav.go(Tab.Tasks, Dest.Task(t.str("id"))) } } }
        if (approvals.isNotEmpty()) {
            header("Waiting for your approval")
            approvals.take(5).forEach { o -> item(key = "ap-" + o.str("id")) { OrderRow(o, work) { nav.go(Tab.Finance, Dest.Order(o.str("id"))) } } }
        }
    }
}

@Composable
fun InboxScreen(nav: Nav, cloud: Cloud, work: Work) {
    @Suppress("UNUSED_VARIABLE") val rev = cloud.revision
    val items = work.inbox()
    RefreshList(cloud) {
        if (items.any { !it.optBoolean("read") }) item("readall") {
            TextButton({ items.filter { !it.optBoolean("read") }.forEach { work.markRead(it) } }) { Icon(Icons.Default.DoneAll, null); Text(" Mark all read") }
        }
        if (items.isEmpty()) empty("Nothing new. Assignments, mentions and approvals show up here.")
        items.forEach { n ->
            item(key = n.str("id")) {
                val unread = !n.optBoolean("read")
                Card(
                    Modifier.fillMaxWidth().clickable {
                        work.markRead(n)
                        cloud.get("tasks", n.str("taskId"))?.let { nav.go(Tab.Tasks, Dest.Task(it.str("id"))) }
                    },
                    colors = if (unread) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer) else CardDefaults.cardColors(),
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text(n.str("text"), fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal) },
                        supportingContent = { n.date("date")?.let { Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(it)) } },
                        trailingContent = { IconButton({ work.clear(n) }) { Icon(Icons.Default.Close, "Clear") } },
                    )
                }
            }
        }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, title: String, subtitle: String? = null, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { Icon(icon, null, tint = Brand) },
            headlineContent = { Text(title) },
            supportingContent = subtitle?.let { { Text(it) } },
            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) },
        )
    }
}

@Composable
fun MoreScreen(nav: Nav, cloud: Cloud) {
    RefreshList(cloud) {
        item("docs") { MenuRow(Icons.Default.Description, "Docs") { nav.push(Dest.Docs) } }
        item("chat") { MenuRow(Icons.AutoMirrored.Filled.Chat, "Chat") { nav.push(Dest.Chat) } }
        item("settings") { MenuRow(Icons.Default.Settings, "Settings", cloud.session?.email) { nav.push(Dest.Settings) } }
    }
}

@Composable
fun SettingsScreen(cloud: Cloud) {
    var confirmOut by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val s = cloud.session
    RefreshList(cloud) {
        header("Account")
        item("acct") {
            Card(Modifier.fillMaxWidth()) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Avatar(s?.name?.ifEmpty { s.email } ?: "", cloud.team.firstOrNull { it.id == cloud.me }?.color, 40) },
                    headlineContent = { Text(s?.name?.ifEmpty { null } ?: "—", fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text(s?.email ?: "") },
                )
            }
        }
        item("fp") {
            Text("Key fingerprint: ${s?.publicKey?.let(E2E::fingerprint) ?: "—"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        header("Workspace")
        item("ws") {
            Card(Modifier.fillMaxWidth()) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(Icons.Default.Business, null, tint = Brand) },
                    headlineContent = { Text(cloud.workspaceName.ifEmpty { "Workspace" }) },
                    supportingContent = { Text("Your role: ${cloud.role} · ${cloud.team.size} members") },
                    trailingContent = { TextButton({ cloud.closeWorkspace() }) { Text("Switch") } },
                )
            }
        }
        item("sync") {
            val st = when (val x = cloud.status) {
                is SyncStatus.Synced -> "Synced " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(x.at))
                is SyncStatus.Error -> x.message
                SyncStatus.Syncing -> "Syncing…"
                SyncStatus.Off -> "Not syncing"
            }
            Text(st, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        header("Team")
        cloud.team.forEach { m ->
            item(key = "m-" + m.id) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Avatar(m.name, m.color) },
                    headlineContent = { Text(m.name) },
                    supportingContent = { Text("${m.email} · ${m.role}") },
                )
            }
        }
        item("out") {
            TextButton({ confirmOut = true }) { Icon(Icons.AutoMirrored.Filled.Logout, null, tint = MaterialTheme.colorScheme.error); Text(" Sign out", color = MaterialTheme.colorScheme.error) }
        }
        item("del") {
            TextButton({ deleting = true }) { Text("Delete my account…", color = MaterialTheme.colorScheme.error) }
        }
        item("ver") { Text("MK Prod for Android ${com.mkoussa.mkprod.BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    if (deleting) DeleteAccountDialog(cloud) { deleting = false }
    if (confirmOut) Confirm("Sign out?", "The offline copy of your workspaces is removed from this device.", "Sign out", { confirmOut = false }) { cloud.signOut() }
}

/** Account deletion, as on the website: a warning, then the password, then the server deletes the account. */
@Composable
private fun DeleteAccountDialog(cloud: Cloud, onDismiss: () -> Unit) {
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Delete your account?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Your profile, keys and sessions are removed permanently. Workspaces where you are the only member are deleted too. If you own a workspace with other members, transfer ownership or delete it first. This cannot be undone.")
                androidx.compose.material3.OutlinedTextField(
                    password, { password = it }, label = { Text("Password") }, singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            androidx.compose.material3.Button(
                {
                    busy = true; error = null
                    scope.launch {
                        try { cloud.deleteAccount(password); onDismiss() } catch (e: Exception) { error = e.message ?: "Could not delete the account." }
                        busy = false
                    }
                },
                enabled = password.isNotEmpty() && !busy,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            ) { Text("Delete account") }
        },
        dismissButton = { TextButton({ onDismiss() }, enabled = !busy) { Text("Cancel") } },
    )
}
