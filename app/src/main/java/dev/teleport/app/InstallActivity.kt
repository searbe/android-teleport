package dev.teleport.app

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Bundle
import android.util.Log
import android.widget.TextView

/**
 * Opened by the Install tap, and only by it: nothing installs without that tap.
 *
 * It is an Activity, not a receiver, because Android may answer the install with "ask the user"
 * (always for the first install of an app) and only something in the foreground may open that dialog.
 * See docs/specs/installing.md.
 */
class InstallActivity : Activity() {
    private lateinit var id: String
    private lateinit var pkg: String
    private lateinit var label: String
    private var uninstalling = false
    private lateinit var text: TextView

    private val status = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) = onStatus(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        text = TextView(this).apply { setPadding(64, 64, 64, 64); textSize = 16f }
        setContentView(text)
        registerReceiver(status, IntentFilter(STATUS), Context.RECEIVER_NOT_EXPORTED)
        start(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        start(intent)
    }

    override fun onDestroy() {
        unregisterReceiver(status)
        super.onDestroy()
    }

    private fun start(intent: Intent) {
        id = intent.getStringExtra("id") ?: return finish()
        pkg = intent.getStringExtra("package") ?: return finish()
        label = intent.getStringExtra("label") ?: pkg
        if (!Store(this).apk(pkg, id).exists()) {
            Notify.failed(this, pkg, label, "That build is no longer on the phone. A newer one replaced it.")
            return finish()
        }
        if (intent.getBooleanExtra("uninstall_first", false)) {
            uninstalling = true
            text.text = "Uninstalling the old $label…"
            packageManager.packageInstaller.uninstall(pkg, sender(0))
        } else {
            install()
        }
    }

    private fun sender(code: Int) = PendingIntent.getBroadcast(
        this, code, Intent(STATUS).setPackage(packageName),
        PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT).intentSender

    private fun install() {
        uninstalling = false
        text.text = "Installing $label…"
        val apk = Store(this).apk(pkg, id)
        Thread {
            try {
                val installer = packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                params.setAppPackageName(pkg)
                params.setSize(apk.length())
                // An update of an app Teleport installed needs no system dialog (Android 12+).
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                val sessionId = installer.createSession(params)
                installer.openSession(sessionId).use { session ->
                    session.openWrite("base.apk", 0, apk.length()).use { out ->
                        apk.inputStream().use { it.copyTo(out, 1 shl 16) }
                        session.fsync(out)
                    }
                    session.commit(sender(sessionId))
                }
            } catch (e: Exception) {
                Log.w("Teleport", "install failed", e)
                runOnUiThread { failed(e.message ?: e.toString(), false) }
            }
        }.start()
    }

    private fun onStatus(intent: Intent) {
        when (val code = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                if (confirm != null) startActivity(confirm)
            }
            PackageInstaller.STATUS_SUCCESS -> {
                if (uninstalling) return install()
                Prefs(this).setState(id, "installed")
                Engine.reportAsync(this, id, "installed")
                Notify.installed(this, pkg, label)
                Engine.onChange?.invoke()
                finish()
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> finish()   // I said no. The build stays ready.
            else -> {
                val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "status $code"
                val fixable = !uninstalling && (
                    "UPDATE_INCOMPATIBLE" in message || "VERSION_DOWNGRADE" in message ||
                        code == PackageInstaller.STATUS_FAILURE_CONFLICT)
                failed(message, fixable)
            }
        }
    }

    private fun failed(message: String, fixable: Boolean) {
        val why = when {
            "UPDATE_INCOMPATIBLE" in message ->
                "It is signed with a different key from the $label already installed. Uninstalling the old one first fixes that, and loses its data."
            "VERSION_DOWNGRADE" in message ->
                "It has a lower version than the $label already installed. Uninstalling the old one first fixes that, and loses its data."
            else -> "Android said: $message"
        }
        Engine.reportAsync(this, id, "failed", why)
        Notify.failed(this, pkg, label, why, if (fixable) id else null)
        finish()
    }

    companion object {
        const val STATUS = "dev.teleport.app.INSTALL_STATUS"
    }
}
