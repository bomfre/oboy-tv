package tv.oboy.app.features.notifications

/** Desktop has no scheduled notifications yet; reminders stay in the app. */
internal actual object EpisodeReleaseNotificationPlatform {
    actual suspend fun notificationsAuthorized(): Boolean = false
    actual suspend fun requestAuthorization(): Boolean = false
    actual suspend fun scheduleEpisodeReleaseNotifications(requests: List<EpisodeReleaseNotificationRequest>) {}
    actual suspend fun clearScheduledEpisodeReleaseNotifications() {}
}
