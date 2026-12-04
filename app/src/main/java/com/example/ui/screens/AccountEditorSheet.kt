package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.crypto.PasswordGenerator
import com.example.crypto.PasswordOptions
import com.example.model.AccountCategory
import com.example.model.AccountEntry
import com.example.ui.components.categoryIcon
import com.example.ui.components.localizedCategoryLabel
import com.example.ui.theme.JetBrainsMonoFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountEditorSheet(
  existingEntry: AccountEntry?,
  prefilledPassword: String?,
  onDismiss: () -> Unit,
  onSave: (AccountEntry, isNew: Boolean) -> Unit,
  onDelete: ((String) -> Unit)? = null,
) {
  val isNew = existingEntry == null
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var title by remember(existingEntry) { mutableStateOf(existingEntry?.title.orEmpty()) }
  var category by remember(existingEntry) {
    mutableStateOf(existingEntry?.category ?: AccountCategory.PERSONAL)
  }
  var username by remember(existingEntry) { mutableStateOf(existingEntry?.username.orEmpty()) }
  var password by remember(existingEntry, prefilledPassword) {
    mutableStateOf(existingEntry?.password ?: prefilledPassword.orEmpty())
  }
  var website by remember(existingEntry) { mutableStateOf(existingEntry?.website.orEmpty()) }
  var notes by remember(existingEntry) { mutableStateOf(existingEntry?.notes.orEmpty()) }
  var showPassword by remember { mutableStateOf(false) }

  val canSave = title.isNotBlank() && username.isNotBlank() && password.isNotBlank()

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .imePadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text =
            stringResource(if (isNew) R.string.editor_new_title else R.string.editor_edit_title),
          style = MaterialTheme.typography.headlineSmall,
        )
        if (!isNew && onDelete != null) {
          TextButton(
            onClick = {
              onDelete(existingEntry.id)
              onDismiss()
            },
            modifier = Modifier.testTag("delete_account_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.DeleteOutline,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.error,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(stringResource(R.string.delete_action), color = MaterialTheme.colorScheme.error)
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        AccountCategory.entries.forEach { cat ->
          val selected = cat == category
          FilterChip(
            selected = selected,
            onClick = { category = cat },
            label = { Text(localizedCategoryLabel(cat)) },
            leadingIcon = {
              Icon(
                imageVector = categoryIcon(cat),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
            },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
              ),
          )
        }
      }

      OutlinedTextField(
        value = title,
        onValueChange = { title = it },
        modifier = Modifier.fillMaxWidth().testTag("account_title_input"),
        label = { Text(stringResource(R.string.editor_title_label)) },
        placeholder = { Text(stringResource(R.string.editor_title_placeholder)) },
        singleLine = true,
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
          ),
      )

      OutlinedTextField(
        value = username,
        onValueChange = { username = it },
        modifier = Modifier.fillMaxWidth().testTag("account_username_input"),
        label = { Text(stringResource(R.string.editor_username_label)) },
        singleLine = true,
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
          ),
      )

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
          value = password,
          onValueChange = { password = it },
          modifier = Modifier.fillMaxWidth().testTag("account_password_input"),
          label = { Text(stringResource(R.string.editor_password_label)) },
          singleLine = true,
          textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFamily),
          visualTransformation =
            if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
          trailingIcon = {
            IconButton(onClick = { showPassword = !showPassword }) {
              Icon(
                imageVector =
                  if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                contentDescription =
                  stringResource(
                    if (showPassword) R.string.hide_password_cd else R.string.reveal_password_cd
                  ),
              )
            }
          },
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = MaterialTheme.colorScheme.primary,
              unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
        )
        OutlinedButton(
          onClick = {
            password = PasswordGenerator.generate(PasswordOptions(length = 20))
            showPassword = true
          },
          modifier = Modifier.testTag("inline_generate_password_button"),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        ) {
          Icon(
            imageVector = Icons.Filled.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            stringResource(R.string.editor_generate_inline),
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }

      OutlinedTextField(
        value = website,
        onValueChange = { website = it },
        modifier = Modifier.fillMaxWidth().testTag("account_website_input"),
        label = { Text(stringResource(R.string.editor_website_label)) },
        placeholder = { Text("https://example.com") },
        singleLine = true,
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
          ),
      )

      OutlinedTextField(
        value = notes,
        onValueChange = { notes = it },
        modifier = Modifier.fillMaxWidth().testTag("account_notes_input"),
        label = { Text(stringResource(R.string.editor_notes_label)) },
        minLines = 2,
        maxLines = 4,
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
          ),
      )

      Button(
        onClick = {
          val entry =
            if (existingEntry != null) {
              existingEntry.copy(
                title = title.trim(),
                category = category,
                username = username.trim(),
                password = password,
                website = website.trim(),
                notes = notes.trim(),
              )
            } else {
              AccountEntry(
                title = title.trim(),
                category = category,
                username = username.trim(),
                password = password,
                website = website.trim(),
                notes = notes.trim(),
              )
            }
          onSave(entry, isNew)
          onDismiss()
        },
        enabled = canSave,
        modifier =
          Modifier
            .fillMaxWidth()
            .height(54.dp)
            .testTag("save_account_button"),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
          ),
        shape = MaterialTheme.shapes.medium,
      ) {
        Text(
          text =
            stringResource(if (isNew) R.string.editor_save_new else R.string.editor_save_existing),
          style = MaterialTheme.typography.titleMedium,
        )
      }

      Spacer(modifier = Modifier.height(12.dp))
    }
  }
}
