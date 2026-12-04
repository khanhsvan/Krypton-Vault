package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.SecurityUpdateGood
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.crypto.ImeiValidator
import com.example.model.AppThemeMode
import com.example.model.AutoLockDuration
import com.example.model.DeviceBindingType
import com.example.model.SecuritySettings
import com.example.model.VaultSessionState
import com.example.ui.components.localizedAutoLockLabel
import com.example.ui.components.localizedLanguageLabel
import com.example.ui.components.localizedThemeLabel
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.AppLanguage

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecuritySettingsScreen(
  vaultState: VaultSessionState.Unlocked,
  settings: SecuritySettings,
  appLanguage: AppLanguage,
  targetBindingType: DeviceBindingType,
  onSelectAutoLock: (AutoLockDuration) -> Unit,
  onToggleLockOnBackground: (Boolean) -> Unit,
  onToggleScreenshotShield: (Boolean) -> Unit,
  onSelectThemeMode: (AppThemeMode) -> Unit,
  onSelectLanguage: (AppLanguage) -> Unit,
  onRelocateSdFolder: () -> Unit,
  onExportEncryptedCopy: () -> Unit,
  onRotateCredentials: (
    newImei: String,
    newRecoveryPin: String,
    newOwnerPin: String,
    onResult: (Boolean, String) -> Unit,
  ) -> Unit,
  onLockNow: () -> Unit,
) {
  var showRotateDialog by remember { mutableStateOf(false) }

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(
      modifier = Modifier.widthIn(max = 620.dp).fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
        text = stringResource(R.string.security_title),
        style = MaterialTheme.typography.headlineMedium,
      )

      // Language Card (System / English / Tiếng Việt)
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
              imageVector = Icons.Filled.Language,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = stringResource(R.string.language_title),
              style = MaterialTheme.typography.titleMedium,
            )
          }
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            AppLanguage.entries.forEach { lang ->
              FilterChip(
                selected = appLanguage == lang,
                onClick = { onSelectLanguage(lang) },
                label = { Text(localizedLanguageLabel(lang)) },
                modifier = Modifier.testTag("language_option_${lang.name.lowercase()}"),
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                  ),
              )
            }
          }
        }
      }

      // Appearance (System / Light / Dark) Card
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
              imageVector = Icons.Filled.Palette,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = stringResource(R.string.appearance_theme_title),
              style = MaterialTheme.typography.titleMedium,
            )
          }
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            AppThemeMode.entries.forEach { mode ->
              val icon =
                when (mode) {
                  AppThemeMode.SYSTEM -> Icons.Filled.BrightnessAuto
                  AppThemeMode.LIGHT -> Icons.Filled.LightMode
                  AppThemeMode.DARK -> Icons.Filled.DarkMode
                }
              FilterChip(
                selected = settings.themeMode == mode,
                onClick = { onSelectThemeMode(mode) },
                label = { Text(localizedThemeLabel(mode)) },
                leadingIcon = {
                  Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                },
                modifier = Modifier.testTag("theme_option_${mode.name.lowercase()}"),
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
        }
      }

      // SD Card Storage Card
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
              imageVector = Icons.Filled.SdStorage,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = stringResource(R.string.sd_location_title),
              style = MaterialTheme.typography.titleMedium,
            )
          }

          Text(
            text = vaultState.folderInfo.displayLabel,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text =
              stringResource(
                R.string.sd_location_meta,
                vaultState.folderInfo.fileSizeBytes,
                vaultState.accounts.size,
              ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedButton(
              onClick = onRelocateSdFolder,
              modifier = Modifier.weight(1f).testTag("relocate_sd_folder_button"),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
              Icon(
                imageVector = Icons.Filled.FolderOpen,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.migrate_folder_action))
            }
            OutlinedButton(
              onClick = onExportEncryptedCopy,
              modifier = Modifier.weight(1f).testTag("export_encrypted_copy_button"),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
            ) {
              Icon(
                imageVector = Icons.Filled.Download,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                stringResource(R.string.export_aes_action),
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }

      // Rotate Keys & Update Security Credentials Card
      Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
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
              imageVector = Icons.Filled.SecurityUpdateGood,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = stringResource(R.string.rekey_card_title),
              style = MaterialTheme.typography.titleMedium,
            )
          }
          Text(
            text =
              stringResource(
                if (targetBindingType == DeviceBindingType.ANDROID_KEYSTORE) {
                  R.string.rekey_card_keystore_desc
                } else {
                  R.string.rekey_card_imei_desc
                }
              ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedButton(
            onClick = { showRotateDialog = true },
            modifier = Modifier.fillMaxWidth().testTag("open_rotate_credentials_button"),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
          ) {
            Icon(
              imageVector = Icons.Filled.Key,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text =
                stringResource(
                  if (targetBindingType == DeviceBindingType.ANDROID_KEYSTORE) {
                    R.string.rekey_button_keystore
                  } else {
                    R.string.rekey_button_imei
                  }
                ),
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }

      // Auto-Lock Timer Card
      Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium,
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = stringResource(R.string.auto_lock_title),
            style = MaterialTheme.typography.titleMedium,
          )

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            AutoLockDuration.entries.forEach { duration ->
              FilterChip(
                selected = settings.autoLockDuration == duration,
                onClick = { onSelectAutoLock(duration) },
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
                style = MaterialTheme.typography.titleMedium,
              )
              Text(
                text = stringResource(R.string.lock_on_background_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = settings.lockOnBackground,
              onCheckedChange = onToggleLockOnBackground,
              modifier = Modifier.testTag("lock_on_background_switch"),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.screen_shield_title),
                style = MaterialTheme.typography.titleMedium,
              )
              Text(
                text = stringResource(R.string.screen_shield_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = settings.screenshotShieldEnabled,
              onCheckedChange = onToggleScreenshotShield,
              modifier = Modifier.testTag("screenshot_shield_switch"),
            )
          }
        }
      }

      // Cryptographic Specification Card
      Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium,
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.VerifiedUser,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = stringResource(R.string.crypto_audit_title),
              style = MaterialTheme.typography.titleMedium,
            )
          }
          val activeBinding = vaultState.folderInfo.existingEnvelope?.deviceBindingType ?: targetBindingType
          AuditRow(
            stringResource(R.string.audit_cipher_label),
            stringResource(R.string.audit_cipher_val),
          )
          AuditRow(
            stringResource(R.string.audit_slots_label),
            stringResource(
              if (activeBinding == DeviceBindingType.ANDROID_KEYSTORE) {
                R.string.audit_slots_keystore
              } else {
                R.string.audit_slots_imei
              }
            ),
          )
          AuditRow(
            stringResource(R.string.audit_kdf_label),
            stringResource(R.string.audit_kdf_val),
          )
          AuditRow(
            stringResource(R.string.audit_bruteforce_label),
            stringResource(R.string.audit_bruteforce_val),
          )
          AuditRow(
            stringResource(R.string.audit_persistence_label),
            stringResource(R.string.audit_persistence_val),
          )
        }
      }

      // About & Privacy Disclosure Card
      Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium,
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Info,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = stringResource(R.string.about_card_title),
              style = MaterialTheme.typography.titleMedium,
            )
          }
          AuditRow(
            stringResource(R.string.about_version_label),
            "${stringResource(R.string.app_name)} v${BuildConfig.VERSION_NAME}",
          )
          AuditRow(
            stringResource(R.string.about_network_label),
            stringResource(R.string.about_network_val),
          )
          AuditRow(
            stringResource(R.string.about_permissions_label),
            stringResource(
              if (targetBindingType == DeviceBindingType.ANDROID_KEYSTORE) {
                R.string.about_permissions_keystore
              } else {
                R.string.about_permissions_imei
              }
            ),
          )
          Text(
            text = stringResource(R.string.about_release_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Button(
        onClick = onLockNow,
        modifier =
          Modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag("security_lock_now_button"),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
          ),
        shape = MaterialTheme.shapes.medium,
      ) {
        Icon(
          imageVector = Icons.Filled.Lock,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(stringResource(R.string.lock_vault_action))
      }

      Spacer(modifier = Modifier.height(24.dp))
    }
  }

  if (showRotateDialog) {
    RotateCredentialsDialog(
      useKeystore = targetBindingType == DeviceBindingType.ANDROID_KEYSTORE,
      onDismiss = { showRotateDialog = false },
      onConfirm = { newImei, newRecoveryPin, newOwnerPin, onError ->
        onRotateCredentials(newImei, newRecoveryPin, newOwnerPin) { ok, msg ->
          if (ok) {
            showRotateDialog = false
          } else {
            onError(msg)
          }
        }
      },
    )
  }
}

@Composable
private fun RotateCredentialsDialog(
  useKeystore: Boolean,
  onDismiss: () -> Unit,
  onConfirm: (
    newImei: String,
    newRecoveryPin: String,
    newOwnerPin: String,
    onError: (String) -> Unit,
  ) -> Unit,
) {
  var imei by remember { mutableStateOf("") }
  var ownerPin by remember { mutableStateOf("") }
  var recoveryPin by remember { mutableStateOf("") }
  var errorMsg by remember { mutableStateOf<String?>(null) }

  val deviceReady = useKeystore || ImeiValidator.isValidImei(imei)
  val canSubmit =
    deviceReady &&
      ownerPin.trim().length >= 4 &&
      recoveryPin.trim().length >= 6

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.rotate_dialog_title)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text =
            stringResource(
              if (useKeystore) R.string.rotate_dialog_keystore_desc else R.string.rotate_dialog_imei_desc
            ),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!useKeystore) {
          OutlinedTextField(
            value = imei,
            onValueChange = { imei = ImeiValidator.normalize(it) },
            label = { Text(stringResource(R.string.rotate_dialog_imei_label)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
          )
        }
        OutlinedTextField(
          value = ownerPin,
          onValueChange = { ownerPin = it },
          label = { Text(stringResource(R.string.rotate_dialog_owner_pin_label)) },
          singleLine = true,
          isError = ownerPin.isNotEmpty() && ownerPin.trim().length < 4,
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        OutlinedTextField(
          value = recoveryPin,
          onValueChange = { recoveryPin = it },
          label = { Text(stringResource(R.string.rotate_dialog_recovery_pin_label)) },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        if (!errorMsg.isNullOrBlank()) {
          Text(
            text = errorMsg!!,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onConfirm(imei, recoveryPin, ownerPin.trim()) { err ->
            errorMsg = err
          }
        },
        enabled = canSubmit,
      ) {
        Text(stringResource(R.string.rotate_dialog_confirm))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel_action)) }
    },
  )
}

@Composable
private fun AuditRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.width(12.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.primary,
    )
  }
}
