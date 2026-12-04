package dev.teleport.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.PowerManager
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * A check: ask the server for the newest builds and download any we haven't handled.
 * Every poll, every "check now" and every network change comes through here, on one thread, so two
 * checks never overlap. The flow is in docs/plans/v1.md.
 */
object Engine {
    private const val TAG = "Teleport"
    private val thread = Executors.newSingleThreadExecutor()
    private val queued = AtomicBoolean(false)

    /** Set by the screen while it is showing, to redraw when something changes. */
    @Volatile var onChange: (() -> Unit)? = null

    fun check(context: Context, retryFailed: Boolean = false) {
        val c = context.applicationContext
        if (retryFailed) Prefs(c).clearFailed()
        if (!queued.compareAndSet(false, true)) return
        thread.execute {
            val lock = c.getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "teleport:check")
            lock.acquire(30 * 60 * 1000L)
            try {
                queued.set(false)
                run(c)
            } catch (e: Exception) {
                Log.w(TAG, "check failed", e)
                Prefs(c).note = "Check failed: ${e.message}"
            } finally {
                if (lock.isHeld) lock.release()
                onChange?.invoke()
            }
        }
    }

    private fun run(c: Context) {
        val p = Prefs(c)
        val base = p.baseUrl
        if (base == null) {
            p.note = "Enter the dev machine's Tailscale name or IP address to start."
            return
        }
        val builds = try {
            val canNotify = c.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()
            Http.json("$base/latest?notifications=${if (canNotify) 1 else 0}&work_mode=${if (p.workMode) 1 else 0}")
                .getJSONArray("builds")
        } catch (e: Exception) {
            p.reachable = false
            p.note = "Can't reach ${p.server} (${e.message}). Check this phone is on the same network or Tailscale, and the dev machine is awake."
            return
        }
        p.reachable = true
        p.note = "Checked at ${java.time.LocalTime.now().withNano(0)}. Nothing new."
        for (i in 0 until builds.length()) {
            val b = builds.getJSONObject(i)
            val id = b.getString("id")
            val pkg = b.getString("package")
            if (p.handled(pkg) == id || p.failed(pkg) == id) continue
            Download(c, base, b).run()
            onChange?.invoke()
        }
    }

    /** Tell the server what happened to a build. Best effort: the CLI's --wait reads it. */
    fun report(base: String, id: String, state: String, bytes: Long = 0, total: Long = 0, error: String = "") {
        try {
            val body = JSONObject().put("state", state).put("bytes", bytes).put("total", total).put("error", error)
            Http.post("$base/builds/$id/status", body.toString())
        } catch (e: Exception) {
            Log.w(TAG, "couldn't report $state for $id: ${e.message}")
        }
    }

    fun reportAsync(context: Context, id: String, state: String, error: String = "") {
        val base = Prefs(context).baseUrl ?: return
        Thread { report(base, id, state, error = error) }.start()
    }
}

/** Something downloaded or copied didn't match its hash. */
private class Mismatch(what: String) : Exception(what)

private class Download(val c: Context, val base: String, val build: JSONObject) {
    private enum class Result { DONE, HELD }
    private class Chunk(val sha: String, val offset: Long, val length: Int)

    private val p = Prefs(c)
    private val store = Store(c)
    private val id = build.getString("id")
    private val pkg = build.getString("package")
    private val size = build.getLong("size")
    private val label = build.optString("label").ifEmpty { pkg }
    private var fetched = 0L

    fun run() {
        try {
            val manifest = Http.json("$base/builds/$id/manifest")
            val result = try {
                attempt(manifest, useKept = true)
            } catch (e: Mismatch) {
                // Any verification failure: throw away what we have and download every chunk.
                Log.w("Teleport", "$id: ${e.message}; downloading it in full")
                store.part(pkg, id).delete()
                attempt(manifest, useKept = false)
            }
            if (result == Result.HELD) return
            store.keep(pkg, id, manifest)
            p.setHandled(pkg, id)
            p.record(build, "downloaded")
            p.note = "Downloaded $label at ${java.time.LocalTime.now().withNano(0)}."
            Engine.report(base, id, "downloaded", fetched)
            Notify.cancelProgress(c)
            if (p.heldAsked == id) Notify.cancelHeld(c)   // it was waiting for Wi-Fi, and Wi-Fi came
            Notify.ready(c, build)
        } catch (e: Mismatch) {
            fail("The download didn't match its checksum, twice. Push the build again.")
        } catch (e: IOException) {
            // The network went, or the disk filled. What was fetched is kept in the part file.
            Notify.cancelProgress(c)
            p.note = "Downloading $label stopped (${e.message}). It carries on at the next check."
        }
    }

    private fun fail(why: String) {
        store.part(pkg, id).delete()
        p.setFailed(pkg, id)
        p.record(build, "failed")
        p.note = "$label: $why"
        Engine.report(base, id, "failed", fetched, error = why)
        Notify.cancelProgress(c)
        Notify.failed(c, pkg, label, why)
    }

    private fun attempt(manifest: JSONObject, useKept: Boolean): Result {
        val list = manifest.getJSONArray("chunks")
        val chunks = ArrayList<Chunk>(list.length())
        var offset = 0L
        for (i in 0 until list.length()) {
            val length = list.getJSONArray(i).getInt(1)
            if (length < 0 || length > MAX_CHUNK) throw Mismatch("a chunk of $length bytes")
            chunks += Chunk(list.getJSONArray(i).getString(0), offset, length)
            offset += length
        }
        if (offset != size) throw Mismatch("the chunks add up to $offset bytes, not $size")

        val part = store.part(pkg, id)
        val resuming = useKept && part.length() == size
        val buf = ByteArray(chunks.maxOfOrNull { it.length } ?: 0)
        val kept = if (useKept) store.index() else emptyMap()
        val sources = HashMap<File, RandomAccessFile>()
        try {
            RandomAccessFile(part, "rw").use { out ->
                out.setLength(size)
                // Fill in everything we can without the network: what an interrupted download left
                // in the part file, then chunks from the builds we kept.
                val need = ArrayList<Chunk>()
                for (ch in chunks) {
                    if (resuming && read(out, ch.offset, buf, ch.length) && sha256(buf, ch.length) == ch.sha) continue
                    val loc = kept[ch.sha]
                    if (loc != null) {
                        val src = sources.getOrPut(loc.file) { RandomAccessFile(loc.file, "r") }
                        if (read(src, loc.offset, buf, ch.length) && sha256(buf, ch.length) == ch.sha) {
                            out.seek(ch.offset)
                            out.write(buf, 0, ch.length)
                            continue
                        }
                    }
                    need += ch
                }
                // Now the size of the download is known, before any of it is fetched.
                val missing = need.sumOf { it.length.toLong() }
                if (Net.metered(c) && p.usedToday + missing > p.allowanceToday) return hold(missing)

                Engine.report(base, id, "downloading", 0, missing)
                p.record(build, "downloading")
                Notify.progress(c, label, 0, missing)
                var lastShown = 0L
                var lastReported = System.currentTimeMillis()
                var i = 0
                while (i < need.size) {
                    // Neighbouring chunks go in one request, up to RANGE bytes.
                    var j = i
                    var end = need[i].offset + need[i].length
                    while (j + 1 < need.size && need[j + 1].offset == end && end - need[i].offset < RANGE) {
                        j++
                        end += need[j].length
                    }
                    // The network can change mid-download: count bytes as metered or not per request.
                    val metered = Net.metered(c)
                    if (metered && p.usedToday + (end - need[i].offset) > p.allowanceToday) {
                        return hold(missing - fetched)
                    }
                    Http.range("$base/builds/$id/apk", need[i].offset, end - 1).use { stream ->
                        for (k in i..j) {
                            val ch = need[k]
                            // Progress is shown as bytes arrive, not per chunk: on a slow link one
                            // 4 MB chunk can take minutes.
                            readFully(stream, buf, ch.length) { n ->
                                fetched += n
                                if (metered) p.addUsed(n.toLong())
                                val now = System.currentTimeMillis()
                                if (now - lastShown > 700) {
                                    Notify.progress(c, label, fetched, missing)
                                    lastShown = now
                                }
                                if (now - lastReported > 3000) {
                                    Engine.report(base, id, "downloading", fetched, missing)
                                    lastReported = now
                                }
                            }
                            if (sha256(buf, ch.length) != ch.sha) throw Mismatch("a downloaded chunk doesn't match")
                            out.seek(ch.offset)
                            out.write(buf, 0, ch.length)
                        }
                    }
                    i = j + 1
                }
            }
        } finally {
            sources.values.forEach { it.close() }
        }
        if (sha256(part) != manifest.getString("sha256")) throw Mismatch("the assembled APK doesn't match")
        return Result.DONE
    }

    private fun hold(missing: Long): Result {
        Notify.cancelProgress(c)
        Engine.report(base, id, "held_for_budget", fetched, missing)
        p.record(build, "held")
        p.note = "$label is waiting: ${missing / Prefs.MB} MB would go over today's mobile-data budget."
        if (p.heldAsked != id) {
            p.heldAsked = id
            Notify.held(c, missing, p.allowanceToday)
        }
        return Result.HELD
    }

    private fun read(f: RandomAccessFile, offset: Long, buf: ByteArray, length: Int): Boolean {
        if (offset + length > f.length()) return false
        f.seek(offset)
        f.readFully(buf, 0, length)
        return true
    }

    private fun readFully(s: InputStream, buf: ByteArray, length: Int, arrived: (Int) -> Unit) {
        var got = 0
        while (got < length) {
            val n = s.read(buf, got, length - got)
            if (n < 0) throw IOException("the connection closed early")
            got += n
            arrived(n)
        }
    }

    companion object {
        const val MAX_CHUNK = 16 * 1024 * 1024
        const val RANGE = 8L * 1024 * 1024
    }
}

fun sha256(buf: ByteArray, length: Int): String =
    MessageDigest.getInstance("SHA-256").apply { update(buf, 0, length) }.digest().hex()

fun sha256(file: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(1 shl 16)
    file.inputStream().use { s ->
        while (true) {
            val n = s.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
        }
    }
    return md.digest().hex()
}

private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

object Http {
    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 30_000
        }

    fun json(url: String): JSONObject {
        val c = open(url)
        try {
            if (c.responseCode != 200) throw IOException("the server answered ${c.responseCode}")
            return JSONObject(c.inputStream.readBytes().decodeToString())
        } finally {
            c.disconnect()
        }
    }

    fun post(url: String, body: String) {
        val c = open(url)
        try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toByteArray()) }
            c.inputStream.readBytes()
        } finally {
            c.disconnect()
        }
    }

    /** Bytes [first]..[last] of a file. Close the stream when done. */
    fun range(url: String, first: Long, last: Long): InputStream {
        val c = open(url)
        c.setRequestProperty("Range", "bytes=$first-$last")
        if (c.responseCode != 206) {
            val code = c.responseCode
            c.disconnect()
            throw IOException("the server answered $code to a range request")
        }
        return c.inputStream
    }
}

object Net {
    /**
     * Whether downloads count against the cellular budget. Tailscale is a VPN, and a VPN can report
     * itself metered whatever is underneath, so this looks at the real networks: if any of them is
     * unmetered (Wi-Fi), we're unmetered.
     */
    fun metered(c: Context): Boolean {
        val cm = c.getSystemService(ConnectivityManager::class.java)
        @Suppress("DEPRECATION")
        val real = cm.allNetworks.mapNotNull { cm.getNetworkCapabilities(it) }.filter {
            !it.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
        if (real.isEmpty()) return cm.isActiveNetworkMetered
        return real.none { it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) }
    }
}
