package tv.oboy.app.features.iptv

/** Broad genres that playlist categories are sorted into, so hundreds of categories can be browsed by kind. */
enum class LiveGenre(val label: String) {
    GENERAL("General"), SPORTS("Sports"), MOVIES_SERIES("Movies & Series"), KIDS("Kids"),
    DOCUMENTARY("Documentary"), NEWS("News"), MUSIC("Music"), REGIONAL("Regional"),
    LIFESTYLE("Lifestyle"), RELIGION("Religion"), OTHER("Other");

    companion object {
        private val words = mapOf(
            SPORTS to listOf(
                "sport", "deport", "futbol", "football", "soccer", "nba", "nfl", "nhl", "mlb", "ufc", "boxe", "boxing",
                "f1", "formula", "tennis", "golf", "cricket", "rugby", "espn", "bein", "dazn", "eventos", "events", "ppv",
                "pay-per-view", "pay per view", "match", "liga", "league", "motor", "racing", "wwe", "fight",
                "basketball", "baseball", "hockey", "volleyball", "handball", "cycling", "wrestling", "mma", "darts", "snooker",
            ),
            KIDS to listOf("kid", "child", "infantil", "enfant", "cartoon", "anime", "junior", "disney", "nick", "baby", "jeunesse"),
            DOCUMENTARY to listOf("documen", "doc", "nature", "history", "historia", "discovery", "nat geo", "science", "cultura", "culture", "animal"),
            NEWS to listOf("news", "noticia", "info", "actualite", "nachricht", "journal"),
            MUSIC to listOf("music", "musica", "musique", "radio", "mtv", "hits", "concert"),
            MOVIES_SERIES to listOf("movie", "film", "cine", "pelicula", "series", "serie", "vod", "premiere", "hbo", "netflix", "drama", "novela"),
            LIFESTYLE to listOf("lifestyle", "food", "cook", "cocina", "travel", "viaje", "fashion", "moda", "home", "hogar", "shopping", "health"),
            RELIGION to listOf("relig", "christ", "church", "islam", "quran", "gospel", "catol", "evangel", "faith", "bible"),
            REGIONAL to listOf("regional", "local", "region", "city", "state", "provincia", "estado"),
            OTHER to listOf("adult", "xxx", "18+", "test", "backup", "other", "otros", "misc", "24/7", "24-7"),
        )
        private val order = listOf(OTHER, SPORTS, KIDS, NEWS, DOCUMENTARY, MUSIC, RELIGION, LIFESTYLE, MOVIES_SERIES, REGIONAL)

        /** The genre a category most likely belongs to, from its name. */
        fun of(category: String): LiveGenre {
            val f = " ${category.lowercase()} "
            for (g in order) {
                for (w in words.getValue(g)) {
                    val hit = if (w.length <= 3) {
                        Regex("[^a-z0-9]" + Regex.escape(w)).containsMatchIn(f)
                    } else {
                        f.contains(w)
                    }
                    if (hit) return g
                }
            }
            return GENERAL
        }

        private val eventName = Regex("""(?i)(\s(vs?\.?|@)\s|\blive\b|en vivo|directo|\d{1,2}:\d{2})""")

        /** A per-event channel named after the game ("Arsenal vs Chelsea", "LIVE: ..."). */
        fun looksLikeLiveEvent(name: String): Boolean = eventName.containsMatchIn(name)
    }
}
