package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AccountCategory
import com.example.model.AccountEntry
import com.example.model.VaultSessionState
import com.example.ui.components.categoryIcon
import com.example.ui.components.localizedCategoryLabel
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun VaultDashboardScreen(
  state: VaultSessionState.Unlocked,
  onSearchQueryChange: (String) -> Unit,
  onSelectCategory: (AccountCategory?) -> Unit,
  onEditAccount: (AccountEntry) -> Unit,
  onAddAccount: () -> Unit,
  onCopyText: (label: String, value: String) -> Unit,
) {
  val copyUsernameLabel = stringResource(R.string.copy_label_username)
  val copyPasswordLabel = stringResource(R.string.copy_label_password)

  val filteredAccounts =
    remember(state.accounts, state.selectedCategory, state.searchQuery) {
      val query = state.searchQuery.trim().lowercase()
      state.accounts.filter { account ->
        val matchesCategory =
          state.selectedCategory == null || account.category == state.selectedCategory
        val matchesQuery =
          query.isEmpty() ||
            account.title.lowercase().contains(query) ||
            account.username.lowercase().contains(query) ||
            account.website.lowercase().contains(query) ||
            account.notes.lowercase().contains(query)
        matchesCategory && matchesQuery
      }
    }

  Column(
    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(
      modifier = Modifier.widthIn(max = 680.dp).fillMaxSize(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      OutlinedTextField(
        value = state.searchQuery,
        onValueChange = onSearchQueryChange,
        modifier = Modifier.fillMaxWidth().testTag("search_accounts_input"),
        placeholder = { Text(stringResource(R.string.search_accounts_hint)) },
        singleLine = true,
        leadingIcon = { Icon(imageVector = Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
          if (state.searchQuery.isNotEmpty()) {
            IconButton(onClick = { onSearchQueryChange("") }) {
              Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(R.string.clear_search_cd),
              )
            }
          }
        },
        shape = MaterialTheme.shapes.medium,
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
          ),
      )

      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = state.selectedCategory == null,
          onClick = { onSelectCategory(null) },
          label = { Text(stringResource(R.string.category_all_count, state.accounts.size)) },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
              selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
              containerColor = MaterialTheme.colorScheme.surface,
            ),
        )
        AccountCategory.entries.forEach { category ->
          val count = state.accounts.count { it.category == category }
          val catLabel = localizedCategoryLabel(category)
          FilterChip(
            selected = state.selectedCategory == category,
            onClick = {
              onSelectCategory(if (state.selectedCategory == category) null else category)
            },
            label = { Text(if (count > 0) "$catLabel ($count)" else catLabel) },
            leadingIcon = {
              Icon(
                imageVector = categoryIcon(category),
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

      if (filteredAccounts.isEmpty()) {
        VaultEmptyState(
          hasAnyAccounts = state.accounts.isNotEmpty(),
          onAddAccount = onAddAccount,
          modifier = Modifier.weight(1f).fillMaxWidth(),
        )
      } else {
        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          contentPadding = PaddingValues(bottom = 96.dp),
        ) {
          items(filteredAccounts, key = { it.id }) { account ->
            AccountVaultCard(
              account = account,
              onEdit = { onEditAccount(account) },
              onCopyUsername = { onCopyText(copyUsernameLabel, account.username) },
              onCopyPassword = { onCopyText(copyPasswordLabel, account.password) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun AccountVaultCard(
  account: AccountEntry,
  onEdit: () -> Unit,
  onCopyUsername: () -> Unit,
  onCopyPassword: () -> Unit,
) {
  var revealed by remember(account.id) { mutableStateOf(false) }
  LaunchedEffect(revealed) {
    if (revealed) {
      delay(30_000L)
      revealed = false
    }
  }
  val catLabel = localizedCategoryLabel(account.category)

  Card(
    modifier =
      Modifier
        .fillMaxWidth()
        .testTag("account_card_${account.id}")
        .clickable(onClick = onEdit),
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
              imageVector = categoryIcon(account.category),
              contentDescription = catLabel,
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(10.dp).size(20.dp),
            )
          }
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = account.title,
              style = MaterialTheme.typography.titleMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text =
                if (account.website.isNotBlank()) {
                  "$catLabel • ${account.website}"
                } else {
                  catLabel
                },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        IconButton(onClick = onEdit) {
          Icon(
            imageVector = Icons.Filled.Edit,
            contentDescription = stringResource(R.string.edit_item_cd, account.title),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainer,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.label_username),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = account.username,
              style = MaterialTheme.typography.bodyMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          IconButton(onClick = onCopyUsername) {
            Icon(
              imageVector = Icons.Filled.ContentCopy,
              contentDescription = stringResource(R.string.copy_username_cd),
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }

      Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainer,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.label_secret),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = if (revealed) account.password else "••••••••••••",
              style =
                MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Row {
            IconButton(onClick = { revealed = !revealed }) {
              Icon(
                imageVector =
                  if (revealed) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                contentDescription =
                  stringResource(
                    if (revealed) R.string.hide_password_cd else R.string.reveal_password_cd
                  ),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
              )
            }
            IconButton(onClick = onCopyPassword) {
              Icon(
                imageVector = Icons.Filled.ContentCopy,
                contentDescription = stringResource(R.string.copy_password_cd),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }

      AnimatedVisibility(visible = account.notes.isNotBlank()) {
        Text(
          text = account.notes,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun VaultEmptyState(
  hasAnyAccounts: Boolean,
  onAddAccount: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.padding(24.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Surface(
      shape = MaterialTheme.shapes.extraLarge,
      color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
    ) {
      Icon(
        imageVector = Icons.Filled.Security,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.padding(20.dp).size(40.dp),
      )
    }
    Spacer(modifier = Modifier.height(16.dp))
    Text(
      text =
        if (hasAnyAccounts) {
          stringResource(R.string.empty_search_title)
        } else {
          stringResource(R.string.empty_vault_title)
        },
      style = MaterialTheme.typography.titleLarge,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text =
        if (hasAnyAccounts) {
          stringResource(R.string.empty_search_subtitle)
        } else {
          stringResource(R.string.empty_vault_subtitle)
        },
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (!hasAnyAccounts) {
      Spacer(modifier = Modifier.height(18.dp))
      OutlinedButton(
        onClick = onAddAccount,
        modifier = Modifier.testTag("empty_add_account_button"),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
      ) {
        Icon(
          imageVector = Icons.Filled.Add,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(stringResource(R.string.add_account), color = MaterialTheme.colorScheme.primary)
      }
    }
  }
}
