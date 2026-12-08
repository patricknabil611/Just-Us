package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PersonAddAlt1
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.ExtraMemberSummary
import com.example.data.model.ListInvite
import com.example.data.model.MemberRole
import com.example.data.model.SharedList
import com.example.ui.screens.requests.AddPersonValidationError
import com.example.ui.theme.rememberHarmonizedListColors

/**
 * Dedicated Solo-mode Share bottom sheet offering both clear actions:
 * 1. "Add person" — enter a Google email, pick "Can edit" or "Can view", and add immediately with
 *    no approval step (creates a pending invite if the recipient doesn't have an account yet).
 * 2. "Share link" — opens the WhatsApp/Android share sheet with the deep link.
 * Also displays current members and pending invites so the owner can adjust roles or remove people.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoloShareListSheet(
    list: SharedList,
    soloInvites: List<ListInvite>,
    isMutating: Boolean,
    validateEmail: (String) -> AddPersonValidationError?,
    onAddPerson: (email: String, role: MemberRole, onSuccess: () -> Unit) -> Unit,
    onChangeMemberRole: (member: ExtraMemberSummary, newRole: MemberRole) -> Unit,
    onRemoveMember: (member: ExtraMemberSummary) -> Unit,
    onUpdateInviteRole: (invite: ListInvite, newRole: MemberRole) -> Unit,
    onRevokeInvite: (invite: ListInvite) -> Unit,
    onShareLink: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val tokens = rememberHarmonizedListColors(list.colorHex)

    var email by remember(list.id) { mutableStateOf("") }
    var selectedRole by remember(list.id) { mutableStateOf(MemberRole.EDITOR) }
    var validationError by remember(list.id) { mutableStateOf<AddPersonValidationError?>(null) }
    var memberPendingRemoval by remember { mutableStateOf<ExtraMemberSummary?>(null) }

    val extraMembers = remember(list.extraMemberUids, list.extraMemberProfiles, list.memberRoles) {
        list.resolvedExtraMembers()
    }

    val errorText = when (validationError) {
        AddPersonValidationError.InvalidEmail -> stringResource(R.string.list_people_error_invalid_email)
        AddPersonValidationError.AlreadyPartner -> stringResource(R.string.list_people_error_already_partner)
        AddPersonValidationError.AlreadyMember -> stringResource(R.string.list_people_error_already_member)
        AddPersonValidationError.DuplicatePending -> stringResource(R.string.list_people_error_duplicate_pending)
        null -> null
    }

    val toRemove = memberPendingRemoval
    if (toRemove != null) {
        AlertDialog(
            onDismissRequest = { memberPendingRemoval = null },
            shape = MaterialTheme.shapes.extraLarge,
            title = {
                Text(text = stringResource(R.string.list_people_remove_dialog_title, toRemove.displayName))
            },
            text = {
                Text(text = stringResource(R.string.list_people_remove_dialog_body, list.title))
            },
            confirmButton = {
                Button(
                    onClick = {
                        memberPendingRemoval = null
                        onRemoveMember(toRemove)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("solo_confirm_remove_member_button"),
                ) {
                    Text(text = stringResource(R.string.list_people_remove_button))
                }
            },
            dismissButton = {
                TextButton(onClick = { memberPendingRemoval = null }) {
                    Text(text = stringResource(R.string.settings_cancel))
                }
            },
        )
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isMutating) onDismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.testTag("solo_share_list_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = tokens.container,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(text = list.icon.ifBlank { "📝" }, fontSize = 20.sp)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.solo_share_sheet_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = list.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Option A: Add person immediately (email + Can edit / Can view)
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("solo_share_add_person_card"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PersonAddAlt1,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.solo_share_add_person_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.solo_share_add_person_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = {
                            email = it.take(254)
                            validationError = null
                        },
                        label = { Text(stringResource(R.string.list_people_email_label)) },
                        placeholder = { Text(stringResource(R.string.list_people_email_placeholder)) },
                        singleLine = true,
                        isError = errorText != null,
                        supportingText = if (errorText != null) {
                            { Text(errorText) }
                        } else {
                            null
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("solo_add_person_email_input"),
                    )

                    MemberRoleSegmentedSelector(
                        selectedRole = selectedRole,
                        enabled = !isMutating,
                        onSelectRole = { selectedRole = it },
                    )

                    Button(
                        onClick = {
                            val err = validateEmail(email)
                            if (err != null) {
                                validationError = err
                            } else {
                                onAddPerson(email.trim(), selectedRole) {
                                    email = ""
                                    validationError = null
                                }
                            }
                        },
                        enabled = !isMutating && email.trim().isNotEmpty(),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("solo_add_person_submit_button"),
                    ) {
                        if (isMutating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.PersonAddAlt1,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(text = stringResource(R.string.solo_share_add_person_button))
                    }
                }
            }

            // Option B: Share link (WhatsApp / system share sheet)
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.extraLarge)
                    .clickable(role = Role.Button, onClick = onShareLink)
                    .testTag("solo_share_link_card"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.solo_share_link_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            text = stringResource(R.string.solo_share_link_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                        )
                    }
                }
            }

            // Active members with role switch & remove
            AnimatedVisibility(visible = extraMembers.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    Text(
                        text = stringResource(R.string.solo_share_people_with_access),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    extraMembers.forEach { member ->
                        SoloMemberManagementRow(
                            member = member,
                            enabled = !isMutating,
                            onToggleRole = { nextRole -> onChangeMemberRole(member, nextRole) },
                            onRemove = { memberPendingRemoval = member },
                        )
                    }
                }
            }

            // Pending sign-in invites with role switch & revoke
            AnimatedVisibility(visible = soloInvites.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    Text(
                        text = stringResource(R.string.solo_share_pending_invites_header),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    soloInvites.forEach { invite ->
                        SoloPendingInviteRow(
                            invite = invite,
                            enabled = !isMutating,
                            onToggleRole = { nextRole -> onUpdateInviteRole(invite, nextRole) },
                            onRevoke = { onRevokeInvite(invite) },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MemberRoleSegmentedSelector(
    selectedRole: MemberRole,
    enabled: Boolean,
    onSelectRole: (MemberRole) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = listOf(
        Triple(MemberRole.EDITOR, R.string.member_role_can_edit, Icons.Outlined.Edit),
        Triple(MemberRole.VIEWER, R.string.member_role_can_view, Icons.Outlined.Visibility),
    )
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (role, labelRes, icon) ->
            SegmentedButton(
                selected = selectedRole == role,
                onClick = { onSelectRole(role) },
                enabled = enabled,
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                icon = {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                modifier = Modifier.testTag("member_role_${role.wireValue}"),
            ) {
                Text(text = stringResource(labelRes), maxLines = 1)
            }
        }
    }
}

@Composable
internal fun SoloMemberManagementRow(
    member: ExtraMemberSummary,
    enabled: Boolean,
    onToggleRole: (MemberRole) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nextRole = if (member.role == MemberRole.EDITOR) MemberRole.VIEWER else MemberRole.EDITOR
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .testTag("solo_member_row_${member.uid}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PartnerAvatar(
                name = member.displayName.ifBlank { member.email },
                photoUrl = member.photoUrl,
                colorId = member.resolvedColorId(),
                size = 38.dp,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = member.displayName.ifBlank { member.email },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (member.email.isNotBlank()) {
                    Text(
                        text = member.email,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            FilterChip(
                selected = member.role == MemberRole.EDITOR,
                onClick = { onToggleRole(nextRole) },
                enabled = enabled,
                label = {
                    Text(
                        text = stringResource(
                            if (member.role == MemberRole.EDITOR) {
                                R.string.member_role_can_edit
                            } else {
                                R.string.member_role_can_view
                            },
                        ),
                        style = MaterialTheme.typography.labelSmall,
                    )
                },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.testTag("solo_member_role_toggle_${member.uid}"),
            )
            IconButton(
                onClick = onRemove,
                enabled = enabled,
                modifier = Modifier.testTag("solo_member_remove_${member.uid}"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.PersonRemove,
                    contentDescription = stringResource(
                        R.string.cd_remove_collaborator,
                        member.displayName.ifBlank { member.email },
                    ),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
internal fun SoloPendingInviteRow(
    invite: ListInvite,
    enabled: Boolean,
    onToggleRole: (MemberRole) -> Unit,
    onRevoke: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentRole = invite.resolvedRole()
    val nextRole = if (currentRole == MemberRole.EDITOR) MemberRole.VIEWER else MemberRole.EDITOR
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("solo_pending_invite_${invite.id}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.HourglassTop,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = invite.email,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.solo_share_invite_pending_signin),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = currentRole == MemberRole.EDITOR,
                    onClick = { onToggleRole(nextRole) },
                    enabled = enabled,
                    label = {
                        Text(
                            text = stringResource(
                                if (currentRole == MemberRole.EDITOR) {
                                    R.string.member_role_can_edit
                                } else {
                                    R.string.member_role_can_view
                                },
                            ),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                    shape = MaterialTheme.shapes.medium,
                )
                Spacer(modifier = Modifier.weight(1f))
                OutlinedButton(
                    onClick = onRevoke,
                    enabled = enabled,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.testTag("solo_revoke_invite_${invite.id}"),
                ) {
                    Text(text = stringResource(R.string.solo_share_invite_revoke))
                }
            }
        }
    }
}
