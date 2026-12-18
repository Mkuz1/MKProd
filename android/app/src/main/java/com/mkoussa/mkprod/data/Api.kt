package com.mkoussa.mkprod.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class ApiError(message: String, val status: Int = 0) : Exception(message)

/** Client for the MK Prod Worker API (web/worker/index.ts), the same server the Mac app and website use. */
class Api(var baseUrl: String = DEFAULT_SERVER, private val userAgent: String = "MK-Prod-App (Android)") {
    var token: String? = null
    /** Called when the server says the session is no longer valid. */
    var onUnauthorized: (() -> Unit)? = null

    suspend fun call(method: String, path: String, body: JSONObject? = null, auth: Boolean = true): JSONObject = withContext(Dispatchers.IO) {
        val conn = URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 15_000
            conn.readTimeout = 25_000
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", userAgent)
            if (auth) {
                val t = token ?: throw ApiError("Not signed in.")
                conn.setRequestProperty("Authorization", "Bearer $t")
            }
            if (body != null) {
                conn.doOutput = true
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            val obj = try { if (text.isBlank()) JSONObject() else JSONObject(text) } catch (e: Exception) { JSONObject() }
            if (code !in 200..299) {
                if (code == 401 && auth) onUnauthorized?.invoke()
                throw ApiError(obj.optString("error").ifEmpty { "Server returned HTTP $code." }, code)
            }
            obj
        } catch (e: ApiError) {
            throw e
        } catch (e: java.io.IOException) {
            throw ApiError("Can't reach the MK Prod server. Check your connection.")
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val DEFAULT_SERVER = "https://mkprod.mk-uz02.workers.dev"
    }
}
