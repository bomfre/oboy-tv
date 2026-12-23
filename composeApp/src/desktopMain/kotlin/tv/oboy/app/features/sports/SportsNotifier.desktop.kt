package tv.oboy.app.features.sports

/** The desktop app shows sports alerts as in-app pop-ups only. */
internal actual object SportsNotifier {
    actual fun schedule(list: List<SportsNotification>) {}
    actual fun showNow(id: String, title: String, text: String) {}
}
