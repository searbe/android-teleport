package dev.teleport.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.IBinder
import android.os.SystemClock
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log

/**
 * Work mode. While it is on, this foreground service exists: it shows the permanent notification,
 * keeps the poll alarm going and starts a check when an unmetered network appears (for a build held
 * for the data budget). The checks themselves run in [Engine].
 */
class WorkService : Service() {
    private val unmetered = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = Engine.check(this@WorkService)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(Notify.WORK_ID, Notify.work(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        val wifiLike = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            .build()
        getSystemService(ConnectivityManager::class.java).registerNetworkCallback(wifiLike, unmetered)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Engine.check(this)
        Poll.schedule(this)
        return START_STICKY
    }

    override fun onDestroy() {
        getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(unmetered)
        Poll.cancel(this)
        super.onDestroy()
    }

    companion object {
        /** The one place work mode is switched. Throws if Android won't let the service start now. */
        fun set(c: Context, on: Boolean) {
            Prefs(c).workMode = on
            val service = Intent(c, WorkService::class.java)
            if (on) {
                try {
                    c.startForegroundService(service)
                } catch (e: Exception) {
                    Prefs(c).workMode = false
                    throw e
                }
            } else {
                c.stopService(service)
            }
            TileService.requestListeningState(c, android.content.ComponentName(c, WorkTile::class.java))
            Engine.onChange?.invoke()
        }
    }
}

/** The poll alarm: one check every [SECONDS] while work mode is on, waking the phone to do it. */
object Poll {
    const val SECONDS = 60L

    private fun intent(c: Context) = PendingIntent.getBroadcast(
        c, 0, Intent(c, PollReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        val at = SystemClock.elapsedRealtime() + SECONDS * 1000
        if (am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, intent(c))
        } else {
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, intent(c))
        }
    }

    fun cancel(c: Context) = c.getSystemService(AlarmManager::class.java).cancel(intent(c))
}

class PollReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        if (!Prefs(c).workMode) return
        Engine.check(c)
        Poll.schedule(c)
    }
}

/**
 * Teleport updating itself is killed mid-install, so [InstallActivity] never hears that it worked.
 * When the new version starts, any build of Teleport no newer than the one running is installed:
 * record that, tell the server, and take down its "New build ready" notification.
 */
object Own {
    fun settle(c: Context) {
        val p = Prefs(c)
        var settled = false
        for (b in p.recent().reversed()) {      // oldest first, so the newest ends up as the installed one
            if (b.getString("package") != c.packageName || b.getString("state") != "downloaded") continue
            if (b.optInt("version_code") > BuildConfig.VERSION_CODE) continue
            p.setInstalled(c.packageName, b.getString("id"))
            Engine.reportAsync(c, b.getString("id"), "installed")
            settled = true
        }
        if (settled) Notify.cancelReady(c, c.packageName)
    }
}

/** After a reboot, or after Teleport updates itself, work mode carries on if it was on. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        Own.settle(c)
        if (!Prefs(c).workMode) return
        try {
            WorkService.set(c, true)
        } catch (e: Exception) {
            Log.w("Teleport", "couldn't restart work mode: ${e.message}")
        }
    }
}

/** The buttons on notifications. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        when (intent.action) {
            LATER -> Notify.cancelReady(c, intent.getStringExtra("package") ?: "")
            WAIT -> Notify.cancelHeld(c)
            ALLOW_MORE -> {
                val p = Prefs(c)
                p.allowMore()
                p.heldAsked = null
                Notify.cancelHeld(c)
                Engine.check(c)
            }
            WORK_OFF -> WorkService.set(c, false)
            PAUSE -> Engine.pause(c)
        }
    }

    companion object {
        const val LATER = "dev.teleport.app.LATER"
        const val WAIT = "dev.teleport.app.WAIT"
        const val ALLOW_MORE = "dev.teleport.app.ALLOW_MORE"
        const val WORK_OFF = "dev.teleport.app.WORK_OFF"
        const val PAUSE = "dev.teleport.app.PAUSE"
    }
}

/** The tile in the pull-down tray. It flips the same setting as the switch in the app. */
class WorkTile : TileService() {
    override fun onStartListening() = show()

    override fun onClick() {
        val on = !Prefs(this).workMode
        try {
            WorkService.set(this, on)
        } catch (e: Exception) {
            // Android wouldn't start the service from here: open the app, which can.
            val open = Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("work_mode", on)
            startActivityAndCollapse(PendingIntent.getActivity(
                this, 1, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
        show()
    }

    private fun show() {
        val tile = qsTile ?: return
        val on = Prefs(this).workMode
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Teleport"
        tile.subtitle = if (on) "Work mode on" else "Work mode off"
        tile.updateTile()
    }
}
