package dev.teleport.app

import android.app.NotificationManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.PowerManager
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/**
 * A check: ask the server for the newest builds and download any we haven't handled, then any older
 * build I asked for. Every poll, every "check now" and every network change comes through here, on
 * one thread, so two checks never overlap. The flow is in docs/plans/v1.md.
 */
object Engine {
    private const val TAG = "Teleport"
    private val thread = Executors.newSingleThreadExecutor()
    private val timer = Executors.newSingleThreadScheduledExecutor()
    private val queued = AtomicBoolean(false)
    private val autoRetries = AtomicInteger(0)

    /** The download running now, for the screen and the notification. */
    class Active(val id: String, val pkg: String, val label: String) {
        @Volatile var total = 0L
        @Volatile var done = 0L
        @Volatile var speed = 0L            // bytes a second
        @Volatile var reconnecting = false
    }

    @Volatile var active: Active? = null
    @Volatile var pauseRequested = false

    /** Set by the screen while it is showing: something changed, or only the progress moved. */
    @Volatile var onChange: (() -> Unit)? = null
    @Volatile var onProgress: (() -> Unit)? = null

    fun check(context: Context, byHand: Boolean = false) {
        val c = context.applicationContext
        if (byHand) {
            Prefs(c).clearFailed()
            autoRetries.set(0)
        }
        if (!queued.compareAndSet(false, true)) return
        thread.execute {
            val lock = c.getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "teleport:check")
            lock.acquire(60 * 60 * 1000L)
            try {
                queued.set(false)
                run(c)
            } catch (e: Exception) {
                Log.w(TAG, "check failed", e)
                Prefs(c).note = "Check failed: ${e.message}"
            } finally {
                active = null
                if (lock.isHeld) lock.release()
                onChange?.invoke()
            }
        }
    }

    /** Pause the running download. It stays paused until [resume]. */
    fun pause(c: Context) {
        val a = active ?: return
        Prefs(c).paused = a.id
        pauseRequested = true
    }

    fun resume(c: Context) {
        Prefs(c).paused = null
        check(c, byHand = true)
    }

    /** A download the network cut short tries again by itself, a few times, without waiting for a poll. */
    fun retryLater(c: Context) {
        if (autoRetries.incrementAndGet() > 20) return
        timer.schedule({ check(c) }, 20, TimeUnit.SECONDS)
    }

    fun downloaded() = autoRetries.set(0)

    private fun run(c: Context) {
        val p = Prefs(c)
        val base = p.baseUrl
        if (base == null) {
            p.note = "Enter the dev machine's Tailscale name or IP address to start."
            return
        }
        Http.code = p.code
        val reply = try {
            val canNotify = c.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
            Http.json("$base/latest?notifications=${if (canNotify) 1 else 0}&work_mode=${if (p.workMode) 1 else 0}")
        } catch (e: NeedsCode) {
            p.reachable = false
            p.paired = false
            p.note = "The dev machine wants its pairing code. Run `teleport code` there and enter it above."
            return
        } catch (e: Exception) {
            p.reachable = false
            p.note = "Can't reach ${p.server} (${e.message}). Check this phone is on the same network or Tailscale, and the dev machine is awake."
            return
        }
        val builds = reply.getJSONArray("builds")
        val all = reply.optJSONArray("all") ?: builds
        p.catalog = all.toString()
        p.paired = reply.optBoolean("paired", false)
        p.reachable = true
        p.note = "Checked at ${java.time.LocalTime.now().withNano(0)}. Nothing new."
        for (b in builds.objects()) {
            val id = b.getString("id")
            val pkg = b.getString("package")
            if (p.handled(pkg) == id || p.failed(pkg) == id || p.paused == id) continue
            Download(c, base, b, wanted = false).run()
            onChange?.invoke()
        }
        // Older builds I tapped in the list.
        for (id in p.wanted) {
            val b = all.objects().firstOrNull { it.getString("id") == id }
            if (b == null || Store(c).apk(b.getString("package"), id).exists()) {
                p.unwant(id)
                continue
            }
            if (p.paused == id) continue
            Download(c, base, b, wanted = true).run()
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
        Http.code = Prefs(context).code
        Thread { report(base, id, state, error = error) }.start()
    }
}

/** Something downloaded or copied didn't match its hash. */
private class Mismatch(what: String) : Exception(what)

/** I paused it. */
private class Paused : Exception()

/** The next request would go over the mobile-data budget. */
private class OverBudget : Exception()

/** Another connection failed for good: stop quietly. */
private class Stopped : Exception()

private class Download(val c: Context, val base: String, val build: JSONObject, val wanted: Boolean) {
    private enum class Result { DONE, HELD }
    private class Chunk(val sha: String, val offset: Long, val length: Int)

    private val p = Prefs(c)
    private val store = Store(c)
    private val id = build.getString("id")
    private val pkg = build.getString("package")
    private val size = build.getLong("size")
    private val label = build.optString("label").ifEmpty { pkg }
    private val fetched = AtomicLong(0)
    private val state = Engine.Active(id, pkg, label)

    fun run() {
        Engine.pauseRequested = false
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
            if (wanted) p.unwant(id) else p.setHandled(pkg, id)
            p.record(build, "downloaded")
            p.note = "Downloaded $label at ${java.time.LocalTime.now().withNano(0)}."
            Engine.report(base, id, "downloaded", fetched.get())
            Engine.downloaded()
            Notify.cancelProgress(c)
            if (p.heldAsked == id) Notify.cancelHeld(c)   // it was waiting for Wi-Fi, and Wi-Fi came
            Notify.ready(c, build)
        } catch (e: Paused) {
            Notify.cancelProgress(c)
            p.record(build, "paused")
            p.note = "$label is paused."
            Engine.report(base, id, "paused", fetched.get(), state.total)
        } catch (e: Mismatch) {
            fail("The download didn't match its checksum, twice. Push the build again.")
        } catch (e: IOException) {
            // The network went, or the disk filled. What was fetched is kept in the part file.
            Notify.cancelProgress(c)
            p.note = "Downloading $label stopped (${e.message}). It tries again by itself."
            Engine.retryLater(c)
        } finally {
            Engine.active = null
        }
    }

    private fun fail(why: String) {
        store.part(pkg, id).delete()
        if (wanted) p.unwant(id) else p.setFailed(pkg, id)
        p.record(build, "failed")
        p.note = "$label: $why"
        Engine.report(base, id, "failed", fetched.get(), error = why)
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
        val longest = chunks.maxOfOrNull { it.length } ?: 0
        val buf = ByteArray(longest)
        val kept = if (useKept) store.index() else emptyMap()
        val sources = HashMap<File, RandomAccessFile>()
        try {
            RandomAccessFile(part, "rw").use { out ->
                out.setLength(size)
                // Fill in everything we can without the network: what an interrupted or paused
                // download left in the part file, then chunks from the builds we kept.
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

                state.total = missing
                Engine.active = state
                Engine.report(base, id, "downloading", 0, missing)
                p.record(build, "downloading")
                Notify.progress(c, label, 0, missing, 0, false)
                Engine.onChange?.invoke()
                try {
                    fetch(need, out, longest)
                } catch (e: OverBudget) {
                    return hold(missing - fetched.get())
                }
            }
        } finally {
            sources.values.forEach { it.close() }
        }
        if (sha256(part) != manifest.getString("sha256")) throw Mismatch("the assembled APK doesn't match")
        return Result.DONE
    }

    /**
     * Fetch [need] over several connections at once. On a bad network one connection crawls or
     * stalls; several keep the download moving, and each retries by itself from the chunk it was on.
     */
    private fun fetch(need: List<Chunk>, out: RandomAccessFile, longest: Int) {
        // Neighbouring chunks go in one request, up to RANGE bytes.
        val ranges = ArrayList<List<Chunk>>()
        var i = 0
        while (i < need.size) {
            var j = i
            var end = need[i].offset + need[i].length
            while (j + 1 < need.size && need[j + 1].offset == end && end - need[i].offset < RANGE) {
                j++
                end += need[j].length
            }
            ranges += need.subList(i, j + 1)
            i = j + 1
        }
        val next = AtomicInteger(0)
        val failure = AtomicReference<Exception?>(null)
        val workers = (1..minOf(CONNECTIONS, ranges.size)).map {
            thread(name = "teleport-download-$it") {
                val buf = ByteArray(longest)
                try {
                    while (failure.get() == null) {
                        val range = ranges.getOrNull(next.getAndIncrement()) ?: break
                        fetchRange(range, out, buf, failure)
                    }
                } catch (e: Stopped) {
                    // another connection already recorded why
                } catch (e: Exception) {
                    failure.compareAndSet(null, e)
                }
            }
        }
        workers.forEach { it.join() }
        tick(force = true)
        failure.get()?.let { throw it }
    }

    private fun fetchRange(range: List<Chunk>, out: RandomAccessFile, buf: ByteArray, failure: AtomicReference<Exception?>) {
        var k = 0
        var tries = 0
        while (k < range.size) {
            stopIfAsked(failure)
            // The network can change mid-download: count bytes as metered or not per request.
            val metered = Net.metered(c)
            val left = range.subList(k, range.size).sumOf { it.length.toLong() }
            if (metered && p.usedToday + left > p.allowanceToday) throw OverBudget()
            var partial = 0
            try {
                val last = range.last()
                Http.range("$base/builds/$id/apk", range[k].offset, last.offset + last.length - 1).use { stream ->
                    state.reconnecting = false
                    while (k < range.size) {
                        val ch = range[k]
                        partial = 0
                        readFully(stream, buf, ch.length) { n ->
                            stopIfAsked(failure)
                            partial += n
                            fetched.addAndGet(n.toLong())
                            if (metered) p.addUsed(n.toLong())
                            tick()
                        }
                        if (sha256(buf, ch.length) != ch.sha) throw Mismatch("a downloaded chunk doesn't match")
                        synchronized(out) {
                            out.seek(ch.offset)
                            out.write(buf, 0, ch.length)
                        }
                        partial = 0
                        k++
                        tries = 0
                    }
                }
            } catch (e: IOException) {
                fetched.addAndGet(-partial.toLong())   // that part-chunk is fetched again
                if (++tries > RETRIES) throw e
                state.reconnecting = true
                tick(force = true)
                Thread.sleep(minOf(1000L * tries * tries, 15_000L))
            }
        }
    }

    private fun stopIfAsked(failure: AtomicReference<Exception?>) {
        if (Engine.pauseRequested) throw Paused()
        if (failure.get() != null) throw Stopped()
    }

    private var lastShown = 0L
    private var lastReported = 0L
    private var speedFrom = System.currentTimeMillis()
    private var speedBytes = 0L

    /** Called as bytes arrive, from any connection: refresh the speed, the screen and the server. */
    @Synchronized
    private fun tick(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastShown < 700) return
        val done = fetched.get()
        if (now - speedFrom >= 2000) {
            state.speed = (done - speedBytes).coerceAtLeast(0) * 1000 / (now - speedFrom)
            speedFrom = now
            speedBytes = done
        }
        state.done = done
        lastShown = now
        Notify.progress(c, label, done, state.total, state.speed, state.reconnecting)
        Engine.onProgress?.invoke()
        if (now - lastReported > 3000) {
            lastReported = now
            val total = state.total
            thread { Engine.report(base, id, "downloading", done, total) }
        }
    }

    private fun hold(missing: Long): Result {
        Notify.cancelProgress(c)
        Engine.report(base, id, "held_for_budget", fetched.get(), missing)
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
        const val RANGE = 2L * 1024 * 1024   // per request: small, so connections share the work
        const val CONNECTIONS = 4
        const val RETRIES = 6                // per connection, in a row, before the download stops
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

fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }

/** The dev machine is paired with a code, and ours is missing or wrong. */
class NeedsCode : IOException("the pairing code is missing or wrong")

object Http {
    /** The pairing code, sent with every request. Set from [Prefs] before each check. */
    @Volatile var code = ""

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 20_000
            if (code.isNotEmpty()) setRequestProperty("X-Teleport-Code", code)
        }

    fun json(url: String): JSONObject {
        val c = open(url)
        try {
            if (c.responseCode == 401) throw NeedsCode()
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
            if (code == 401) throw NeedsCode()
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
