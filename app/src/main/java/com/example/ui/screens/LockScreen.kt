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
import androidx.compose.material.icons.filled.HourglassTop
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
import com.example.model.DeviceBindingType
import com.example.model.VaultSessionState
import com.example.ui.components.CipherStatusBadge
import com.example.ui.components.HardwareKeyStatusCard
import com.example.ui.components.ImeiInputCard
import com.example.ui.components.LanguageModeChip
import com.example.ui.components.ObsidianBackdrop
import com.example.ui.components.ThemeModeChip
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.TextPrimaryDark
import com.example.util.AppLanguage

@Composable
fun LockScreen(
  state: VaultSessionState.Locked,
  themeMode: AppThemeMode,
  appLanguage: AppLanguage,
  onCycleThemeMode: () -> Unit,
  onCycleLanguage: () -> Unit,
  onCreateVault: (imei: String, ownerPin: String, recoveryPin: String) -> Unit,
  onUnlockVault: (imei: String, ownerPin: String?) -> Unit,
  onRecoverWithPin: (recoveryPin: String) -> Unit,
  onAutoReadImei: () -> Unit,
  onDialCheckClick: () -> Unit,
  onOpenAboutPhoneClick: () -> Unit,
  onChangeSdFolder: () -> Unit,
) {
  var imeiInput by rememberSaveable { mutableStateOf(state.detectedImei.orEmpty()) }
  val effectiveBindingType =
    if (state.isCreatingNew) {
      state.preferredBindingType
    } else {
      state.folderInfo.existingEnvelope?.deviceBindingType ?: DeviceBindingType.IMEI
    }
  val usesKeystore = effectiveBindingType == DeviceBindingType.ANDROID_KEYSTORE
  val keystoreReadyForUnlock = !usesKeystore || state.isCreatingNew || state.hasLocalKeystoreToken
  val requiresOwnerPin =
    state.isCreatingNew ||
      usesKeystore ||
      state.folderInfo.existingEnvelope?.hasSecondaryPin == true
  val supportsRecoverySlot = state.folderInfo.existingEnvelope?.recoverySlot != null

  val defaultRecoveryMode =
    !state.isCreatingNew && usesKeystore && !state.hasLocalKeystoreToken && supportsRecoverySlot
  var useRecoveryMode by rememberSaveable(state.isCreatingNew, defaultRecoveryMode) {
    mutableStateOf(defaultRecoveryMode)
  }
  var ownerPin by rememberSaveable { mutableStateOf("") }
  var recoveryPin by rememberSaveable { mutableStateOf("") }
  var confirmRecoveryPin by rememberSaveable { mutableStateOf("") }
  var showOwnerPin by remember { mutableStateOf(false) }
  var showRecoveryPin by remember { mutableStateOf(false) }

  LaunchedEffect(state.detectedImei) {
    val auto = state.detectedImei
    if (!auto.isNullOrBlank()) {
      imeiInput = auto
    }
  }

  val isLockedOut = state.lockoutSecondsRemaining > 0
  val deviceFactorReady =
    if (usesKeystore) {
      keystoreReadyForUnlock
    } else {
      ImeiValidator.isValidImei(imeiInput)
    }
  val ownerPinValid =
    when {
      state.isCreatingNew -> ownerPin.trim().length >= 4
      requiresOwnerPin -> ownerPin.trim().isNotEmpty()
      else -> true
    }
  val recoveryPinValid = recoveryPin.trim().length >= 6
  val recoveryConfirmed =
    !state.isCreatingNew || recoveryPin.trim() == confirmRecoveryPin.trim()

  val canSubmit =
    when {
      state.isBusy || isLockedOut -> false
      state.isCreatingNew ->
        deviceFactorReady && ownerPinValid && recoveryPinValid && recoveryConfirmed
      useRecoveryMode -> recoveryPinValid
      else -> deviceFactorReady && ownerPinValid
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
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            LanguageModeChip(language = appLanguage, onClick = onCycleLanguage)
            ThemeModeChip(themeMode = themeMode, onClick = onCycleThemeMode)
          }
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
            contentDescription = stringResource(R.string.lock_banner_cd),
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
                  stringResource(
                    if (usesKeystore) R.string.badge_new_sd_keystore else R.string.badge_new_sd_imei
                  )
                } else {
                  stringResource(
                    R.string.badge_existing_vault_accounts,
                    state.folderInfo.existingEnvelope?.accountCountHint ?: 0,
                  )
                }
            )
            Text(
              text =
                stringResource(
                  when {
                    state.isCreatingNew -> R.string.lock_title_create
                    useRecoveryMode -> R.string.lock_title_recovery
                    else -> R.string.lock_title_unlock
                  }
                ),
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
                      stringResource(
                        R.string.vault_detected_with_size,
                        stringResource(R.string.vault_detected_badge),
                        state.folderInfo.fileSizeBytes,
                      )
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
              Text(stringResource(R.string.change_sd_folder))
            }
          }
        }

        // Persistent Brute-Force Lockout Warning Banner
        if (isLockedOut) {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth().testTag("lockout_warning_banner"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Icon(
                imageVector = Icons.Filled.HourglassTop,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(22.dp),
              )
              Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = stringResource(R.string.lockout_title),
                  style = MaterialTheme.typography.titleSmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                  text =
                    stringResource(
                      R.string.lockout_desc,
                      state.failedAttempts,
                      state.lockoutSecondsRemaining,
                    ),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                )
              }
            }
          }
        }

        // Mode Switcher for Existing Vaults: Hardware/IMEI vs New Device Recovery PIN
        if (!state.isCreatingNew && supportsRecoverySlot) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = !useRecoveryMode,
              onClick = { useRecoveryMode = false },
              modifier = Modifier.weight(1f).testTag("mode_imei_unlock_chip"),
              label = {
                Text(
                  stringResource(
                    if (usesKeystore) R.string.mode_hardware_key else R.string.mode_device_imei
                  )
                )
              },
              leadingIcon = {
                Icon(
                  imageVector = if (usesKeystore) Icons.Filled.Shield else Icons.Filled.SimCard,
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
              label = { Text(stringResource(R.string.mode_new_device_pin)) },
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
                  text = stringResource(R.string.recovery_card_title),
                  style = MaterialTheme.typography.titleMedium,
                )
              }
              Text(
                text =
                  stringResource(
                    if (usesKeystore && !state.hasLocalKeystoreToken) {
                      R.string.recovery_card_desc_keystore_missing
                    } else {
                      R.string.recovery_card_desc_default
                    }
                  ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              OutlinedTextField(
                value = recoveryPin,
                onValueChange = { recoveryPin = it },
                modifier = Modifier.fillMaxWidth().testTag("recovery_pin_unlock_input"),
                label = { Text(stringResource(R.string.recovery_pin_unlock_label)) },
                singleLine = true,
                textStyle =
                  MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                leadingIcon = { Icon(imageVector = Icons.Filled.Key, contentDescription = null) },
                trailingIcon = {
                  IconButton(onClick = { showRecoveryPin = !showRecoveryPin }) {
                    Icon(
                      imageVector =
                        if (showRecoveryPin) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                      contentDescription =
                        stringResource(
                          if (showRecoveryPin) R.string.hide_pin_cd else R.string.show_pin_cd
                        ),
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
          // Device Binding Card: Android Keystore (Android 10+) OR Device IMEI (Android < 10 / legacy)
          if (usesKeystore) {
            HardwareKeyStatusCard(
              isReady = keystoreReadyForUnlock,
              isCreatingNew = state.isCreatingNew,
            )
          } else {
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
                    onCreateVault(imeiInput, ownerPin.trim(), recoveryPin)
                  } else {
                    onUnlockVault(
                      imeiInput,
                      if (requiresOwnerPin) ownerPin.trim() else null,
                    )
                  }
                }
              },
            )
          }

          // Mandatory Owner Master PIN Card
          if (requiresOwnerPin && keystoreReadyForUnlock) {
            Card(
              modifier = Modifier.fillMaxWidth(),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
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
                    imageVector = Icons.Filled.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = stringResource(R.string.owner_pin_title),
                    style = MaterialTheme.typography.titleMedium,
                  )
                }
                Text(
                  text =
                    stringResource(
                      when {
                        state.isCreatingNew && usesKeystore -> R.string.owner_pin_create_keystore_desc
                        state.isCreatingNew -> R.string.owner_pin_create_imei_desc
                        usesKeystore -> R.string.owner_pin_unlock_keystore_desc
                        else -> R.string.owner_pin_unlock_imei_desc
                      }
                    ),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                  value = ownerPin,
                  onValueChange = { ownerPin = it },
                  modifier = Modifier.fillMaxWidth().testTag("secondary_pin_input"),
                  label = {
                    Text(
                      stringResource(
                        if (state.isCreatingNew) {
                          R.string.owner_pin_create_label
                        } else {
                          R.string.owner_pin_unlock_label
                        }
                      )
                    )
                  },
                  placeholder = { Text(stringResource(R.string.owner_pin_placeholder)) },
                  singleLine = true,
                  isError = state.isCreatingNew && ownerPin.isNotEmpty() && ownerPin.trim().length < 4,
                  supportingText =
                    if (state.isCreatingNew && ownerPin.isNotEmpty() && ownerPin.trim().length < 4) {
                      { Text(stringResource(R.string.pin_min_4_error)) }
                    } else {
                      null
                    },
                  textStyle =
                    MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFamily),
                  leadingIcon = { Icon(imageVector = Icons.Filled.Key, contentDescription = null) },
                  trailingIcon = {
                    IconButton(onClick = { showOwnerPin = !showOwnerPin }) {
                      Icon(
                        imageVector =
                          if (showOwnerPin) {
                            Icons.Filled.VisibilityOff
                          } else {
                            Icons.Filled.Visibility
                          },
                        contentDescription =
                          stringResource(
                            if (showOwnerPin) R.string.hide_pin_cd else R.string.show_pin_cd
                          ),
                      )
                    }
                  },
                  visualTransformation =
                    if (showOwnerPin) {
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
                    text = stringResource(R.string.recovery_create_title),
                    style = MaterialTheme.typography.titleMedium,
                  )
                }
                Text(
                  text = stringResource(R.string.recovery_create_desc),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                  value = recoveryPin,
                  onValueChange = { recoveryPin = it },
                  modifier = Modifier.fillMaxWidth().testTag("create_recovery_pin_input"),
                  label = { Text(stringResource(R.string.recovery_create_label)) },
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
                        contentDescription =
                          stringResource(
                            if (showRecoveryPin) R.string.hide_pin_cd else R.string.show_pin_cd
                          ),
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
                  label = { Text(stringResource(R.string.recovery_confirm_label)) },
                  singleLine = true,
                  isError = confirmRecoveryPin.isNotEmpty() && !recoveryConfirmed,
                  supportingText =
                    if (confirmRecoveryPin.isNotEmpty() && !recoveryConfirmed) {
                      { Text(stringResource(R.string.recovery_mismatch_error)) }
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
                onCreateVault(imeiInput, ownerPin.trim(), recoveryPin)
              useRecoveryMode -> onRecoverWithPin(recoveryPin)
              else ->
                onUnlockVault(
                  imeiInput,
                  if (requiresOwnerPin) ownerPin.trim() else null,
                )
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
            Text(
              text = stringResource(R.string.deriving_key_progress),
              style = MaterialTheme.typography.titleMedium,
            )
          } else {
            Icon(
              imageVector =
                when {
                  isLockedOut -> Icons.Filled.HourglassTop
                  useRecoveryMode && !state.isCreatingNew -> Icons.Filled.Restore
                  else -> Icons.Filled.LockOpen
                },
              contentDescription = null,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text =
                when {
                  isLockedOut ->
                    stringResource(R.string.locked_countdown_button, state.lockoutSecondsRemaining)
                  state.isCreatingNew -> stringResource(R.string.create_new_vault)
                  useRecoveryMode -> stringResource(R.string.recover_accounts_action)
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
