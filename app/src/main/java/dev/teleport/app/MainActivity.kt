package dev.teleport.app

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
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
 * The one screen: the server's name, work mode, the download in progress, builds by app, the setup
 * checklist and the budget. The builds list is in docs/specs/builds-screen.md.
 */
class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var server: EditText
    private lateinit var workMode: Switch
    private lateinit var note: TextView
    private lateinit var checklist: LinearLayout
    private lateinit var allowance: EditText
    private lateinit var used: TextView
    private lateinit var builds: LinearLayout

    // The download in progress, or the paused one.
    private lateinit var download: LinearLayout
    private lateinit var downloadTitle: TextView
    private lateinit var downloadBar: ProgressBar
    private lateinit var downloadDetail: TextView
    private lateinit var downloadButton: Button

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
        Own.settle(this)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }
        fun heading(text: String) = column.addView(TextView(this).apply {
            this.text = text
            textSize = 18f
            setPadding(0, 48, 0, 12)
        })

        heading("Dev machine")
        server = EditText(this).apply {
            hint = "Its Tailscale name or IP address"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_DONE
            setSingleLine()
            setText(prefs.server)
            setOnEditorActionListener { _, _, _ -> saveAndCheck(); false }
        }
        column.addView(server)
        workMode = Switch(this).apply {
            text = "Work mode: check every minute"
            setPadding(0, 24, 0, 24)
            setOnClickListener { setWorkMode(isChecked) }
        }
        column.addView(workMode)
        column.addView(Button(this).apply {
            text = "Check now"
            setOnClickListener { saveAndCheck() }
        })
        note = TextView(this).apply { setPadding(0, 16, 0, 0) }
        column.addView(note)

        download = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 48, 0, 0)
            visibility = View.GONE
        }
        downloadTitle = TextView(this).apply { textSize = 16f; setTypeface(typeface, Typeface.BOLD) }
        downloadBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000 }
        downloadDetail = TextView(this)
        downloadButton = Button(this)
        listOf(downloadTitle, downloadBar, downloadDetail, downloadButton).forEach { download.addView(it) }
        column.addView(download)

        heading("Builds")
        builds = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(builds)

        heading("Setup")
        checklist = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(checklist)

        heading("Mobile-data budget")
        allowance = EditText(this).apply {
            hint = "MB a day"
            inputType = InputType.TYPE_CLASS_NUMBER
            imeOptions = EditorInfo.IME_ACTION_DONE
            setSingleLine()
            setText(prefs.allowanceMb.toString())
            setOnEditorActionListener { _, _, _ -> saveAllowance(); false }
            setOnFocusChangeListener { _, focused -> if (!focused) saveAllowance() }
        }
        column.addView(allowance)
        used = TextView(this)
        column.addView(used)

        // Android draws apps edge to edge: keep the content clear of the bars.
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(column)
        })
        handle(intent)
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
        saveAllowance()
        super.onPause()
    }

    private fun saveAndCheck() {
        prefs.server = server.text.toString()
        note.text = "Checking…"
        Engine.check(this, byHand = true)
    }

    private fun saveAllowance() {
        allowance.text.toString().toIntOrNull()?.let { prefs.allowanceMb = it }
    }

    private fun setWorkMode(on: Boolean) {
        prefs.server = server.text.toString()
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
                id == active -> "downloading"
                id == prefs.paused -> "paused"
                id == installed -> "installed"
                onPhone -> "on the phone"
                id in wanted -> "queued"
                was == "failed" -> "failed"
                was == "held" -> "waiting for Wi-Fi"
                else -> "on the dev machine"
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

    private fun tap(row: Row) {
        when {
            row.state == "paused" -> Engine.resume(this)
            row.state == "downloading" || row.state == "queued" -> Unit
            row.onPhone -> startActivity(Notify.installIntent(this, row.id, row.pkg, row.label))
            row.onServer -> {
                prefs.want(row.id)
                Engine.check(this, byHand = true)
            }
        }
        refresh()
    }

    private fun showBuilds() {
        builds.removeAllViews()
        val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        val byApp = rows().groupBy { it.pkg }
        for ((pkg, list) in byApp) {
            val newest = list.first()
            val isOpen = pkg in open
            builds.addView(TextView(this).apply {
                val count = if (list.size == 1) "1 build" else "${list.size} builds"
                text = "${if (isOpen) "▾" else "▸"}  ${newest.label}\n      $count - newest: " +
                    newest.message.ifEmpty { "version ${newest.version}" } + " - ${newest.state}"
                textSize = 16f
                setPadding(0, 24, 0, 24)
                setOnClickListener {
                    if (!open.add(pkg)) open.remove(pkg)
                    showBuilds()
                }
            })
            if (!isOpen) continue
            for (row in list) {
                val hint = when {
                    row.state == "paused" -> " - tap to resume"
                    row.state == "downloading" || row.state == "queued" -> ""
                    row.state == "installed" -> " - tap to install again"
                    row.onPhone -> " - tap to install"
                    row.onServer -> " - tap to download"
                    else -> ""
                }
                builds.addView(TextView(this).apply {
                    text = row.message.ifEmpty { "(no message)" } + "\n" +
                        time.format(Date(row.time)) + " - version ${row.version} - ${row.state}$hint"
                    setPadding(72, 16, 0, 16)
                    if (row.state == "installed") setTypeface(typeface, Typeface.BOLD)
                    setOnClickListener { tap(row) }
                })
            }
        }
        if (byApp.isEmpty()) builds.addView(TextView(this).apply { text = "None yet." })
    }

    // --- everything

    private fun refresh() {
        workMode.isChecked = prefs.workMode
        note.text = prefs.note
        used.text = "Used today on mobile data: ${Notify.mb(prefs.usedToday)} of ${Notify.mb(prefs.allowanceToday)}"
        showDownload()
        showBuilds()

        checklist.removeAllViews()
        fun item(ok: Boolean, text: String, fix: (() -> Unit)?) = checklist.addView(TextView(this).apply {
            this.text = (if (ok) "✓  " else "✗  ") + text + (if (!ok && fix != null) "  - tap to fix" else "")
            setPadding(0, 16, 0, 16)
            if (!ok && fix != null) setOnClickListener { fix() }
        })
        val mine = Uri.parse("package:$packageName")
        item(notificationsOn(), "Notifications allowed") {
            fixingNotifications = true
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        item(packageManager.canRequestPackageInstalls(), "Install unknown apps allowed for Teleport") {
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, mine))
        }
        item(getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName),
            "Battery use unrestricted, so checks carry on with the screen off") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, mine))
        }
        item(prefs.reachable, "Dev machine reachable", null)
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
