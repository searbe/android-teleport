package dev.teleport.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Everything the app remembers, apart from the APKs themselves (see [Store]). */
class Prefs(context: Context) {
    private val p = context.getSharedPreferences("teleport", Context.MODE_PRIVATE)

    /** What I typed for the dev machine: a Tailscale name or address, with an optional port. */
    var server: String
        get() = p.getString("server", "") ?: ""
        set(v) = p.edit().putString("server", v.trim()).apply()

    /** The pairing code from `teleport code`, sent with every request. Letters and digits only. */
    var code: String
        get() = p.getString("code", "") ?: ""
        set(v) = p.edit().putString("code", v.lowercase().filter { it.isLetterOrDigit() }).apply()

    val baseUrl: String?
        get() {
            val s = server.removePrefix("http://").trimEnd('/')
            if (s.isEmpty()) return null
            return "http://" + if (s.substringAfterLast(']').contains(':')) s else "$s:8765"
        }

    var workMode: Boolean
        get() = p.getBoolean("work_mode", false)
        set(v) = p.edit().putBoolean("work_mode", v).apply()

    var askedNotifications: Boolean
        get() = p.getBoolean("asked_notifications", false)
        set(v) = p.edit().putBoolean("asked_notifications", v).apply()

    /** One line for the app's screen: what the last check found. */
    var note: String
        get() = p.getString("note", "") ?: ""
        set(v) = p.edit().putString("note", v).apply()

    /** The dev machine said it is locked to our code. */
    var paired: Boolean
        get() = p.getBoolean("paired", false)
        set(v) = p.edit().putBoolean("paired", v).apply()

    var reachable: Boolean
        get() = p.getBoolean("reachable", false)
        set(v) = p.edit().putBoolean("reachable", v).apply()

    /** The newest build of [pkg] that is downloaded and has been offered for install. */
    fun handled(pkg: String) = p.getString("handled_$pkg", null)
    fun setHandled(pkg: String, id: String) = p.edit().putString("handled_$pkg", id).apply()

    /** A build that failed for good. It isn't tried again until I tap "check now". */
    fun failed(pkg: String) = p.getString("failed_$pkg", null)
    fun setFailed(pkg: String, id: String) = p.edit().putString("failed_$pkg", id).apply()
    fun clearFailed() {
        val e = p.edit()
        p.all.keys.filter { it.startsWith("failed_") }.forEach { e.remove(it) }
        e.apply()
    }

    /** The build whose download I paused. It stays paused until I resume it. */
    var paused: String?
        get() = p.getString("paused", null)
        set(v) = p.edit().putString("paused", v).apply()

    /** Older builds I tapped in the list: download them at the next check. */
    val wanted: Set<String> get() = p.getStringSet("wanted", emptySet())!!.toSet()
    fun want(id: String) = p.edit().putStringSet("wanted", wanted + id).apply()
    fun unwant(id: String) = p.edit().putStringSet("wanted", wanted - id).apply()

    /** Every build the dev machine had at the last check, as the server sent it. */
    var catalog: String
        get() = p.getString("catalog", "[]") ?: "[]"
        set(v) = p.edit().putString("catalog", v).apply()

    /** The build of [pkg] Teleport installed last. */
    fun installedId(pkg: String) = p.getString("installed_$pkg", null)
    fun setInstalled(pkg: String, id: String) {
        p.edit().putString("installed_$pkg", id).apply()
        setState(id, "installed")
    }

    /** The build I've already been asked about going over budget for, so I'm asked once. */
    var heldAsked: String?
        get() = p.getString("held_asked", null)
        set(v) = p.edit().putString("held_asked", v).apply()

    // --- the cellular budget (docs/specs/cellular-budget.md)

    var allowanceMb: Int
        get() = p.getInt("allowance_mb", 700)
        set(v) = p.edit().putInt("allowance_mb", v.coerceAtLeast(0)).apply()

    private fun rollDay() {
        val today = LocalDate.now().toString()
        if (p.getString("budget_day", null) != today) {
            p.edit().putString("budget_day", today).putLong("budget_used", 0).putLong("budget_extra", 0).apply()
        }
    }

    val usedToday: Long get() { rollDay(); return p.getLong("budget_used", 0) }
    val allowanceToday: Long get() { rollDay(); return allowanceMb * MB + p.getLong("budget_extra", 0) }
    fun addUsed(bytes: Long) = synchronized(LOCK) {   // several connections count at once
        rollDay()
        p.edit().putLong("budget_used", p.getLong("budget_used", 0) + bytes).apply()
    }
    fun allowMore() { rollDay(); p.edit().putLong("budget_extra", p.getLong("budget_extra", 0) + EXTRA_MB * MB).apply() }

    // --- recent builds, newest first, for the app's screen

    fun recent(): List<JSONObject> {
        val a = JSONArray(p.getString("recent", "[]"))
        return (0 until a.length()).map { a.getJSONObject(it) }
    }

    fun record(build: JSONObject, state: String) {
        val id = build.getString("id")
        val entry = JSONObject().apply {
            put("id", id)
            put("package", build.getString("package"))
            put("label", build.optString("label"))
            put("message", build.optString("message"))
            put("version_code", build.optInt("version_code"))
            put("state", state)
            put("time", System.currentTimeMillis())
        }
        val rest = recent().filter { it.getString("id") != id }
        p.edit().putString("recent", JSONArray((listOf(entry) + rest).take(40)).toString()).apply()
    }

    fun setState(id: String, state: String) {
        recent().firstOrNull { it.getString("id") == id }?.let { record(it, state) }
    }

    companion object {
        const val MB = 1_000_000L
        const val EXTRA_MB = 700
        private val LOCK = Any()
    }
}
