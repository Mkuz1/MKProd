package com.mkoussa.mkprod.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * The workspace operations the app offers, mirroring Store / FinanceStore in the Mac app so the
 * same edits produce the same objects (activity lines, status log, order history, audit entries).
 */
class Work(val cloud: Cloud) {
    // MARK: Lookups

    fun memberName(id: String?): String = id?.let { i -> cloud.team.firstOrNull { it.id.equals(i, true) }?.name } ?: "Someone"
    private val myName get() = memberName(cloud.me).let { if (it == "Someone") cloud.session?.name?.ifEmpty { null } ?: "Me" else it }

    fun spaces() = cloud.all("spaces").sortedBy { it.str("name").lowercase() }
    fun lists(spaceId: String) = cloud.all("lists").filter { it.str("spaceId").equals(spaceId, true) && !it.optBoolean("archived") }.sortedBy { it.str("name").lowercase() }
    fun folders(spaceId: String) = cloud.all("folders").filter { it.str("spaceId").equals(spaceId, true) }

    fun tasks(): List<JSONObject> = cloud.all("tasks").filter { !it.optBoolean("archived") && !it.has("trashedAt") }
    fun tasks(listId: String) = tasks().filter { it.str("listId").equals(listId, true) && it.strOrNull("parentId") == null }.sortedBy { it.num("order") }
    fun subtasks(taskId: String) = tasks().filter { it.str("parentId").equals(taskId, true) }.sortedBy { it.num("order") }

    fun spaceOfList(listId: String?): JSONObject? = cloud.get("lists", listId)?.let { cloud.get("spaces", it.str("spaceId")) }
    fun statuses(task: JSONObject): List<JSONObject> = spaceOfList(task.str("listId"))?.objects("statuses")?.ifEmpty { null } ?: DEFAULT_STATUSES
    fun status(task: JSONObject): JSONObject? = statuses(task).firstOrNull { it.str("id").equals(task.str("statusId"), true) }
    fun isClosed(task: JSONObject) = status(task)?.str("kind").let { it == "done" || it == "closed" }
    fun isOverdue(task: JSONObject) = !isClosed(task) && (task.date("dueDate")?.before(startOfToday()) ?: false)
    fun isMine(task: JSONObject) = task.strings("assigneeIds").any { it.equals(cloud.me, true) }

    fun dueTodayOrOverdue(): List<JSONObject> {
        val end = startOfToday().time + 86_400_000
        return tasks().filter { isMine(it) && !isClosed(it) && (it.date("dueDate")?.time ?: Long.MAX_VALUE) < end }.sortedBy { it.date("dueDate") }
    }

    // MARK: Tasks

    fun addTask(title: String, listId: String, parentId: String? = null, due: Date? = null): JSONObject {
        val sp = spaceOfList(listId)
        val statusId = sp?.objects("statuses")?.firstOrNull()?.str("id") ?: newId()
        val order = (cloud.all("tasks").filter { it.str("listId").equals(listId, true) }.maxOfOrNull { it.num("order") } ?: 0.0) + 1
        val now = Iso.now()
        val t = JSONObject()
            .put("id", newId()).put("listId", listId.uppercase(Locale.ROOT)).setOrRemove("parentId", parentId)
            .put("title", title).put("details", "").put("statusId", statusId).put("priority", 0)
            .put("assigneeIds", JSONArray()).put("watcherIds", JSONArray()).put("tags", JSONArray())
            .setOrRemove("dueDate", due?.let(Iso::format)).put("recurrence", "none")
            .put("checklists", JSONArray()).put("comments", JSONArray()).put("attachments", JSONArray())
            .put("blockedBy", JSONArray()).put("linkedTaskIds", JSONArray()).put("customValues", JSONArray())
            .put("activity", JSONArray().put(activity("$myName created this task")))
            .put("created", now).put("updated", now).put("order", order).put("archived", false).put("isMilestone", false)
        cloud.put("tasks", t)
        return t
    }

    /** Applies a change to a copy of the task and records what changed, as Store.updateTask does. */
    fun updateTask(id: String, change: (JSONObject) -> Unit) {
        val before = cloud.get("tasks", id) ?: return
        val t = before.copy()
        change(t)
        val now = Iso.now()
        val acts = t.arr("activity")
        if (t.str("statusId") != before.str("statusId")) {
            val log = t.optJSONArray("statusLog") ?: JSONArray()
            if (log.length() == 0) log.put(JSONObject().put("statusId", before.str("statusId")).put("at", before.str("created").ifEmpty { now }))
            log.put(JSONObject().put("statusId", t.str("statusId")).put("at", now))
            t.put("statusLog", log)
            acts.put(activity("$myName changed status to ${status(t)?.str("name") ?: "?"}"))
            t.setOrRemove("completedAt", if (isClosed(t)) now else null)
        }
        if (t.optInt("priority") != before.optInt("priority")) acts.put(activity("$myName set priority to ${PRIORITIES[t.optInt("priority")]}"))
        for (a in t.strings("assigneeIds") - before.strings("assigneeIds").toSet()) acts.put(activity("$myName assigned ${memberName(a)}"))
        if (t.strOrNull("dueDate") != before.strOrNull("dueDate")) {
            acts.put(activity(t.date("dueDate")?.let { "$myName set due date to ${shortDate(it)}" } ?: "$myName removed the due date"))
        }
        t.put("activity", acts)
        t.put("updated", now)
        cloud.put("tasks", t)
    }

    fun setDone(task: JSONObject, done: Boolean) {
        val target = statuses(task).firstOrNull { if (done) it.str("kind") == "done" else it.str("kind") == "open" } ?: return
        updateTask(task.str("id")) { it.put("statusId", target.str("id")) }
    }

    fun addComment(taskId: String, text: String) = updateTask(taskId) {
        it.put("comments", it.arr("comments").put(JSONObject().put("id", newId()).put("authorId", cloud.me).put("text", text).put("date", Iso.now()).put("resolved", false)))
    }

    fun trashTask(taskId: String) = updateTask(taskId) { it.put("trashedAt", Iso.now()) }

    private fun activity(text: String) = JSONObject().put("id", newId()).put("date", Iso.now()).put("text", text)

    // MARK: Inbox

    fun inbox() = cloud.all("inbox").filter { !it.optBoolean("cleared") }.sortedByDescending { it.date("date") }
    fun unreadCount() = inbox().count { !it.optBoolean("read") }
    fun markRead(item: JSONObject, read: Boolean = true) = cloud.put("inbox", item.copy().put("read", read))
    fun clear(item: JSONObject) = cloud.put("inbox", item.copy().put("cleared", true).put("read", true))
    fun notify(text: String, taskId: String? = null) =
        cloud.put("inbox", JSONObject().put("id", newId()).put("date", Iso.now()).put("text", text).setOrRemove("taskId", taskId).put("read", false).put("cleared", false))

    // MARK: Docs and chat

    fun docs() = cloud.all("docs").sortedByDescending { it.date("updated") }
    fun saveDoc(id: String, title: String, body: String) {
        val d = cloud.get("docs", id)?.copy() ?: return
        d.put("title", title).put("body", body).put("updated", Iso.now())
        cloud.put("docs", d)
    }
    fun newDoc(title: String): JSONObject {
        val now = Iso.now()
        val d = JSONObject().put("id", newId()).put("title", title).put("body", "").put("icon", "doc.text").put("created", now).put("updated", now).put("favorite", false)
        cloud.put("docs", d); return d
    }

    fun channels() = cloud.all("channels").sortedBy { it.str("name").lowercase() }
    fun messages(channelId: String) = cloud.all("messages").filter { it.str("channelId").equals(channelId, true) }.sortedBy { it.date("date") }
    fun send(channelId: String, text: String) =
        cloud.put("messages", JSONObject().put("id", newId()).put("channelId", channelId).put("authorId", cloud.me).put("text", text).put("date", Iso.now()))

    // MARK: Finance (FinanceStore.swift)

    private val finance get() = cloud.all("financeSettings").firstOrNull()
    val currency get() = finance?.str("currency")?.ifEmpty { null } ?: "AED"

    fun money(v: Double, cur: String = currency): String {
        val f = NumberFormat.getNumberInstance(Locale.US).apply { maximumFractionDigits = 2; minimumFractionDigits = 0 }
        return "$cur ${f.format(v)}"
    }

    fun entity(id: String?) = cloud.get("entities", id)
    fun orders() = cloud.all("orders").sortedByDescending { it.optInt("number") }
    fun amount(o: JSONObject) = o.objects("items").sumOf { it.num("qty") * it.num("unitPrice") }
    fun budgets() = cloud.all("budgets").sortedWith(compareByDescending<JSONObject> { it.optInt("year") }.thenBy { it.str("category") })
    fun contracts() = cloud.all("contracts").sortedBy { it.date("endDate") }

    fun isPending(s: String) = s.startsWith("Pending")
    private val isFinanceAdmin get() = cloud.isAdmin

    private fun levels(o: JSONObject) = entity(o.str("entityId"))?.strings("approvalLevels")?.filter { it != "Requestor" } ?: emptyList()
    private fun roleOf(o: JSONObject, member: String) = entity(o.str("entityId"))?.objects("roles")?.firstOrNull { it.str("memberId").equals(member, true) }?.str("role")

    private fun nextStatus(o: JSONObject): String? {
        val current = o.str("status")
        if (current == UNBUDGETED) return null
        val lv = levels(o)
        val i = lv.indexOf(current.removePrefix("Pending "))
        if (i >= 0 && i + 1 < lv.size) return "Pending ${lv[i + 1]}"
        return if (o.optBoolean("isUnbudgeted")) UNBUDGETED else null
    }

    private fun canApproveDirectly(o: JSONObject, member: String): Boolean {
        val s = o.str("status")
        if (!isPending(s) || s == "Pending") return false
        if (s == UNBUDGETED) return if (member.equals(cloud.me, true)) isFinanceAdmin else cloud.team.firstOrNull { it.id.equals(member, true) }?.let { it.role == "owner" || it.role == "admin" } ?: false
        if (member.equals(cloud.me, true) && isFinanceAdmin) return true
        val role = roleOf(o, member) ?: return false
        if (role == "Requestor") return false
        return s == "Pending $role" || s == "Pending Approval"
    }

    fun canApprove(o: JSONObject): Boolean {
        if (canApproveDirectly(o, cloud.me)) return true
        val now = Date()
        val delegations = finance?.objects("delegations") ?: emptyList()
        return delegations.any { d ->
            d.str("to").equals(cloud.me, true) && !d.str("from").equals(cloud.me, true) && (d.date("until")?.let { !it.before(now) } ?: false) && canApproveDirectly(o, d.str("from"))
        }
    }

    fun approvals() = orders().filter { canApprove(it) }

    fun approve(id: String, note: String = "") {
        val o = cloud.get("orders", id) ?: return
        if (!canApprove(o)) return
        val next = nextStatus(o)
        val x = o.copy()
        val to = next ?: "Approved"
        x.put("status", to)
        if (next == null) { x.put("approvedBy", cloud.me); x.put("approvedDate", Iso.now()) }
        x.put("history", x.arr("history").put(event("Approved", o.str("status"), to, note)))
        x.put("updated", Iso.now())
        cloud.put("orders", x)
        audit("Approved order #${o.optInt("number")}", note)
    }

    fun reject(id: String, reason: String) {
        val o = cloud.get("orders", id) ?: return
        if (!canApprove(o)) return
        val x = o.copy().put("status", "Rejected")
        x.put("history", x.arr("history").put(event("Rejected", o.str("status"), "Rejected", reason)))
        x.put("updated", Iso.now())
        cloud.put("orders", x)
        audit("Rejected order #${o.optInt("number")}", reason)
    }

    fun fulfilmentActions(o: JSONObject): List<String> {
        if (o.str("type").ifEmpty { "order" } != "order") return emptyList()
        return when (o.str("status")) {
            "Approved" -> listOf("Ordered", "Cancelled")
            "Ordered" -> listOf("Shipped", "Delivered", "Cancelled")
            "Shipped" -> listOf("Delivered")
            "Delivered" -> listOf("Completed")
            else -> emptyList()
        }
    }

    fun setOrderStatus(id: String, status: String, note: String = "") {
        val o = cloud.get("orders", id) ?: return
        val x = o.copy().put("status", status)
        if (status == "Delivered") { x.put("actualDelivery", Iso.now()); if (note.isNotEmpty()) x.put("deliveryNotes", note) }
        x.put("history", x.arr("history").put(event("Status changed", o.str("status"), status, note)))
        x.put("updated", Iso.now())
        cloud.put("orders", x)
        audit("Order #${o.optInt("number")} → $status", note)
    }

    private fun event(action: String, from: String, to: String, note: String) =
        JSONObject().put("id", newId()).put("date", Iso.now()).put("memberId", cloud.me).put("action", action).put("from", from).put("to", to).put("note", note)

    fun audit(action: String, details: String = "") =
        cloud.put("audit", JSONObject().put("id", newId()).put("date", Iso.now()).put("memberId", cloud.me).put("action", action).put("details", details))

    /** Spent / committed / pending against one budget, as LineFigures in the Mac app. */
    data class Figures(val allocated: Double, val spent: Double, val committed: Double, val pending: Double) {
        val balance get() = allocated - spent - committed
        val utilization get() = if (allocated > 0) (spent + committed) / allocated else 0.0
    }

    fun figures(b: JSONObject): Figures {
        val allocated = b.objects("lineItems").sumOf { it.num("allocated") }
        var spent = 0.0; var committed = 0.0; var pending = 0.0
        for (o in cloud.all("orders").filter { it.str("budgetId").equals(b.str("id"), true) }) {
            val a = amount(o); val s = o.str("status")
            if (o.str("type") == "expense") {
                if (s == "Recorded" || s == "Approved") spent += a else if (isPending(s)) pending += a
            } else if (s in listOf("Delivered", "Completed", "Recorded")) spent += a
            else if (s in listOf("Approved", "Ordered", "Shipped")) committed += a
            else if (isPending(s)) pending += a
        }
        return Figures(allocated, spent, committed, pending)
    }

    fun saveContract(c: JSONObject) = cloud.put("contracts", c)

    companion object {
        const val UNBUDGETED = "Pending Unbudgeted Approval"
        val PRIORITIES = listOf("No priority", "Low", "Normal", "High", "Urgent")
        val DEFAULT_STATUSES: List<JSONObject> by lazy { Defaults.statuses().let { a -> (0 until a.length()).map { a.getJSONObject(it) } } }

        fun startOfToday(): Date = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.time
        fun shortDate(d: Date): String = java.text.SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(d)
    }
}
