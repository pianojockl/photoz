package org.pianojockl.sift.data.vpn

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.pianojockl.sift.R
import java.net.InetSocketAddress
import java.net.Socket

enum class RethinkAction {
    STARTED,
    STOPPED,
    PAUSED,
    RESUMED,
    NOT_INSTALLED,
    NOT_CONFIGURED,
    FAILED,
}

fun RethinkAction.messageRes(): Int = when (this) {
    RethinkAction.STARTED -> R.string.rethink_started
    RethinkAction.STOPPED -> R.string.rethink_stopped
    RethinkAction.PAUSED -> R.string.rethink_paused
    RethinkAction.RESUMED -> R.string.rethink_resumed
    RethinkAction.NOT_INSTALLED -> R.string.rethink_not_installed
    RethinkAction.NOT_CONFIGURED -> R.string.rethink_missing_ids
    RethinkAction.FAILED -> R.string.rethink_failed
}

/**
 * Sends RethinkDNS automation broadcasts (v058+) to start/stop its WireGuard
 * tunnels. RethinkDNS keeps the keys and tunnel; Sift only asks it to act.
 */
object RethinkVpn {

    const val PACKAGE = "com.celzero.bravedns"
    const val ACTION_WG_START = "com.celzero.bravedns.intent.action.WG_START"
    const val ACTION_WG_STOP = "com.celzero.bravedns.intent.action.WG_STOP"
    const val ACTION_WG_PAUSE = "com.celzero.bravedns.intent.action.WG_PAUSE"
    const val ACTION_WG_RESUME = "com.celzero.bravedns.intent.action.WG_RESUME"

    fun isInstalled(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(PACKAGE, 0)
    }.isSuccess

    fun sendAction(
        context: Context,
        action: String,
        wgIds: String,
        success: RethinkAction,
    ): RethinkAction {
        if (wgIds.trim().isEmpty()) return RethinkAction.NOT_CONFIGURED
        if (!isInstalled(context)) return RethinkAction.NOT_INSTALLED
        return if (send(context, action, wgIds)) success else RethinkAction.FAILED
    }

    /**
     * Probes the NAS first: if SMB port 445 is reachable the tunnel is
     * assumed up and gets stopped, otherwise WireGuard is started.
     */
    suspend fun toggle(context: Context, host: String, wgIds: String): RethinkAction {
        if (wgIds.trim().isEmpty()) return RethinkAction.NOT_CONFIGURED
        if (!isInstalled(context)) return RethinkAction.NOT_INSTALLED
        val reachable = host.isNotBlank() && withContext(Dispatchers.IO) {
            runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, SMB_PORT), PROBE_TIMEOUT_MS)
                    true
                }
            }.getOrDefault(false)
        }
        return if (reachable) {
            if (send(context, ACTION_WG_STOP, wgIds)) {
                RethinkAction.STOPPED
            } else {
                RethinkAction.FAILED
            }
        } else {
            if (send(context, ACTION_WG_START, wgIds)) {
                RethinkAction.STARTED
            } else {
                RethinkAction.FAILED
            }
        }
    }

    fun open(context: Context): Boolean {
        val launch = context.packageManager.getLaunchIntentForPackage(PACKAGE) ?: return false
        return runCatching {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            true
        }.getOrDefault(false)
    }

    private fun send(context: Context, action: String, wgIds: String): Boolean = runCatching {
        val intent = Intent(action).apply {
            setPackage(PACKAGE)
            putExtra(EXTRA_SENDER, context.packageName)
            putExtra(EXTRA_WG_IDS, wgIds.trim())
        }
        context.sendBroadcast(intent)
        true
    }.getOrDefault(false)

    private const val EXTRA_SENDER = "sender"
    private const val EXTRA_WG_IDS = "wg_ids"
    private const val SMB_PORT = 445
    private const val PROBE_TIMEOUT_MS = 700
}
