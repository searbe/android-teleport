package dev.teleport.app

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowInsetsController
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date

/**
 * The one screen: the dev machine and work mode, the download in progress, builds by app, the setup
 * checklist and the budget. The builds list is in docs/specs/builds-screen.md; the look is [Look].
 */
class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var look: Look
    private lateinit var server: EditText
    private lateinit var code: EditText
    private lateinit var workMode: Switch
    private lateinit var note: TextView
    private lateinit var checklist: LinearLayout
    private lateinit var allowance: EditText
    private lateinit var used: TextView
    private lateinit var usedBar: ProgressBar
    private lateinit var builds: LinearLayout

    // The download in progress, or the paused one.
    private lateinit var download: LinearLayout
    private lateinit var downloadTitle: TextView
    private lateinit var downloadBar: ProgressBar
    private lateinit var downloadDetail: TextView
    private lateinit var downloadButton: TextView

    /** Apps whose builds are showing. */
    private val open = HashSet<String>()

    /** One build in the list: what the dev machine has, joined with what this phone knows. */
    private class Row(
        val id: String, val pkg: String, val label: String, val message: String,
        val version: Int, val time: Long, val state: String, val onPhone: Boolean, val onServer: Boolean,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        look = Look(this)
        Own.settle(this)
        if (!look.dark) {   // dark icons on the light backdrop
            val lightBars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(lightBars, lightBars)
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(look.dp(12), look.dp(16), look.dp(12), look.dp(24))
        }

        // The app mark and name.
        column.addView(look.row().apply {
            setPadding(look.dp(4), 0, 0, look.dp(12))
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_teleport)
                imageTintList = ColorStateList.valueOf(look.accent)
                layoutParams = LinearLayout.LayoutParams(look.dp(26), look.dp(26)).apply { marginEnd = look.dp(8) }
            })
            addView(look.text("Teleport", 22f, bold = true))
        })

        // Dev machine and work mode.
        column.addView(look.heading("Dev machine"))
        column.addView(look.card().apply {
            server = look.field("Its Tailscale name or IP address").apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                imeOptions = EditorInfo.IME_ACTION_DONE
                setText(prefs.server)
                setOnEditorActionListener { _, _, _ -> saveAndCheck(); false }
            }
            addView(server)
            code = look.field("Pairing code, from `teleport code` on the dev machine").apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                imeOptions = EditorInfo.IME_ACTION_DONE
                setText(prefs.code.chunked(4).joinToString("-"))
                setOnEditorActionListener { _, _, _ -> saveAndCheck(); false }
                layoutParams = LinearLayout.LayoutParams(Look.MATCH, Look.WRAP).apply { topMargin = look.dp(8) }
            }
            addView(code)
            addView(look.row().apply {
                setPadding(0, look.dp(14), 0, look.dp(14))
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = Look.fill()
                    addView(look.text("Work mode"))
                    addView(look.quiet("Checks for builds every minute"))
                })
                workMode = Switch(context).apply {
                    val on = intArrayOf(android.R.attr.state_checked)
                    val states = arrayOf(on, intArrayOf())
                    thumbTintList = ColorStateList(states, intArrayOf(look.accent, look.weak))
                    trackTintList = ColorStateList(states, intArrayOf(look.accent and 0x66FFFFFF, look.track))
                    setOnClickListener { setWorkMode(isChecked) }
                }
                addView(workMode)
            })
            addView(look.button("Check now") { saveAndCheck() })
            note = look.quiet("").apply { setPadding(0, look.dp(10), 0, 0) }
            addView(note)
        })

        // The download in progress.
        download = look.card().apply { visibility = View.GONE }
        downloadTitle = look.text("", bold = true)
        downloadBar = bar().apply { max = 1000 }
        downloadDetail = look.quiet("")
        downloadButton = look.button("Pause", primary = true) {}
        download.addView(downloadTitle)
        download.addView(downloadBar)
        download.addView(downloadDetail)
        download.addView(downloadButton, LinearLayout.LayoutParams(Look.MATCH, Look.WRAP).apply { topMargin = look.dp(12) })
        column.addView(download, 1)   // first, above the dev machine: it is what is happening now

        column.addView(look.heading("Builds"))
        builds = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(builds)

        column.addView(look.heading("Setup"))
        checklist = look.card()
        column.addView(checklist)

        column.addView(look.heading("Mobile-data budget"))
        column.addView(look.card().apply {
            addView(look.row().apply {
                allowance = look.field("700").apply {
                    inputType = InputType.TYPE_CLASS_NUMBER
                    imeOptions = EditorInfo.IME_ACTION_DONE
                    setText(prefs.allowanceMb.toString())
                    setOnEditorActionListener { _, _, _ -> saveAllowance(); false }
                    setOnFocusChangeListener { _, focused -> if (!focused) saveAllowance() }
                    layoutParams = LinearLayout.LayoutParams(look.dp(96), Look.WRAP).apply { marginEnd = look.dp(12) }
                }
                addView(allowance)
                addView(look.text("MB a day, then Teleport asks"))
            })
            usedBar = bar().apply { max = 1000 }
            addView(usedBar)
            used = look.quiet("")
            addView(used)
        })

        // Android draws apps edge to edge: keep the content clear of the bars.
        setContentView(ScrollView(this).apply {
            setBackgroundColor(look.canvas)
            fitsSystemWindows = true
            addView(column)
        })
        handle(intent)
    }

    /** A thin progress bar in the accent colour. */
    private fun bar() = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
        progressTintList = ColorStateList.valueOf(look.accent)
        progressBackgroundTintList = ColorStateList.valueOf(look.track)
        layoutParams = LinearLayout.LayoutParams(Look.MATCH, look.dp(6)).apply {
            topMargin = look.dp(12)
            bottomMargin = look.dp(8)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** The tile sends us here when Android won't let it start work mode itself. */
    private fun handle(intent: Intent) {
        if (intent.hasExtra("work_mode")) {
            setWorkMode(intent.getBooleanExtra("work_mode", false))
            intent.removeExtra("work_mode")
        }
    }

    override fun onResume() {
        super.onResume()
        Engine.onChange = { runOnUiThread { refresh() } }
        Engine.onProgress = { runOnUiThread { showDownload() } }
        refresh()
        // Without this nothing Teleport does is visible, so ask outright the first time.
        if (!notificationsOn() && !prefs.askedNotifications) {
            prefs.askedNotifications = true
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        Engine.check(this)   // opening the app asks once
    }

    override fun onPause() {
        Engine.onChange = null
        Engine.onProgress = null
        prefs.server = server.text.toString()   // typed and left: keep it, don't lose it
        prefs.code = code.text.toString()
        saveAllowance()
        super.onPause()
    }

    private fun saveAndCheck() {
        prefs.server = server.text.toString()
        prefs.code = code.text.toString()
        note.text = "Checking…"
        Engine.check(this, byHand = true)
    }

    private fun saveAllowance() {
        allowance.text.toString().toIntOrNull()?.let { prefs.allowanceMb = it }
    }

    private fun setWorkMode(on: Boolean) {
        prefs.server = server.text.toString()
        prefs.code = code.text.toString()
        try {
            WorkService.set(this, on)
        } catch (e: Exception) {
            Toast.makeText(this, "Android wouldn't start work mode: ${e.message}", Toast.LENGTH_LONG).show()
        }
        refresh()
    }

    // --- the download in progress

    private fun showDownload() {
        val active = Engine.active
        val paused = prefs.paused
        when {
            active != null -> {
                download.visibility = View.VISIBLE
                downloadTitle.text = "Downloading ${active.label}"
                downloadBar.visibility = View.VISIBLE
                downloadBar.progress = if (active.total > 0) (active.done * 1000 / active.total).toInt() else 0
                downloadDetail.text =
                    Notify.progressText(active.done, active.total, active.speed, active.reconnecting)
                downloadButton.text = "Pause"
                downloadButton.setOnClickListener { Engine.pause(this) }
            }
            paused != null -> {
                val row = rows().firstOrNull { it.id == paused }
                download.visibility = View.VISIBLE
                downloadTitle.text = "Paused: ${row?.label ?: "a build"}"
                downloadBar.visibility = View.GONE
                downloadDetail.text = "What was downloaded is kept."
                downloadButton.text = "Resume"
                downloadButton.setOnClickListener { Engine.resume(this); refresh() }
            }
            else -> download.visibility = View.GONE
        }
    }

    // --- builds, by app

    private fun rows(): List<Row> {
        val store = Store(this)
        val active = Engine.active?.id
        val wanted = prefs.wanted
        val known = prefs.recent().associateBy { it.getString("id") }
        fun row(b: JSONObject, onServer: Boolean): Row {
            val id = b.getString("id")
            val pkg = b.getString("package")
            val onPhone = store.apk(pkg, id).exists()
            val was = known[id]?.getString("state")
            val installed = prefs.installedId(pkg) ?: known.values
                .firstOrNull { it.getString("package") == pkg && it.getString("state") == "installed" }?.getString("id")
            val state = when {
                id == active -> "Downloading"
                id == prefs.paused -> "Paused"
                id == installed -> "Installed"
                onPhone -> "On the phone"
                id in wanted -> "Queued"
                was == "failed" -> "Failed"
                was == "held" -> "Waiting for Wi-Fi"
                else -> "On the dev machine"
            }
            val time = if (b.has("created")) (b.getDouble("created") * 1000).toLong() else b.optLong("time")
            return Row(id, pkg, b.optString("label").ifEmpty { pkg }, b.optString("message"),
                b.optInt("version_code"), time, state, onPhone, onServer)
        }
        val fromServer = JSONArray(prefs.catalog).objects().map { row(it, true) }
        val ids = fromServer.map { it.id }.toSet()
        // A build the dev machine has dropped is still worth listing while its APK is here.
        val onlyHere = prefs.recent().filter { it.getString("id") !in ids }.map { row(it, false) }.filter { it.onPhone }
        return (fromServer + onlyHere).sortedByDescending { it.time }
    }

    private fun colour(state: String) = when (state) {
        "Installed", "Downloading" -> look.accent
        "Failed" -> look.error
        "Paused", "Waiting for Wi-Fi", "Queued" -> look.warn
        "On the phone" -> look.ink
        else -> look.weak
    }

    /** What tapping a build's button does, and what the button says. Null: nothing to do now. */
    private fun action(row: Row): Pair<String, () -> Unit>? = when {
        row.state == "Paused" -> "Resume" to { Engine.resume(this) }
        row.state == "Downloading" || row.state == "Queued" -> null
        row.onPhone -> (if (row.state == "Installed") "Reinstall" else "Install") to
            { startActivity(Notify.installIntent(this, row.id, row.pkg, row.label)) }
        row.onServer -> "Download" to {
            prefs.want(row.id)
            Engine.check(this, byHand = true)
        }
        else -> null
    }

    private fun showBuilds() {
        builds.removeAllViews()
        val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        val byApp = rows().groupBy { it.pkg }
        for ((pkg, list) in byApp) {
            val newest = list.first()
            val isOpen = pkg in open
            val card = look.card()
            // The app: tap to show or hide its builds.
            card.addView(look.tappable(look.row().apply {
                addView(look.caret(isOpen))
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = Look.fill()
                    addView(look.text(newest.label, 16f, bold = true))
                    val count = if (list.size == 1) "1 build" else "${list.size} builds"
                    addView(look.quiet("$count · newest: " + newest.message.ifEmpty { "version ${newest.version}" }).apply {
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                    })
                })
                addView(look.chip(newest.state, colour(newest.state)).apply {
                    layoutParams = LinearLayout.LayoutParams(Look.WRAP, Look.WRAP).apply { marginStart = look.dp(8) }
                })
            }) {
                if (!open.add(pkg)) open.remove(pkg)
                showBuilds()
            })
            if (isOpen) {
                for (row in list) {
                    card.addView(look.divider())
                    card.addView(look.row().apply {
                        setPadding(0, look.dp(8), 0, 0)
                        addView(LinearLayout(context).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = Look.fill()
                            addView(look.text(row.message.ifEmpty { "No message" }))
                            addView(look.quiet("${time.format(Date(row.time))} · version ${row.version}"))
                            addView(look.text(row.state, 13f, colour(row.state), bold = row.state == "Installed"))
                        })
                        action(row)?.let { (label, tap) ->
                            addView(look.button(label, primary = label == "Install", small = true) { tap(); refresh() }.apply {
                                layoutParams = LinearLayout.LayoutParams(Look.WRAP, Look.WRAP).apply {
                                    marginStart = look.dp(12)
                                }
                            })
                        }
                    })
                }
            }
            builds.addView(card)
        }
        if (byApp.isEmpty()) {
            builds.addView(look.card().apply {
                addView(look.quiet("No builds yet. Push one from the dev machine with: teleport app.apk"))
            })
        }
    }

    // --- everything

    private fun refresh() {
        workMode.isChecked = prefs.workMode
        note.text = prefs.note
        val usedNow = prefs.usedToday
        val allowed = prefs.allowanceToday
        used.text = "Used today on mobile data: ${Notify.mb(usedNow)} of ${Notify.mb(allowed)}"
        usedBar.progress = if (allowed > 0) (usedNow * 1000 / allowed).toInt().coerceAtMost(1000) else 0
        showDownload()
        showBuilds()

        checklist.removeAllViews()
        fun item(ok: Boolean, text: String, fix: (() -> Unit)?) = checklist.addView(look.row().apply {
            minimumHeight = look.dp(40)
            gravity = Gravity.CENTER_VERTICAL
            addView(look.dot(if (ok) look.ok else look.warn))
            addView(look.text(text).apply { layoutParams = Look.fill() })
            if (!ok && fix != null) addView(look.button("Fix", small = true) { fix() })
        })
        val mine = Uri.parse("package:$packageName")
        item(notificationsOn(), "Notifications allowed") {
            fixingNotifications = true
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        item(packageManager.canRequestPackageInstalls(), "Install unknown apps allowed") {
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, mine))
        }
        item(getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName),
            "Battery unrestricted, so checks carry on with the screen off") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, mine))
        }
        item(prefs.reachable, "Dev machine reachable", null)
        item(prefs.paired, if (prefs.paired) "Paired: only this phone is answered"
            else "Not paired yet: enter the pairing code above, then Check now", null)
    }

    private fun notificationsOn() = getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    /** A build downloaded while notifications were off was never announced: announce the newest per app. */
    private fun showMissed() {
        val seen = HashSet<String>()
        for (b in prefs.recent()) {
            val pkg = b.getString("package")
            if (!seen.add(pkg)) continue
            if (b.getString("state") == "downloaded" && Store(this).apk(pkg, b.getString("id")).exists()) {
                Notify.ready(this, b)
            }
        }
    }

    private var fixingNotifications = false

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) {
        // Refused twice, Android stops asking: when I tapped the checklist, send me to the settings page.
        if (!notificationsOn() && fixingNotifications) {
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        }
        fixingNotifications = false
        if (notificationsOn()) showMissed()   // only here, once: never on every open
        refresh()
    }
}
