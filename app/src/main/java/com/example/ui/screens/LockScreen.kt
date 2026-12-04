package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PhonelinkSetup
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SimCard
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.crypto.ImeiValidator
import com.example.model.AppThemeMode
import com.example.model.VaultSessionState
import com.example.ui.components.CipherStatusBadge
import com.example.ui.components.ImeiInputCard
import com.example.ui.components.ObsidianBackdrop
import com.example.ui.components.ThemeModeChip
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.TextPrimaryDark

@Composable
fun LockScreen(
  state: VaultSessionState.Locked,
  themeMode: AppThemeMode,
  onCycleThemeMode: () -> Unit,
  onCreateVault: (imei: String, secondaryPin: String?, recoveryPin: String) -> Unit,
  onUnlockWithImei: (imei: String, secondaryPin: String?) -> Unit,
  onRecoverWithPin: (recoveryPin: String) -> Unit,
  onAutoReadImei: () -> Unit,
  onDialCheckClick: () -> Unit,
  onOpenAboutPhoneClick: () -> Unit,
  onChangeSdFolder: () -> Unit,
) {
  var imeiInput by rememberSaveable { mutableStateOf(state.detectedImei.orEmpty()) }
  val requiresSecondaryPin = state.folderInfo.existingEnvelope?.hasSecondaryPin == true
  val supportsRecoverySlot = state.folderInfo.existingEnvelope?.recoverySlot != null

  var useRecoveryMode by rememberSaveable(state.isCreatingNew) { mutableStateOf(false) }
  var enableSecondaryPin by rememberSaveable(state.isCreatingNew) {
    mutableStateOf(requiresSecondaryPin)
  }
  var secondaryPin by rememberSaveable { mutableStateOf("") }
  var recoveryPin by rememberSaveable { mutableStateOf("") }
  var confirmRecoveryPin by rememberSaveable { mutableStateOf("") }
  var showSecondaryPin by remember { mutableStateOf(false) }
  var showRecoveryPin by remember { mutableStateOf(false) }

  LaunchedEffect(state.detectedImei) {
    val auto = state.detectedImei
    if (!auto.isNullOrBlank()) {
      imeiInput = auto
    }
  }

  val imeiReady = ImeiValidator.isValidImei(imeiInput)
  val secondaryPinReady = !enableSecondaryPin || secondaryPin.trim().isNotEmpty()
  val recoveryPinValid = recoveryPin.trim().length >= 6
  val recoveryConfirmed = !state.isCreatingNew || recoveryPin.trim() == confirmRecoveryPin.trim()

  val canSubmit =
    when {
      state.isBusy -> false
      state.isCreatingNew -> imeiReady && secondaryPinReady && recoveryPinValid && recoveryConfirmed
      useRecoveryMode -> recoveryPinValid
      else -> imeiReady && secondaryPinReady
    }

  ObsidianBackdrop {
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .statusBarsPadding()
          .navigationBarsPadding()
          .imePadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Column(
        modifier = Modifier.widthIn(max = 580.dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleLarge,
          )
          ThemeModeChip(themeMode = themeMode, onClick = onCycleThemeMode)
        }

        // Compact Vault Header
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .height(140.dp)
              .clip(MaterialTheme.shapes.large),
        ) {
          Image(
            painter = painterResource(id = R.drawable.krypton_vault_hero_1796351475883),
            contentDescription = "Krypton Vault lock status banner",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
          Box(
            modifier =
              Modifier
                .fillMaxSize()
                .background(
                  Brush.verticalGradient(
                    colors =
                      listOf(
                        ObsidianCanvas.copy(alpha = 0.25f),
                        ObsidianCanvas.copy(alpha = 0.94f),
                      )
                  )
                )
          )
          Column(
            modifier = Modifier.align(Alignment.BottomStart).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            CipherStatusBadge(
              text =
                if (state.isCreatingNew) {
                  "NEW SD VAULT • AES-256-GCM"
                } else {
                  "ENCRYPTED VAULT • ${state.folderInfo.existingEnvelope?.accountCountHint ?: 0} ACCOUNTS"
                }
            )
            Text(
              text =
                when {
                  state.isCreatingNew -> "Initialize Encrypted Vault"
                  useRecoveryMode -> "New Device PIN Recovery"
                  else -> "Unlock SD Card Vault"
                },
              style = MaterialTheme.typography.headlineMedium,
              color = TextPrimaryDark,
            )
          }
        }

        // Bound SD Card Folder Card
        Card(
          modifier = Modifier.fillMaxWidth(),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          shape = MaterialTheme.shapes.medium,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              modifier = Modifier.weight(1f),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f),
              ) {
                Icon(
                  imageVector = Icons.Filled.SdStorage,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.padding(8.dp).size(20.dp),
                )
              }
              Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = state.folderInfo.displayLabel,
                  style = MaterialTheme.typography.titleMedium,
                )
                Text(
                  text =
                    if (state.isCreatingNew) {
                      stringResource(R.string.new_vault_badge)
                    } else {
                      "${stringResource(R.string.vault_detected_badge)} (${state.folderInfo.fileSizeBytes} B)"
                    },
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
            TextButton(
              onClick = onChangeSdFolder,
              modifier = Modifier.testTag("change_folder_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.FolderOpen,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text("Change")
            }
          }
        }

        // Mode Switcher for Existing Vaults: Bound Device IMEI vs New Device Recovery PIN
        if (!state.isCreatingNew && supportsRecoverySlot) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = !useRecoveryMode,
              onClick = { useRecoveryMode = false },
              modifier = Modifier.weight(1f).testTag("mode_imei_unlock_chip"),
              label = { Text("Device IMEI") },
              leadingIcon = {
                Icon(
                  imageVector = Icons.Filled.SimCard,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
              },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                  selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
            FilterChip(
              selected = useRecoveryMode,
              onClick = { useRecoveryMode = true },
              modifier = Modifier.weight(1f).testTag("mode_pin_recovery_chip"),
              label = { Text("New Device PIN") },
              leadingIcon = {
                Icon(
                  imageVector = Icons.Filled.PhonelinkSetup,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
              },
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                  selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
          }
        }

        if (!state.isCreatingNew && useRecoveryMode) {
          // Cross-Device Recovery PIN Card
          Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            shape = MaterialTheme.shapes.medium,
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Restore,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(20.dp),
                )
                Text(
                  text = "Recover SD Vault on New Device",
                  style = MaterialTheme.typography.titleMedium,
                )
              }
              Text(
                text =
                  "Moved your SD card to a new device or reinstalled the app? Enter your Recovery PIN to decrypt all accounts and bind this device's new IMEI and security settings.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              OutlinedTextField(
                value = recoveryPin,
                onValueChange = { recoveryPin = it },
                modifier = Modifier.fillMaxWidth().testTag("recovery_pin_unlock_input"),
                label = { Text("Recovery PIN (6+ characters)") },
                singleLine = true,
                textStyle =
                  MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                leadingIcon = { Icon(imageVector = Icons.Filled.Key, contentDescription = null) },
                trailingIcon = {
                  IconButton(onClick = { showRecoveryPin = !showRecoveryPin }) {
                    Icon(
                      imageVector =
                        if (showRecoveryPin) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                      contentDescription = if (showRecoveryPin) "Hide PIN" else "Show PIN",
                    )
                  }
                },
                visualTransformation =
                  if (showRecoveryPin) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                colors =
                  OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                  ),
              )
            }
          }
        } else {
          // Device IMEI Authentication Card
          ImeiInputCard(
            imeiValue = imeiInput,
            onImeiChange = { imeiInput = it },
            imeiMode = state.imeiMode,
            onAutoReadClick = onAutoReadImei,
            onDialCheckClick = onDialCheckClick,
            onOpenAboutPhoneClick = onOpenAboutPhoneClick,
            onSubmitIme = {
              if (canSubmit) {
                if (state.isCreatingNew) {
                  onCreateVault(
                    imeiInput,
                    if (enableSecondaryPin) secondaryPin else null,
                    recoveryPin,
                  )
                } else {
                  onUnlockWithImei(imeiInput, if (enableSecondaryPin) secondaryPin else null)
                }
              }
            },
          )

          // Required Recovery PIN when creating a new vault
          if (state.isCreatingNew) {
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
                    imageVector = Icons.Filled.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = "New-Device Recovery PIN (Required)",
                    style = MaterialTheme.typography.titleMedium,
                  )
                }
                Text(
                  text =
                    "Used to recover all accounts and re-bind security if you move this SD card to a new phone and reinstall the app.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                  value = recoveryPin,
                  onValueChange = { recoveryPin = it },
                  modifier = Modifier.fillMaxWidth().testTag("create_recovery_pin_input"),
                  label = { Text("Recovery PIN (min 6 characters)") },
                  singleLine = true,
                  textStyle =
                    MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFamily),
                  visualTransformation =
                    if (showRecoveryPin) VisualTransformation.None else PasswordVisualTransformation(),
                  trailingIcon = {
                    IconButton(onClick = { showRecoveryPin = !showRecoveryPin }) {
                      Icon(
                        imageVector =
                          if (showRecoveryPin) {
                            Icons.Filled.VisibilityOff
                          } else {
                            Icons.Filled.Visibility
                          },
                        contentDescription = if (showRecoveryPin) "Hide PIN" else "Show PIN",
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
                  modifier = Modifier.fillMaxWidth().testTag("confirm_recovery_pin_input"),
                  label = { Text("Confirm Recovery PIN") },
                  singleLine = true,
                  isError = confirmRecoveryPin.isNotEmpty() && !recoveryConfirmed,
                  supportingText =
                    if (confirmRecoveryPin.isNotEmpty() && !recoveryConfirmed) {
                      { Text("Recovery PINs do not match") }
                    } else {
                      null
                    },
                  textStyle =
                    MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFamily),
                  visualTransformation =
                    if (showRecoveryPin) VisualTransformation.None else PasswordVisualTransformation(),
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

          // Optional / Required Local Dual-Factor PIN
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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text =
                      if (requiresSecondaryPin) {
                        "Master PIN Required"
                      } else {
                        stringResource(R.string.secondary_pin_toggle)
                      },
                    style = MaterialTheme.typography.titleMedium,
                  )
                  Text(
                    text =
                      if (requiresSecondaryPin) {
                        "This SD vault is protected by both IMEI and Master PIN."
                      } else {
                        "Optional defense-in-depth alongside IMEI on this device."
                      },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                if (!requiresSecondaryPin) {
                  Switch(
                    checked = enableSecondaryPin,
                    onCheckedChange = { enableSecondaryPin = it },
                    modifier = Modifier.testTag("secondary_pin_switch"),
                  )
                }
              }

              if (enableSecondaryPin) {
                OutlinedTextField(
                  value = secondaryPin,
                  onValueChange = { secondaryPin = it },
                  modifier = Modifier.fillMaxWidth().testTag("secondary_pin_input"),
                  label = { Text("Master PIN / Passphrase") },
                  placeholder = { Text("Enter secret PIN") },
                  singleLine = true,
                  textStyle =
                    MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFamily),
                  leadingIcon = { Icon(imageVector = Icons.Filled.Key, contentDescription = null) },
                  trailingIcon = {
                    IconButton(onClick = { showSecondaryPin = !showSecondaryPin }) {
                      Icon(
                        imageVector =
                          if (showSecondaryPin) {
                            Icons.Filled.VisibilityOff
                          } else {
                            Icons.Filled.Visibility
                          },
                        contentDescription = if (showSecondaryPin) "Hide PIN" else "Show PIN",
                      )
                    }
                  },
                  visualTransformation =
                    if (showSecondaryPin) {
                      VisualTransformation.None
                    } else {
                      PasswordVisualTransformation()
                    },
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
            when {
              state.isCreatingNew ->
                onCreateVault(
                  imeiInput,
                  if (enableSecondaryPin) secondaryPin else null,
                  recoveryPin,
                )
              useRecoveryMode -> onRecoverWithPin(recoveryPin)
              else -> onUnlockWithImei(imeiInput, if (enableSecondaryPin) secondaryPin else null)
            }
          },
          enabled = canSubmit,
          modifier =
            Modifier
              .fillMaxWidth()
              .height(56.dp)
              .testTag("authenticate_vault_button"),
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
            Text("Deriving AES-256 Key…", style = MaterialTheme.typography.titleMedium)
          } else {
            Icon(
              imageVector =
                if (useRecoveryMode && !state.isCreatingNew) {
                  Icons.Filled.Restore
                } else {
                  Icons.Filled.LockOpen
                },
              contentDescription = null,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text =
                when {
                  state.isCreatingNew -> stringResource(R.string.create_new_vault)
                  useRecoveryMode -> "Recover Accounts & Update Security"
                  else -> stringResource(R.string.unlock_vault_action)
                },
              style = MaterialTheme.typography.titleMedium,
            )
          }
        }
      }
    }
  }
}
