package com.example.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.repository.CoupleRepository

/**
 * Material 3 ModalBottomSheet (28dp rounded top corners) for sending a partner invite by Google email.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartnerInviteSheet(
    myEmail: String,
    isSending: Boolean,
    serverError: String?,
    onDismiss: () -> Unit,
    onSendInvite: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var partnerEmail by rememberSaveable { mutableStateOf("") }
    var localErrorRes by rememberSaveable { mutableStateOf<Int?>(null) }

    fun validateAndSubmit() {
        val normalized = partnerEmail.trim().lowercase()
        when {
            !CoupleRepository.EMAIL_REGEX.matches(normalized) -> {
                localErrorRes = R.string.invite_error_invalid_email
            }
            normalized == myEmail.trim().lowercase() -> {
                localErrorRes = R.string.invite_error_self_email
            }
            else -> {
                localErrorRes = null
                onSendInvite(normalized)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isSending) onDismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.testTag("partner_invite_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Text(
                text = stringResource(R.string.invite_sheet_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.invite_sheet_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(20.dp))

            val displayedError = localErrorRes?.let { stringResource(it) } ?: serverError

            OutlinedTextField(
                value = partnerEmail,
                onValueChange = {
                    partnerEmail = it
                    localErrorRes = null
                },
                label = { Text(text = stringResource(R.string.invite_email_label)) },
                placeholder = { Text(text = stringResource(R.string.invite_email_placeholder)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Email,
                        contentDescription = null,
                    )
                },
                singleLine = true,
                enabled = !isSending,
                isError = displayedError != null,
                supportingText = displayedError?.let { msg ->
                    { Text(text = msg) }
                },
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Send,
                ),
                keyboardActions = KeyboardActions(
                    onSend = { if (!isSending) validateAndSubmit() },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("partner_invite_email_input"),
            )

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = ::validateAndSubmit,
                enabled = !isSending && partnerEmail.isNotBlank(),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("partner_invite_send_button"),
            ) {
                if (isSending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.5.dp,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(text = stringResource(R.string.invite_sending))
                } else {
                    Text(
                        text = stringResource(R.string.invite_send_button),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}
