package tv.oboy.app.core.auth

import co.touchlab.kermit.Logger
import tv.oboy.app.core.network.SupabaseProvider
import tv.oboy.app.core.storage.LocalAccountDataCleaner
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.postgrest.postgrest
import tv.oboy.app.core.sync.AppStateSync
import tv.oboy.app.core.sync.GuestUpgrade
import tv.oboy.app.features.profiles.ProfileRepository
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import oboy.composeapp.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString

private const val KEY_HAD_ACCOUNT_SESSION = "had_account_session"
private const val KEY_SIGNED_OUT_NOTICE = "signed_out_notice"

/** A code was emailed and the person has to type it in: to confirm a new account, or to choose a new password. */
data class PendingEmailCode(val email: String, val purpose: Purpose) {
    enum class Purpose { ConfirmAccount, ResetPassword }
}

object AuthRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val log = Logger.withTag("AuthRepository")

    private val _state = MutableStateFlow<AuthState>(AuthState.Loading)
    val state: StateFlow<AuthState> = _state.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _pendingEmailCode = MutableStateFlow<PendingEmailCode?>(null)
    val pendingEmailCode: StateFlow<PendingEmailCode?> = _pendingEmailCode.asStateFlow()

    private var initialized = false
    private var sessionStatusJob: Job? = null
    private var validatedRemoteUserId: String? = null
    private val refreshMutex = Mutex()

    fun initialize() {
        if (initialized) return
        initialized = true

        val savedAnonId = AuthStorage.loadAnonymousUserId()
        val offline = tv.oboy.app.core.network.ServerConfigurationRepository.active.value.backendUrl ==
            tv.oboy.app.core.network.OFFLINE_BACKEND_URL
        if (offline) {
            // No account server: use the app as a local guest, with no sign-in screen.
            if (savedAnonId == null) signInAnonymously() else _state.value = AuthState.Authenticated(savedAnonId, null, true)
            return
        }
        if (savedAnonId != null) {
            _state.value = AuthState.Authenticated(
                userId = savedAnonId,
                email = null,
                isAnonymous = true,
            )
        }

        sessionStatusJob = scope.launch {
            if (AuthStorage.loadFlag(KEY_SIGNED_OUT_NOTICE)) {
                _error.value = getString(Res.string.auth_notice_signed_out)
            }
            SupabaseProvider.client.auth.sessionStatus.collect { status ->
                if (AuthStorage.loadAnonymousUserId() != null || holdSessionUpdates) return@collect
                when (status) {
                    is SessionStatus.Authenticated -> {
                        val user = status.session.user
                        val userId = user?.id.orEmpty()
                        if (!validateRemoteSession(userId)) return@collect
                        AuthStorage.saveFlag(KEY_HAD_ACCOUNT_SESSION, true)
                        AuthStorage.saveFlag(KEY_SIGNED_OUT_NOTICE, false)
                        _state.value = AuthState.Authenticated(
                            userId = userId,
                            email = user?.email,
                            isAnonymous = false,
                        )
                    }
                    is SessionStatus.NotAuthenticated -> {
                        if (AuthStorage.loadFlag(KEY_HAD_ACCOUNT_SESSION)) {
                            resetAfterLostSession()
                        } else {
                            _state.value = AuthState.Unauthenticated
                        }
                    }
                    is SessionStatus.Initializing -> {
                        if (AuthStorage.loadAnonymousUserId() == null) {
                            _state.value = AuthState.Loading
                        }
                    }
                    is SessionStatus.RefreshFailure -> Unit
                }
            }
        }
    }

    private suspend fun validateRemoteSession(userId: String): Boolean {
        if (userId.isBlank() || validatedRemoteUserId == userId) return true

        return runCatching {
            SupabaseProvider.client.auth.retrieveUserForCurrentSession(false)
            validatedRemoteUserId = userId
            true
        }.getOrElse { e ->
            val invalid = if (e.isJwtExpiredError()) refreshRejected() else e.isInvalidSessionError()
            if (invalid) {
                log.w(e) { "Stored Supabase session no longer belongs to an active account; clearing local auth" }
                clearLocalSessionAfterRemoteInvalidation()
                false
            } else {
                log.w(e) { "Unable to validate stored Supabase session; keeping cached auth state" }
                true
            }
        }
    }

    @OptIn(ExperimentalUuidApi::class)
    fun signInAnonymously() {
        _error.value = null
        val userId = Uuid.random().toString()
        AuthStorage.saveAnonymousUserId(userId)
        _state.value = AuthState.Authenticated(
            userId = userId,
            email = null,
            isAnonymous = true,
        )
    }

    suspend fun signUpWithEmail(email: String, password: String): Result<Unit> = signInStep(Res.string.auth_sign_up_failed) {
        SupabaseProvider.client.auth.signUpWith(Email) {
            this.email = email.trim()
            this.password = password
        }
        // No session yet means the server wants the address confirmed first.
        if (SupabaseProvider.client.auth.currentSessionOrNull() == null) {
            _pendingEmailCode.value = PendingEmailCode(email.trim(), PendingEmailCode.Purpose.ConfirmAccount)
        } else {
            finishSignIn()
        }
    }

    suspend fun signInWithEmail(email: String, password: String): Result<Unit> = signInStep(Res.string.auth_sign_in_failed) {
        try {
            SupabaseProvider.client.auth.signInWith(Email) {
                this.email = email.trim()
                this.password = password
            }
        } catch (error: AuthRestException) {
            if (!error.isEmailNotConfirmed()) throw error
            SupabaseProvider.client.auth.resendEmail(OtpType.Email.SIGNUP, email.trim())
            _pendingEmailCode.value = PendingEmailCode(email.trim(), PendingEmailCode.Purpose.ConfirmAccount)
            return@signInStep
        }
        finishSignIn()
    }

    /** Emails a code for choosing a new password. */
    suspend fun requestPasswordReset(email: String): Result<Unit> = signInStep(Res.string.auth_sign_in_failed) {
        SupabaseProvider.client.auth.resetPasswordForEmail(email.trim())
        _pendingEmailCode.value = PendingEmailCode(email.trim(), PendingEmailCode.Purpose.ResetPassword)
    }

    suspend fun resendEmailCode(): Result<Unit> = signInStep(Res.string.auth_sign_in_failed) {
        val pending = _pendingEmailCode.value ?: return@signInStep
        when (pending.purpose) {
            PendingEmailCode.Purpose.ConfirmAccount ->
                SupabaseProvider.client.auth.resendEmail(OtpType.Email.SIGNUP, pending.email)
            PendingEmailCode.Purpose.ResetPassword ->
                SupabaseProvider.client.auth.resetPasswordForEmail(pending.email)
        }
    }

    /** Checks the emailed code, sets [newPassword] when resetting, and signs in. */
    suspend fun submitEmailCode(code: String, newPassword: String? = null): Result<Unit> =
        signInStep(Res.string.auth_sign_in_failed) {
            val pending = _pendingEmailCode.value ?: return@signInStep
            val auth = SupabaseProvider.client.auth
            when (pending.purpose) {
                PendingEmailCode.Purpose.ConfirmAccount ->
                    auth.verifyEmailOtp(OtpType.Email.SIGNUP, email = pending.email, token = code.trim())
                PendingEmailCode.Purpose.ResetPassword -> {
                    // The code works once, so a retry after a refused password continues with the session it opened.
                    if (codeAcceptedFor != pending.email) {
                        holdSessionUpdates = true
                        auth.verifyEmailOtp(OtpType.Email.RECOVERY, email = pending.email, token = code.trim())
                        codeAcceptedFor = pending.email
                    }
                    auth.updateUser { password = newPassword.orEmpty() }
                    codeAcceptedFor = null
                    holdSessionUpdates = false
                }
            }
            _pendingEmailCode.value = null
            finishSignIn()
        }

    suspend fun cancelEmailCode() {
        _pendingEmailCode.value = null
        _error.value = null
        if (codeAcceptedFor != null) {
            runCatching { SupabaseProvider.client.auth.clearSession() }
            codeAcceptedFor = null
        }
        holdSessionUpdates = false
    }

    suspend fun changePassword(newPassword: String): Result<Unit> = signInStep(Res.string.auth_password_change_failed) {
        SupabaseProvider.client.auth.updateUser { password = newPassword }
    }

    private var codeAcceptedFor: String? = null

    /** While a new password is being chosen, the session the code opened must not count as signed in yet. */
    @kotlin.concurrent.Volatile
    private var holdSessionUpdates = false

    /** Runs outside the caller's scope: the sign-in screen goes away as soon as the session starts. */
    private suspend fun signInStep(fallback: StringResource, block: suspend () -> Unit): Result<Unit> = scope.async {
        _error.value = null
        try {
            block()
            Result.success(Unit)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            log.e(error) { "Account step failed" }
            _error.value = if (error.isWrongEmailCode()) {
                getString(Res.string.auth_code_wrong)
            } else {
                error.safeAuthErrorDescription() ?: getString(fallback)
            }
            Result.failure(error)
        }
    }.await()

    /**
     * With no guest on this device the session collector takes over. A guest's sources, lists and settings are copied
     * into the account first, and only then does the app switch to it, so nothing on the device is lost.
     */
    private suspend fun finishSignIn() {
        val auth = SupabaseProvider.client.auth
        val session = auth.currentSessionOrNull() ?: return
        val userId = session.user?.id ?: auth.retrieveUserForCurrentSession(true).id
        if (AuthStorage.loadAnonymousUserId() == null) {
            acceptSession(userId, session.user?.email)
            return
        }
        try {
            GuestUpgrade.copyIntoAccount(userId)
        } catch (error: Throwable) {
            runCatching { auth.clearSession() }
            throw error
        }
        AuthStorage.clearAnonymousUserId()
        acceptSession(userId, session.user?.email)
        ProfileRepository.saveForAccount()
    }

    private fun acceptSession(userId: String, email: String?) {
        validatedRemoteUserId = userId
        AuthStorage.saveFlag(KEY_HAD_ACCOUNT_SESSION, true)
        AuthStorage.saveFlag(KEY_SIGNED_OUT_NOTICE, false)
        _state.value = AuthState.Authenticated(userId = userId, email = email, isAnonymous = false)
    }

    suspend fun signOut(): Result<Unit> {
        _error.value = null
        val anonymousRead = runCatching { AuthStorage.loadAnonymousUserId() }
        val wasAnonymous = anonymousRead.getOrNull() != null
        val anonymousClear = runCatching { AuthStorage.clearAnonymousUserId() }
        if (!wasAnonymous) runCatching { AppStateSync.sync() }
        AuthStorage.saveFlag(KEY_HAD_ACCOUNT_SESSION, false)
        AuthStorage.saveFlag(KEY_SIGNED_OUT_NOTICE, false)
        validatedRemoteUserId = null
        val remoteSignOut = if (wasAnonymous) {
            Result.success(Unit)
        } else {
            runCatching { SupabaseProvider.client.auth.signOut() }
        }

        val fallbackSessionClear = if (remoteSignOut.isFailure) {
            runCatching { SupabaseProvider.client.auth.clearSession() }
                .onFailure { error -> log.w(error) { "Failed to clear Supabase session after sign-out failure" } }
        } else {
            Result.success(Unit)
        }
        val localCleanup = runCatching { LocalAccountDataCleaner.wipe() }
        _state.value = AuthState.Unauthenticated

        val failure = anonymousRead.exceptionOrNull()
            ?: anonymousClear.exceptionOrNull()
            ?: remoteSignOut.exceptionOrNull()
            ?: fallbackSessionClear.exceptionOrNull()
            ?: localCleanup.exceptionOrNull()
        val cancellation = remoteSignOut.exceptionOrNull() as? CancellationException
            ?: fallbackSessionClear.exceptionOrNull() as? CancellationException
        if (cancellation != null) throw cancellation
        return if (failure == null) {
            Result.success(Unit)
        } else {
            log.e(failure) { "Sign-out did not complete cleanly; all local cleanup steps were attempted" }
            _error.value = failure.message ?: runCatching {
                getString(Res.string.auth_sign_out_failed)
            }.getOrDefault("Sign out failed")
            Result.failure(failure)
        }
    }

    suspend fun prepareForServerSwitch(): Result<Unit> {
        _error.value = null
        val anonymousClear = runCatching { AuthStorage.clearAnonymousUserId() }
        AuthStorage.saveFlag(KEY_HAD_ACCOUNT_SESSION, false)
        validatedRemoteUserId = null
        val sessionClear = runCatching { SupabaseProvider.client.auth.clearSession() }
        _state.value = AuthState.Unauthenticated
        val failure = anonymousClear.exceptionOrNull() ?: sessionClear.exceptionOrNull()
        val cancellation = sessionClear.exceptionOrNull() as? CancellationException
        if (cancellation != null) throw cancellation
        return if (failure == null) Result.success(Unit) else Result.failure(failure)
    }

    fun reinitialize() {
        sessionStatusJob?.cancel()
        sessionStatusJob = null
        initialized = false
        validatedRemoteUserId = null
        _state.value = AuthState.Loading
        initialize()
    }

    suspend fun signOutIfSessionInvalid(error: Throwable, source: String): Boolean {
        val invalid = if (error.isJwtExpiredError()) refreshRejected() else error.isDeletedAccountError()
        if (!invalid) return false

        log.w(error) { "$source failed because the current Supabase account/session is no longer valid; clearing local auth" }
        clearLocalSessionAfterRemoteInvalidation()
        return true
    }

    private suspend fun refreshRejected(): Boolean = refreshMutex.withLock {
        try {
            SupabaseProvider.client.auth.refreshCurrentSession()
            false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            log.w(e) { "Supabase session refresh failed" }
            e.isInvalidRefreshError()
        }
    }

    private suspend fun clearLocalSessionAfterRemoteInvalidation() {
        AuthStorage.saveFlag(KEY_HAD_ACCOUNT_SESSION, false)
        runCatching {
            SupabaseProvider.client.auth.clearSession()
        }.onFailure { e ->
            log.w(e) { "Failed to clear Supabase session after remote invalidation; continuing local reset" }
        }
        resetAfterLostSession()
    }

    private suspend fun resetAfterLostSession() {
        val notice = runCatching { getString(Res.string.auth_notice_signed_out) }.getOrNull()
        AuthStorage.clearAnonymousUserId()
        validatedRemoteUserId = null
        val localCleanup = runCatching { LocalAccountDataCleaner.wipe() }
        AuthStorage.saveFlag(KEY_HAD_ACCOUNT_SESSION, false)
        AuthStorage.saveFlag(KEY_SIGNED_OUT_NOTICE, true)
        _error.value = notice
        _state.value = AuthState.Unauthenticated
        localCleanup.onFailure { error ->
            log.e(error) { "Local account cleanup failed after losing the session" }
        }
    }

    suspend fun deleteAccount(): Result<Unit> = runCatching {
        _error.value = null
        SupabaseProvider.client.postgrest.rpc("delete_my_account")
        AuthStorage.saveFlag(KEY_HAD_ACCOUNT_SESSION, false)
        // The account is gone, so only the session kept on this device is left to clear.
        SupabaseProvider.client.auth.clearSession()
        validatedRemoteUserId = null
        try {
            LocalAccountDataCleaner.wipe()
        } finally {
            _state.value = AuthState.Unauthenticated
        }
    }.onFailure { e ->
        log.e(e) { "Account deletion failed" }
        _error.value = e.message ?: getString(Res.string.auth_account_deletion_failed)
    }

    fun clearError() {
        _error.value = null
    }

    private fun Throwable.safeAuthErrorDescription(): String? =
        findCause<AuthRestException>()
            ?.errorDescription
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: findCause<RestException>()
                ?.description
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
}
