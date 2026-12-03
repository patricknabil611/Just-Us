package com.example.ui.screens.requests

import android.util.Log
import android.util.Patterns
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.AppNotification
import com.example.data.model.ApprovalStatus
import com.example.data.model.CollaboratorApproval
import com.example.data.model.Couple
import com.example.data.model.SharedList
import com.example.data.model.UserProfile
import com.example.data.repository.ApprovalsRepository
import com.example.data.repository.ListsRepository
import com.example.data.repository.NotificationsRepository
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Locale

@Immutable
data class ApprovalsUiState(
    val isLoading: Boolean = true,
    val pendingForMyApproval: List<CollaboratorApproval> = emptyList(),
    val incomingInvitations: List<CollaboratorApproval> = emptyList(),
    val mySentRequests: List<CollaboratorApproval> = emptyList(),
    val allCoupleApprovals: List<CollaboratorApproval> = emptyList(),
    val notifications: List<AppNotification> = emptyList(),
    val pendingCountByListId: Map<String, Int> = emptyMap(),
    val actionableBadgeCount: Int = 0,
    val isMutating: Boolean = false,
    val errorMessage: String? = null,
) {
    fun pendingApprovalsForList(listId: String): List<CollaboratorApproval> {
        return allCoupleApprovals.filter {
            it.listId == listId && it.resolvedStatus() in setOf(
                ApprovalStatus.AWAITING_PARTNERS,
                ApprovalStatus.PENDING,
            )
        }
    }
}

sealed interface AddPersonValidationError {
    data object InvalidEmail : AddPersonValidationError
    data object AlreadyPartner : AddPersonValidationError
    data object AlreadyMember : AddPersonValidationError
    data object DuplicatePending : AddPersonValidationError
}

/**
 * Per-user ViewModel managing collaborator approval requests, incoming invitations,
 * immediate extra-member removal, FCM device token sync, and real-time notifications.
 */
class ApprovalsViewModel(
    private val userId: String,
    private val userEmail: String?,
    private val approvalsRepository: ApprovalsRepository,
    private val notificationsRepository: NotificationsRepository,
    private val listsRepository: ListsRepository,
) : ViewModel() {

    private val isMutating = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val _notificationEvents = MutableSharedFlow<AppNotification>(extraBufferCapacity = 16)
    val notificationEvents: SharedFlow<AppNotification> = _notificationEvents.asSharedFlow()

    private val dispatchedNotificationIds = mutableSetOf<String>()

    private val coupleApprovalsFlow = approvalsRepository.observeCoupleApprovals(userId)
        .catch { err ->
            Log.w(TAG, "Couple approvals stream error", err)
            emit(emptyList())
        }

    private val incomingInvitationsFlow = approvalsRepository.observeIncomingInvitations(userEmail)
        .catch { err ->
            Log.w(TAG, "Incoming invitations stream error", err)
            emit(emptyList())
        }

    private val notificationsFlow = notificationsRepository.observeNotificationsForUser(userId, userEmail)
        .catch { err ->
            Log.w(TAG, "Notifications stream error", err)
            emit(emptyList())
        }

    val uiState: StateFlow<ApprovalsUiState> = combine(
        coupleApprovalsFlow,
        incomingInvitationsFlow,
        notificationsFlow,
        isMutating,
        errorMessage,
    ) { coupleApprovals, incomingAll, notifications, mutating, error ->
        val normalizedEmail = userEmail?.trim()?.lowercase(Locale.ROOT)
        val pendingForMe = coupleApprovals.filter { approval ->
            val status = approval.resolvedStatus()
            if (approval.isAccessRequest()) {
                status == ApprovalStatus.AWAITING_PARTNERS ||
                    (status == ApprovalStatus.PENDING && approval.firstApprovedByUid != userId)
            } else {
                status == ApprovalStatus.PENDING && approval.requestedByUid != userId
            }
        }
        val incomingActionable = incomingAll.filter {
            it.resolvedStatus() == ApprovalStatus.APPROVED &&
                normalizedEmail != null &&
                it.targetEmail.equals(normalizedEmail, ignoreCase = true)
        }
        val sentByMe = coupleApprovals.filter { approval ->
            approval.requestedByUid == userId ||
                (approval.isAccessRequest() &&
                    approval.firstApprovedByUid == userId &&
                    approval.resolvedStatus() == ApprovalStatus.PENDING)
        }
        val pendingByList = coupleApprovals
            .filter {
                it.resolvedStatus() in setOf(
                    ApprovalStatus.AWAITING_PARTNERS,
                    ApprovalStatus.PENDING,
                )
            }
            .groupingBy { it.listId }
            .eachCount()

        ApprovalsUiState(
            isLoading = false,
            pendingForMyApproval = pendingForMe,
            incomingInvitations = incomingActionable,
            mySentRequests = sentByMe,
            allCoupleApprovals = coupleApprovals,
            notifications = notifications,
            pendingCountByListId = pendingByList,
            actionableBadgeCount = pendingForMe.size + incomingActionable.size,
            isMutating = mutating,
            errorMessage = error,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ApprovalsUiState(isLoading = true),
    )

    init {
        observeUnreadNotificationsForDispatch()
    }

    private fun observeUnreadNotificationsForDispatch() {
        viewModelScope.launch {
            notificationsFlow.collect { list ->
                list.filter { !it.read && it.id.isNotBlank() && it.id !in dispatchedNotificationIds }
                    .forEach { notification ->
                        dispatchedNotificationIds.add(notification.id)
                        _notificationEvents.tryEmit(notification)
                        notificationsRepository.markRead(notification.id)
                    }
            }
        }
    }

    fun validateAddPersonEmail(
        rawEmail: String,
        list: SharedList,
        couple: Couple?,
    ): AddPersonValidationError? {
        val clean = rawEmail.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(clean).matches()) {
            return AddPersonValidationError.InvalidEmail
        }
        if (couple != null) {
            if (clean.equals(couple.partnerAEmail, ignoreCase = true) ||
                clean.equals(couple.partnerBEmail, ignoreCase = true)
            ) {
                return AddPersonValidationError.AlreadyPartner
            }
        }
        val alreadyExtra = list.resolvedExtraMembers().any { it.email.equals(clean, ignoreCase = true) }
        if (alreadyExtra) {
            return AddPersonValidationError.AlreadyMember
        }
        val alreadyPending = uiState.value.allCoupleApprovals.any {
            it.listId == list.id &&
                it.resolvedStatus() in setOf(ApprovalStatus.AWAITING_PARTNERS, ApprovalStatus.PENDING) &&
                it.targetEmail.equals(clean, ignoreCase = true)
        }
        if (alreadyPending) {
            return AddPersonValidationError.DuplicatePending
        }
        return null
    }

    fun requestAddCollaborator(
        list: SharedList,
        couple: Couple,
        requester: UserProfile,
        targetEmail: String,
        onSuccess: () -> Unit = {},
    ) {
        viewModelScope.launch {
            isMutating.value = true
            errorMessage.value = null
            val result = approvalsRepository.requestAddCollaborator(
                list = list,
                couple = couple,
                requester = requester,
                targetEmail = targetEmail,
            )
            isMutating.value = false
            result.onSuccess { onSuccess() }
                .onFailure { err -> errorMessage.value = err.localizedMessage }
        }
    }

    fun approveRequest(
        approval: CollaboratorApproval,
        approver: UserProfile,
        onSuccess: (fullyApproved: Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            isMutating.value = true
            errorMessage.value = null
            val result = approvalsRepository.approveRequest(approval, approver)
            isMutating.value = false
            result.onSuccess { fullyApproved -> onSuccess(fullyApproved) }
                .onFailure { err -> errorMessage.value = err.localizedMessage }
        }
    }

    fun rejectRequest(
        approval: CollaboratorApproval,
        rejecter: UserProfile,
        onSuccess: () -> Unit = {},
    ) {
        viewModelScope.launch {
            isMutating.value = true
            errorMessage.value = null
            val result = approvalsRepository.rejectRequest(approval, rejecter)
            isMutating.value = false
            result.onSuccess { onSuccess() }
                .onFailure { err -> errorMessage.value = err.localizedMessage }
        }
    }

    fun cancelRequest(
        approvalId: String,
        onSuccess: () -> Unit = {},
    ) {
        viewModelScope.launch {
            isMutating.value = true
            errorMessage.value = null
            val result = approvalsRepository.cancelRequest(approvalId)
            isMutating.value = false
            result.onSuccess { onSuccess() }
                .onFailure { err -> errorMessage.value = err.localizedMessage }
        }
    }

    fun acceptInvitation(
        approval: CollaboratorApproval,
        joiner: UserProfile,
        onSuccess: () -> Unit = {},
    ) {
        viewModelScope.launch {
            isMutating.value = true
            errorMessage.value = null
            val result = approvalsRepository.acceptCollaboratorInvitation(approval, joiner)
            isMutating.value = false
            result.onSuccess { onSuccess() }
                .onFailure { err -> errorMessage.value = err.localizedMessage }
        }
    }

    fun declineInvitation(
        approvalId: String,
        onSuccess: () -> Unit = {},
    ) {
        viewModelScope.launch {
            isMutating.value = true
            errorMessage.value = null
            val result = approvalsRepository.declineCollaboratorInvitation(approvalId)
            isMutating.value = false
            result.onSuccess { onSuccess() }
                .onFailure { err -> errorMessage.value = err.localizedMessage }
        }
    }

    fun removeExtraMember(
        list: SharedList,
        targetUid: String,
        actorName: String,
        onSuccess: () -> Unit = {},
    ) {
        viewModelScope.launch {
            isMutating.value = true
            errorMessage.value = null
            val result = listsRepository.removeExtraMember(
                list = list,
                targetUid = targetUid,
                actorName = actorName,
                notificationsRepository = notificationsRepository,
            )
            isMutating.value = false
            result.onSuccess { onSuccess() }
                .onFailure { err -> errorMessage.value = err.localizedMessage }
        }
    }

    fun clearError() {
        errorMessage.update { null }
    }

    class Factory(
        private val userId: String,
        private val userEmail: String?,
        private val approvalsRepository: ApprovalsRepository,
        private val notificationsRepository: NotificationsRepository,
        private val listsRepository: ListsRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ApprovalsViewModel(
                userId = userId,
                userEmail = userEmail,
                approvalsRepository = approvalsRepository,
                notificationsRepository = notificationsRepository,
                listsRepository = listsRepository,
            ) as T
        }
    }

    companion object {
        private const val TAG = "ApprovalsViewModel"
    }
}
