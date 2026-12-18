package com.mkoussa.mkprod.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/** Dates on the wire: ISO 8601 in UTC without fractions, as Swift's JSONEncoder writes them. */
object Iso {
    private fun fmt(p: String) = SimpleDateFormat(p, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    fun format(d: Date): String = fmt("yyyy-MM-dd'T'HH:mm:ss'Z'").format(d)
    fun now(): String = format(Date())
    fun parse(s: String?): Date? {
        if (s.isNullOrEmpty()) return null
        for (p in listOf("yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd")) {
            try { return fmt(p).parse(s) } catch (_: Exception) {}
        }
        return null
    }
}

fun newId(): String = UUID.randomUUID().toString().uppercase(Locale.ROOT)

fun JSONObject.str(key: String): String = if (isNull(key)) "" else optString(key, "")
fun JSONObject.strOrNull(key: String): String? = if (!has(key) || isNull(key)) null else optString(key)
fun JSONObject.date(key: String): Date? = Iso.parse(strOrNull(key))
fun JSONObject.num(key: String): Double = optDouble(key, 0.0).let { if (it.isNaN()) 0.0 else it }
fun JSONObject.arr(key: String): JSONArray = optJSONArray(key) ?: JSONArray()
fun JSONObject.objects(key: String): List<JSONObject> = arr(key).let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }
fun JSONObject.strings(key: String): List<String> = arr(key).let { a -> (0 until a.length()).map { a.optString(it) } }

/** Sets or removes (null) a key; Swift omits nil optionals, so do we. */
fun JSONObject.setOrRemove(key: String, value: Any?): JSONObject { if (value == null) remove(key) else put(key, value); return this }

fun JSONObject.copy(): JSONObject = JSONObject(toString())

fun jsonArrayOf(items: List<Any>): JSONArray = JSONArray().also { a -> items.forEach { a.put(it) } }

/**
 * Three-way merge of one object, as SyncKind.merge in the Mac app: fields changed locally keep
 * the local value, others take the remote value; arrays of objects with ids merge item by item.
 */
object Merge {
    fun merge(base: JSONObject?, local: JSONObject, remote: JSONObject): JSONObject = objects(base ?: JSONObject(), local, remote)

    private fun same(a: Any?, b: Any?): Boolean = when {
        a == null && b == null -> true
        a == null || b == null -> false
        a is JSONObject || a is JSONArray -> a.toString() == b?.toString()
        a is Number && b is Number -> a.toDouble() == b.toDouble()
        else -> a == b
    }

    private fun idArray(a: Any?): List<JSONObject>? {
        val arr = a as? JSONArray ?: return null
        val out = (0 until arr.length()).map { arr.opt(it) as? JSONObject ?: return null }
        return if (out.all { it.has("id") }) out else null
    }

    private fun objects(base: JSONObject, local: JSONObject, remote: JSONObject): JSONObject {
        val out = JSONObject(remote.toString())
        val keys = (local.keys().asSequence() + remote.keys().asSequence()).toSet()
        for (k in keys) {
            val lv = local.opt(k); val rv = remote.opt(k); val bv = base.opt(k)
            val la = idArray(lv); val ra = idArray(rv)
            if (la != null && ra != null) {
                out.put(k, arrays(idArray(bv) ?: emptyList(), la, ra))
            } else if (!same(lv, bv)) {
                if (lv == null) out.remove(k) else out.put(k, lv)
            }
        }
        return out
    }

    private fun arrays(base: List<JSONObject>, local: List<JSONObject>, remote: List<JSONObject>): JSONArray {
        fun key(o: JSONObject) = o.opt("id").toString()
        val b = base.associateBy(::key); val l = local.associateBy(::key); val r = remote.associateBy(::key)
        val out = JSONArray()
        val seen = HashSet<String>()
        for (item in remote + local) {
            val k = key(item)
            if (!seen.add(k)) continue
            val lo = l[k]; val ro = r[k]; val inBase = b.containsKey(k)
            when {
                lo != null && ro != null -> out.put(objects(b[k] ?: JSONObject(), lo, ro))
                lo != null -> if (!inBase) out.put(lo)
                ro != null -> if (!inBase) out.put(ro)
            }
        }
        return out
    }
}
