package space.stecher.scanwatch.ancs

import android.Manifest
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.telephony.TelephonyManager
import space.stecher.scanwatch.R
import space.stecher.scanwatch.data.WatchManager

/**
 * Incoming calls to the watch (like the Withings app's `PhoneCallReceiver`): listens to PHONE_STATE, resolves the
 * caller's name from the contacts and drives [CallTracker]. The number needs READ_CALL_LOG, the name READ_CONTACTS;
 * without them the watch shows "Unbekannter Anrufer". Calls are skipped in Do Not Disturb, as in the Withings app.
 */
class CallReceiver : BroadcastReceiver() {
    companion object {
        const val APP_INCOMING = "space.stecher.scanwatch-call"
        const val APP_MISSED = "space.stecher.scanwatch-missedcall"

        /** Sends [CallTracker] actions to the watch; posts are dropped in Do Not Disturb, removals always go out. */
        fun apply(ctx: Context, actions: List<CallTracker.Action>, quiet: Boolean = false) {
            val ancs = WatchManager.get(ctx).ancs
            for (a in actions) when (a) {
                is CallTracker.Action.Remove -> ancs.remove(a.key)
                is CallTracker.Action.Post -> if (!quiet) {
                    val incoming = a.category == CallTracker.CATEGORY_INCOMING
                    val what = if (incoming) "Eingehender Anruf" else "Verpasster Anruf"
                    ancs.post(a.key, a.category, if (incoming) APP_INCOMING else APP_MISSED, a.caller, what, what,
                        ctx.getDrawable(if (incoming) R.drawable.ic_call_incoming else R.drawable.ic_call_missed))
                }
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val ctx = context.applicationContext
        val wm = WatchManager.get(ctx)
        if (!wm.prefs.notificationsEnabled || !wm.prefs.callsEnabled) return
        val state = when (intent.getStringExtra(TelephonyManager.EXTRA_STATE)) {
            TelephonyManager.EXTRA_STATE_RINGING -> CallTracker.State.RINGING
            TelephonyManager.EXTRA_STATE_OFFHOOK -> CallTracker.State.OFFHOOK
            TelephonyManager.EXTRA_STATE_IDLE -> CallTracker.State.IDLE
            else -> return
        }
        @Suppress("DEPRECATION")
        val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)?.takeIf { it.isNotBlank() }
        val who = number?.let { contactName(ctx, it) ?: it }
        apply(ctx, wm.calls.onState(state, who), doNotDisturb(ctx))
    }

    private fun contactName(ctx: Context, number: String): String? {
        if (ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        return runCatching {
            ctx.contentResolver.query(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    /** Priority-only, alarms-only and total silence all suppress calls on the watch (Withings `ve0.e`). */
    private fun doNotDisturb(ctx: Context): Boolean =
        ctx.getSystemService(NotificationManager::class.java).currentInterruptionFilter.let {
            it == NotificationManager.INTERRUPTION_FILTER_PRIORITY || it == NotificationManager.INTERRUPTION_FILTER_NONE ||
                it == NotificationManager.INTERRUPTION_FILTER_ALARMS
        }
}
