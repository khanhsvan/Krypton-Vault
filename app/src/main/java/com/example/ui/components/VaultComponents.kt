package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PermDeviceInformation
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.crypto.ImeiValidator
import com.example.crypto.PasswordStrength
import com.example.model.AccountCategory
import com.example.model.AppThemeMode
import com.example.model.AutoLockDuration
import com.example.model.ImeiAcquisitionMode
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.AppLanguage

@Composable
fun ObsidianBackdrop(
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit,
) {
  val bg = MaterialTheme.colorScheme.background
  val glow = MaterialTheme.colorScheme.primary
  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(bg)
        .drawBehind {
          drawCircle(
            brush =
              Brush.radialGradient(
                colors = listOf(glow.copy(alpha = 0.14f), Color.Transparent),
                center = Offset(size.width * 0.5f, size.height * 0.08f),
                radius = size.maxDimension * 0.55f,
              ),
            center = Offset(size.width * 0.5f, size.height * 0.08f),
            radius = size.maxDimension * 0.55f,
          )
        },
    content = content,
  )
}

@Composable
fun ThemeModeChip(
  themeMode: AppThemeMode,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val icon =
    when (themeMode) {
      AppThemeMode.SYSTEM -> Icons.Filled.BrightnessAuto
      AppThemeMode.LIGHT -> Icons.Filled.LightMode
      AppThemeMode.DARK -> Icons.Filled.DarkMode
    }
  val label = localizedThemeLabel(themeMode)
  AssistChip(
    onClick = onClick,
    modifier = modifier.testTag("theme_mode_chip"),
    label = { Text(label) },
    leadingIcon = {
      Icon(
        imageVector = icon,
        contentDescription = stringResource(R.string.theme_mode_cd, label),
        modifier = Modifier.size(16.dp),
      )
    },
    colors =
      AssistChipDefaults.assistChipColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        labelColor = MaterialTheme.colorScheme.onSurface,
        leadingIconContentColor = MaterialTheme.colorScheme.primary,
      ),
  )
}

@Composable
fun LanguageModeChip(
  language: AppLanguage,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val shortLabel =
    when (language) {
      AppLanguage.SYSTEM -> stringResource(R.string.language_chip_auto)
      AppLanguage.ENGLISH -> stringResource(R.string.language_chip_en)
      AppLanguage.VIETNAMESE -> stringResource(R.string.language_chip_vi)
    }
  val fullLabel = localizedLanguageLabel(language)
  AssistChip(
    onClick = onClick,
    modifier = modifier.testTag("language_mode_chip"),
    label = { Text(shortLabel) },
    leadingIcon = {
      Icon(
        imageVector = Icons.Filled.Language,
        contentDescription = stringResource(R.string.language_cd, fullLabel),
        modifier = Modifier.size(16.dp),
      )
    },
    colors =
      AssistChipDefaults.assistChipColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        labelColor = MaterialTheme.colorScheme.onSurface,
        leadingIconContentColor = MaterialTheme.colorScheme.primary,
      ),
  )
}

@Composable
fun CipherStatusBadge(
  text: String = "AES-256-GCM • PBKDF2-SHA256",
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(999.dp),
    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.Lock,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.size(14.dp),
      )
      Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
      )
    }
  }
}

@Composable
fun HardwareKeyStatusCard(
  isReady: Boolean,
  isCreatingNew: Boolean,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier.fillMaxWidth().testTag("hardware_keystore_card"),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border =
      BorderStroke(
        1.dp,
        if (isReady) {
          MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
        } else {
          MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
        },
      ),
    shape = MaterialTheme.shapes.medium,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Surface(
        shape = MaterialTheme.shapes.small,
        color =
          if (isReady) {
            MaterialTheme.colorScheme.primaryContainer
          } else {
            MaterialTheme.colorScheme.errorContainer
          },
      ) {
        Icon(
          imageVector = if (isReady) Icons.Filled.Lock else Icons.Filled.ErrorOutline,
          contentDescription = null,
          tint =
            if (isReady) {
              MaterialTheme.colorScheme.onPrimaryContainer
            } else {
              MaterialTheme.colorScheme.onErrorContainer
            },
          modifier = Modifier.padding(10.dp).size(20.dp),
        )
      }
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text =
            stringResource(
              if (isReady) R.string.hw_key_ready_title else R.string.hw_key_missing_title
            ),
          style = MaterialTheme.typography.titleMedium,
        )
        Text(
          text =
            stringResource(
              when {
                !isReady -> R.string.hw_key_missing_desc
                isCreatingNew -> R.string.hw_key_create_desc
                else -> R.string.hw_key_unlock_desc
              }
            ),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImeiInputCard(
  imeiValue: String,
  onImeiChange: (String) -> Unit,
  imeiMode: ImeiAcquisitionMode,
  onAutoReadClick: () -> Unit,
  onDialCheckClick: () -> Unit,
  onOpenAboutPhoneClick: () -> Unit,
  onSubmitIme: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val digits = ImeiValidator.normalize(imeiValue)
  val isComplete = digits.length == ImeiValidator.IMEI_LENGTH
  val isLuhnValid = isComplete && ImeiValidator.isValidImei(digits)

  Card(
    modifier = modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shape = MaterialTheme.shapes.medium,
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Filled.SimCard,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = stringResource(R.string.imei_auth_title),
            style = MaterialTheme.typography.titleMedium,
          )
        }
        Text(
          text = "${digits.length}/15",
          style = MaterialTheme.typography.labelMedium,
          color =
            if (isLuhnValid) {
              MaterialTheme.colorScheme.primary
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
      }

      val (bannerColor, bannerTint, bannerText) =
        when (imeiMode) {
          ImeiAcquisitionMode.AUTO_READ_AVAILABLE ->
            Triple(
              MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
              MaterialTheme.colorScheme.onPrimaryContainer,
              stringResource(R.string.imei_banner_auto_ok),
            )
          ImeiAcquisitionMode.AUTO_READ_NEEDS_PERMISSION ->
            Triple(
              MaterialTheme.colorScheme.surfaceContainer,
              MaterialTheme.colorScheme.primary,
              stringResource(R.string.imei_banner_needs_perm),
            )
          ImeiAcquisitionMode.ANDROID_KEYSTORE_HARDWARE,
          ImeiAcquisitionMode.MANUAL_VERIFICATION_FALLBACK ->
            Triple(
              MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
              MaterialTheme.colorScheme.onTertiaryContainer,
              stringResource(R.string.imei_banner_fallback),
            )
        }

      Surface(
        shape = MaterialTheme.shapes.small,
        color = bannerColor,
        border = BorderStroke(1.dp, bannerTint.copy(alpha = 0.35f)),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(10.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.Filled.Info,
            contentDescription = null,
            tint = bannerTint,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = bannerText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }

      OutlinedTextField(
        value = digits,
        onValueChange = { onImeiChange(ImeiValidator.normalize(it)) },
        modifier = Modifier.fillMaxWidth().testTag("imei_input"),
        label = { Text(stringResource(R.string.imei_label)) },
        placeholder = {
          Text(
            text = "356938035643809",
            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFamily),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
          )
        },
        textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
        singleLine = true,
        leadingIcon = {
          Icon(
            imageVector = Icons.Filled.Badge,
            contentDescription = stringResource(R.string.imei_digits_cd),
          )
        },
        trailingIcon = {
          if (isComplete) {
            Icon(
              imageVector = if (isLuhnValid) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
              contentDescription =
                stringResource(
                  if (isLuhnValid) R.string.imei_valid_cd else R.string.imei_invalid_cd
                ),
              tint =
                if (isLuhnValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
          }
        },
        isError = isComplete && !isLuhnValid,
        supportingText = {
          val msg =
            when {
              isLuhnValid -> stringResource(R.string.imei_luhn_valid)
              isComplete -> stringResource(R.string.imei_luhn_invalid)
              else -> stringResource(R.string.imei_never_stored)
            }
          Text(
            text = msg,
            color =
              when {
                isLuhnValid -> MaterialTheme.colorScheme.primary
                isComplete -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.onSurfaceVariant
              },
          )
        },
        keyboardOptions =
          KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onSubmitIme() }),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
          ),
      )

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (
          imeiMode == ImeiAcquisitionMode.AUTO_READ_AVAILABLE ||
            imeiMode == ImeiAcquisitionMode.AUTO_READ_NEEDS_PERMISSION
        ) {
          OutlinedButton(
            onClick = onAutoReadClick,
            modifier = Modifier.testTag("auto_read_imei_button"),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
          ) {
            Icon(
              imageVector = Icons.Filled.SimCard,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.auto_read_imei))
          }
        }
        AssistChip(
          onClick = onDialCheckClick,
          modifier = Modifier.testTag("dial_imei_chip"),
          label = { Text(stringResource(R.string.open_dialer_imei)) },
          leadingIcon = {
            Icon(
              imageVector = Icons.Filled.Dialpad,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
          },
          colors =
            AssistChipDefaults.assistChipColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainer,
              labelColor = MaterialTheme.colorScheme.onSurface,
              leadingIconContentColor = MaterialTheme.colorScheme.primary,
            ),
        )
        AssistChip(
          onClick = onOpenAboutPhoneClick,
          modifier = Modifier.testTag("about_phone_imei_chip"),
          label = { Text(stringResource(R.string.about_phone_imei)) },
          leadingIcon = {
            Icon(
              imageVector = Icons.Filled.PermDeviceInformation,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
          },
          colors =
            AssistChipDefaults.assistChipColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainer,
              labelColor = MaterialTheme.colorScheme.onSurface,
              leadingIconContentColor = MaterialTheme.colorScheme.primary,
            ),
        )
      }
    }
  }
}

fun categoryIcon(category: AccountCategory): ImageVector =
  when (category) {
    AccountCategory.BANKING -> Icons.Filled.AccountBalance
    AccountCategory.SOCIAL -> Icons.Filled.Group
    AccountCategory.WORK -> Icons.Filled.Work
    AccountCategory.CLOUD -> Icons.Filled.Cloud
    AccountCategory.SHOPPING -> Icons.Filled.ShoppingBag
    AccountCategory.PERSONAL -> Icons.Filled.Person
  }

@Composable
fun localizedCategoryLabel(category: AccountCategory): String =
  stringResource(
    when (category) {
      AccountCategory.BANKING -> R.string.cat_banking
      AccountCategory.SOCIAL -> R.string.cat_social
      AccountCategory.WORK -> R.string.cat_work
      AccountCategory.CLOUD -> R.string.cat_cloud
      AccountCategory.SHOPPING -> R.string.cat_shopping
      AccountCategory.PERSONAL -> R.string.cat_personal
    }
  )

@Composable
fun localizedThemeLabel(mode: AppThemeMode): String =
  stringResource(
    when (mode) {
      AppThemeMode.SYSTEM -> R.string.theme_mode_system
      AppThemeMode.LIGHT -> R.string.theme_mode_light
      AppThemeMode.DARK -> R.string.theme_mode_dark
    }
  )

@Composable
fun localizedAutoLockLabel(duration: AutoLockDuration): String =
  stringResource(
    when (duration) {
      AutoLockDuration.ONE_MINUTE -> R.string.lock_1_min
      AutoLockDuration.THREE_MINUTES -> R.string.lock_3_min
      AutoLockDuration.FIVE_MINUTES -> R.string.lock_5_min
      AutoLockDuration.TEN_MINUTES -> R.string.lock_10_min
      AutoLockDuration.FIFTEEN_MINUTES -> R.string.lock_15_min
    }
  )

@Composable
fun localizedStrengthLabel(strength: PasswordStrength): String =
  stringResource(
    when (strength) {
      PasswordStrength.WEAK -> R.string.strength_weak
      PasswordStrength.FAIR -> R.string.strength_fair
      PasswordStrength.STRONG -> R.string.strength_strong
      PasswordStrength.FORTRESS -> R.string.strength_fortress
    }
  )

@Composable
fun localizedLanguageLabel(language: AppLanguage): String =
  stringResource(
    when (language) {
      AppLanguage.SYSTEM -> R.string.language_system
      AppLanguage.ENGLISH -> R.string.language_english
      AppLanguage.VIETNAMESE -> R.string.language_vietnamese
    }
  )
