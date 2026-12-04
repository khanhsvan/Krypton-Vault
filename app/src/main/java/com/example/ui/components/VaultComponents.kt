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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.crypto.ImeiValidator
import com.example.model.AccountCategory
import com.example.model.AppThemeMode
import com.example.model.ImeiAcquisitionMode
import com.example.ui.theme.JetBrainsMonoFamily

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
  AssistChip(
    onClick = onClick,
    modifier = modifier.testTag("theme_mode_chip"),
    label = { Text(themeMode.label) },
    leadingIcon = {
      Icon(
        imageVector = icon,
        contentDescription = "Theme mode: ${themeMode.label}",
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
            text = "Device IMEI Authentication",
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
              "Hardware IMEI auto-read succeeded on this device.",
            )
          ImeiAcquisitionMode.AUTO_READ_NEEDS_PERMISSION ->
            Triple(
              MaterialTheme.colorScheme.surfaceContainer,
              MaterialTheme.colorScheme.primary,
              "Grant phone state permission to auto-read IMEI, or enter from *#06#.",
            )
          ImeiAcquisitionMode.MANUAL_VERIFICATION_ANDROID_10_PLUS ->
            Triple(
              MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
              MaterialTheme.colorScheme.onTertiaryContainer,
              "Android 10+ restricts automatic IMEI reads. Dial *#06# to verify your hardware IMEI.",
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
        label = { Text("15-Digit Device IMEI") },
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
          Icon(imageVector = Icons.Filled.Badge, contentDescription = "IMEI digits")
        },
        trailingIcon = {
          if (isComplete) {
            Icon(
              imageVector = if (isLuhnValid) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
              contentDescription = if (isLuhnValid) "Valid IMEI" else "Invalid IMEI checksum",
              tint =
                if (isLuhnValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
          }
        },
        isError = isComplete && !isLuhnValid,
        supportingText = {
          val msg =
            when {
              isLuhnValid -> "Luhn checksum verified • Ready for AES-256 key derivation"
              isComplete -> "Invalid IMEI check digit — double check *#06#"
              else -> "Never stored on disk or SD card"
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
        if (imeiMode != ImeiAcquisitionMode.MANUAL_VERIFICATION_ANDROID_10_PLUS) {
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
            Text("Auto-Read IMEI")
          }
        }
        AssistChip(
          onClick = onDialCheckClick,
          modifier = Modifier.testTag("dial_imei_chip"),
          label = { Text("Open Dialer (*#06#)") },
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
          label = { Text("About Phone IMEI") },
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
