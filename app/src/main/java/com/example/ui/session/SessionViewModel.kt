package com.example.ui.session

import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.core.ui.UiState
import com.example.data.firebase.unwrapFirestoreError
import com.example.data.model.AppMode
import com.example.data.model.Couple
import com.example.data.model.NotificationType
import com.example.data.model.PartnerInvite
import com.example.data.model.SharedList
import com.example.data.model.UserProfile
import com.example.data.repository.CoupleRepository
import com.example.data.repository.ListsRepository
import com.example.data.repository.NotificationsRepository
import com.example.data.repository.UserRepository
import com.example.ui.theme.PartnerColorId
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class SessionData(
    val profile: UserProfile,
    val couple: Couple?,
    val incomingInvites: List<PartnerInvite>,
    val outgoingInvites: List<PartnerInvite>,
)

@Immutable
data class SessionActionState(
    val isSavingMode: Boolean = false,
    val modeError: String? = null,
    val isCompletingOnboarding: Boolean = false,
    val onboardingError: String? = null,
    val isUpdatingColor: Boolean = false,
    val isInviteSheetVisible: Boolean = false,
    val isSendingInvite: Boolean = false,
    val inviteSheetError: String? = null,
    val busyInviteId: String? = null,
    val snackbarEvent: SnackbarMessage? = null,
)

@Immutable
data class SnackbarMessage(
    val id: Long = System.nanoTime(),
    @StringRes val messageRes: Int,
    val formatArg: String? = null,
)

/**
 * Per-UID authenticated session ViewModel (instantiated via viewModel(key = uid, factory = ...)).
 * Owns realtime Firestore observation of /users/{uid}, /couples, and /partnerInvites.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionViewModel(
    private val currentUserId: String,
    private val firebaseUser: FirebaseUser,
    private val userRepository: UserRepository,
    private val coupleRepository: CoupleRepository,
    private val listsRepository: ListsRepository? = null,
    private val notificationsRepository: NotificationsRepository? = null,
) : ViewModel() {

    private val _actionState = MutableStateFlow(SessionActionState())
    val actionState: StateFlow<SessionActionState> = _actionState.asStateFlow()

    private val initialEmail: String = firebaseUser.email?.trim()?.lowercase().orEmpty()

    init {
        viewModelScope.launch {
            userRepository.ensureUserProfile(firebaseUser)
        }
    }

    val sessionState: StateFlow<UiState<SessionData>> = userRepository
        .observeUserProfile(currentUserId)
        .flatMapLatest { profile ->
            if (profile == null) {
                flowOf<UiState<SessionData>>(UiState.Loading)
            } else {
                val effectiveEmail = profile.email.ifBlank { initialEmail }
                combine(
                    coupleRepository.observeCouple(currentUserId),
                    coupleRepository.observeIncomingPendingInvites(currentUserId, effectiveEmail),
                    coupleRepository.observeOutgoingPendingInvites(currentUserId),
                ) { couple, incoming, outgoing ->
                    UiState.Success(
                        SessionData(
                            profile = profile,
                            couple = couple,
                            incomingInvites = incoming,
                            outgoingInvites = outgoing,
                        ),
                    )
                }.onEach { state ->
                    if (state is UiState.Success) {
                        val couple = state.data.couple
                        if (couple != null && couple.id.isNotBlank() && state.data.profile.coupleId != couple.id) {
                            viewModelScope.launch {
                                userRepository.syncCoupleId(couple.id)
                            }
                        }
                    }
                }
            }
        }
        .catch { error ->
            val firestoreError = error.unwrapFirestoreError()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing authenticated session", rootError)
            emit(UiState.Error(R.string.state_error_title, rootError.localizedMessage))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading,
        )

    fun retryProfileSync() {
        viewModelScope.launch {
            userRepository.ensureUserProfile(firebaseUser)
        }
    }

    fun selectInitialMode(mode: AppMode) {
        if (_actionState.value.isSavingMode) return
        _actionState.update { it.copy(isSavingMode = true, modeError = null) }
        viewModelScope.launch {
            val result = userRepository.updateAppMode(mode)
            _actionState.update { state ->
                if (result.isSuccess) {
                    state.copy(isSavingMode = false, modeError = null)
                } else {
                    state.copy(
                        isSavingMode = false,
                        modeError = result.exceptionOrNull()?.localizedMessage,
                    )
                }
            }
        }
    }

    /**
     * Switches between Partner mode and Solo mode without deleting any user data:
     * - Partner -> Solo: pauses pairing (coupleId stays intact), shared lists stay shared with
     *   partner edit rights, private lists stay private, and partner is notified.
     * - Solo -> Partner: for privacy, sets all existing Solo lists to Private until user chooses
     *   to share them, switches mode to Partner, and triggers partner pairing if not yet paired.
     */
    fun switchAppMode(
        targetMode: AppMode,
        currentLists: List<SharedList>,
        onNeedPartnerPairing: () -> Unit = {},
    ) {
        val current = (sessionState.value as? UiState.Success)?.data ?: return
        if (current.profile.resolvedMode() == targetMode || _actionState.value.isSavingMode) return

        _actionState.update { it.copy(isSavingMode = true, modeError = null) }
        viewModelScope.launch {
            if (targetMode == AppMode.PARTNER && listsRepository != null) {
                val privacyResult = listsRepository.setAllPersonalSoloListsPrivate(currentLists)
                if (privacyResult.isFailure) {
                    _actionState.update { state ->
                        state.copy(
                            isSavingMode = false,
                            snackbarEvent = SnackbarMessage(messageRes = R.string.state_error_title),
                        )
                    }
                    return@launch
                }
            }

            val modeResult = userRepository.updateAppMode(targetMode)
            if (modeResult.isFailure) {
                _actionState.update { state ->
                    state.copy(
                        isSavingMode = false,
                        snackbarEvent = SnackbarMessage(messageRes = R.string.state_error_title),
                    )
                }
                return@launch
            }

            if (targetMode == AppMode.SOLO) {
                val couple = current.couple
                val otherPartner = couple?.otherPartner(currentUserId)
                if (couple != null && otherPartner != null && notificationsRepository != null) {
                    val actorName = current.profile.displayName
                        .ifBlank { current.profile.firstName.ifBlank { "Partner" } }
                    notificationsRepository.createNotification(
                        type = NotificationType.PARTNER_SWITCHED_SOLO,
                        coupleId = couple.id,
                        listId = null,
                        listTitle = "Just Us",
                        actorUid = currentUserId,
                        actorName = actorName,
                        recipientUid = otherPartner.uid,
                    )
                }
            } else if (targetMode == AppMode.PARTNER && current.couple == null) {
                onNeedPartnerPairing()
            }

            _actionState.update { state ->
                state.copy(
                    isSavingMode = false,
                    snackbarEvent = SnackbarMessage(
                        messageRes = if (targetMode == AppMode.SOLO) {
                            R.string.mode_switched_solo_snackbar
                        } else {
                            R.string.mode_switched_partner_snackbar
                        },
                    ),
                )
            }
        }
    }

    fun completeOnboarding(colorId: PartnerColorId) {
        if (_actionState.value.isCompletingOnboarding) return
        _actionState.update { it.copy(isCompletingOnboarding = true, onboardingError = null) }
        viewModelScope.launch {
            val result = userRepository.completeOnboarding(colorId)
            _actionState.update { state ->
                if (result.isSuccess) {
                    state.copy(isCompletingOnboarding = false, onboardingError = null)
                } else {
                    state.copy(
                        isCompletingOnboarding = false,
                        onboardingError = result.exceptionOrNull()?.localizedMessage,
                    )
                }
            }
        }
    }

    fun updateUserColor(colorId: PartnerColorId) {
        val current = (sessionState.value as? UiState.Success)?.data ?: return
        if (current.profile.resolvedColorId() == colorId || _actionState.value.isUpdatingColor) return

        _actionState.update { it.copy(isUpdatingColor = true) }
        viewModelScope.launch {
            val userResult = userRepository.updateUserColor(colorId)
            if (userResult.isSuccess && current.couple != null) {
                coupleRepository.updateMyColorInCouple(current.couple, colorId)
            }
            _actionState.update { state ->
                state.copy(
                    isUpdatingColor = false,
                    snackbarEvent = if (userResult.isSuccess) {
                        SnackbarMessage(messageRes = R.string.settings_color_updated_snackbar)
                    } else {
                        SnackbarMessage(messageRes = R.string.state_error_title)
                    },
                )
            }
        }
    }

    fun openInviteSheet() {
        _actionState.update { it.copy(isInviteSheetVisible = true, inviteSheetError = null) }
    }

    fun dismissInviteSheet() {
        _actionState.update { it.copy(isInviteSheetVisible = false, inviteSheetError = null) }
    }

    fun sendPartnerInvite(partnerEmail: String) {
        val current = (sessionState.value as? UiState.Success)?.data ?: return
        if (_actionState.value.isSendingInvite) return

        _actionState.update { it.copy(isSendingInvite = true, inviteSheetError = null) }
        viewModelScope.launch {
            val result = coupleRepository.sendPartnerInvite(current.profile, partnerEmail)
            _actionState.update { state ->
                if (result.isSuccess) {
                    state.copy(
                        isSendingInvite = false,
                        isInviteSheetVisible = false,
                        inviteSheetError = null,
                        snackbarEvent = SnackbarMessage(
                            messageRes = R.string.invite_sent_snackbar,
                            formatArg = partnerEmail.trim().lowercase(),
                        ),
                    )
                } else {
                    state.copy(
                        isSendingInvite = false,
                        inviteSheetError = result.exceptionOrNull()?.localizedMessage,
                    )
                }
            }
        }
    }

    fun acceptInvite(invite: PartnerInvite) {
        val current = (sessionState.value as? UiState.Success)?.data ?: return
        if (_actionState.value.busyInviteId != null) return

        _actionState.update { it.copy(busyInviteId = invite.id) }
        viewModelScope.launch {
            val result = coupleRepository.acceptInvite(invite, current.profile)
            _actionState.update { state ->
                state.copy(
                    busyInviteId = null,
                    snackbarEvent = if (result.isSuccess) {
                        SnackbarMessage(
                            messageRes = R.string.invite_accepted_snackbar,
                            formatArg = invite.fromFirstName.ifBlank { invite.fromDisplayName },
                        )
                    } else {
                        SnackbarMessage(messageRes = R.string.invite_action_failed)
                    },
                )
            }
        }
    }

    fun declineInvite(invite: PartnerInvite) {
        if (_actionState.value.busyInviteId != null) return

        _actionState.update { it.copy(busyInviteId = invite.id) }
        viewModelScope.launch {
            val result = coupleRepository.declineInvite(invite.id)
            _actionState.update { state ->
                state.copy(
                    busyInviteId = null,
                    snackbarEvent = if (result.isSuccess) {
                        SnackbarMessage(messageRes = R.string.invite_declined_snackbar)
                    } else {
                        SnackbarMessage(messageRes = R.string.invite_action_failed)
                    },
                )
            }
        }
    }

    fun cancelOutgoingInvite(invite: PartnerInvite) {
        if (_actionState.value.busyInviteId != null) return

        _actionState.update { it.copy(busyInviteId = invite.id) }
        viewModelScope.launch {
            val result = coupleRepository.cancelInvite(invite.id)
            _actionState.update { state ->
                state.copy(
                    busyInviteId = null,
                    snackbarEvent = if (result.isSuccess) {
                        SnackbarMessage(messageRes = R.string.invite_cancelled_snackbar)
                    } else {
                        SnackbarMessage(messageRes = R.string.invite_action_failed)
                    },
                )
            }
        }
    }

    fun consumeSnackbar() {
        _actionState.update { it.copy(snackbarEvent = null) }
    }

    private companion object {
        const val TAG = "SessionVM"
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
