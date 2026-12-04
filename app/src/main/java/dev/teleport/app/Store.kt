package dev.teleport.app

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * The APKs kept on the phone, each with its manifest, so a new build only needs the chunks these
 * don't hold. The phone never chunks: a manifest says where each chunk sits in its APK.
 */
class Store(context: Context) {
    private val root = File(context.filesDir, "builds")

    private fun dir(pkg: String) = File(root, pkg.replace(Regex("[^A-Za-z0-9._]"), "_")).apply { mkdirs() }
    fun apk(pkg: String, id: String) = File(dir(pkg), "$id.apk")
    fun part(pkg: String, id: String) = File(dir(pkg), "$id.part")
    private fun manifest(pkg: String, id: String) = File(dir(pkg), "$id.json")

    class Loc(val file: File, val offset: Long)

    /** Where every chunk we already hold is: its SHA-256 to a file and an offset in it. */
    fun index(): Map<String, Loc> {
        val out = HashMap<String, Loc>()
        for (json in root.walkTopDown().filter { it.extension == "json" }) {
            val apk = File(json.parentFile, json.nameWithoutExtension + ".apk")
            if (!apk.exists()) continue
            val chunks = try { JSONObject(json.readText()).getJSONArray("chunks") } catch (e: Exception) { continue }
            var offset = 0L
            for (i in 0 until chunks.length()) {
                val c = chunks.getJSONArray(i)
                out.putIfAbsent(c.getString(0), Loc(apk, offset))
                offset += c.getLong(1)
            }
        }
        return out
    }

    /** A verified download becomes a kept build. Older ones beyond [KEEP] go, with stale part files. */
    fun keep(pkg: String, id: String, manifest: JSONObject) {
        part(pkg, id).renameTo(apk(pkg, id))
        manifest(pkg, id).writeText(manifest.toString())
        val files = dir(pkg).listFiles() ?: return
        val apks = files.filter { it.extension == "apk" }.sortedByDescending { it.lastModified() }
        val keep = apks.take(KEEP).map { it.nameWithoutExtension }.toSet()
        files.filter { it.nameWithoutExtension !in keep }.forEach { it.delete() }
    }

    companion object {
        const val KEEP = 2
    }
}
