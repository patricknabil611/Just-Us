package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonAddAlt1
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CollaboratorApproval
import com.example.data.model.Couple
import com.example.data.model.ExtraMemberSummary
import com.example.data.model.ListInvite
import com.example.data.model.MemberRole
import com.example.data.model.SharedList
import com.example.data.model.UserProfile
import com.example.ui.screens.requests.AddPersonValidationError
import com.example.ui.theme.PartnerColorId

/**
 * "People" section embedded inside a list's settings sheet.
 * - Partner-shared lists (coupleId != null): always enforce two-sided partner approval to add extra
 *   collaborators, even if the owner later switched to Solo mode.
 * - Solo lists (coupleId == null) owned by a Solo mode user: allow instant "Add person" with
 *   Can edit / Can view role selection, live role changes, and pending sign-in invites.
 */
@Composable
fun ListPeopleSection(
    list: SharedList,
    isPrivateEffective: Boolean,
    currentUser: UserProfile,
    couple: Couple?,
    pendingApprovals: List<CollaboratorApproval>,
    isMutatingPeople: Boolean,
    validateEmail: (String) -> AddPersonValidationError?,
    onRequestAddPerson: (email: String, onSuccess: () -> Unit) -> Unit,
    onRemoveExtraMember: (member: ExtraMemberSummary) -> Unit,
    onCancelPendingRequest: (approvalId: String) -> Unit,
    modifier: Modifier = Modifier,
    soloInvites: List<ListInvite> = emptyList(),
    onAddSoloPerson: ((email: String, role: MemberRole, onSuccess: () -> Unit) -> Unit)? = null,
    onChangeSoloMemberRole: ((member: ExtraMemberSummary, newRole: MemberRole) -> Unit)? = null,
    onUpdateSoloInviteRole: ((invite: ListInvite, newRole: MemberRole) -> Unit)? = null,
    onRevokeSoloInvite: ((invite: ListInvite) -> Unit)? = null,
) {
    var showAddPersonDialog by remember { mutableStateOf(false) }
    var memberPendingRemoval by remember { mutableStateOf<ExtraMemberSummary?>(null) }

    val isSoloInstantShare = list.isSoloList() &&
        list.ownerUid == currentUser.uid &&
        currentUser.isSoloMode() &&
        onAddSoloPerson != null
    val canAddPeople = if (isSoloInstantShare) {
        !isPrivateEffective && !isMutatingPeople
    } else {
        !isPrivateEffective && couple != null && !isMutatingPeople
    }
    val extraMembers = remember(list.extraMemberUids, list.extraMemberProfiles, list.memberRoles) {
        list.resolvedExtraMembers()
    }
    val partner = remember(couple, currentUser.uid) { couple?.otherPartner(currentUser.uid) }

    // Confirmation dialog for immediate extra collaborator removal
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
                        onRemoveExtraMember(toRemove)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("confirm_remove_collaborator_button"),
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

    // Add person dialog: instant role-based add for Solo lists, or two-sided approval for Partner lists
    if (showAddPersonDialog) {
        if (isSoloInstantShare && onAddSoloPerson != null) {
            SoloAddPersonDialog(
                isSubmitting = isMutatingPeople,
                validateEmail = validateEmail,
                onDismiss = { if (!isMutatingPeople) showAddPersonDialog = false },
                onSubmit = { email, role ->
                    onAddSoloPerson(email, role) {
                        showAddPersonDialog = false
                    }
                },
            )
        } else {
            AddPersonDialog(
                isSubmitting = isMutatingPeople,
                validateEmail = validateEmail,
                onDismiss = { if (!isMutatingPeople) showAddPersonDialog = false },
                onSubmit = { email ->
                    onRequestAddPerson(email) {
                        showAddPersonDialog = false
                    }
                },
            )
        }
    }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .testTag("list_people_section"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.list_people_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                FilledTonalButton(
                    onClick = { showAddPersonDialog = true },
                    enabled = canAddPeople,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.testTag("list_people_add_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PersonAddAlt1,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.list_people_add_person))
                }
            }

            // Explanation banner when disabled (Private or Unpaired), Solo instant share, or two-sided approval
            val helperText = when {
                isPrivateEffective -> stringResource(R.string.list_people_private_disabled_hint)
                isSoloInstantShare -> stringResource(R.string.list_people_solo_instant_note)
                !list.isSoloList() && currentUser.isSoloMode() ->
                    stringResource(R.string.list_people_partner_list_approval_still_required)
                couple == null -> stringResource(R.string.list_people_unpaired_disabled_hint)
                else -> stringResource(R.string.list_people_two_sided_note)
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (isPrivateEffective) {
                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("list_people_helper_banner"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = if (isPrivateEffective) Icons.Outlined.Lock else Icons.Outlined.Info,
                        contentDescription = null,
                        tint = if (isPrivateEffective) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = helperText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isPrivateEffective) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }

            // Partner 1 (Current user)
            PersonRowItem(
                name = currentUser.displayName.ifBlank { currentUser.firstName },
                email = currentUser.email,
                photoUrl = currentUser.photoUrl,
                colorId = currentUser.resolvedColorId(),
                roleBadge = stringResource(
                    if (list.ownerUid == currentUser.uid) {
                        R.string.list_people_role_owner
                    } else {
                        R.string.list_people_role_partner
                    },
                ),
            )

            // Partner 2 (shown whenever list is a couple list, shared & paired)
            if (!isPrivateEffective && !list.isSoloList() && partner != null) {
                PersonRowItem(
                    name = partner.displayName.ifBlank { partner.firstName },
                    email = partner.email,
                    photoUrl = partner.photoUrl,
                    colorId = partner.colorId,
                    roleBadge = stringResource(
                        if (list.ownerUid == partner.uid) {
                            R.string.list_people_role_owner
                        } else {
                            R.string.list_people_role_partner
                        },
                    ),
                )
            }

            // Extra collaborators with role management (Solo owner) or immediate Remove action
            AnimatedVisibility(visible = !isPrivateEffective && extraMembers.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    Text(
                        text = stringResource(R.string.list_people_extra_members_header),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    extraMembers.forEach { member ->
                        if (isSoloInstantShare && onChangeSoloMemberRole != null) {
                            SoloMemberManagementRow(
                                member = member,
                                enabled = !isMutatingPeople,
                                onToggleRole = { nextRole -> onChangeSoloMemberRole(member, nextRole) },
                                onRemove = { memberPendingRemoval = member },
                            )
                        } else {
                            PersonRowItem(
                                name = member.displayName,
                                email = member.email,
                                photoUrl = member.photoUrl,
                                colorId = member.resolvedColorId(),
                                roleBadge = stringResource(
                                    if (member.role == MemberRole.VIEWER) {
                                        R.string.member_role_can_view
                                    } else {
                                        R.string.list_people_role_collaborator
                                    },
                                ),
                                trailingAction = {
                                    IconButton(
                                        onClick = { memberPendingRemoval = member },
                                        enabled = !isMutatingPeople,
                                        modifier = Modifier.testTag("remove_collaborator_${member.uid}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.PersonRemove,
                                            contentDescription = stringResource(
                                                R.string.cd_remove_collaborator,
                                                member.displayName,
                                            ),
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }

            // Pending sign-in invites for Solo lists
            AnimatedVisibility(
                visible = !isPrivateEffective &&
                    isSoloInstantShare &&
                    soloInvites.isNotEmpty() &&
                    onUpdateSoloInviteRole != null &&
                    onRevokeSoloInvite != null,
            ) {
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
                            enabled = !isMutatingPeople,
                            onToggleRole = { nextRole -> onUpdateSoloInviteRole?.invoke(invite, nextRole) },
                            onRevoke = { onRevokeSoloInvite?.invoke(invite) },
                        )
                    }
                }
            }

            // Pending partner approval requests for this list
            AnimatedVisibility(visible = !isPrivateEffective && pendingApprovals.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    Text(
                        text = stringResource(R.string.list_people_pending_requests_header),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    pendingApprovals.forEach { approval ->
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("list_pending_approval_${approval.id}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.HourglassTop,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = approval.targetEmail,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = stringResource(R.string.requests_status_pending),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                                    )
                                }
                                if (approval.requestedByUid == currentUser.uid) {
                                    TextButton(
                                        onClick = { onCancelPendingRequest(approval.id) },
                                        enabled = !isMutatingPeople,
                                    ) {
                                        Text(text = stringResource(R.string.requests_action_cancel))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonRowItem(
    name: String,
    email: String,
    photoUrl: String?,
    colorId: PartnerColorId,
    roleBadge: String,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PartnerAvatar(
            name = name,
            photoUrl = photoUrl,
            colorId = colorId,
            size = 40.dp,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                ) {
                    Text(
                        text = roleBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
            if (email.isNotBlank()) {
                Text(
                    text = email,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailingAction != null) {
            Spacer(modifier = Modifier.width(4.dp))
            trailingAction()
        }
    }
}

@Composable
private fun AddPersonDialog(
    isSubmitting: Boolean,
    validateEmail: (String) -> AddPersonValidationError?,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    var email by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<AddPersonValidationError?>(null) }

    val errorText = when (validationError) {
        AddPersonValidationError.InvalidEmail -> stringResource(R.string.list_people_error_invalid_email)
        AddPersonValidationError.AlreadyPartner -> stringResource(R.string.list_people_error_already_partner)
        AddPersonValidationError.AlreadyMember -> stringResource(R.string.list_people_error_already_member)
        AddPersonValidationError.DuplicatePending -> stringResource(R.string.list_people_error_duplicate_pending)
        null -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(text = stringResource(R.string.list_people_add_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.list_people_add_dialog_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
                        .testTag("add_person_email_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val error = validateEmail(email)
                    if (error != null) {
                        validationError = error
                    } else {
                        onSubmit(email.trim())
                    }
                },
                enabled = !isSubmitting,
                modifier = Modifier.testTag("add_person_submit_button"),
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(text = stringResource(R.string.list_people_send_request))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSubmitting,
            ) {
                Text(text = stringResource(R.string.settings_cancel))
            }
        },
    )
}

@Composable
private fun SoloAddPersonDialog(
    isSubmitting: Boolean,
    validateEmail: (String) -> AddPersonValidationError?,
    onDismiss: () -> Unit,
    onSubmit: (String, MemberRole) -> Unit,
) {
    var email by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(MemberRole.EDITOR) }
    var validationError by remember { mutableStateOf<AddPersonValidationError?>(null) }

    val errorText = when (validationError) {
        AddPersonValidationError.InvalidEmail -> stringResource(R.string.list_people_error_invalid_email)
        AddPersonValidationError.AlreadyPartner -> stringResource(R.string.list_people_error_already_partner)
        AddPersonValidationError.AlreadyMember -> stringResource(R.string.list_people_error_already_member)
        AddPersonValidationError.DuplicatePending -> stringResource(R.string.list_people_error_duplicate_pending)
        null -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(text = stringResource(R.string.solo_share_add_person_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.solo_share_add_person_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
                        .testTag("solo_dialog_add_person_email_input"),
                )
                MemberRoleSegmentedSelector(
                    selectedRole = selectedRole,
                    enabled = !isSubmitting,
                    onSelectRole = { selectedRole = it },
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val error = validateEmail(email)
                    if (error != null) {
                        validationError = error
                    } else {
                        onSubmit(email.trim(), selectedRole)
                    }
                },
                enabled = !isSubmitting,
                modifier = Modifier.testTag("solo_dialog_add_person_submit"),
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(text = stringResource(R.string.solo_share_add_person_button))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSubmitting,
            ) {
                Text(text = stringResource(R.string.settings_cancel))
            }
        },
    )
}
