package com.mkoussa.mkprod.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mkoussa.mkprod.data.Cloud
import com.mkoussa.mkprod.data.SyncStatus
import com.mkoussa.mkprod.data.Work

/** Where the person is inside a tab. */
sealed class Dest {
    data object Home : Dest()
    data object Spaces : Dest()
    data class Space(val id: String) : Dest()
    data class TaskList(val id: String) : Dest()
    data class Task(val id: String) : Dest()
    data object Inbox : Dest()
    data object Finance : Dest()
    data class Order(val id: String) : Dest()
    data class Budget(val id: String) : Dest()
    data class Contract(val id: String) : Dest()
    data object More : Dest()
    data object Docs : Dest()
    data class Doc(val id: String) : Dest()
    data object Chat : Dest()
    data class Channel(val id: String) : Dest()
    data object Settings : Dest()
}

enum class Tab(val label: String, val icon: ImageVector, val root: Dest) {
    Home("Home", Icons.Default.Home, Dest.Home),
    Tasks("Tasks", Icons.Default.CheckCircle, Dest.Spaces),
    Inbox("Inbox", Icons.Default.Inbox, Dest.Inbox),
    Finance("Finance", Icons.Default.AccountBalanceWallet, Dest.Finance),
    More("More", Icons.Default.MoreHoriz, Dest.More),
}

class Nav(private val stacks: Map<Tab, SnapshotStateList<Dest>>, tab: Tab) {
    var tab by mutableStateOf(tab)
    val stack get() = stacks.getValue(tab)
    val current get() = stack.last()
    fun push(d: Dest) { stack.add(d) }
    fun pop(): Boolean = if (stack.size > 1) { stack.removeAt(stack.lastIndex); true } else false
    fun select(t: Tab) { if (t == tab) { while (stack.size > 1) stack.removeAt(stack.lastIndex) } else tab = t }
    /** Opens a destination in the tab it belongs to (used from Home and Inbox). */
    fun go(t: Tab, d: Dest) { tab = t; stack.add(d) }
}

@Composable
fun MKProdApp(cloud: Cloud, work: Work, startTab: Tab = Tab.Home, startStack: List<Dest> = emptyList()) {
    when {
        !cloud.isSignedIn -> SignInScreen(cloud)
        cloud.needsEmailVerification -> VerifyEmailScreen(cloud)
        cloud.workspaceId == null -> WorkspacePicker(cloud)
        else -> Workspace(cloud, work, startTab, startStack)
    }
    RecoveryCodeDialog(cloud)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Workspace(cloud: Cloud, work: Work, startTab: Tab, startStack: List<Dest>) {
    var savedTab by rememberSaveable { mutableStateOf(startTab.name) }
    val nav = remember {
        Nav(Tab.entries.associateWith { t -> mutableStateListOf(t.root).also { if (t == startTab) it.addAll(startStack) } }, Tab.valueOf(savedTab))
    }
    savedTab = nav.tab.name
    BackHandler(enabled = nav.stack.size > 1 || nav.tab != Tab.Home) { if (!nav.pop()) nav.tab = Tab.Home }
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    @Suppress("UNUSED_VARIABLE") val rev = cloud.revision
    val unread = work.unreadCount()
    val approvals = work.approvals().size

    @Composable
    fun badge(t: Tab) {
        val n = when (t) { Tab.Inbox -> unread; Tab.Finance -> approvals; else -> 0 }
        BadgedBox(badge = { if (n > 0) Badge(containerColor = Color(0xFFFF3B30), contentColor = Color.White) { Text("$n") } }) { Icon(t.icon, t.label) }
    }

    val haptic = LocalHapticFeedback.current
    Box(Modifier.fillMaxSize()) {
        AppBackground()
        Row(Modifier.fillMaxSize()) {
            if (wide) {
                NavigationRail(header = { Logo(40) }, containerColor = Color.Transparent, modifier = Modifier.padding(8.dp).glass(RoundedCornerShape(28.dp))) {
                    Tab.entries.forEach { t -> NavigationRailItem(selected = nav.tab == t, onClick = { nav.select(t) }, icon = { badge(t) }, label = { Text(t.label) }) }
                }
            }
            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = Color.Transparent,
                topBar = {
                    TopAppBar(
                        title = { Text(title(nav.current, work, cloud), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold) },
                        navigationIcon = { if (nav.stack.size > 1) IconButton({ nav.pop() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                        actions = { SyncIndicator(cloud) },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = glassFill()),
                    )
                },
                bottomBar = {
                    if (!wide) GlassTabBar(Tab.entries.size, Tab.entries.indexOf(nav.tab), Modifier.navigationBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)) { i, selected ->
                        val t = Tab.entries[i]
                        val tint by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, label = "tab")
                        Column(
                            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(28.dp))
                                .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Tab) {
                                    if (nav.tab != t) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); nav.select(t)
                                }
                                .semantics { this.selected = selected },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            CompositionLocalProvider(LocalContentColor provides tint) { badge(t) }
                            Text(t.label, style = MaterialTheme.typography.labelSmall, color = tint, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                        }
                    }
                },
            ) { pad ->
                Box(Modifier.padding(pad).fillMaxSize()) {
                    AnimatedContent(nav.current, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "screen") { d ->
                        Screen(d, nav, cloud, work)
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncIndicator(cloud: Cloud) {
    when (val s = cloud.status) {
        is SyncStatus.Error -> IconButton({ }) { Icon(Icons.Default.SyncProblem, s.message, tint = MaterialTheme.colorScheme.error) }
        SyncStatus.Syncing -> Icon(Icons.Default.Sync, "Syncing", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp))
        else -> {}
    }
}

private fun title(d: Dest, work: Work, cloud: Cloud): String = when (d) {
    Dest.Home -> cloud.workspaceName.ifEmpty { "Home" }
    Dest.Spaces -> "Spaces"
    is Dest.Space -> work.cloud.get("spaces", d.id)?.optString("name") ?: "Space"
    is Dest.TaskList -> work.cloud.get("lists", d.id)?.optString("name") ?: "List"
    is Dest.Task -> "Task"
    Dest.Inbox -> "Inbox"
    Dest.Finance -> "Finance"
    is Dest.Order -> work.cloud.get("orders", d.id)?.let { "Order #${it.optInt("number")}" } ?: "Order"
    is Dest.Budget -> work.cloud.get("budgets", d.id)?.optString("category") ?: "Budget"
    is Dest.Contract -> "Contract"
    Dest.More -> "More"
    Dest.Docs -> "Docs"
    is Dest.Doc -> "Doc"
    Dest.Chat -> "Chat"
    is Dest.Channel -> work.cloud.get("channels", d.id)?.let { "# " + it.optString("name") } ?: "Channel"
    Dest.Settings -> "Settings"
}

@Composable
private fun Screen(d: Dest, nav: Nav, cloud: Cloud, work: Work) {
    when (d) {
        Dest.Home -> HomeScreen(nav, cloud, work)
        Dest.Spaces -> SpacesScreen(nav, cloud, work)
        is Dest.Space -> SpaceScreen(d.id, nav, cloud, work)
        is Dest.TaskList -> TaskListScreen(d.id, nav, cloud, work)
        is Dest.Task -> TaskScreen(d.id, nav, cloud, work)
        Dest.Inbox -> InboxScreen(nav, cloud, work)
        Dest.Finance -> FinanceScreen(nav, cloud, work)
        is Dest.Order -> OrderScreen(d.id, cloud, work)
        is Dest.Budget -> BudgetScreen(d.id, cloud, work)
        is Dest.Contract -> ContractScreen(d.id, nav, cloud, work)
        Dest.More -> MoreScreen(nav, cloud)
        Dest.Docs -> DocsScreen(nav, cloud, work)
        is Dest.Doc -> DocScreen(d.id, cloud, work)
        Dest.Chat -> ChatScreen(nav, cloud, work)
        is Dest.Channel -> ChannelScreen(d.id, cloud, work)
        Dest.Settings -> SettingsScreen(cloud)
    }
}
