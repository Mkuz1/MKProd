package com.mkoussa.mkprod.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mkoussa.mkprod.data.Cloud
import com.mkoussa.mkprod.data.Iso
import com.mkoussa.mkprod.data.Work
import com.mkoussa.mkprod.data.copy
import com.mkoussa.mkprod.data.date
import com.mkoussa.mkprod.data.num
import com.mkoussa.mkprod.data.objects
import com.mkoussa.mkprod.data.str
import org.json.JSONObject
import java.util.Date

fun statusColor(s: String): Color = when {
    s.startsWith("Pending") -> Color(0xFFF59E0B)
    s == "Approved" || s == "Recorded" -> Color(0xFF3B82F6)
    s == "Ordered" || s == "Shipped" -> Color(0xFF8B5CF6)
    s == "Delivered" || s == "Completed" -> Color(0xFF10B981)
    s == "Rejected" || s == "Cancelled" -> Color(0xFFEF4444)
    else -> Color.Gray
}

@Composable
fun OrderRow(o: JSONObject, work: Work, onOpen: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("#${o.optInt("number")} · ${o.str("title")}", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(o.str("supplier"), work.entity(o.str("entityId"))?.str("name") ?: "", work.memberName(o.str("requestedBy"))).filter { it.isNotEmpty() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.padding(2.dp))
                Pill(o.str("status"), statusColor(o.str("status")))
            }
            Spacer(Modifier.width(12.dp))
            Text(work.money(work.amount(o), o.str("currency").ifEmpty { work.currency }), fontWeight = FontWeight.SemiBold)
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun FinanceScreen(nav: Nav, cloud: Cloud, work: Work) {
    @Suppress("UNUSED_VARIABLE") val rev = cloud.revision
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val approvals = work.approvals()
    Column {
        PrimaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp, containerColor = Color.Transparent, divider = {}) {
            listOf("Approvals", "Orders", "Budgets", "Contracts").forEachIndexed { i, t ->
                Tab(tab == i, { tab = i }, text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t, maxLines = 1, softWrap = false)
                        if (i == 0 && approvals.isNotEmpty()) { Spacer(Modifier.width(4.dp)); Badge { Text("${approvals.size}") } }
                    }
                })
            }
        }
        when (tab) {
            0 -> RefreshList(cloud) {
                if (approvals.isEmpty()) empty("Nothing is waiting for your approval.")
                approvals.forEach { o -> item(key = o.str("id")) { OrderRow(o, work) { nav.push(Dest.Order(o.str("id"))) } } }
            }
            1 -> RefreshList(cloud) {
                val orders = work.orders()
                if (orders.isEmpty()) empty("No orders yet.")
                orders.forEach { o -> item(key = o.str("id")) { OrderRow(o, work) { nav.push(Dest.Order(o.str("id"))) } } }
            }
            2 -> RefreshList(cloud) {
                val budgets = work.budgets()
                if (budgets.isEmpty()) empty("No budgets yet.")
                budgets.groupBy { it.optInt("year") }.forEach { (year, bs) ->
                    header("$year")
                    bs.forEach { b -> item(key = b.str("id")) { BudgetCard(b, work) { nav.push(Dest.Budget(b.str("id"))) } } }
                }
            }
            else -> RefreshList(cloud) {
                val contracts = work.contracts()
                if (contracts.isEmpty()) empty("No contracts yet.")
                contracts.forEach { c -> item(key = c.str("id")) { ContractRow(c, work) { nav.push(Dest.Contract(c.str("id"))) } } }
            }
        }
    }
}

@Composable
private fun BudgetCard(b: JSONObject, work: Work, onOpen: () -> Unit) {
    val f = work.figures(b)
    Card(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row {
                Column(Modifier.weight(1f)) {
                    Text(b.str("category"), fontWeight = FontWeight.SemiBold)
                    Text(work.entity(b.str("entityId"))?.str("name") ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(work.money(f.allocated), fontWeight = FontWeight.SemiBold)
            }
            LinearProgressIndicator(progress = { f.utilization.toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(),
                color = if (f.utilization > 1) MaterialTheme.colorScheme.error else if (f.utilization > 0.85) Color(0xFFF59E0B) else Brand)
            Text("Spent ${work.money(f.spent)} · Committed ${work.money(f.committed)} · Left ${work.money(f.balance)}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ContractRow(c: JSONObject, work: Work, onOpen: () -> Unit) {
    val end = c.date("endDate")
    val daysLeft = end?.let { ((it.time - Date().time) / 86_400_000).toInt() }
    Card(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(c.str("title"), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(c.str("supplier"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.padding(2.dp))
                when {
                    c.optBoolean("terminated") -> Pill("Terminated", Color.Gray)
                    daysLeft == null -> {}
                    daysLeft < 0 -> Pill("Expired", Color(0xFFEF4444))
                    daysLeft <= 60 -> Pill("Ends in $daysLeft days", Color(0xFFF59E0B))
                    else -> Pill("Ends ${Work.shortDate(end)}", Color(0xFF10B981))
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(work.money(c.num("value")), fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun Field(label: String, value: String) {
    if (value.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, Modifier.width(130.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1f))
    }
}

@Composable
fun OrderScreen(id: String, cloud: Cloud, work: Work) {
    @Suppress("UNUSED_VARIABLE") val rev = cloud.revision
    val o = cloud.get("orders", id) ?: run { Text("This order was deleted.", Modifier.padding(16.dp)); return }
    var reject by remember { mutableStateOf(false) }
    var approveNote by remember { mutableStateOf(false) }
    val cur = o.str("currency").ifEmpty { work.currency }
    RefreshList(cloud) {
        item("head") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(o.str("title"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pill(o.str("status"), statusColor(o.str("status")))
                    if (o.optBoolean("isUnbudgeted")) Pill("Unbudgeted", Color(0xFFEF4444))
                    Text(work.money(work.amount(o), cur), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (work.canApprove(o) && cloud.canWrite) item("actions") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button({ approveNote = true }, Modifier.weight(1f)) { Text("Approve") }
                OutlinedButton({ reject = true }, Modifier.weight(1f), colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Reject") }
            }
        }
        val next = work.fulfilmentActions(o)
        if (next.isNotEmpty() && cloud.canWrite) item("fulfil") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                next.forEach { s -> OutlinedButton({ work.setOrderStatus(id, s) }) { Text("Mark $s") } }
            }
        }
        item("fields") {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Field("Type", if (o.str("type") == "expense") "Direct expense" else "Purchase order")
                    Field("Entity", work.entity(o.str("entityId"))?.str("name") ?: "")
                    Field("Budget", work.cloud.get("budgets", o.str("budgetId"))?.let { b ->
                        b.str("category") + (b.objects("lineItems").firstOrNull { it.str("id").equals(o.str("lineItemId"), true) }?.let { " › " + it.str("name") } ?: "")
                    } ?: "")
                    Field("Supplier", o.str("supplier"))
                    Field("Supplier email", o.str("supplierEmail"))
                    Field("Requested by", work.memberName(o.str("requestedBy")))
                    Field("Requested", o.date("requestedDate")?.let(Work::shortDate) ?: "")
                    Field("PO number", o.str("poNumber"))
                    Field("LPO", o.str("lpo"))
                    Field("Expected", o.date("expectedDelivery")?.let(Work::shortDate) ?: "")
                    Field("Delivered", o.date("actualDelivery")?.let(Work::shortDate) ?: "")
                    Field("Tracking", o.str("trackingNumber"))
                    Field("Notes", o.str("notes"))
                }
            }
        }
        header("Items")
        o.objects("items").forEach { l ->
            item(key = "l-" + l.str("id")) {
                Row(Modifier.fillMaxWidth()) {
                    Text(l.str("name"), Modifier.weight(1f))
                    Text("${l.num("qty").let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }} × ${work.money(l.num("unitPrice"), cur)}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        header("History")
        o.objects("history").reversed().forEachIndexed { i, e ->
            item(key = "e-$i") {
                Column {
                    Text("${e.str("action")}${if (e.str("to").isNotEmpty()) " → " + e.str("to") else ""}", fontWeight = FontWeight.Medium)
                    Text("${work.memberName(e.str("memberId"))} · ${e.date("date")?.let(Work::shortDate) ?: ""}${if (e.str("note").isNotEmpty()) " · " + e.str("note") else ""}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (approveNote) TextPrompt("Approve order #${o.optInt("number")}", "Note (optional)", confirm = "Approve", required = false, onDismiss = { approveNote = false }) { work.approve(id, it) }
    if (reject) TextPrompt("Reject order #${o.optInt("number")}", "Reason", confirm = "Reject", onDismiss = { reject = false }) { work.reject(id, it) }
}

@Composable
fun BudgetScreen(id: String, cloud: Cloud, work: Work) {
    @Suppress("UNUSED_VARIABLE") val rev = cloud.revision
    val b = cloud.get("budgets", id) ?: run { Text("This budget was deleted.", Modifier.padding(16.dp)); return }
    val f = work.figures(b)
    RefreshList(cloud) {
        item("head") { BudgetCard(b, work) {} }
        if (b.str("notes").isNotEmpty()) item("notes") { Text(b.str("notes")) }
        header("Lines")
        b.objects("lineItems").forEach { l ->
            item(key = l.str("id")) {
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp)) {
                        Text(l.str("name"), Modifier.weight(1f))
                        Text(work.money(l.num("allocated")), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        header("Orders against this budget")
        val orders = work.orders().filter { it.str("budgetId").equals(id, true) }
        if (orders.isEmpty()) empty("No orders yet.")
        orders.forEach { o -> item(key = "o-" + o.str("id")) { OrderRow(o, work) {} } }
        item("pending") { Text("Pending approval: ${work.money(f.pending)}", style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
fun ContractScreen(id: String, nav: Nav, cloud: Cloud, work: Work) {
    @Suppress("UNUSED_VARIABLE") val rev = cloud.revision
    val c = cloud.get("contracts", id) ?: run { Text("This contract was deleted.", Modifier.padding(16.dp)); return }
    var title by remember(id) { mutableStateOf(c.str("title")) }
    var supplier by remember(id) { mutableStateOf(c.str("supplier")) }
    var value by remember(id) { mutableStateOf(c.num("value").let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }) }
    var contact by remember(id) { mutableStateOf(c.str("contact")) }
    var email by remember(id) { mutableStateOf(c.str("email")) }
    var phone by remember(id) { mutableStateOf(c.str("phone")) }
    var notes by remember(id) { mutableStateOf(c.str("notes")) }
    var autoRenew by remember(id) { mutableStateOf(c.optBoolean("autoRenew")) }
    var terminated by remember(id) { mutableStateOf(c.optBoolean("terminated")) }
    var pickEnd by remember { mutableStateOf(false) }
    var pickStart by remember { mutableStateOf(false) }
    val editable = cloud.canWrite

    fun save(change: (JSONObject) -> Unit = {}) {
        val x = (cloud.get("contracts", id) ?: return).copy()
        x.put("title", title).put("supplier", supplier).put("value", value.toDoubleOrNull() ?: 0.0).put("contact", contact).put("email", email)
            .put("phone", phone).put("notes", notes).put("autoRenew", autoRenew).put("terminated", terminated)
        change(x)
        work.saveContract(x)
        work.audit("Updated contract", title)
    }

    RefreshList(cloud) {
        item("form") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Title") }, enabled = editable, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(supplier, { supplier = it }, label = { Text("Supplier") }, enabled = editable, modifier = Modifier.fillMaxWidth())
                Text("${c.str("type").ifEmpty { "Contract" }} · ${work.entity(c.str("entityId"))?.str("name") ?: "All entities"}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(value, { value = it }, label = { Text("Value (${work.currency})") }, enabled = editable, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ pickStart = true }, enabled = editable) { Text("Starts " + (c.date("startDate")?.let(Work::shortDate) ?: "—")) }
                    OutlinedButton({ pickEnd = true }, enabled = editable) { Text("Ends " + (c.date("endDate")?.let(Work::shortDate) ?: "—")) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Renews automatically", Modifier.weight(1f)); Switch(autoRenew, { autoRenew = it }, enabled = editable) }
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Terminated", Modifier.weight(1f)); Switch(terminated, { terminated = it }, enabled = editable) }
                OutlinedTextField(contact, { contact = it }, label = { Text("Contact") }, enabled = editable, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(email, { email = it }, label = { Text("Email") }, enabled = editable, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(phone, { phone = it }, label = { Text("Phone") }, enabled = editable, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, enabled = editable, minLines = 3, modifier = Modifier.fillMaxWidth())
                if (editable) Button({ save(); nav.pop() }, Modifier.fillMaxWidth(), enabled = title.isNotBlank()) { Text("Save") }
            }
        }
    }
    if (pickStart) DayPicker(c.date("startDate"), { pickStart = false }) { d -> if (d != null) save { it.put("startDate", Iso.format(d)) } }
    if (pickEnd) DayPicker(c.date("endDate"), { pickEnd = false }) { d -> if (d != null) save { it.put("endDate", Iso.format(d)) } }
}
