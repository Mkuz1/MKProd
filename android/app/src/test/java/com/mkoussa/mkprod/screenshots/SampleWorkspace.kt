package com.mkoussa.mkprod.screenshots

import com.mkoussa.mkprod.data.Cloud
import com.mkoussa.mkprod.data.Iso
import com.mkoussa.mkprod.data.MemoryStore
import com.mkoussa.mkprod.data.Session
import com.mkoussa.mkprod.data.TeamMember
import com.mkoussa.mkprod.data.WorkspaceRef
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

/** An in-memory workspace for screenshots: no network, no keystore. */
object SampleWorkspace {
    const val ME = "11111111-0000-4000-8000-000000000001"
    private const val SARA = "11111111-0000-4000-8000-000000000002"
    private const val OMAR = "11111111-0000-4000-8000-000000000003"
    const val WS = "22222222-0000-4000-8000-000000000001"
    const val OPS = "33333333-0000-4000-8000-000000000001"
    private const val MKT = "33333333-0000-4000-8000-000000000002"
    const val LAUNCH = "44444444-0000-4000-8000-000000000001"
    private const val CAMPAIGN = "44444444-0000-4000-8000-000000000003"
    const val TASK = "55555555-0000-4000-8000-000000000001"
    private const val ENTITY = "66666666-0000-4000-8000-000000000001"
    private const val BUDGET = "77777777-0000-4000-8000-000000000001"
    const val CHANNEL = "88888888-0000-4000-8000-000000000001"

    private val st = listOf(
        "99999999-0000-4000-8000-000000000001" to ("To Do" to ("#87909E" to "open")),
        "99999999-0000-4000-8000-000000000002" to ("In Progress" to ("#5B8DEF" to "active")),
        "99999999-0000-4000-8000-000000000003" to ("Review" to ("#F0A33A" to "active")),
        "99999999-0000-4000-8000-000000000004" to ("Complete" to ("#3DBE7A" to "done")),
    )
    private fun statuses() = JSONArray(st.map { (id, v) -> JSONObject().put("id", id).put("name", v.first).put("colorHex", v.second.first).put("kind", v.second.second) })
    private fun days(n: Int) = Iso.format(Date(System.currentTimeMillis() + n * 86_400_000L))
    private var n = 0
    private fun id(prefix: String) = "%s-0000-4000-8000-%012d".format(prefix, ++n)

    val team = listOf(
        TeamMember(ME, "maya@northwind.example", "Maya Haddad", "#7B68EE", "owner", null, true),
        TeamMember(SARA, "sara@northwind.example", "Sara Khalil", "#D6409F", "admin", null, true),
        TeamMember(OMAR, "omar@northwind.example", "Omar Nasser", "#10B981", "member", null, true),
    )

    private fun task(title: String, list: String, status: Int, due: Int?, prio: Int, who: List<String>, details: String = "", id: String = id("aaaaaaaa")) =
        JSONObject().put("id", id).put("listId", list).put("title", title).put("details", details).put("statusId", st[status].first)
            .put("priority", prio).put("assigneeIds", JSONArray(who)).put("watcherIds", JSONArray()).put("tags", JSONArray())
            .apply { if (due != null) put("dueDate", days(due)) }
            .put("recurrence", "none").put("checklists", JSONArray()).put("comments", JSONArray()).put("attachments", JSONArray())
            .put("blockedBy", JSONArray()).put("linkedTaskIds", JSONArray()).put("customValues", JSONArray())
            .put("activity", JSONArray().put(JSONObject().put("id", id("bbbbbbbb")).put("date", days(-3)).put("text", "Maya Haddad created this task")))
            .put("created", days(-3)).put("updated", days(-1)).put("order", n.toDouble()).put("archived", false).put("isMilestone", false)

    private fun order(num: Int, title: String, supplier: String, status: String, items: List<Triple<String, Double, Double>>, by: String) =
        JSONObject().put("id", id("cccccccc")).put("number", num).put("type", "order").put("title", title).put("entityId", ENTITY)
            .put("budgetId", BUDGET).put("lineItemId", "dddddddd-0000-4000-8000-000000000001").put("supplier", supplier).put("supplierEmail", "")
            .put("items", JSONArray(items.map { JSONObject().put("id", id("eeeeeeee")).put("name", it.first).put("qty", it.second).put("unitPrice", it.third) }))
            .put("currency", "AED").put("poNumber", "").put("lpo", "").put("itemCategory", "IT Equipment").put("status", status)
            .put("isUnbudgeted", false).put("requestedBy", by).put("requestedDate", days(-2)).put("trackingNumber", "").put("deliveryNotes", "")
            .put("notes", "").put("history", JSONArray().put(JSONObject().put("id", id("ffffffff")).put("date", days(-2)).put("memberId", by).put("action", "Submitted").put("from", "").put("to", status).put("note", "")))
            .put("updated", days(-2))

    fun data(): Map<String, List<JSONObject>> {
        n = 100
        val detail = task("Finalise launch checklist", LAUNCH, 1, 0, 3, listOf(ME, SARA), "Confirm vendors, print run and the store opening plan with the team before Thursday.", TASK)
        detail.put("checklists", JSONArray().put(JSONObject().put("id", id("abababab")).put("name", "Before launch").put("items", JSONArray()
            .put(JSONObject().put("id", id("acacacac")).put("text", "Signage approved").put("done", true))
            .put(JSONObject().put("id", id("adadadad")).put("text", "Staff rota published").put("done", false)))))
        detail.put("comments", JSONArray().put(JSONObject().put("id", id("aeaeaeae")).put("authorId", SARA).put("text", "Printer confirmed for Wednesday morning.").put("date", days(-1)).put("resolved", false)))
        return mapOf(
            "spaces" to listOf(
                JSONObject().put("id", OPS).put("name", "Operations").put("colorHex", "#7B68EE").put("icon", "square.grid.2x2").put("statuses", statuses()).put("fields", JSONArray()).put("isPrivate", false),
                JSONObject().put("id", MKT).put("name", "Marketing").put("colorHex", "#D6409F").put("icon", "square.grid.2x2").put("statuses", statuses()).put("fields", JSONArray()).put("isPrivate", false),
            ),
            "lists" to listOf(
                JSONObject().put("id", LAUNCH).put("spaceId", OPS).put("name", "Store launch").put("archived", false),
                JSONObject().put("id", "44444444-0000-4000-8000-000000000002").put("spaceId", OPS).put("name", "Facilities").put("archived", false),
                JSONObject().put("id", CAMPAIGN).put("spaceId", MKT).put("name", "Spring campaign").put("archived", false),
            ),
            "tasks" to listOf(
                detail,
                task("Book opening-day photographer", LAUNCH, 0, -1, 2, listOf(ME)),
                task("Order uniforms for new staff", LAUNCH, 0, 4, 1, listOf(OMAR)),
                task("Review floor plan with landlord, including the loading bay and fire exits on the east side", LAUNCH, 2, 2, 4, listOf(ME)),
                task("Set up point-of-sale terminals", LAUNCH, 1, 6, 2, listOf(OMAR)),
                task("Sign cleaning contract", LAUNCH, 3, -4, 0, listOf(SARA)),
                task("Draft spring newsletter", CAMPAIGN, 0, 0, 2, listOf(ME)),
            ),
            "entities" to listOf(JSONObject().put("id", ENTITY).put("name", "Northwind LLC").put("code", "NW").put("approvalLevels", JSONArray(listOf("Requestor", "Manager"))).put("roles", JSONArray())),
            "budgets" to listOf(
                JSONObject().put("id", BUDGET).put("entityId", ENTITY).put("year", 2026).put("category", "IT").put("notes", "")
                    .put("lineItems", JSONArray().put(JSONObject().put("id", "dddddddd-0000-4000-8000-000000000001").put("name", "Hardware").put("allocated", 60000.0).put("notes", ""))
                        .put(JSONObject().put("id", id("dededede")).put("name", "Software").put("allocated", 25000.0).put("notes", ""))).put("created", days(-60)),
                JSONObject().put("id", id("dfdfdfdf")).put("entityId", ENTITY).put("year", 2026).put("category", "Facilities").put("notes", "")
                    .put("lineItems", JSONArray().put(JSONObject().put("id", id("e0e0e0e0")).put("name", "Maintenance").put("allocated", 40000.0).put("notes", ""))).put("created", days(-60)),
            ),
            "orders" to listOf(
                order(1042, "Laptops for the new store team", "TechSource Trading", "Pending Manager", listOf(Triple("Laptop 14\"", 4.0, 4200.0), Triple("Docking station", 4.0, 650.0)), OMAR),
                order(1043, "Barcode scanners", "Retail Systems FZE", "Pending Manager", listOf(Triple("Scanner", 6.0, 890.0)), SARA),
                order(1039, "Office chairs", "Comfort Furniture", "Approved", listOf(Triple("Chair", 10.0, 720.0)), ME),
            ),
            "contracts" to listOf(
                JSONObject().put("id", id("e1e1e1e1")).put("entityId", ENTITY).put("title", "Cleaning services").put("supplier", "Sparkle Facility Services").put("type", "Service")
                    .put("value", 48000.0).put("startDate", days(-300)).put("endDate", days(45)).put("autoRenew", false).put("terminated", false)
                    .put("contact", "Lina").put("email", "").put("phone", "").put("notes", ""),
            ),
            "financeSettings" to listOf(JSONObject().put("id", "00000000-0000-0000-0000-000000000001").put("currency", "AED")),
            "docs" to listOf(
                JSONObject().put("id", id("e2e2e2e2")).put("title", "Store opening runbook").put("body", "# Opening day\n\n- [x] Keys collected\n- [ ] Float counted\n\nDoors open at **9:00**.")
                    .put("icon", "doc.text").put("created", days(-5)).put("updated", days(-1)).put("favorite", false),
            ),
            "channels" to listOf(JSONObject().put("id", CHANNEL).put("name", "general")),
            "messages" to listOf(
                JSONObject().put("id", id("e3e3e3e3")).put("channelId", CHANNEL).put("authorId", SARA).put("text", "Morning! Signage arrives at 10.").put("date", days(0)),
                JSONObject().put("id", id("e4e4e4e4")).put("channelId", CHANNEL).put("authorId", ME).put("text", "Great, I'll be on site.").put("date", days(0)),
            ),
            "inbox" to listOf(
                JSONObject().put("id", id("e5e5e5e5")).put("date", days(0)).put("text", "Omar Nasser submitted order #1042 for approval").put("read", false).put("cleared", false),
                JSONObject().put("id", id("e6e6e6e6")).put("date", days(-1)).put("text", "You were assigned \"Finalise launch checklist\"").put("taskId", TASK).put("read", true).put("cleared", false),
            ),
        )
    }

    val session = Session("offline", ME, "maya@northwind.example", "Maya Haddad", null)
    val workspace = WorkspaceRef(WS, "Northwind", "owner")
    val others = listOf(workspace, WorkspaceRef("22222222-0000-4000-8000-000000000002", "Northwind Procurement", "admin"), WorkspaceRef("22222222-0000-4000-8000-000000000003", "Personal", "owner"))

    fun cloud(open: Boolean = true) = Cloud(MemoryStore(), "test").apply { loadOffline(SampleWorkspace.session, workspace, SampleWorkspace.team, data(), others, open) }
    fun signedOut() = Cloud(MemoryStore(), "test")
}
