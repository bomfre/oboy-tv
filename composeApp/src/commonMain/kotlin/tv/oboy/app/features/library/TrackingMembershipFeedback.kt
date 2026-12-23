package tv.oboy.app.features.library

import tv.oboy.app.core.ui.OboyToastController
import tv.oboy.app.features.tracking.TrackingLibraryTab
import tv.oboy.app.features.tracking.TrackingMembershipApplyResult
import tv.oboy.app.features.tracking.TrackingProviderId
import tv.oboy.app.features.tracking.TrackingProviderRegistry
import oboy.composeapp.generated.resources.Res
import oboy.composeapp.generated.resources.library_added_to_status
import oboy.composeapp.generated.resources.library_added_toast
import oboy.composeapp.generated.resources.library_removed_toast
import oboy.composeapp.generated.resources.tracking_list_status_rewritten
import org.jetbrains.compose.resources.getString

internal suspend fun toggleLibraryWithFeedback(
    item: LibraryItem,
    failureMessage: String,
    onRemovalConfirmation: (PendingTrackingMembershipRemoval) -> Unit,
) {
    val wasSaved = LibraryRepository.isSaved(item.id, item.type)
    val toggle: suspend (Set<TrackingProviderId>) -> TrackingMembershipApplyResult = { confirmedProviders ->
        LibraryRepository.toggleSaved(item = item, confirmedRemovalProviders = confirmedProviders)
    }
    val showFailure: suspend (Throwable) -> Unit = { error ->
        OboyToastController.show(error.message ?: failureMessage)
    }
    executeTrackingMembershipOperation(
        operation = { toggle(emptySet()) },
        onSuccess = { result ->
            if (result.requiresRemovalConfirmation) {
                onRemovalConfirmation(
                    PendingTrackingMembershipRemoval(
                        itemTitle = item.name,
                        confirmations = result.requiredRemovalConfirmations,
                        retry = toggle,
                        onApplied = { applied -> showLibraryToggleFeedback(applied, wasSaved) },
                        onFailure = showFailure,
                    ),
                )
            } else {
                showLibraryToggleFeedback(result, wasSaved)
            }
        },
        onFailure = showFailure,
    )
}

private suspend fun showLibraryToggleFeedback(result: TrackingMembershipApplyResult, wasSaved: Boolean) {
    if (result.rewrites.isNotEmpty()) {
        showTrackingMembershipRewriteFeedback(result)
        return
    }
    val addedStatus = result.addedStatus
    OboyToastController.show(
        when {
            addedStatus != null -> getString(Res.string.library_added_to_status, getString(addedStatus.titleResource))
            wasSaved -> getString(Res.string.library_removed_toast)
            else -> getString(Res.string.library_added_toast)
        },
    )
}

internal suspend fun showTrackingMembershipRewriteFeedback(result: TrackingMembershipApplyResult) {
    val rewrite = result.rewrites.firstOrNull() ?: return
    val providerName = TrackingProviderRegistry.authProvider(rewrite.providerId)
        ?.descriptor
        ?.displayName
        ?: rewrite.providerId.storageId.replaceFirstChar { char -> char.titlecase() }
    val tabs = TrackingProviderRegistry.libraryProvider(rewrite.providerId)?.snapshot()?.tabs.orEmpty()
    val requestedTitle = tabs.statusTitle(rewrite.requestedListKey, providerName)
    val resolvedTitle = tabs.statusTitle(rewrite.resolvedListKey, providerName)
    OboyToastController.show(
        getString(
            Res.string.tracking_list_status_rewritten,
            providerName,
            resolvedTitle,
            requestedTitle,
        ),
    )
}

private fun List<TrackingLibraryTab>.statusTitle(
    key: String,
    providerName: String,
): String = firstOrNull { tab -> tab.key == key }
    ?.title
    ?.removePrefix("$providerName ")
    ?: key.substringAfterLast(':')
