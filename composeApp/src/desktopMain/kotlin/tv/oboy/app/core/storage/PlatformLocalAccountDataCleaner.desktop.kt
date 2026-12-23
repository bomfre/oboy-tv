package tv.oboy.app.core.storage

import tv.oboy.app.desktop.Context

internal actual object PlatformLocalAccountDataCleaner {
    private val preferenceNames = listOf(
        "episode_shuffle",
        "oboy_addons",
        "oboy_library",
        "oboy_library_display_settings",
        "oboy_home_catalog_settings",
        "oboy_player_settings",
        "torrent_settings",
        "oboy_profile_cache",
        "oboy_avatar_cache",
        "oboy_profile_pin_cache",
        "oboy_theme_settings",
        "oboy_poster_card_style",
        "oboy_debrid_settings",
        "oboy_mdblist_settings",
        "oboy_mdblist_auth",
        "oboy_mdblist_sync",
        "oboy_auth",
        "oboy_trakt_auth",
        "oboy_simkl_auth",
        "oboy_simkl_sync",
        "oboy_trakt_library",
        "oboy_trakt_settings",
        "oboy_watched",
        "oboy_stream_link_cache",
        "oboy_stream_badge_settings",
        "oboy_continue_watching_preferences",
        "oboy_cw_enrichment",
        "oboy_episode_release_notifications",
        "oboy_episode_release_notifications_platform",
        "oboy_calendar",
        "oboy_watch_progress",
        "oboy_discover_selection",
        "oboy_collection_mobile_settings",
        "oboy_collections",
        "oboy_plugins",
        "oboy_member_access",
    )

    private var appContext: Context? = null

    fun initialize(context: Context) {
        appContext = context.applicationContext
    }

    actual fun wipe() {
        val context = appContext ?: return
        preferenceNames.forEach { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
        }
        context.filesDir.resolve("oboy_plugin_scrapers").deleteRecursively()
    }
}
