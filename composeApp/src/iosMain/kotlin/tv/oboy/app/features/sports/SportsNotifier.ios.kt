package tv.oboy.app.features.sports

import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter

internal actual object SportsNotifier {
    private const val PREFIX = "sports:"

    /** iOS keeps at most 64 waiting notifications per app, and episode alerts need some of them. */
    private const val MAX_WAITING = 40

    private var lastScheduled: Set<String>? = null

    actual fun schedule(list: List<SportsNotification>) {
        val next = list.sortedBy { it.atEpochMs }.take(MAX_WAITING)
        val signature = next.map { "${it.id}@${it.atEpochMs}" }.toSet()
        if (signature == lastScheduled) return
        lastScheduled = signature

        val center = UNUserNotificationCenter.currentNotificationCenter()
        val keep = next.map { PREFIX + it.id }.toSet()
        center.getPendingNotificationRequestsWithCompletionHandler { pending ->
            val stale = pending.orEmpty().filterIsInstance<UNNotificationRequest>()
                .map { it.identifier }
                .filter { it.startsWith(PREFIX) && it !in keep }
            if (stale.isNotEmpty()) center.removePendingNotificationRequestsWithIdentifiers(stale)
        }
        if (next.isEmpty()) return
        // iOS shows its question only the first time; later calls answer straight away.
        center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { granted, _ ->
            if (!granted) return@requestAuthorizationWithOptions
            val now = NSDate().timeIntervalSince1970
            for (n in next) {
                val delay = n.atEpochMs / 1000.0 - now
                if (delay > 0) add(PREFIX + n.id, n.title, n.text, delay)
            }
        }
    }

    actual fun showNow(id: String, title: String, text: String) = add(PREFIX + id, title, text, null)

    private fun add(id: String, title: String, text: String, delaySeconds: Double?) {
        val content = UNMutableNotificationContent().apply {
            setTitle(title)
            setBody(text)
            setSound(UNNotificationSound.defaultSound)
        }
        val trigger = delaySeconds?.let { UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(it, repeats = false) }
        UNUserNotificationCenter.currentNotificationCenter()
            .addNotificationRequest(UNNotificationRequest.requestWithIdentifier(id, content, trigger)) { _ -> }
    }
}
