package space.stecher.scanwatch.ancs

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import space.stecher.scanwatch.data.WatchManager

/**
 * Forwards phone notifications to the watch. Category mapping as in the Withings app (`rzr.T`):
 * call → 1 (incoming call), msg/social → 4, reminder/alarm/event → 5, email → 6,
 * recommendation/promo → 7, everything else 0 (other).
 */
class AncsListener : NotificationListenerService() {
    companion object {
        fun category(c: String?): Int = when (c) {
            Notification.CATEGORY_CALL -> 1
            Notification.CATEGORY_MESSAGE, Notification.CATEGORY_SOCIAL -> 4
            Notification.CATEGORY_REMINDER, Notification.CATEGORY_ALARM, Notification.CATEGORY_EVENT -> 5
            Notification.CATEGORY_EMAIL -> 6
            Notification.CATEGORY_RECOMMENDATION, Notification.CATEGORY_PROMO -> 7
            else -> 0
        }
    }

    private fun server() = WatchManager.get(applicationContext).ancs

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val wm = WatchManager.get(applicationContext)
        if (!wm.prefs.notificationsEnabled) return
        val n = sbn.notification
        val isCall = n.category == Notification.CATEGORY_CALL
        // Skip what the app filters too: ongoing (music, downloads), group summaries, ourselves.
        if (sbn.packageName == packageName) return
        // With the call feature on, calls come from CallReceiver; the dialer's own notifications would be duplicates.
        if (wm.prefs.callsEnabled && (isCall || n.category == Notification.CATEGORY_MISSED_CALL)) return
        if ((sbn.isOngoing && !isCall) || (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if (sbn.packageName !in wm.prefs.notificationSeenApps)
            wm.prefs.notificationSeenApps = wm.prefs.notificationSeenApps + sbn.packageName
        if (!wm.prefs.notificationAllowed(sbn.packageName)) return
        val e = n.extras
        val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ?: e.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
        val text = (e.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: e.getCharSequence(Notification.EXTRA_TEXT))?.toString()
        if (title.isNullOrBlank() && text.isNullOrBlank()) return
        val sub = e.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
        val appName = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        }.getOrDefault(sbn.packageName)
        val cat = category(n.category)
        server().post(sbn.key, cat, sbn.packageName + (n.category?.let { "-$it" } ?: ""),
            title ?: appName, sub ?: appName, text, runCatching { n.smallIcon?.loadDrawable(this) }.getOrNull())
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        server().remove(sbn.key)
    }
}
