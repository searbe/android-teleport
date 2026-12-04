package dev.teleport.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.json.JSONObject

/** Every notification Teleport shows. The channels are in docs/plans/app.md. */
object Notify {
    private const val WORK = "work"
    private const val PROGRESS = "progress"
    private const val BUILDS = "builds"
    private const val BUDGET = "budget"

    const val WORK_ID = 1
    private const val PROGRESS_ID = 2
    private const val BUDGET_ID = 3
    fun buildId(pkg: String) = 100 + (pkg.hashCode() and 0xffff)
    private fun resultId(pkg: String) = 100_000 + (pkg.hashCode() and 0xffff)

    private fun manager(c: Context): NotificationManager {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(listOf(
            NotificationChannel(WORK, "Work mode", NotificationManager.IMPORTANCE_MIN),
            NotificationChannel(PROGRESS, "Downloads", NotificationManager.IMPORTANCE_LOW),
            NotificationChannel(BUILDS, "Builds", NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(BUDGET, "Data budget", NotificationManager.IMPORTANCE_HIGH),
        ))
        return nm
    }

    private fun builder(c: Context, channel: String): Notification.Builder {
        manager(c)
        return Notification.Builder(c, channel).setSmallIcon(R.drawable.ic_teleport)
            .setColor(c.getColor(R.color.icon_background))   // without a colour the icon is white on white
    }

    private fun openApp(c: Context): PendingIntent = PendingIntent.getActivity(
        c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    private fun action(c: Context, what: String, pkg: String = ""): PendingIntent = PendingIntent.getBroadcast(
        c, (what + pkg).hashCode(),
        Intent(c, ActionReceiver::class.java).setAction(what).putExtra("package", pkg),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun installIntent(c: Context, id: String, pkg: String, label: String, uninstallFirst: Boolean = false): Intent =
        Intent(c, InstallActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("id", id).putExtra("package", pkg).putExtra("label", label)
            .putExtra("uninstall_first", uninstallFirst)

    private fun install(c: Context, id: String, pkg: String, label: String, uninstallFirst: Boolean): PendingIntent =
        PendingIntent.getActivity(
            c, (id + uninstallFirst).hashCode(), installIntent(c, id, pkg, label, uninstallFirst),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun work(c: Context): Notification = builder(c, WORK)
        .setContentTitle("Work mode is on")
        .setContentText("Checking for new builds every minute")
        .setOngoing(true)
        .setContentIntent(openApp(c))
        .addAction(Notification.Action.Builder(null, "Turn off", action(c, ActionReceiver.WORK_OFF)).build())
        .build()

    fun speed(bytesPerSecond: Long): String =
        if (bytesPerSecond >= Prefs.MB) "%.1f MB/s".format(bytesPerSecond / 1e6) else "${bytesPerSecond / 1000} kB/s"

    fun progressText(done: Long, total: Long, bytesPerSecond: Long, reconnecting: Boolean): String =
        "${mb(done)} of ${mb(total)} - " + if (reconnecting) "reconnecting" else speed(bytesPerSecond)

    fun progress(c: Context, label: String, done: Long, total: Long, bytesPerSecond: Long, reconnecting: Boolean) {
        val n = builder(c, PROGRESS)
            .setContentTitle("Downloading $label")
            .setContentText(progressText(done, total, bytesPerSecond, reconnecting))
            .addAction(Notification.Action.Builder(null, "Pause", action(c, ActionReceiver.PAUSE)).build())
            .setProgress(1000, if (total > 0) (done * 1000 / total).toInt() else 0, total == 0L)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp(c))
            .build()
        manager(c).notify(PROGRESS_ID, n)
    }

    fun cancelProgress(c: Context) = manager(c).cancel(PROGRESS_ID)

    fun ready(c: Context, build: JSONObject) {
        val pkg = build.getString("package")
        val id = build.getString("id")
        val label = build.optString("label").ifEmpty { pkg }
        val message = build.optString("message")
        val version = build.optInt("version_code")
        val what = if (version > 0) "$label, version $version" else label
        val n = builder(c, BUILDS)
            .setContentTitle(if (message.isEmpty()) "New build ready" else "New build ready: $message")
            .setContentText(what)
            .setStyle(Notification.BigTextStyle().bigText(what))
            .setContentIntent(openApp(c))
            .addAction(Notification.Action.Builder(null, "Install", install(c, id, pkg, label, false)).build())
            .addAction(Notification.Action.Builder(null, "Later", action(c, ActionReceiver.LATER, pkg)).build())
            .build()
        manager(c).cancel(resultId(pkg))
        manager(c).notify(buildId(pkg), n)
    }

    fun cancelReady(c: Context, pkg: String) = manager(c).cancel(buildId(pkg))

    fun installed(c: Context, pkg: String, label: String) {
        val launch = c.packageManager.getLaunchIntentForPackage(pkg)
        // An app with nothing to open (no launcher activity) is installed all the same: don't promise a tap.
        val b = builder(c, BUILDS).setContentTitle(if (launch != null) "Installed - tap to open" else "Installed")
            .setContentText(label).setAutoCancel(true)
        if (launch != null) {
            b.setContentIntent(PendingIntent.getActivity(
                c, pkg.hashCode(), launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
        manager(c).cancel(buildId(pkg))
        manager(c).notify(resultId(pkg), b.build())
    }

    /** [uninstallId] set: Android refused the update, and uninstalling the old app first would fix it. */
    fun failed(c: Context, pkg: String, label: String, why: String, uninstallId: String? = null) {
        val b = builder(c, BUILDS)
            .setContentTitle("$label wasn't installed")
            .setContentText(why)
            .setStyle(Notification.BigTextStyle().bigText(why))
            .setContentIntent(openApp(c))
            .setAutoCancel(true)
        if (uninstallId != null) {
            b.addAction(Notification.Action.Builder(
                null, "Uninstall old & install", install(c, uninstallId, pkg, label, true)).build())
        }
        manager(c).notify(resultId(pkg), b.build())
    }

    fun held(c: Context, missing: Long, allowance: Long) {
        val text = "New build (${mb(missing)} to download) waiting - would go over today's " +
            "${mb(allowance)} mobile-data budget"
        val n = builder(c, BUDGET)
            .setContentTitle("Build waiting for Wi-Fi")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(openApp(c))
            .addAction(Notification.Action.Builder(
                null, "Download anyway (+${Prefs.EXTRA_MB} MB)", action(c, ActionReceiver.ALLOW_MORE)).build())
            .addAction(Notification.Action.Builder(null, "Wait for Wi-Fi", action(c, ActionReceiver.WAIT)).build())
            .build()
        manager(c).notify(BUDGET_ID, n)
    }

    fun cancelHeld(c: Context) = manager(c).cancel(BUDGET_ID)

    fun mb(bytes: Long): String =
        if (bytes in 1 until 10 * Prefs.MB) "%.1f MB".format(bytes / 1e6) else "${bytes / Prefs.MB} MB"
}
