package com.mkoussa.mkprod

import com.mkoussa.mkprod.crypto.E2E
import com.mkoussa.mkprod.data.Api
import com.mkoussa.mkprod.data.objects
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.UUID

/**
 * Read-only check against the live server: sign in, unlock the private key, unwrap the
 * workspace key and decrypt pulled records. Runs only with MKPROD_TEST_EMAIL / MKPROD_TEST_PASSWORD set.
 */
class LiveServerTest {
    @Test fun signInAndDecrypt() = runBlocking {
        val email = System.getenv("MKPROD_TEST_EMAIL"); val password = System.getenv("MKPROD_TEST_PASSWORD")
        assumeTrue(email != null && password != null)
        val api = Api(userAgent = "MK-Prod-App test (Android)")
        val pk = E2E.passwordKeys(email!!, password!!)
        val login = api.call("POST", "/api/auth/login", JSONObject().put("email", email.lowercase()).put("authKey", pk.authKey).put("wantToken", true), auth = false)
        api.token = login.getString("token")
        try {
            val user = login.getJSONObject("user")
            val pair = E2E.unlock(pk.kek, user.getString("encPrivateKey"))
            check(pair.publicKey == user.getString("publicKey")) { "derived public key differs from the server's" }
            println("unlocked key, fingerprint ${E2E.fingerprint(pair.publicKey)}")
            val me = api.call("GET", "/api/me")
            val uid = UUID.fromString(user.getString("id"))
            for (ws in me.objects("workspaces")) {
                val wsId = UUID.fromString(ws.getString("id"))
                val sync = api.call("POST", "/api/workspaces/${ws.getString("id")}/sync", JSONObject().put("cursor", 0).put("push", JSONArray()).put("viewing", "").put("client", "test"))
                val keys = sync.objects("myKeys").associate { it.getInt("version") to E2E.unwrap(it.getString("wrapped"), pair, wsId, uid, it.getInt("version")) }
                var ok = 0; var personal = 0; var failed = 0
                for (r in sync.objects("records")) {
                    val d = r.optJSONObject("data") ?: continue
                    if (!d.has("enc")) continue
                    try {
                        val key = if (d.has("p")) E2E.personalKey(pair) else keys.getValue(d.getInt("v"))
                        JSONObject(String(E2E.decryptRecord(d.getString("enc"), key, wsId, r.getString("kind"), r.getString("id"))))
                        if (d.has("p")) personal++ else ok++
                    } catch (e: Exception) { failed++ }
                }
                println("workspace '${ws.optString("name")}': keyVersion=${sync.optInt("keyVersion")} keys=${keys.keys} records=${sync.objects("records").size} decrypted=$ok personal=$personal failed=$failed")
            }
        } finally {
            try { api.call("POST", "/api/auth/logout", JSONObject()) } catch (_: Exception) {}
        }
    }
}
