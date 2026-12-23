package tv.oboy.app.features.profiles

import tv.oboy.app.core.ui.OboyToastController
import oboy.composeapp.generated.resources.Res
import oboy.composeapp.generated.resources.profile_already_active
import org.jetbrains.compose.resources.getString

internal sealed interface RememberedStartup {
    data object None : RememberedStartup
    data class Enter(val profile: OboyProfile) : RememberedStartup
    data class Unlock(val profile: OboyProfile) : RememberedStartup
}

internal fun rememberedStartup(
    profiles: List<OboyProfile>,
    rememberLastProfileEnabled: Boolean,
    hasEverSelectedProfile: Boolean,
    activeProfileIndex: Int,
): RememberedStartup {
    if (!rememberLastProfileEnabled || !hasEverSelectedProfile) return RememberedStartup.None
    val profile = profiles.find { it.profileIndex == activeProfileIndex } ?: return RememberedStartup.None
    return if (profile.pinEnabled) RememberedStartup.Unlock(profile) else RememberedStartup.Enter(profile)
}

internal fun routeProfileSelection(
    profile: OboyProfile,
    isEditMode: Boolean,
    activeProfileIndex: Int? = null,
    onEditProfile: (OboyProfile) -> Unit,
    onActiveProfileSelected: (OboyProfile) -> Unit,
    onPinRequired: (OboyProfile) -> Unit,
    onProfileSelected: (OboyProfile) -> Unit,
) {
    when {
        isEditMode -> onEditProfile(profile)
        profile.profileIndex == activeProfileIndex -> onActiveProfileSelected(profile)
        profile.pinEnabled -> onPinRequired(profile)
        else -> onProfileSelected(profile)
    }
}

internal suspend fun showAlreadyActiveProfileToast(profile: OboyProfile) {
    OboyToastController.show(getString(Res.string.profile_already_active, profile.name))
}
