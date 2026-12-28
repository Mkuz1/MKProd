package com.mkoussa.mkprod.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mkoussa.mkprod.crypto.E2E
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

data class Session(val token: String, val userId: String, val email: String, val name: String, val publicKey: String?)
data class WorkspaceRef(val id: String, val name: String, val role: String)
data class TeamMember(val id: String, val email: String, val name: String, val color: String, val role: String, val publicKey: String?, val hasKey: Boolean)

sealed class SyncStatus {
    data object Off : SyncStatus()
    data object Syncing : SyncStatus()
    data class Synced(val at: Long) : SyncStatus()
    data class Error(val message: String) : SyncStatus()
}

/** Thrown by signIn when the account wants the authenticator code. */
class MfaRequired : Exception("Enter the 6-digit code from your authenticator app.")

/**
 * Account, keys and the shared workspace, synced with the MK Prod server exactly as the Mac app
 * does it (Sources/MKProd/CloudClient.swift and CloudSync.swift): every object is one row,
 * end-to-end encrypted with the workspace key (AAD "<ws>|<kind>|<id>"), personal rows (inbox,
 * reminders, private views) with the person's own key. Objects are kept as raw JSON, so fields
 * this app doesn't show survive edits untouched.
 */
class Cloud(private val vault: SecureStore, userAgent: String) {
    val api = Api(userAgent = userAgent)
    private val scope = CoroutineScope(Dispatchers.Main)
    private val mutex = Mutex()

    var session by mutableStateOf<Session?>(null); private set
    private var keyPair: E2E.KeyPair? = null
    var workspaces by mutableStateOf<List<WorkspaceRef>>(emptyList()); private set
    var workspaceId by mutableStateOf<String?>(null); private set
    var workspaceName by mutableStateOf(""); private set
    var role by mutableStateOf("member"); private set
    var team by mutableStateOf<List<TeamMember>>(emptyList()); private set
    var status by mutableStateOf<SyncStatus>(SyncStatus.Off); private set
    var needsEmailVerification by mutableStateOf(false); private set
    var newRecoveryCode by mutableStateOf<String?>(null)
    /** Bumped whenever records change, so Compose re-reads them. */
    var revision by mutableIntStateOf(0); private set

    val isSignedIn get() = session != null && keyPair != null
    val canWrite get() = role != "viewer"
    val isAdmin get() = role == "owner" || role == "admin"
    val me get() = session?.userId ?: ""

    // Workspace state
    private var cursor = 0L
    private var keyVersion = 0
    private val keys = HashMap<Int, ByteArray>()
    private val records = HashMap<String, LinkedHashMap<String, JSONObject>>()
    private val lastSynced = HashMap<String, String>()
    private val dirty = LinkedHashSet<String>()
    private val deleted = LinkedHashSet<String>()
    private var pendingMfa: Triple<String, ByteArray, String>? = null
    private var loop: Job? = null
    private var lastActivity = 0L

    init {
        api.onUnauthorized = { scope.launch { clearSession() } }
        vault.get("session")?.let { raw ->
            try {
                val o = JSONObject(String(raw))
                val s = Session(o.getString("token"), o.getString("userId"), o.str("email"), o.str("name"), o.strOrNull("publicKey"))
                keyPair = E2E.KeyPair(E2E.unb64(o.getString("privateKey")))
                session = s
                api.token = s.token
                workspaceId = o.strOrNull("workspaceId")
                workspaceId?.let { loadWorkspace(it) }
            } catch (_: Exception) { vault.delete("session") }
        }
    }

    /** Set by [loadOffline]: no request leaves the app. */
    private var offline = false

    /**
     * Loads a signed-in session and a workspace from memory, without the network (screenshots, previews).
     * Nothing syncs: [start] is never called and [put] is not used.
     */
    fun loadOffline(session: Session, ws: WorkspaceRef, members: List<TeamMember>, data: Map<String, List<JSONObject>>, others: List<WorkspaceRef> = listOf(ws), open: Boolean = true) {
        offline = true
        this.session = session
        keyPair = E2E.KeyPair(com.mkoussa.mkprod.crypto.P256.newPrivateKey())
        workspaces = others
        if (open) {
            workspaceId = ws.id; workspaceName = ws.name; role = ws.role
            team = members
            data.forEach { (kind, list) -> records[kind] = LinkedHashMap(list.associateBy { it.getString("id").uppercase(Locale.ROOT) }) }
            status = SyncStatus.Synced(System.currentTimeMillis())
        }
        revision++
    }

    // MARK: - Records

    fun all(kind: String): List<JSONObject> = records[kind]?.values?.toList() ?: emptyList()
    fun get(kind: String, id: String?): JSONObject? = id?.let { records[kind]?.get(it.uppercase(Locale.ROOT)) }

    /** Saves a local edit (or a new object); it syncs within a second. */
    fun put(kind: String, obj: JSONObject) {
        val id = obj.getString("id").uppercase(Locale.ROOT)
        obj.put("id", id)
        records.getOrPut(kind) { LinkedHashMap() }[id] = obj
        dirty.add("$kind/$id"); deleted.remove("$kind/$id")
        changed()
    }

    fun remove(kind: String, id: String) {
        val k = "$kind/${id.uppercase(Locale.ROOT)}"
        records[kind]?.remove(id.uppercase(Locale.ROOT))
        dirty.remove(k)
        if (lastSynced.containsKey(k)) deleted.add(k)
        changed()
    }

    private fun changed() {
        revision++
        lastActivity = System.currentTimeMillis()
        scope.launch { delay(800); sync() }
    }

    // MARK: - Account

    suspend fun signIn(email: String, password: String) {
        val e = email.trim().lowercase(Locale.ROOT)
        val pk = withContext(Dispatchers.Default) { E2E.passwordKeys(e, password) }
        val body = JSONObject().put("email", e).put("authKey", pk.authKey).put("wantToken", true)
        val obj = try {
            api.call("POST", "/api/auth/login", body, auth = false)
        } catch (err: ApiError) {
            if (err.status != 409) throw err
            // Account from before client-side encryption: prove the password once, then upgrade.
            api.call("POST", "/api/auth/login", JSONObject(body.toString()).put("password", password), auth = false)
        }
        if (obj.optBoolean("mfa") && obj.has("mfaToken")) {
            pendingMfa = Triple(obj.getString("mfaToken"), pk.kek, e)
            throw MfaRequired()
        }
        finishAuth(obj, pk.kek, e)
    }

    suspend fun completeMfa(code: String) {
        val p = pendingMfa ?: throw ApiError("Sign in first.")
        api.token = p.first
        try {
            val obj = api.call("POST", "/api/auth/mfa", JSONObject().put("code", code.trim()).put("wantToken", true))
            pendingMfa = null
            finishAuth(obj, p.second, p.third)
        } catch (e: Exception) {
            api.token = null
            throw e
        }
    }

    suspend fun signUp(email: String, password: String, name: String) {
        val e = email.trim().lowercase(Locale.ROOT)
        val (pk, pair, enc) = withContext(Dispatchers.Default) {
            val pk = E2E.passwordKeys(e, password)
            val (pair, enc) = E2E.newKeyPair(pk.kek)
            Triple(pk, pair, enc)
        }
        val obj = api.call("POST", "/api/auth/signup", JSONObject().put("email", e).put("name", name).put("authKey", pk.authKey)
            .put("publicKey", pair.publicKey).put("encPrivateKey", enc).put("wantToken", true), auth = false)
        finishAuth(obj, pk.kek, e)
    }

    suspend fun recover(email: String, code: String, newPassword: String) {
        val e = email.trim().lowercase(Locale.ROOT)
        val rk = withContext(Dispatchers.Default) { E2E.recoveryKeys(e, code) }
        val start = api.call("POST", "/api/auth/recover", JSONObject().put("email", e).put("recAuth", rk.authKey), auth = false)
        val pair = E2E.unlock(rk.kek, start.getString("encPrivateKeyRec"))
        val pk = withContext(Dispatchers.Default) { E2E.passwordKeys(e, newPassword) }
        api.token = start.getString("token")
        val obj = api.call("POST", "/api/auth/recover/finish", JSONObject().put("newAuthKey", pk.authKey)
            .put("encPrivateKey", E2E.sealPrivateKey(pair, pk.kek)).put("wantToken", true))
        finishAuth(obj, pk.kek, e)
    }

    suspend fun verifyEmail(code: String) {
        api.call("POST", "/api/auth/verify", JSONObject().put("code", code.trim()))
        needsEmailVerification = false
    }

    suspend fun resendVerification() { api.call("POST", "/api/auth/verify/resend", JSONObject()) }

    private suspend fun finishAuth(obj: JSONObject, kek: ByteArray, email: String) {
        val token = obj.optString("token").ifEmpty { throw ApiError("Unexpected sign-in response from the server.") }
        val user = obj.optJSONObject("user") ?: throw ApiError("Unexpected sign-in response from the server.")
        var s = Session(token, user.getString("id").uppercase(Locale.ROOT), user.str("email").ifEmpty { email }, user.str("name"), user.strOrNull("publicKey"))
        api.token = token
        val pair: E2E.KeyPair
        val enc = user.strOrNull("encPrivateKey")
        if (enc != null && s.publicKey != null) {
            pair = try { E2E.unlock(kek, enc) } catch (e: Exception) { throw ApiError("Could not unlock your encryption keys with this password.") }
        } else {
            val (p, encNew) = withContext(Dispatchers.Default) { E2E.newKeyPair(kek) }
            api.call("PUT", "/api/me/keys", JSONObject().put("publicKey", p.publicKey).put("encPrivateKey", encNew))
            s = s.copy(publicKey = p.publicKey)
            pair = p
        }
        val me = api.call("GET", "/api/me")
        val meUser = me.optJSONObject("user")
        needsEmailVerification = obj.optBoolean("needsVerification") || (meUser?.has("emailVerified") == true && !meUser.optBoolean("emailVerified"))
        if (meUser?.optBoolean("hasRecovery") != true) {
            val code = E2E.newRecoveryCode()
            val rk = withContext(Dispatchers.Default) { E2E.recoveryKeys(s.email, code) }
            api.call("PUT", "/api/me/recovery", JSONObject().put("recAuth", rk.authKey).put("encPrivateKeyRec", E2E.sealPrivateKey(pair, rk.kek)))
            newRecoveryCode = code
        }
        keyPair = pair
        session = s
        saveSession()
        applyWorkspaceList(me)
    }

    /** Deletes the account on the server (password re-checked there). Workspaces where this person is the only
     *  member go too; owning a workspace with other members is refused (409, message shown as is). */
    suspend fun deleteAccount(password: String) {
        val s = session ?: throw IllegalStateException("Not signed in.")
        val pk = withContext(Dispatchers.Default) { E2E.passwordKeys(s.email, password) }
        api.call("DELETE", "/api/me", JSONObject().put("authKey", pk.authKey))
        clearSession()
    }

    fun signOut() {
        scope.launch {
            try { api.call("POST", "/api/auth/logout", JSONObject()) } catch (_: Exception) {}
            clearSession()
        }
    }

    private fun clearSession() {
        loop?.cancel()
        session = null; keyPair = null; pendingMfa = null; api.token = null
        needsEmailVerification = false
        workspaceId = null; workspaces = emptyList(); team = emptyList()
        resetWorkspaceState()
        vault.deleteAll()
        status = SyncStatus.Off
    }

    private fun saveSession() {
        val s = session ?: return
        val pair = keyPair ?: return
        val o = JSONObject().put("token", s.token).put("userId", s.userId).put("email", s.email).put("name", s.name)
            .setOrRemove("publicKey", s.publicKey).put("privateKey", E2E.b64(pair.privateKey)).setOrRemove("workspaceId", workspaceId)
        vault.put("session", o.toString().toByteArray())
    }

    suspend fun refreshWorkspaces() { if (offline) return; applyWorkspaceList(api.call("GET", "/api/me")) }

    private fun applyWorkspaceList(me: JSONObject) {
        workspaces = me.objects("workspaces").map { WorkspaceRef(it.getString("id").uppercase(Locale.ROOT), it.str("name").ifEmpty { "Workspace" }, it.str("role").ifEmpty { "member" }) }
    }

    suspend fun acceptInvite(code: String) {
        api.call("POST", "/api/invites/accept", JSONObject().put("code", code.trim()))
        refreshWorkspaces()
    }

    suspend fun createWorkspace(name: String) {
        val obj = api.call("POST", "/api/workspaces", JSONObject().put("name", name))
        val id = obj.getString("id").uppercase(Locale.ROOT)
        refreshWorkspaces()
        open(WorkspaceRef(id, name, "owner"))
        // A first space and list, like the Mac app.
        val space = JSONObject().put("id", newId()).put("name", "Team").put("colorHex", "#7B68EE").put("icon", "square.grid.2x2")
            .put("statuses", Defaults.statuses()).put("fields", JSONArray()).put("isPrivate", false)
        put("spaces", space)
        put("lists", JSONObject().put("id", newId()).put("spaceId", space.getString("id")).put("name", "Tasks").put("archived", false))
    }

    // MARK: - Workspace

    fun open(ws: WorkspaceRef) {
        if (ws.id == workspaceId) return
        saveWorkspace()
        resetWorkspaceState()
        workspaceId = ws.id
        workspaceName = ws.name
        role = ws.role
        loadWorkspace(ws.id)
        saveSession()
        revision++
        start()
    }

    fun closeWorkspace() {
        saveWorkspace()
        loop?.cancel()
        workspaceId = null
        resetWorkspaceState()
        saveSession()
        revision++
        status = SyncStatus.Off
    }

    private fun resetWorkspaceState() {
        cursor = 0; keyVersion = 0; keys.clear(); records.clear(); lastSynced.clear(); dirty.clear(); deleted.clear()
        team = emptyList(); workspaceName = ""
    }

    private fun loadWorkspace(id: String) {
        val raw = vault.get("ws-$id") ?: return
        try {
            val o = JSONObject(String(raw))
            cursor = o.optLong("cursor"); keyVersion = o.optInt("keyVersion")
            workspaceName = o.str("name"); role = o.str("role").ifEmpty { role }
            o.optJSONObject("keys")?.let { k -> k.keys().forEach { v -> keys[v.toInt()] = E2E.unb64(k.getString(v)) } }
            o.optJSONObject("records")?.let { r -> r.keys().forEach { kind -> val m = LinkedHashMap<String, JSONObject>(); val a = r.getJSONArray(kind); for (i in 0 until a.length()) a.getJSONObject(i).let { m[it.getString("id").uppercase(Locale.ROOT)] = it }; records[kind] = m } }
            o.optJSONObject("lastSynced")?.let { l -> l.keys().forEach { lastSynced[it] = l.getString(it) } }
            o.optJSONArray("dirty")?.let { a -> for (i in 0 until a.length()) dirty.add(a.getString(i)) }
            o.optJSONArray("deleted")?.let { a -> for (i in 0 until a.length()) deleted.add(a.getString(i)) }
            team = o.objects("team").map(::member)
        } catch (_: Exception) { resetWorkspaceState() }
    }

    private fun saveWorkspace() {
        val id = workspaceId ?: return
        val r = JSONObject(); records.forEach { (k, m) -> r.put(k, JSONArray(m.values.toList())) }
        val k = JSONObject(); keys.forEach { (v, raw) -> k.put(v.toString(), E2E.b64(raw)) }
        val o = JSONObject().put("cursor", cursor).put("keyVersion", keyVersion).put("name", workspaceName).put("role", role)
            .put("keys", k).put("records", r).put("lastSynced", JSONObject(lastSynced as Map<*, *>))
            .put("dirty", JSONArray(dirty.toList())).put("deleted", JSONArray(deleted.toList()))
            .put("team", JSONArray(team.map { JSONObject().put("id", it.id).put("email", it.email).put("name", it.name).put("color", it.color).put("role", it.role).setOrRemove("publicKey", it.publicKey).put("hasKey", it.hasKey) }))
        vault.put("ws-$id", o.toString().toByteArray())
    }

    /** Syncs every 2 s while things are changing, every 6 s when quiet, while the app is open. */
    fun start() {
        loop?.cancel()
        if (workspaceId == null || !isSignedIn) return
        loop = scope.launch {
            while (isActive) {
                sync()
                delay(if (System.currentTimeMillis() - lastActivity < 60_000) 2_000 else 6_000)
            }
        }
    }

    fun stop() { loop?.cancel(); saveWorkspace() }

    // MARK: - Sync

    private val wsPath get() = "/api/workspaces/$workspaceId"

    suspend fun sync() {
        if (offline || workspaceId == null || !isSignedIn) return
        if (mutex.isLocked) return
        mutex.withLock {
            val ws = workspaceId ?: return
            if (status !is SyncStatus.Synced) status = SyncStatus.Syncing
            try {
                while (exchange(JSONArray(), emptyList())) { if (workspaceId != ws) return }
                if (keyVersion == 0 && isAdmin) startNewKeyVersion()
                if (keyVersion > 0 && keys[keyVersion] == null) {
                    status = SyncStatus.Error("Waiting for a teammate to share the encryption key with you.")
                    saveWorkspace(); return
                }
                try { shareKeys() } catch (_: Exception) {}
                if (canWrite) push() else revertLocalEdits()
                saveWorkspace()
                status = SyncStatus.Synced(System.currentTimeMillis())
            } catch (e: ApiError) {
                if (e.status == 403 && e.message?.contains("not a member") == true) {
                    closeWorkspace(); status = SyncStatus.Error("You no longer have access to this workspace.")
                } else status = SyncStatus.Error(e.message ?: "Sync failed")
            } catch (e: Exception) {
                status = SyncStatus.Error(e.message ?: "Sync failed")
            }
        }
    }

    private suspend fun push() {
        val ws = UUID.fromString(workspaceId ?: return)
        val wsKey = keys[keyVersion]
        val personal = keyPair?.let { E2E.personalKey(it) }
        val batch = JSONArray()
        val sent = ArrayList<Pair<String, String?>>()
        var size = 0
        suspend fun flush() { if (batch.length() > 0) { exchange(batch, sent.toList()); while (batch.length() > 0) batch.remove(0); sent.clear(); size = 0 } }
        for (key in dirty.toList()) {
            val (kind, id) = key.split("/").let { it[0] to it[1] }
            val obj = records[kind]?.get(id) ?: continue
            val plain = obj.toString()
            val isPersonal = kind in PERSONAL
            val data: Any = when {
                isPersonal -> JSONObject().put("enc", E2E.encryptRecord(plain.toByteArray(), personal ?: continue, ws, kind, id)).put("v", keyVersion).put("p", 1)
                keyVersion > 0 -> JSONObject().put("enc", E2E.encryptRecord(plain.toByteArray(), wsKey ?: continue, ws, kind, id)).put("v", keyVersion)
                else -> JSONObject(plain)
            }
            if (batch.length() > 0 && size + plain.length > 1_200_000) flush()
            batch.put(JSONObject().put("kind", kind).put("id", id).put("data", data).put("deleted", false))
            sent.add(key to plain); size += plain.length
        }
        for (key in deleted.toList()) {
            val (kind, id) = key.split("/").let { it[0] to it[1] }
            batch.put(JSONObject().put("kind", kind).put("id", id).put("deleted", true))
            sent.add(key to null)
        }
        flush()
    }

    /** One POST /sync round trip. Returns true when the server has more rows to send. */
    private suspend fun exchange(push: JSONArray, sent: List<Pair<String, String?>>): Boolean {
        // A 409 means the key was rotated: the next pull brings the new version and the push is retried.
        val obj = api.call("POST", "$wsPath/sync", JSONObject().put("cursor", cursor).put("push", push).put("strict", true).put("viewing", "").put("client", "android"))
        // Rows a teammate changed first: not stored. They stay dirty, are merged below, and go out with the next sync.
        val refused = obj.objects("conflicts").map { "${it.str("kind")}/${it.str("id").uppercase(Locale.ROOT)}" }.toSet()
        if (refused.isNotEmpty()) lastActivity = System.currentTimeMillis()
        for ((key, plain) in sent) {
            if (key in refused) continue
            if (plain == null) { deleted.remove(key); lastSynced.remove(key); continue }
            lastSynced[key] = plain
            val (kind, id) = key.split("/").let { it[0] to it[1] }
            if (records[kind]?.get(id)?.toString() == plain) dirty.remove(key)
        }
        role = obj.optString("role", role)
        val v = obj.optInt("keyVersion", keyVersion)
        if (v > keyVersion) keyVersion = v
        unlockKeys(obj.objects("myKeys"))
        team = obj.objects("members").map(::member).ifEmpty { team }
        val rows = decrypt(obj.objects("records")) ?: return false
        apply(rows)
        cursor = maxOf(cursor, obj.optLong("cursor", cursor))
        return obj.optBoolean("more")
    }

    private fun member(r: JSONObject) = TeamMember(
        r.str("id").uppercase(Locale.ROOT), r.str("email"), r.str("name").ifEmpty { r.str("email") }, r.str("color").ifEmpty { "#7B68EE" },
        r.str("role").ifEmpty { "member" }, r.strOrNull("publicKey"), r.optBoolean("hasKey") || r.optInt("hasKey") == 1,
    )

    private fun apply(rows: List<JSONObject>) {
        if (rows.isEmpty()) return
        lastActivity = System.currentTimeMillis()
        for (r in rows) {
            val kind = r.str("kind"); val id = r.str("id").uppercase(Locale.ROOT)
            if (kind.isEmpty() || id.isEmpty()) continue
            val key = "$kind/$id"
            val map = records.getOrPut(kind) { LinkedHashMap() }
            if (r.optBoolean("deleted")) { map.remove(id); lastSynced.remove(key); dirty.remove(key); continue }
            val remote = r.optJSONObject("data") ?: continue
            if (key in dirty) {
                val local = map[id]
                val base = lastSynced[key]?.let { JSONObject(it) }
                if (local != null) map[id] = Merge.merge(base, local, remote)
            } else {
                map[id] = remote
            }
            lastSynced[key] = remote.toString()
        }
        revision++
    }

    // MARK: - Keys

    private fun unlockKeys(mine: List<JSONObject>) {
        val pair = keyPair ?: return
        val ws = UUID.fromString(workspaceId ?: return); val uid = UUID.fromString(me)
        for (w in mine) {
            val v = w.optInt("version"); if (keys.containsKey(v)) continue
            try { keys[v] = E2E.unwrap(w.getString("wrapped"), pair, ws, uid, v) } catch (_: Exception) {}
        }
    }

    /** Decrypted rows, or null when a row needs the current key and we don't have it yet. */
    private fun decrypt(rows: List<JSONObject>): List<JSONObject>? {
        val ws = UUID.fromString(workspaceId ?: return rows)
        val out = ArrayList<JSONObject>()
        for (r in rows) {
            val d = r.optJSONObject("data")
            if (r.optBoolean("deleted") || d == null || !d.has("enc")) { out.add(r); continue }
            val kind = r.str("kind"); val id = r.str("id"); val v = d.optInt("v")
            if (d.has("p")) {
                // A personal row: ours decrypts with our own key; teammates' are skipped.
                val pair = keyPair ?: continue
                try { r.put("data", JSONObject(String(E2E.decryptRecord(d.getString("enc"), E2E.personalKey(pair), ws, kind, id)))); out.add(r) } catch (_: Exception) {}
                continue
            }
            val raw = keys[v] ?: if (v >= keyVersion) return null else continue
            try { r.put("data", JSONObject(String(E2E.decryptRecord(d.getString("enc"), raw, ws, kind, id)))); out.add(r) } catch (_: Exception) {}
        }
        return out
    }

    private suspend fun shareKeys() {
        val raw = keys[keyVersion] ?: return
        if (!canWrite) return
        val ws = UUID.fromString(workspaceId ?: return)
        val needs = team.filter { it.publicKey != null && !it.hasKey && it.id != me }
        if (needs.isEmpty()) return
        val wraps = JSONArray(needs.map { JSONObject().put("userId", it.id).put("wrapped", E2E.wrap(raw, it.publicKey!!, ws, UUID.fromString(it.id), keyVersion)) })
        api.call("POST", "$wsPath/keys", JSONObject().put("version", keyVersion).put("wraps", wraps))
    }

    /** First encryption of a workspace (an owner or admin opening it); everything is re-pushed encrypted. */
    private suspend fun startNewKeyVersion() {
        val pair = keyPair ?: return
        val ws = UUID.fromString(workspaceId ?: return)
        val version = keyVersion + 1
        val raw = E2E.randomBytes(32)
        val recipients = team.mapNotNull { m -> m.publicKey?.let { m.id to it } }.toMutableList()
        if (recipients.none { it.first == me }) recipients.add(me to pair.publicKey)
        val wraps = JSONArray(recipients.map { (id, pub) -> JSONObject().put("userId", id).put("wrapped", E2E.wrap(raw, pub, ws, UUID.fromString(id), version)) })
        api.call("POST", "$wsPath/keys", JSONObject().put("version", version).put("wraps", wraps))
        keys[version] = raw
        keyVersion = version
        records.forEach { (kind, m) -> m.keys.forEach { dirty.add("$kind/$it") } }
    }

    private fun revertLocalEdits() {
        if (dirty.isEmpty() && deleted.isEmpty()) return
        for (key in dirty + deleted) {
            val (kind, id) = key.split("/").let { it[0] to it[1] }
            val m = records.getOrPut(kind) { LinkedHashMap() }
            val synced = lastSynced[key]
            if (synced == null) m.remove(id) else m[id] = JSONObject(synced)
        }
        dirty.clear(); deleted.clear(); revision++
    }

    companion object {
        val PERSONAL = setOf("inbox", "reminders", "privateViews")
    }
}

object Defaults {
    fun statuses(): JSONArray = JSONArray(listOf(
        status("To Do", "#87909E", "open"), status("In Progress", "#5B8DEF", "active"),
        status("Review", "#F0A33A", "active"), status("Complete", "#3DBE7A", "done"),
    ))
    private fun status(name: String, color: String, kind: String) = JSONObject().put("id", newId()).put("name", name).put("colorHex", color).put("kind", kind)
}
