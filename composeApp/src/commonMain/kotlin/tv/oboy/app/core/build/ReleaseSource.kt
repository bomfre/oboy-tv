package tv.oboy.app.core.build

/**
 * Where Oboy TV looks for new versions: a public GitHub repository whose releases carry the APKs.
 * Change [REPOSITORY] here to move the update channel; nothing else needs to change.
 */
object ReleaseSource {
    const val REPOSITORY = "bomfre/oboy-tv"
    const val RELEASES_API = "https://api.github.com/repos/$REPOSITORY"
    const val WEBSITE = "https://github.com/$REPOSITORY"
}
