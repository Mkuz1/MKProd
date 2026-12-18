package com.mkoussa.mkprod.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.material3.ListItemDefaults
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mkoussa.mkprod.data.Cloud
import com.mkoussa.mkprod.data.Work
import com.mkoussa.mkprod.data.date
import com.mkoussa.mkprod.data.str
import kotlinx.coroutines.delay
import java.text.DateFormat

@Composable
fun DocsScreen(nav: Nav, cloud: Cloud, work: Work) {
    @Suppress("UNUSED_VARIABLE") val rev = cloud.revision
    var adding by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        RefreshList(cloud) {
            val docs = work.docs()
            if (docs.isEmpty()) empty("No docs yet.")
            docs.forEach { d ->
                item(key = d.str("id")) {
                    Card(Modifier.fillMaxWidth().clickable { nav.push(Dest.Doc(d.str("id"))) }) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { Icon(Icons.Default.Description, null, tint = Brand) },
                            headlineContent = { Text(d.str("title").ifEmpty { "Untitled" }, fontWeight = FontWeight.Medium) },
                            supportingContent = { Text(d.str("body").lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.trimStart('#', ' ') ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                }
            }
            item("space") { Spacer(Modifier.padding(36.dp)) }
        }
        if (cloud.canWrite) ExtendedFloatingActionButton(onClick = { adding = true }, modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp), icon = { Icon(Icons.Default.Add, null) }, text = { Text("New doc") })
    }
    if (adding) TextPrompt("New doc", "Title", confirm = "Create", onDismiss = { adding = false }) { nav.push(Dest.Doc(work.newDoc(it).str("id"))) }
}

@Composable
fun DocScreen(id: String, cloud: Cloud, work: Work) {
    val d = cloud.get("docs", id) ?: run { Text("This doc was deleted.", Modifier.padding(16.dp)); return }
    var title by remember(id) { mutableStateOf(d.str("title")) }
    var body by remember(id) { mutableStateOf(d.str("body")) }
    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(title, body) {
        delay(800)
        val cur = cloud.get("docs", id) ?: return@LaunchedEffect
        if (title != cur.str("title") || body != cur.str("body")) work.saveDoc(id, title, body)
    }
    // A teammate's edit arrives while reading: show it.
    @Suppress("UNUSED_VARIABLE") val rev = cloud.revision
    LaunchedEffect(rev) { if (!editing) { cloud.get("docs", id)?.let { title = it.str("title"); body = it.str("body") } } }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 840.dp).fillMaxSize().padding(16.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (cloud.canWrite) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!editing, { editing = false }, label = { Text("Read") })
                FilterChip(editing, { editing = true }, label = { Text("Edit") })
            }
            if (editing) {
                OutlinedTextField(title, { title = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(body, { body = it }, label = { Text("Markdown") }, modifier = Modifier.fillMaxWidth().weight(1f))
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    item { Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp)) }
                    items(body.lines()) { MarkdownLine(it) }
                }
            }
        }
    }
}

@Composable
private fun MarkdownLine(line: String) {
    val t = line.trimEnd()
    when {
        t.startsWith("### ") -> Text(t.drop(4), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
        t.startsWith("## ") -> Text(t.drop(3), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
        t.startsWith("# ") -> Text(t.drop(2), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
        t.startsWith("- [ ] ") -> Text("☐ " + t.drop(6))
        t.startsWith("- [x] ", ignoreCase = true) -> Text("☑ " + t.drop(6))
        t.startsWith("- ") || t.startsWith("* ") -> Text("•  " + t.drop(2), modifier = Modifier.padding(start = 8.dp))
        t.startsWith("> ") -> Text(t.drop(2), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp))
        t.isEmpty() -> Spacer(Modifier.padding(4.dp))
        else -> Text(t.replace("**", ""))
    }
}

@Composable
fun ChatScreen(nav: Nav, cloud: Cloud, work: Work) {
    @Suppress("UNUSED_VARIABLE") val rev = cloud.revision
    RefreshList(cloud) {
        val ch = work.channels()
        if (ch.isEmpty()) empty("No channels yet.")
        ch.forEach { c ->
            item(key = c.str("id")) {
                val last = work.messages(c.str("id")).lastOrNull()
                Card(Modifier.fillMaxWidth().clickable { nav.push(Dest.Channel(c.str("id"))) }) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Default.Tag, null, tint = Brand) },
                        headlineContent = { Text(c.str("name")) },
                        supportingContent = { last?.let { Text("${work.memberName(it.str("authorId"))}: ${it.str("text")}", maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                    )
                }
            }
        }
    }
}

@Composable
fun ChannelScreen(id: String, cloud: Cloud, work: Work) {
    @Suppress("UNUSED_VARIABLE") val rev = cloud.revision
    val msgs = work.messages(id)
    var text by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    LaunchedEffect(msgs.size) { if (msgs.isNotEmpty()) list.animateScrollToItem(msgs.size - 1) }
    Column(Modifier.fillMaxSize().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        LazyColumn(Modifier.weight(1f).widthIn(max = 840.dp).fillMaxWidth(), state = list, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(msgs, key = { it.str("id") }) { m ->
                Row {
                    Avatar(work.memberName(m.str("authorId")), cloud.team.firstOrNull { it.id.equals(m.str("authorId"), true) }?.color)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(work.memberName(m.str("authorId")), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                            m.date("date")?.let { Text(DateFormat.getTimeInstance(DateFormat.SHORT).format(it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        Text(m.str("text"))
                    }
                }
            }
        }
        if (cloud.canWrite) Row(Modifier.widthIn(max = 840.dp).fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(text, { text = it }, placeholder = { Text("Message") }, modifier = Modifier.weight(1f))
            IconButton({ work.send(id, text.trim()); text = "" }, enabled = text.isNotBlank()) { Icon(Icons.AutoMirrored.Filled.Send, "Send") }
        }
    }
}
