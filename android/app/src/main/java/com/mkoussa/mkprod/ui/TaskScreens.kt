package com.mkoussa.mkprod.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.material3.ListItemDefaults
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mkoussa.mkprod.data.Cloud
import com.mkoussa.mkprod.data.Iso
import com.mkoussa.mkprod.data.Work
import com.mkoussa.mkprod.data.date
import com.mkoussa.mkprod.data.jsonArrayOf
import com.mkoussa.mkprod.data.objects
import com.mkoussa.mkprod.data.setOrRemove
import com.mkoussa.mkprod.data.str
import com.mkoussa.mkprod.data.strings
import kotlinx.coroutines.delay
import org.json.JSONObject

val priorityColors = listOf(androidx.compose.ui.graphics.Color.Gray, androidx.compose.ui.graphics.Color(0xFF8A8F98), androidx.compose.ui.graphics.Color(0xFF3B82F6), androidx.compose.ui.graphics.Color(0xFFF59E0B), androidx.compose.ui.graphics.Color(0xFFEF4444))

@Composable
fun TaskRow(t: JSONObject, work: Work, showList: Boolean = false, showStatus: Boolean = true, onOpen: () -> Unit) {
    val closed = work.isClosed(t)
    val st = work.status(t)
    Card(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(Modifier.padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ work.setDone(t, !closed) }) {
                Icon(if (closed) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked, if (closed) "Reopen" else "Complete",
                    tint = if (closed) parseColor("#3DBE7A") else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(t.str("title"), maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium,
                    textDecoration = if (closed) TextDecoration.LineThrough else null)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (showStatus) st?.let { Pill(it.str("name"), parseColor(it.str("colorHex"))) }
                    t.date("dueDate")?.let {
                        Text(Work.shortDate(it), style = MaterialTheme.typography.labelSmall,
                            color = if (work.isOverdue(t)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (showList) work.cloud.get("lists", t.str("listId"))?.let { Text(it.str("name"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
                }
            }
            val p = t.optInt("priority")
            if (p > 0) Icon(Icons.Default.Flag, Work.PRIORITIES[p], tint = priorityColors[p], modifier = Modifier.size(18.dp))
            t.strings("assigneeIds").firstOrNull()?.let { a ->
                Spacer(Modifier.width(6.dp))
                Avatar(work.memberName(a), work.cloud.team.firstOrNull { it.id.equals(a, true) }?.color, 24)
            }
            Spacer(Modifier.width(6.dp))
        }
    }
}

@Composable
fun SpacesScreen(nav: Nav, cloud: Cloud, work: Work) {
    @Suppress("UNUSED_VARIABLE") val rev = cloud.revision
    RefreshList(cloud) {
        val spaces = work.spaces()
        if (spaces.isEmpty()) empty("No spaces yet. Create one in MK Prod on the web or the Mac.")
        spaces.forEach { s ->
            item(key = s.str("id")) {
                Card(Modifier.fillMaxWidth().clickable { nav.push(Dest.Space(s.str("id"))) }) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Default.GridView, null, tint = parseColor(s.str("colorHex"))) },
                        headlineContent = { Text(s.str("name"), fontWeight = FontWeight.SemiBold) },
                        supportingContent = { Text("${work.lists(s.str("id")).size} lists") },
                    )
                }
            }
        }
    }
}

@Composable
fun SpaceScreen(id: String, nav: Nav, cloud: Cloud, work: Work) {
    @Suppress("UNUSED_VARIABLE") val rev = cloud.revision
    RefreshList(cloud) {
        val lists = work.lists(id)
        val folders = work.folders(id).associateBy { it.str("id").uppercase() }
        if (lists.isEmpty()) empty("No lists in this space.")
        lists.groupBy { it.str("folderId").uppercase() }.toSortedMap(compareBy { folders[it]?.str("name") ?: "" }).forEach { (fid, ls) ->
            folders[fid]?.let { header(it.str("name")) }
            ls.forEach { l ->
                item(key = l.str("id")) {
                    val open = work.tasks(l.str("id")).count { !work.isClosed(it) }
                    Card(Modifier.fillMaxWidth().clickable { nav.push(Dest.TaskList(l.str("id"))) }) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { Icon(Icons.AutoMirrored.Filled.List, null, tint = parseColor(l.str("colorHex"))) },
                            headlineContent = { Text(l.str("name")) },
                            supportingContent = { Text("$open open") },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TaskListScreen(id: String, nav: Nav, cloud: Cloud, work: Work) {
    @Suppress("UNUSED_VARIABLE") val rev = cloud.revision
    var showClosed by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        RefreshList(cloud) {
            item("filters") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(showClosed, { showClosed = !showClosed }, label = { Text("Show closed") })
                }
            }
            val tasks = work.tasks(id).filter { showClosed || !work.isClosed(it) }
            if (tasks.isEmpty()) empty("Nothing here. Tap New task to add one.")
            val statuses = tasks.firstOrNull()?.let { work.statuses(it) } ?: emptyList()
            tasks.groupBy { work.status(it)?.str("id") ?: "" }
                .toSortedMap(compareBy { sid -> statuses.indexOfFirst { it.str("id") == sid }.let { if (it < 0) 99 else it } })
                .forEach { (sid, ts) ->
                    header("${statuses.firstOrNull { it.str("id") == sid }?.str("name") ?: "Other"} · ${ts.size}")
                    ts.forEach { t -> item(key = t.str("id")) { TaskRow(t, work, showStatus = false) { nav.push(Dest.Task(t.str("id"))) } } }
                }
            item("spacer") { Spacer(Modifier.padding(36.dp)) }
        }
        if (cloud.canWrite) ExtendedFloatingActionButton(
            onClick = { adding = true }, icon = { Icon(Icons.Default.Add, null) }, text = { Text("New task") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
    if (adding) TextPrompt("New task", "Task name", confirm = "Add", onDismiss = { adding = false }) { work.addTask(it, id) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskScreen(id: String, nav: Nav, cloud: Cloud, work: Work) {
    @Suppress("UNUSED_VARIABLE") val rev = cloud.revision
    val t = cloud.get("tasks", id) ?: run { Text("This task was deleted.", Modifier.padding(16.dp)); return }
    var title by remember(id) { mutableStateOf(t.str("title")) }
    var details by remember(id) { mutableStateOf(t.str("details")) }
    var comment by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    var statusMenu by remember { mutableStateOf(false) }
    var prioMenu by remember { mutableStateOf(false) }
    var peopleMenu by remember { mutableStateOf(false) }
    var addingSub by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val editable = cloud.canWrite

    // Text edits save shortly after typing stops.
    LaunchedEffect(title, details) {
        delay(700)
        val cur = cloud.get("tasks", id) ?: return@LaunchedEffect
        if (title.isNotBlank() && (title != cur.str("title") || details != cur.str("details"))) work.updateTask(id) { it.put("title", title.trim()).put("details", details) }
    }

    RefreshList(cloud) {
        item("title") {
            OutlinedTextField(title, { title = it }, label = { Text("Title") }, enabled = editable, modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.titleMedium)
        }
        item("props") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    val st = work.status(t)
                    OutlinedButton({ statusMenu = true }, enabled = editable) { Text(st?.str("name") ?: "Status", color = parseColor(st?.str("colorHex"))) }
                    DropdownMenu(statusMenu, { statusMenu = false }) {
                        work.statuses(t).forEach { s -> DropdownMenuItem({ Text(s.str("name")) }, { work.updateTask(id) { it.put("statusId", s.str("id")) }; statusMenu = false }) }
                    }
                }
                Box {
                    val p = t.optInt("priority")
                    OutlinedButton({ prioMenu = true }, enabled = editable) {
                        Icon(Icons.Default.Flag, null, tint = priorityColors[p], modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text(Work.PRIORITIES[p])
                    }
                    DropdownMenu(prioMenu, { prioMenu = false }) {
                        Work.PRIORITIES.forEachIndexed { i, name -> DropdownMenuItem({ Text(name) }, { work.updateTask(id) { it.put("priority", i) }; prioMenu = false }) }
                    }
                }
                OutlinedButton({ picking = true }, enabled = editable) {
                    Icon(Icons.Default.CalendarToday, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp))
                    Text(t.date("dueDate")?.let { "Due " + Work.shortDate(it) } ?: "Due date")
                }
                Box {
                    val people = t.strings("assigneeIds")
                    OutlinedButton({ peopleMenu = true }, enabled = editable) {
                        Text(if (people.isEmpty()) "Assign" else people.joinToString { work.memberName(it) }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DropdownMenu(peopleMenu, { peopleMenu = false }) {
                        cloud.team.forEach { m ->
                            val on = people.any { it.equals(m.id, true) }
                            DropdownMenuItem(
                                { Text(m.name) },
                                leadingIcon = { Checkbox(on, null) },
                                onClick = { work.updateTask(id) { it.put("assigneeIds", jsonArrayOf(if (on) people.filterNot { p -> p.equals(m.id, true) } else people + m.id)) } },
                            )
                        }
                    }
                }
            }
        }
        item("details") {
            OutlinedTextField(details, { details = it }, label = { Text("Description") }, enabled = editable, minLines = 3, modifier = Modifier.fillMaxWidth())
        }

        // Checklists
        t.objects("checklists").forEach { cl ->
            header(cl.str("name").ifEmpty { "Checklist" })
            cl.objects("items").forEach { ci ->
                item(key = "ci-" + ci.str("id")) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(ci.optBoolean("done"), { on ->
                            work.updateTask(id) { task ->
                                task.objects("checklists").forEach { c -> c.objects("items").forEach { if (it.str("id") == ci.str("id")) it.put("done", on) } }
                                // objects() returns the live children, so the change is already in `task`.
                            }
                        }, enabled = editable)
                        Text(ci.str("text"))
                    }
                }
            }
        }

        val subs = work.subtasks(id)
        header("Subtasks · ${subs.size}")
        subs.forEach { s -> item(key = "sub-" + s.str("id")) { TaskRow(s, work) { nav.push(Dest.Task(s.str("id"))) } } }
        if (editable) item("addsub") { TextButton({ addingSub = true }) { Icon(Icons.Default.Add, null); Text("Add subtask") } }

        header("Comments")
        t.objects("comments").sortedBy { it.date("date") }.forEach { c ->
            item(key = "c-" + c.str("id")) {
                Row(Modifier.padding(vertical = 4.dp)) {
                    Avatar(work.memberName(c.str("authorId")), cloud.team.firstOrNull { it.id.equals(c.str("authorId"), true) }?.color)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(work.memberName(c.str("authorId")), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                            c.date("date")?.let { Text(Work.shortDate(it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        Text(c.str("text"))
                    }
                }
            }
        }
        if (editable) item("newcomment") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(comment, { comment = it }, placeholder = { Text("Write a comment") }, modifier = Modifier.weight(1f))
                IconButton({ work.addComment(id, comment.trim()); comment = "" }, enabled = comment.isNotBlank()) { Icon(Icons.AutoMirrored.Filled.Send, "Send") }
            }
        }

        header("Activity")
        t.objects("activity").takeLast(15).reversed().forEachIndexed { i, a ->
            item(key = "a-$i-" + a.str("id")) {
                Text("${a.date("date")?.let { Work.shortDate(it) } ?: ""} · ${a.str("text")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (editable) item("delete") {
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            TextButton({ confirmDelete = true }) { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error); Text("Move to trash", color = MaterialTheme.colorScheme.error) }
        }
    }
    if (picking) DayPicker(t.date("dueDate"), { picking = false }) { d -> work.updateTask(id) { it.setOrRemove("dueDate", d?.let(Iso::format)) } }
    if (addingSub) TextPrompt("New subtask", "Subtask name", confirm = "Add", onDismiss = { addingSub = false }) { work.addTask(it, t.str("listId"), parentId = id) }
    if (confirmDelete) Confirm("Move to trash?", "\"${t.str("title")}\" can be restored from Trash on the web or the Mac.", "Move to trash", { confirmDelete = false }) {
        work.trashTask(id); nav.pop()
    }
}
