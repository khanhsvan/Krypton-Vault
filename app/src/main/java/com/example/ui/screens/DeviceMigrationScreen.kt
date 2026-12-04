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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.crypto.ImeiValidator
import com.example.model.AutoLockDuration
import com.example.model.SecuritySettings
import com.example.model.VaultSessionState
import com.example.ui.components.ImeiInputCard
import com.example.ui.components.ObsidianBackdrop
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
    newSecondaryPin: String?,
    autoLockDuration: AutoLockDuration,
    lockOnBackground: Boolean,
  ) -> Unit,
  onCancel: () -> Unit,
) {
  BackHandler(enabled = !state.isBusy) {
    onCancel()
  }

  var newImei by rememberSaveable { mutableStateOf(state.detectedImei.orEmpty()) }
  var newRecoveryPin by rememberSaveable { mutableStateOf("") }
  var confirmRecoveryPin by rememberSaveable { mutableStateOf("") }
  var enableSecondaryPin by rememberSaveable { mutableStateOf(false) }
  var newSecondaryPin by rememberSaveable { mutableStateOf("") }
  var autoLock by rememberSaveable { mutableStateOf(currentSettings.autoLockDuration) }
  var lockOnBackground by rememberSaveable { mutableStateOf(currentSettings.lockOnBackground) }
  var showPins by remember { mutableStateOf(false) }

  LaunchedEffect(state.detectedImei) {
    val auto = state.detectedImei
    if (!auto.isNullOrBlank()) {
      newImei = auto
    }
  }

  val imeiReady = ImeiValidator.isValidImei(newImei)
  val pinReady = newRecoveryPin.trim().length >= 6 && newRecoveryPin.trim() == confirmRecoveryPin.trim()
  val secondaryReady = !enableSecondaryPin || newSecondaryPin.trim().isNotEmpty()
  val canSubmit = imeiReady && pinReady && secondaryReady && !state.isBusy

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
                text = "Recovered ${state.recoveredAccounts.size} Account(s)",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
              Text(
                text =
                  "Bind this new device's IMEI and update your Recovery PIN & security settings to generate a fresh AES-256 vault key on your SD card.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
          }
        }

        Text(
          text = "Update New Device Security",
          style = MaterialTheme.typography.headlineMedium,
        )

        ImeiInputCard(
          imeiValue = newImei,
          onImeiChange = { newImei = it },
          imeiMode = state.imeiMode,
          onAutoReadClick = onAutoReadImei,
          onDialCheckClick = onDialCheckClick,
          onOpenAboutPhoneClick = onOpenAboutPhoneClick,
          onSubmitIme = {},
        )

        // New Recovery PIN + Optional Master PIN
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
                text = "Update Recovery & Access PINs",
                style = MaterialTheme.typography.titleMedium,
              )
            }

            OutlinedTextField(
              value = newRecoveryPin,
              onValueChange = { newRecoveryPin = it },
              modifier = Modifier.fillMaxWidth().testTag("migration_recovery_pin_input"),
              label = { Text("New Recovery PIN (min 6 characters)") },
              singleLine = true,
              textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFamily),
              visualTransformation =
                if (showPins) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                IconButton(onClick = { showPins = !showPins }) {
                  Icon(
                    imageVector =
                      if (showPins) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (showPins) "Hide PINs" else "Show PINs",
                  )
                }
              },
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
              label = { Text("Confirm New Recovery PIN") },
              singleLine = true,
              isError =
                confirmRecoveryPin.isNotEmpty() &&
                  newRecoveryPin.trim() != confirmRecoveryPin.trim(),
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

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Require Master PIN on Unlock",
                  style = MaterialTheme.typography.titleMedium,
                )
                Text(
                  text = "Adds a second factor alongside this device's IMEI.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = enableSecondaryPin,
                onCheckedChange = { enableSecondaryPin = it },
              )
            }

            if (enableSecondaryPin) {
              OutlinedTextField(
                value = newSecondaryPin,
                onValueChange = { newSecondaryPin = it },
                modifier = Modifier.fillMaxWidth().testTag("migration_secondary_pin_input"),
                label = { Text("New Local Master PIN") },
                singleLine = true,
                leadingIcon = { Icon(imageVector = Icons.Filled.Key, contentDescription = null) },
                textStyle =
                  MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFamily),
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
              text = "Session Protection",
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
                  label = { Text(duration.label) },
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
              Text(
                text = "Lock Immediately on Background",
                style = MaterialTheme.typography.bodyMedium,
              )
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
              if (enableSecondaryPin) newSecondaryPin else null,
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
            Text("Rotating AES-256 Keys…", style = MaterialTheme.typography.titleMedium)
          } else {
            Icon(
              imageVector = Icons.Filled.SecurityUpdateGood,
              contentDescription = null,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = "Re-Key Vault & Open Accounts",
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
          Text("Cancel & Lock Vault")
        }
      }
    }
  }
}
