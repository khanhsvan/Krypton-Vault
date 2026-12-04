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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.crypto.PasswordOptions
import com.example.crypto.PasswordStrength
import com.example.ui.components.localizedStrengthLabel
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.viewmodel.GeneratorUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PasswordGeneratorScreen(
  state: GeneratorUiState,
  onUpdateOptions: (PasswordOptions) -> Unit,
  onRegenerate: () -> Unit,
  onCopyPassword: (String) -> Unit,
  onUseInNewAccount: (String) -> Unit,
) {
  val strengthColor =
    when (state.strength) {
      PasswordStrength.WEAK -> MaterialTheme.colorScheme.error
      PasswordStrength.FAIR -> MaterialTheme.colorScheme.tertiary
      PasswordStrength.STRONG -> MaterialTheme.colorScheme.primary
      PasswordStrength.FORTRESS -> MaterialTheme.colorScheme.primary
    }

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
        text = stringResource(R.string.generator_title),
        style = MaterialTheme.typography.headlineMedium,
      )
      Text(
        text = stringResource(R.string.generator_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        shape = MaterialTheme.shapes.medium,
      ) {
        Column(
          modifier = Modifier.padding(18.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = state.generatedPassword,
              style =
                MaterialTheme.typography.titleLarge.copy(
                  fontFamily = JetBrainsMonoFamily,
                  color = MaterialTheme.colorScheme.primary,
                ),
              modifier = Modifier.padding(14.dp).testTag("generated_password_text"),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = stringResource(R.string.strength_label, localizedStrengthLabel(state.strength)),
              style = MaterialTheme.typography.labelLarge,
              color = strengthColor,
            )
            Text(
              text = stringResource(R.string.entropy_bits, state.entropyBits.roundToInt()),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          LinearProgressIndicator(
            progress = { state.strength.fraction },
            modifier =
              Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(MaterialTheme.shapes.small),
            color = strengthColor,
            trackColor = MaterialTheme.colorScheme.surfaceContainer,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            OutlinedButton(
              onClick = onRegenerate,
              modifier = Modifier.weight(1f).testTag("regenerate_password_button"),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
              Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.regenerate_password))
            }
            Button(
              onClick = { onCopyPassword(state.generatedPassword) },
              modifier = Modifier.weight(1f).testTag("copy_generated_password_button"),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = MaterialTheme.colorScheme.primary,
                  contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
              Icon(
                imageVector = Icons.Filled.ContentCopy,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(stringResource(R.string.copy_password))
            }
          }
        }
      }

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
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = stringResource(R.string.password_length_title),
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              text = stringResource(R.string.password_length_chars, state.options.length),
              style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFamily),
              color = MaterialTheme.colorScheme.primary,
            )
          }

          Slider(
            value = state.options.length.toFloat(),
            onValueChange = { newVal ->
              onUpdateOptions(state.options.copy(length = newVal.roundToInt()))
            },
            valueRange = 8f..64f,
            steps = 55,
            modifier = Modifier.testTag("password_length_slider"),
            colors =
              SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainer,
              ),
          )

          Text(
            text = stringResource(R.string.character_sets_title),
            style = MaterialTheme.typography.titleMedium,
          )

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            CharsetChip(
              label = stringResource(R.string.charset_upper),
              selected = state.options.includeUppercase,
              onClick = {
                onUpdateOptions(
                  state.options.copy(includeUppercase = !state.options.includeUppercase)
                )
              },
            )
            CharsetChip(
              label = stringResource(R.string.charset_lower),
              selected = state.options.includeLowercase,
              onClick = {
                onUpdateOptions(
                  state.options.copy(includeLowercase = !state.options.includeLowercase)
                )
              },
            )
            CharsetChip(
              label = stringResource(R.string.charset_digits),
              selected = state.options.includeDigits,
              onClick = {
                onUpdateOptions(state.options.copy(includeDigits = !state.options.includeDigits))
              },
            )
            CharsetChip(
              label = stringResource(R.string.charset_symbols),
              selected = state.options.includeSymbols,
              onClick = {
                onUpdateOptions(state.options.copy(includeSymbols = !state.options.includeSymbols))
              },
            )
            CharsetChip(
              label = stringResource(R.string.charset_no_ambiguous),
              selected = state.options.excludeAmbiguous,
              onClick = {
                onUpdateOptions(
                  state.options.copy(excludeAmbiguous = !state.options.excludeAmbiguous)
                )
              },
            )
          }
        }
      }

      OutlinedButton(
        onClick = { onUseInNewAccount(state.generatedPassword) },
        modifier =
          Modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag("save_generated_to_account_button"),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
        shape = MaterialTheme.shapes.medium,
      ) {
        Icon(
          imageVector = Icons.Filled.Add,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(stringResource(R.string.use_in_account), color = MaterialTheme.colorScheme.primary)
      }

      Spacer(modifier = Modifier.height(24.dp))
    }
  }
}

@Composable
private fun CharsetChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
) {
  FilterChip(
    selected = selected,
    onClick = onClick,
    label = { Text(label) },
    colors =
      FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
      ),
  )
}
