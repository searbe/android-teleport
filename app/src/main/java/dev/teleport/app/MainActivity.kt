package dev.teleport.app

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.text.DateFormat
import java.util.Date

/** The one screen: the server's name, work mode, the setup checklist, the budget, recent builds. */
class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var server: EditText
    private lateinit var workMode: Switch
    private lateinit var note: TextView
    private lateinit var checklist: LinearLayout
    private lateinit var allowance: EditText
    private lateinit var used: TextView
    private lateinit var builds: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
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

        heading("Recent builds")
        builds = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(builds)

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
        refresh()
        // Without this nothing Teleport does is visible, so ask outright the first time.
        if (!notificationsOn() && !prefs.askedNotifications) {
            prefs.askedNotifications = true
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        if (notificationsOn()) showMissed()
        Engine.check(this)   // opening the app asks once
    }

    override fun onPause() {
        Engine.onChange = null
        saveAllowance()
        super.onPause()
    }

    private fun saveAndCheck() {
        prefs.server = server.text.toString()
        note.text = "Checking…"
        Engine.check(this, retryFailed = true)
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

    private fun refresh() {
        workMode.isChecked = prefs.workMode
        note.text = prefs.note
        used.text = "Used today on mobile data: ${Notify.mb(prefs.usedToday)} of ${Notify.mb(prefs.allowanceToday)}"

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

        builds.removeAllViews()
        val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        for (b in prefs.recent()) {
            val pkg = b.getString("package")
            val id = b.getString("id")
            val label = b.optString("label").ifEmpty { pkg }
            val state = b.getString("state")
            val canInstall = state == "downloaded" && Store(this).apk(pkg, id).exists()
            builds.addView(TextView(this).apply {
                text = listOf(
                    label + b.optString("message").let { if (it.isEmpty()) "" else ": $it" },
                    time.format(Date(b.getLong("time"))) + " - " + state + if (canInstall) " - tap to install" else "",
                ).joinToString("\n")
                setPadding(0, 16, 0, 16)
                if (canInstall) setOnClickListener { startActivity(Notify.installIntent(context, id, pkg, label)) }
            })
        }
        if (builds.childCount == 0) builds.addView(TextView(this).apply { text = "None yet." })
    }

    private fun notificationsOn() = getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    /** A build downloaded while notifications were off was never announced: announce the newest per app. */
    private fun showMissed() {
        val shown = getSystemService(NotificationManager::class.java).activeNotifications.map { it.id }.toSet()
        val seen = HashSet<String>()
        for (b in prefs.recent()) {
            val pkg = b.getString("package")
            if (!seen.add(pkg)) continue
            if (b.getString("state") != "downloaded" || !Store(this).apk(pkg, b.getString("id")).exists()) continue
            if (Notify.buildId(pkg) !in shown) Notify.ready(this, b)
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
        if (notificationsOn()) showMissed()
        refresh()
    }
}
