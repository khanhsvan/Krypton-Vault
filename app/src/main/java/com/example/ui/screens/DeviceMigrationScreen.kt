package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.SecurityUpdateGood
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.crypto.ImeiValidator
import com.example.model.AutoLockDuration
import com.example.model.DeviceBindingType
import com.example.model.SecuritySettings
import com.example.model.VaultSessionState
import com.example.ui.components.HardwareKeyStatusCard
import com.example.ui.components.ImeiInputCard
import com.example.ui.components.ObsidianBackdrop
import com.example.ui.components.localizedAutoLockLabel
import com.example.ui.theme.JetBrainsMonoFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceMigrationScreen(
  state: VaultSessionState.NeedsDeviceMigration,
  currentSettings: SecuritySettings,
  onAutoReadImei: () -> Unit,
  onDialCheckClick: () -> Unit,
  onOpenAboutPhoneClick: () -> Unit,
  onCompleteMigration: (
    newImei: String,
    newRecoveryPin: String,
    newOwnerPin: String,
    autoLockDuration: AutoLockDuration,
    lockOnBackground: Boolean,
  ) -> Unit,
  onCancel: () -> Unit,
) {
  BackHandler(enabled = !state.isBusy) {
    onCancel()
  }

  val useKeystore = state.targetBindingType == DeviceBindingType.ANDROID_KEYSTORE
  var newImei by rememberSaveable { mutableStateOf(state.detectedImei.orEmpty()) }
  var newOwnerPin by rememberSaveable { mutableStateOf("") }
  var newRecoveryPin by rememberSaveable { mutableStateOf("") }
  var confirmRecoveryPin by rememberSaveable { mutableStateOf("") }
  var autoLock by rememberSaveable { mutableStateOf(currentSettings.autoLockDuration) }
  var lockOnBackground by rememberSaveable { mutableStateOf(currentSettings.lockOnBackground) }
  var showPins by remember { mutableStateOf(false) }

  LaunchedEffect(state.detectedImei) {
    val auto = state.detectedImei
    if (!auto.isNullOrBlank()) {
      newImei = auto
    }
  }

  val deviceBindingReady = useKeystore || ImeiValidator.isValidImei(newImei)
  val ownerPinReady = newOwnerPin.trim().length >= 4
  val recoveryPinReady =
    newRecoveryPin.trim().length >= 6 && newRecoveryPin.trim() == confirmRecoveryPin.trim()
  val canSubmit = deviceBindingReady && ownerPinReady && recoveryPinReady && !state.isBusy

  ObsidianBackdrop {
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .statusBarsPadding()
          .navigationBarsPadding()
          .imePadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Column(
        modifier = Modifier.widthIn(max = 580.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // Recovery Verified Banner
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Filled.CheckCircle,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.size(28.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = stringResource(R.string.migration_recovered_title, state.recoveredAccounts.size),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
              Text(
                text =
                  stringResource(
                    if (useKeystore) {
                      R.string.migration_recovered_keystore_desc
                    } else {
                      R.string.migration_recovered_imei_desc
                    }
                  ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
          }
        }

        Text(
          text = stringResource(R.string.migration_header),
          style = MaterialTheme.typography.headlineMedium,
        )

        if (useKeystore) {
          HardwareKeyStatusCard(isReady = true, isCreatingNew = true)
        } else {
          ImeiInputCard(
            imeiValue = newImei,
            onImeiChange = { newImei = it },
            imeiMode = state.imeiMode,
            onAutoReadClick = onAutoReadImei,
            onDialCheckClick = onDialCheckClick,
            onOpenAboutPhoneClick = onOpenAboutPhoneClick,
            onSubmitIme = {},
          )
        }

        // Mandatory Owner Master PIN + New Recovery PIN
        Card(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          shape = MaterialTheme.shapes.medium,
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = stringResource(R.string.migration_pins_title),
                style = MaterialTheme.typography.titleMedium,
              )
            }
            Text(
              text =
                stringResource(
                  if (useKeystore) R.string.migration_pins_keystore_desc else R.string.migration_pins_imei_desc
                ),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
              value = newOwnerPin,
              onValueChange = { newOwnerPin = it },
              modifier = Modifier.fillMaxWidth().testTag("migration_secondary_pin_input"),
              label = { Text(stringResource(R.string.migration_owner_pin_label)) },
              singleLine = true,
              isError = newOwnerPin.isNotEmpty() && newOwnerPin.trim().length < 4,
              supportingText =
                if (newOwnerPin.isNotEmpty() && newOwnerPin.trim().length < 4) {
                  { Text(stringResource(R.string.pin_min_4_error)) }
                } else {
                  null
                },
              leadingIcon = { Icon(imageVector = Icons.Filled.Key, contentDescription = null) },
              trailingIcon = {
                IconButton(onClick = { showPins = !showPins }) {
                  Icon(
                    imageVector =
                      if (showPins) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription =
                      stringResource(if (showPins) R.string.hide_pin_cd else R.string.show_pin_cd),
                  )
                }
              },
              textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFamily),
              visualTransformation =
                if (showPins) VisualTransformation.None else PasswordVisualTransformation(),
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
              colors =
                OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = MaterialTheme.colorScheme.primary,
                  unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
            )

            OutlinedTextField(
              value = newRecoveryPin,
              onValueChange = { newRecoveryPin = it },
              modifier = Modifier.fillMaxWidth().testTag("migration_recovery_pin_input"),
              label = { Text(stringResource(R.string.migration_recovery_pin_label)) },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFamily),
              visualTransformation =
                if (showPins) VisualTransformation.None else PasswordVisualTransformation(),
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
              colors =
                OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = MaterialTheme.colorScheme.primary,
                  unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
            )

            OutlinedTextField(
              value = confirmRecoveryPin,
              onValueChange = { confirmRecoveryPin = it },
              modifier = Modifier.fillMaxWidth().testTag("migration_confirm_pin_input"),
              label = { Text(stringResource(R.string.migration_confirm_pin_label)) },
              singleLine = true,
              isError =
                confirmRecoveryPin.isNotEmpty() &&
                  newRecoveryPin.trim() != confirmRecoveryPin.trim(),
              supportingText =
                if (
                  confirmRecoveryPin.isNotEmpty() &&
                  newRecoveryPin.trim() != confirmRecoveryPin.trim()
                ) {
                  { Text(stringResource(R.string.recovery_mismatch_error)) }
                } else {
                  null
                },
              textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFamily),
              visualTransformation =
                if (showPins) VisualTransformation.None else PasswordVisualTransformation(),
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
              colors =
                OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = MaterialTheme.colorScheme.primary,
                  unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
            )
          }
        }

        // Security Policy Update Card
        Card(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          shape = MaterialTheme.shapes.medium,
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = stringResource(R.string.migration_session_title),
              style = MaterialTheme.typography.titleMedium,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              AutoLockDuration.entries.forEach { duration ->
                FilterChip(
                  selected = autoLock == duration,
                  onClick = { autoLock = duration },
                  label = { Text(localizedAutoLockLabel(duration)) },
                  colors =
                    FilterChipDefaults.filterChipColors(
                      selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                      selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                      containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                )
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = stringResource(R.string.lock_on_background_title),
                  style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                  text = stringResource(R.string.migration_bg_desc, localizedAutoLockLabel(autoLock)),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = lockOnBackground,
                onCheckedChange = { lockOnBackground = it },
              )
            }
          }
        }

        if (!state.errorMessage.isNullOrBlank()) {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f)),
          ) {
            Text(
              text = state.errorMessage,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.padding(12.dp),
            )
          }
        }

        Button(
          onClick = {
            onCompleteMigration(
              newImei,
              newRecoveryPin,
              newOwnerPin.trim(),
              autoLock,
              lockOnBackground,
            )
          },
          enabled = canSubmit,
          modifier =
            Modifier
              .fillMaxWidth()
              .height(56.dp)
              .testTag("complete_device_migration_button"),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
          shape = MaterialTheme.shapes.medium,
        ) {
          if (state.isBusy) {
            CircularProgressIndicator(
              modifier = Modifier.size(22.dp),
              strokeWidth = 2.5.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = stringResource(R.string.migration_rotating_keys),
              style = MaterialTheme.typography.titleMedium,
            )
          } else {
            Icon(
              imageVector = Icons.Filled.SecurityUpdateGood,
              contentDescription = null,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = stringResource(R.string.migration_submit_action),
              style = MaterialTheme.typography.titleMedium,
            )
          }
        }

        OutlinedButton(
          onClick = onCancel,
          enabled = !state.isBusy,
          modifier = Modifier.fillMaxWidth().height(48.dp),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Text(stringResource(R.string.migration_cancel_action))
        }
      }
    }
  }
}
