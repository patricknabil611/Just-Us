package com.example.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Couple
import com.example.data.model.PartnerInvite
import com.example.ui.components.PartnerAvatar
import com.example.ui.components.UserTagChip
import com.example.ui.session.SessionActionState
import com.example.ui.session.SessionData
import com.example.ui.theme.PartnerColorId

@Composable
internal fun HomePartnerStatusSection(
    sessionData: SessionData,
    actionState: SessionActionState,
    firstName: String,
    onOpenInviteSheet: () -> Unit,
    onAcceptInvite: (PartnerInvite) -> Unit,
    onDeclineInvite: (PartnerInvite) -> Unit,
    onCancelOutgoingInvite: (PartnerInvite) -> Unit,
    modifier: Modifier = Modifier,
) {
    val couple = sessionData.couple
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (couple != null) {
            PairedCoupleBanner(
                couple = couple,
                currentUid = sessionData.profile.uid,
                myFirstName = firstName,
                myPhotoUrl = sessionData.profile.photoUrl,
                myColorId = sessionData.profile.resolvedColorId(),
            )
        } else {
            sessionData.incomingInvites.forEach { invite ->
                IncomingPartnerInviteCard(
                    invite = invite,
                    isBusy = actionState.busyInviteId == invite.id,
                    onAccept = { onAcceptInvite(invite) },
                    onDecline = { onDeclineInvite(invite) },
                )
            }
            sessionData.outgoingInvites.forEach { invite ->
                OutgoingPartnerInviteCard(
                    invite = invite,
                    isBusy = actionState.busyInviteId == invite.id,
                    onCancel = { onCancelOutgoingInvite(invite) },
                )
            }
            if (sessionData.outgoingInvites.isEmpty()) {
                InvitePartnerCard(onInviteClick = onOpenInviteSheet)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PairedCoupleBanner(
    couple: Couple,
    currentUid: String,
    myFirstName: String,
    myPhotoUrl: String?,
    myColorId: PartnerColorId,
) {
    val partner = couple.otherPartner(currentUid) ?: return

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_paired_couple_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.FavoriteBorder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.home_paired_with, partner.firstName),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                UserTagChip(
                    name = myFirstName,
                    photoUrl = myPhotoUrl,
                    colorId = myColorId,
                )
                UserTagChip(
                    name = partner.firstName,
                    photoUrl = partner.photoUrl,
                    colorId = partner.colorId,
                )
            }
        }
    }
}

@Composable
internal fun InvitePartnerCard(
    onInviteClick: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_invite_partner_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.PersonAdd,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.invite_card_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.invite_card_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onInviteClick,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("home_invite_partner_button"),
            ) {
                Text(text = stringResource(R.string.invite_card_action))
            }
        }
    }
}

@Composable
internal fun IncomingPartnerInviteCard(
    invite: PartnerInvite,
    isBusy: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    val senderName = invite.fromFirstName.ifBlank { invite.fromDisplayName }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("incoming_partner_invite_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PartnerAvatar(
                    name = senderName,
                    photoUrl = invite.fromPhotoUrl,
                    colorId = invite.resolvedFromColorId(),
                    size = 44.dp,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.invite_incoming_title, senderName),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.invite_incoming_subtitle, invite.fromEmail),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedButton(
                    onClick = onDecline,
                    enabled = !isBusy,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("decline_invite_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.invite_decline_action))
                }

                Button(
                    onClick = onAccept,
                    enabled = !isBusy,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("accept_invite_button"),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.invite_accept_action))
                    }
                }
            }
        }
    }
}

@Composable
internal fun OutgoingPartnerInviteCard(
    invite: PartnerInvite,
    isBusy: Boolean,
    onCancel: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("outgoing_partner_invite_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.MarkEmailUnread,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.invite_outgoing_title, invite.toEmail),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.invite_outgoing_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))
            FilledTonalButton(
                onClick = onCancel,
                enabled = !isBusy,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("cancel_outgoing_invite_button"),
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(text = stringResource(R.string.invite_cancel_action))
                }
            }
        }
    }
}
