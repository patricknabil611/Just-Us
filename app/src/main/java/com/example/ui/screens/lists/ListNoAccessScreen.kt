package com.example.ui.screens.lists

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ApprovalStatus
import com.example.data.model.CollaboratorApproval
import com.example.data.model.ShareLinkMetadata
import com.example.ui.theme.rememberHarmonizedListColors

/**
 * Shown when a signed-in user opens a shared deep link to a list they are not a member of.
 *
 * Security & privacy guarantees:
 * - NEVER reveals any list items, notes, or private list existence.
 * - For shared lists with published [shareMeta], displays only the owner's first name and
 *   list title/emoji pill, and offers "Request access" via the Phase 4 two-sided partner approval.
 * - For private or deleted lists ([shareMeta] == null), displays a neutral message with zero
 *   leakage of owner identity or existence.
 */
@Composable
fun ListNoAccessScreen(
    shareMeta: ShareLinkMetadata?,
    existingRequest: CollaboratorApproval?,
    isRequestingAccess: Boolean,
    isJoiningList: Boolean,
    onRequestAccess: (ShareLinkMetadata) -> Unit,
    onJoinApprovedList: (CollaboratorApproval) -> Unit,
    onCancelRequest: (String) -> Unit,
    onBackHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val requestStatus = existingRequest?.resolvedStatus()
    val isSoloLink = shareMeta?.isSoloShareLink() == true
    val canRequestAccess = shareMeta != null && (
        (isSoloLink && shareMeta.ownerUid.isNotBlank()) ||
            (!shareMeta.coupleId.isNullOrBlank() && shareMeta.partnerUids.size == 2)
        )

    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp)
            .testTag("list_no_access_screen"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 480.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Emblem circle
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (requestStatus == ApprovalStatus.APPROVED) {
                        Icons.Outlined.CheckCircle
                    } else {
                        Icons.Outlined.Lock
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(36.dp),
                )
            }

            // Optional shared list identity pill (ONLY title + emoji; NEVER items or notes)
            if (shareMeta != null) {
                val listTokens = rememberHarmonizedListColors(shareMeta.listColorHex)
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = listTokens.container,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = shareMeta.listIcon.ifBlank { "📝" },
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = shareMeta.listTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            // Friendly headline
            Text(
                text = if (shareMeta != null) {
                    stringResource(R.string.no_access_ask_owner, shareMeta.ownerFirstName)
                } else {
                    stringResource(R.string.no_access_title)
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("no_access_headline"),
            )

            // Supporting explanation
            Text(
                text = if (shareMeta != null) {
                    stringResource(R.string.no_access_privacy_note)
                } else {
                    stringResource(R.string.no_access_private_or_missing)
                },
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Dynamic Request-Access / Two-Sided Approval Status Card
            if (shareMeta != null) {
                when (requestStatus) {
                    ApprovalStatus.APPROVED -> {
                        if (existingRequest != null) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.no_access_approved_ready),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        textAlign = TextAlign.Center,
                                    )
                                    Button(
                                        onClick = { onJoinApprovedList(existingRequest) },
                                        enabled = !isJoiningList,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("no_access_join_button"),
                                    ) {
                                        if (isJoiningList) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(stringResource(R.string.no_access_joining))
                                        } else {
                                            Icon(
                                                imageVector = Icons.Outlined.CheckCircle,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(stringResource(R.string.no_access_join_now_button))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    ApprovalStatus.AWAITING_PARTNERS, ApprovalStatus.PENDING -> {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("no_access_pending_card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.HourglassTop,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.no_access_request_sent),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                val stepText = if (existingRequest?.isSoloAccessRequest() == true || isSoloLink) {
                                    stringResource(
                                        R.string.no_access_awaiting_owner,
                                        shareMeta.ownerFirstName,
                                    )
                                } else if (
                                    requestStatus == ApprovalStatus.PENDING &&
                                    !existingRequest?.firstApprovedByName.isNullOrBlank()
                                ) {
                                    stringResource(
                                        R.string.no_access_awaiting_second_partner,
                                        existingRequest!!.firstApprovedByName!!,
                                    )
                                } else {
                                    stringResource(R.string.no_access_awaiting_both_partners)
                                }
                                Text(
                                    text = stepText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                if (existingRequest != null && existingRequest.id.isNotBlank()) {
                                    TextButton(
                                        onClick = { onCancelRequest(existingRequest.id) },
                                        enabled = !isRequestingAccess,
                                        modifier = Modifier.testTag("no_access_cancel_request_button"),
                                    ) {
                                        Text(stringResource(R.string.no_access_cancel_request))
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        if (requestStatus == ApprovalStatus.REJECTED) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(R.string.no_access_rejected_message),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                        }

                        if (canRequestAccess) {
                            Button(
                                onClick = { onRequestAccess(shareMeta) },
                                enabled = !isRequestingAccess,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("no_access_request_button"),
                            ) {
                                if (isRequestingAccess) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.no_access_requesting))
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.PersonAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.no_access_request_button))
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Shield,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.no_access_not_paired_hint,
                                            shareMeta.ownerFirstName,
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onBackHome,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("no_access_back_home_button"),
            ) {
                Text(stringResource(R.string.no_access_go_home))
            }
        }
    }
}
