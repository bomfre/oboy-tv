package tv.oboy.app.features.library

internal expect object LibraryClock {
    fun nowEpochMs(): Long
}
