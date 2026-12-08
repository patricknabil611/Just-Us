package com.example.ui.screens.requests

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.ui.JustUsEmptyState
import com.example.data.model.AppNotification
import com.example.data.model.ApprovalStatus
import com.example.data.model.CollaboratorApproval
import com.example.data.model.MemberRole
import com.example.notifications.JustUsNotificationHelper
import com.example.ui.components.MemberRoleSegmentedSelector
import com.example.ui.theme.rememberHarmonizedListColors

/**
 * Dedicated "Requests" screen displaying:
 * 1. Pending partner requests awaiting your Approve / Decline decision (never self-approved)
 * 2. Approved collaborator list invitations for you to Join / Decline
 * 3. Requests you sent with live status badges (and Cancel while pending)
 * 4. Recent collaborator notification updates
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RequestsScreen(
    uiState: ApprovalsUiState,
    onBack: () -> Unit,
    onApprove: (CollaboratorApproval, MemberRole) -> Unit,
    onDecline: (CollaboratorApproval) -> Unit,
    onCancel: (String) -> Unit,
    onAcceptInvitation: (CollaboratorApproval) -> Unit,
    onDeclineInvitation: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val context = LocalContext.current

    val isEverythingEmpty = uiState.pendingForMyApproval.isEmpty() &&
        uiState.incomingInvitations.isEmpty() &&
        uiState.mySentRequests.isEmpty() &&
        uiState.notifications.isEmpty()

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .testTag("requests_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.requests_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("requests_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            if (isEverythingEmpty) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    JustUsEmptyState(
                        title = stringResource(R.string.requests_empty_title),
                        subtitle = stringResource(R.string.requests_empty_subtitle),
                        icon = Icons.Outlined.CheckCircle,
                        modifier = Modifier.testTag("requests_empty_state"),
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 700.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // 1. Pending partner approval requests waiting for MY decision
                    if (uiState.pendingForMyApproval.isNotEmpty()) {
                        item(key = "header_needs_approval") {
                            RequestsSectionHeader(
                                text = stringResource(R.string.requests_section_needs_approval),
                                count = uiState.pendingForMyApproval.size,
                            )
                        }
                        items(
                            items = uiState.pendingForMyApproval,
                            key = { "need_approval_${it.id}" },
                        ) { approval ->
                            PendingPartnerApprovalCard(
                                approval = approval,
                                isMutating = uiState.isMutating,
                                onApprove = { role -> onApprove(approval, role) },
                                onDecline = { onDecline(approval) },
                            )
                        }
                    }

                    // 2. Approved collaborator list invitations sent to ME
                    if (uiState.incomingInvitations.isNotEmpty()) {
                        item(key = "header_invitations") {
                            RequestsSectionHeader(
                                text = stringResource(R.string.requests_section_invitations),
                                count = uiState.incomingInvitations.size,
                            )
                        }
                        items(
                            items = uiState.incomingInvitations,
                            key = { "invite_${it.id}" },
                        ) { invitation ->
                            IncomingCollaboratorInviteCard(
                                invitation = invitation,
                                isMutating = uiState.isMutating,
                                onJoin = { onAcceptInvitation(invitation) },
                                onDecline = { onDeclineInvitation(invitation.id) },
                            )
                        }
                    }

                    // 3. Requests I sent to my partner
                    if (uiState.mySentRequests.isNotEmpty()) {
                        item(key = "header_sent") {
                            RequestsSectionHeader(
                                text = stringResource(R.string.requests_section_sent),
                                count = uiState.mySentRequests.size,
                            )
                        }
                        items(
                            items = uiState.mySentRequests,
                            key = { "sent_${it.id}" },
                        ) { request ->
                            SentApprovalCard(
                                approval = request,
                                isMutating = uiState.isMutating,
                                onCancel = { onCancel(request.id) },
                            )
                        }
                    }

                    // 4. Recent collaborator notifications
                    if (uiState.notifications.isNotEmpty()) {
                        item(key = "header_notifications") {
                            RequestsSectionHeader(
                                text = stringResource(R.string.requests_section_notifications),
                                count = null,
                            )
                        }
                        items(
                            items = uiState.notifications,
                            key = { "notif_${it.id}" },
                        ) { notification ->
                            val (title, body) = JustUsNotificationHelper.formatTitleAndBody(context, notification)
                            NotificationFeedCard(
                                title = title,
                                body = body,
                            )
                        }
                    }

                    item(key = "requests_bottom_spacer") {
                        Spacer(modifier = Modifier.height(32.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun RequestsSectionHeader(
    text: String,
    count: Int?,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 6.dp, start = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (count != null && count > 0) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun PendingPartnerApprovalCard(
    approval: CollaboratorApproval,
    isMutating: Boolean,
    onApprove: (MemberRole) -> Unit,
    onDecline: () -> Unit,
) {
    val tokens = rememberHarmonizedListColors(approval.listColorHex)
    var selectedRole by remember(approval.id) { mutableStateOf(MemberRole.EDITOR) }
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.5.dp, tokens.accent.copy(alpha = 0.45f)),
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("approval_card_${approval.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = tokens.container,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(text = approval.listIcon.ifBlank { "📝" }, fontSize = 20.sp)
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = approval.listTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitleText = when {
                        approval.isSoloAccessRequest() -> stringResource(
                            R.string.requests_solo_access_subtitle,
                            approval.requestedByName,
                            approval.targetEmail,
                        )
                        approval.isAccessRequest() -> stringResource(
                            R.string.requests_access_request_subtitle,
                            approval.requestedByName,
                            approval.targetEmail,
                        )
                        else -> stringResource(
                            R.string.requests_asked_to_add,
                            approval.requestedByName,
                            approval.targetEmail,
                        )
                    }
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (approval.isSoloAccessRequest() || approval.isAccessRequest()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        val stepText = when {
                            approval.isSoloAccessRequest() -> stringResource(R.string.requests_solo_access_hint)
                            approval.resolvedStatus() == ApprovalStatus.PENDING &&
                                !approval.firstApprovedByName.isNullOrBlank() -> stringResource(
                                R.string.requests_access_step_two_hint,
                                approval.firstApprovedByName,
                            )
                            else -> stringResource(R.string.requests_access_step_one_hint)
                        }
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                text = stepText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }

            if (approval.isSoloAccessRequest()) {
                MemberRoleSegmentedSelector(
                    selectedRole = selectedRole,
                    enabled = !isMutating,
                    onSelectRole = { selectedRole = it },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDecline,
                    enabled = !isMutating,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("decline_approval_${approval.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.requests_action_decline))
                }
                Button(
                    onClick = { onApprove(selectedRole) },
                    enabled = !isMutating,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("approve_approval_${approval.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.requests_action_approve))
                }
            }
        }
    }
}

@Composable
private fun IncomingCollaboratorInviteCard(
    invitation: CollaboratorApproval,
    isMutating: Boolean,
    onJoin: () -> Unit,
    onDecline: () -> Unit,
) {
    val tokens = rememberHarmonizedListColors(invitation.listColorHex)
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = tokens.container.copy(alpha = 0.72f),
        border = BorderStroke(1.5.dp, tokens.accent.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("invitation_card_${invitation.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = tokens.cardSurface,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(text = invitation.listIcon.ifBlank { "📝" }, fontSize = 20.sp)
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = invitation.listTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.onContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val firstPartnerName = if (invitation.isAccessRequest()) {
                        invitation.firstApprovedByName
                    } else {
                        invitation.requestedByName
                    }
                    val subtitle = if (
                        !invitation.isSoloAccessRequest() &&
                        !firstPartnerName.isNullOrBlank() &&
                        !invitation.approvedByName.isNullOrBlank()
                    ) {
                        stringResource(
                            R.string.requests_invited_you,
                            firstPartnerName,
                            invitation.approvedByName,
                        )
                    } else {
                        stringResource(R.string.requests_invited_you_simple)
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.onContainer.copy(alpha = 0.85f),
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.GroupAdd,
                    contentDescription = null,
                    tint = tokens.accent,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDecline,
                    enabled = !isMutating,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("decline_invite_${invitation.id}"),
                ) {
                    Text(text = stringResource(R.string.requests_action_decline))
                }
                Button(
                    onClick = onJoin,
                    enabled = !isMutating,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("join_invite_${invitation.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MarkEmailRead,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.requests_action_join))
                }
            }
        }
    }
}

@Composable
private fun SentApprovalCard(
    approval: CollaboratorApproval,
    isMutating: Boolean,
    onCancel: () -> Unit,
) {
    val status = approval.resolvedStatus()
    val statusRes = when (status) {
        ApprovalStatus.AWAITING_PARTNERS -> R.string.requests_status_awaiting_partners
        ApprovalStatus.PENDING -> if (approval.isAccessRequest()) {
            R.string.requests_access_waiting_partner_hint
        } else {
            R.string.requests_status_pending
        }
        ApprovalStatus.APPROVED -> R.string.requests_status_approved
        ApprovalStatus.REJECTED -> R.string.requests_status_rejected
        ApprovalStatus.ACCEPTED -> R.string.requests_status_accepted
        ApprovalStatus.DECLINED -> R.string.requests_status_declined
        ApprovalStatus.CANCELLED -> R.string.requests_status_cancelled
    }
    val badgeBg = when (status) {
        ApprovalStatus.AWAITING_PARTNERS, ApprovalStatus.PENDING -> MaterialTheme.colorScheme.secondaryContainer
        ApprovalStatus.APPROVED, ApprovalStatus.ACCEPTED -> MaterialTheme.colorScheme.primaryContainer
        ApprovalStatus.REJECTED, ApprovalStatus.DECLINED -> MaterialTheme.colorScheme.errorContainer
        ApprovalStatus.CANCELLED -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val badgeFg = when (status) {
        ApprovalStatus.AWAITING_PARTNERS, ApprovalStatus.PENDING -> MaterialTheme.colorScheme.onSecondaryContainer
        ApprovalStatus.APPROVED, ApprovalStatus.ACCEPTED -> MaterialTheme.colorScheme.onPrimaryContainer
        ApprovalStatus.REJECTED, ApprovalStatus.DECLINED -> MaterialTheme.colorScheme.onErrorContainer
        ApprovalStatus.CANCELLED -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sent_approval_${approval.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = approval.listIcon.ifBlank { "📝" }, fontSize = 20.sp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = approval.listTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.requests_sent_for_email, approval.targetEmail),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = badgeBg,
                ) {
                    Text(
                        text = stringResource(statusRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            if (status == ApprovalStatus.PENDING && !approval.isAccessRequest()) {
                TextButton(
                    onClick = onCancel,
                    enabled = !isMutating,
                    modifier = Modifier.testTag("cancel_approval_${approval.id}"),
                ) {
                    Text(text = stringResource(R.string.requests_action_cancel))
                }
            }
        }
    }
}

@Composable
private fun NotificationFeedCard(
    title: String,
    body: String,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Outlined.NotificationsNone,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
