package com.example

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AccountEntry
import com.example.model.AppThemeMode
import com.example.model.AutoLockDuration
import com.example.model.SecuritySettings
import com.example.model.VaultSessionState
import com.example.model.VaultTab
import com.example.storage.SafVaultStore
import com.example.ui.components.ObsidianBackdrop
import com.example.ui.screens.AccountEditorSheet
import com.example.ui.screens.DeviceMigrationScreen
import com.example.ui.screens.LockScreen
import com.example.ui.screens.PasswordGeneratorScreen
import com.example.ui.screens.SecuritySettingsScreen
import com.example.ui.screens.SetupScreen
import com.example.ui.screens.VaultDashboardScreen
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.KryptonVaultTheme
import com.example.viewmodel.GeneratorUiState
import com.example.viewmodel.VaultViewModel
import com.example.viewmodel.VaultViewModelFactory
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val context = LocalContext.current
      val view = LocalView.current
      val vaultViewModel: VaultViewModel =
        viewModel(factory = remember(context) { VaultViewModelFactory(context.applicationContext) })
      val sessionState by vaultViewModel.sessionState.collectAsStateWithLifecycle()
      val securitySettings by vaultViewModel.securitySettings.collectAsStateWithLifecycle()
      val generatorState by vaultViewModel.generatorState.collectAsStateWithLifecycle()

      val systemDark = isSystemInDarkTheme()
      val isDarkEffective =
        when (securitySettings.themeMode) {
          AppThemeMode.SYSTEM -> systemDark
          AppThemeMode.DARK -> true
          AppThemeMode.LIGHT -> false
        }

      SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val insetsController = WindowCompat.getInsetsController(window, view)
        insetsController.isAppearanceLightStatusBars = !isDarkEffective
        insetsController.isAppearanceLightNavigationBars = !isDarkEffective
      }

      // Enforce FLAG_SECURE only when explicitly enabled (off by default for emulator/mirroring compatibility)
      LaunchedEffect(securitySettings.screenshotShieldEnabled) {
        if (securitySettings.screenshotShieldEnabled) {
          window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE,
          )
        } else {
          window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
      }

      // Background auto-lock observer
      val lifecycleOwner = LocalLifecycleOwner.current
      DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
          if (event == Lifecycle.Event.ON_STOP) {
            vaultViewModel.onAppBackgrounded()
          }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
      }

      KryptonVaultTheme(themeMode = securitySettings.themeMode) {
        KryptonVaultApp(
          sessionState = sessionState,
          securitySettings = securitySettings,
          generatorState = generatorState,
          viewModel = vaultViewModel,
        )
      }
    }
  }
}

@Composable
private fun KryptonVaultApp(
  sessionState: VaultSessionState,
  securitySettings: SecuritySettings,
  generatorState: GeneratorUiState,
  viewModel: VaultViewModel,
) {
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  val folderPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) {
        viewModel.onSdFolderSelected(uri)
      }
    }

  val exportFileLauncher =
    rememberLauncherForActivityResult(
      ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
      if (uri != null) {
        viewModel.exportVaultCopy(uri)
      }
    }

  val phonePermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        viewModel.refreshImeiProbe()
      } else {
        scope.launch {
          snackbarHostState.showSnackbar("Permission denied. Enter your 15-digit IMEI from *#06#.")
        }
      }
    }

  val openDialerForImei: () -> Unit = {
    val intent = Intent(Intent.ACTION_DIAL)
    runCatching { context.startActivity(intent) }
      .onSuccess {
        scope.launch {
          snackbarHostState.showSnackbar("Dial *#06# on the keypad to view your device IMEI")
        }
      }
      .onFailure {
        scope.launch {
          snackbarHostState.showSnackbar("Open your Phone app and dial *#06# to view IMEI.")
        }
      }
  }

  val openAboutPhoneForImei: () -> Unit = {
    val intent = Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)
    runCatching { context.startActivity(intent) }.onFailure {
      scope.launch {
        snackbarHostState.showSnackbar("Open Settings → About phone to check your IMEI.")
      }
    }
  }

  Box(modifier = Modifier.fillMaxSize()) {
    AnimatedContent(
      targetState = sessionState,
      contentKey = { it::class },
      label = "VaultSessionTransition",
    ) { currentState ->
      when (currentState) {
        is VaultSessionState.Loading -> {
          ObsidianBackdrop {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Text(
                  text = "Inspecting SD card vault…",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }

        is VaultSessionState.NeedsFolderSetup -> {
          SetupScreen(
            errorMessage = currentState.errorMessage,
            themeMode = securitySettings.themeMode,
            onCycleThemeMode = viewModel::cycleThemeMode,
            onSelectSdFolder = { folderPickerLauncher.launch(null) },
          )
        }

        is VaultSessionState.Locked -> {
          LockScreen(
            state = currentState,
            themeMode = securitySettings.themeMode,
            onCycleThemeMode = viewModel::cycleThemeMode,
            onCreateVault = { imei, pin, recPin ->
              viewModel.createNewVault(imei, pin, recPin)
            },
            onUnlockWithImei = { imei, pin -> viewModel.unlockWithImei(imei, pin) },
            onRecoverWithPin = { recPin -> viewModel.recoverWithPinForNewDevice(recPin) },
            onAutoReadImei = {
              phonePermissionLauncher.launch(Manifest.permission.READ_PHONE_STATE)
            },
            onDialCheckClick = openDialerForImei,
            onOpenAboutPhoneClick = openAboutPhoneForImei,
            onChangeSdFolder = { folderPickerLauncher.launch(null) },
          )
        }

        is VaultSessionState.NeedsDeviceMigration -> {
          DeviceMigrationScreen(
            state = currentState,
            currentSettings = securitySettings,
            onAutoReadImei = {
              phonePermissionLauncher.launch(Manifest.permission.READ_PHONE_STATE)
            },
            onDialCheckClick = openDialerForImei,
            onOpenAboutPhoneClick = openAboutPhoneForImei,
            onCompleteMigration = { newImei, newRecPin, newSecPin, autoLock, lockBg ->
              viewModel.completeDeviceMigration(
                newImeiInput = newImei,
                newRecoveryPinInput = newRecPin,
                newSecondaryPinInput = newSecPin,
                autoLockDuration = autoLock,
                lockOnBackground = lockBg,
              )
            },
            onCancel = viewModel::cancelMigrationAndLock,
          )
        }

        is VaultSessionState.Unlocked -> {
          UnlockedVaultScaffold(
            state = currentState,
            securitySettings = securitySettings,
            generatorState = generatorState,
            snackbarHostState = snackbarHostState,
            viewModel = viewModel,
            onRelocateSdFolder = { folderPickerLauncher.launch(null) },
            onExportEncryptedCopy = { exportFileLauncher.launch(SafVaultStore.VAULT_FILE_NAME) },
            onCopyText = { label, value ->
              val clipboard =
                context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
              clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
              viewModel.recordUserInteraction()
              scope.launch { snackbarHostState.showSnackbar("$label copied to clipboard") }
            },
          )
        }
      }
    }

    if (sessionState !is VaultSessionState.Unlocked) {
      SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
      )
    }
  }
}

@Composable
private fun UnlockedVaultScaffold(
  state: VaultSessionState.Unlocked,
  securitySettings: SecuritySettings,
  generatorState: GeneratorUiState,
  snackbarHostState: SnackbarHostState,
  viewModel: VaultViewModel,
  onRelocateSdFolder: () -> Unit,
  onExportEncryptedCopy: () -> Unit,
  onCopyText: (label: String, value: String) -> Unit,
) {
  var editingEntry by remember { mutableStateOf<AccountEntry?>(null) }
  var showEditor by remember { mutableStateOf(false) }
  var prefilledPassword by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(state.statusBanner) {
    val msg = state.statusBanner
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearStatusBanner()
    }
  }

  BackHandler(enabled = state.activeTab != VaultTab.VAULT) {
    viewModel.selectTab(VaultTab.VAULT)
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavigationRail = maxWidth >= 600.dp

    ObsidianBackdrop {
      Row(modifier = Modifier.fillMaxSize()) {
        if (useNavigationRail) {
          NavigationRail(
            modifier = Modifier.statusBarsPadding().navigationBarsPadding(),
            containerColor = MaterialTheme.colorScheme.surface,
          ) {
            Spacer(modifier = Modifier.size(12.dp))
            VaultTab.entries.forEach { tab ->
              NavigationRailItem(
                selected = state.activeTab == tab,
                onClick = { viewModel.selectTab(tab) },
                icon = {
                  Icon(imageVector = tabIcon(tab), contentDescription = tabLabel(tab))
                },
                label = { Text(tabLabel(tab)) },
                colors =
                  NavigationRailItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                  ),
              )
            }
          }
        }

        Scaffold(
          modifier = Modifier.weight(1f).fillMaxSize(),
          containerColor = Color.Transparent,
          contentWindowInsets = WindowInsets(0, 0, 0, 0),
          snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
          topBar = {
            VaultTopBar(
              state = state,
              autoLockDuration = securitySettings.autoLockDuration,
              onLockClick = { viewModel.lockVault() },
            )
          },
          floatingActionButton = {
            if (state.activeTab == VaultTab.VAULT) {
              FloatingActionButton(
                onClick = {
                  editingEntry = null
                  prefilledPassword = null
                  showEditor = true
                },
                modifier = Modifier.testTag("add_account_fab"),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ) {
                Icon(
                  imageVector = Icons.Filled.Add,
                  contentDescription = stringResource(R.string.add_account),
                )
              }
            }
          },
          bottomBar = {
            if (!useNavigationRail) {
              NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
              ) {
                VaultTab.entries.forEach { tab ->
                  NavigationBarItem(
                    selected = state.activeTab == tab,
                    onClick = { viewModel.selectTab(tab) },
                    icon = {
                      Icon(imageVector = tabIcon(tab), contentDescription = tabLabel(tab))
                    },
                    label = { Text(tabLabel(tab)) },
                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                    colors =
                      NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                      ),
                  )
                }
              }
            }
          },
        ) { innerPadding ->
          Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (state.activeTab) {
              VaultTab.VAULT ->
                VaultDashboardScreen(
                  state = state,
                  onSearchQueryChange = viewModel::updateSearchQuery,
                  onSelectCategory = viewModel::selectCategory,
                  onEditAccount = { entry ->
                    editingEntry = entry
                    prefilledPassword = null
                    showEditor = true
                  },
                  onAddAccount = {
                    editingEntry = null
                    prefilledPassword = null
                    showEditor = true
                  },
                  onCopyText = onCopyText,
                )

              VaultTab.GENERATOR ->
                PasswordGeneratorScreen(
                  state = generatorState,
                  onUpdateOptions = viewModel::updateGeneratorOptions,
                  onRegenerate = viewModel::regeneratePassword,
                  onCopyPassword = { pwd -> onCopyText("Generated password", pwd) },
                  onUseInNewAccount = { pwd ->
                    editingEntry = null
                    prefilledPassword = pwd
                    viewModel.selectTab(VaultTab.VAULT)
                    showEditor = true
                  },
                )

              VaultTab.SECURITY ->
                SecuritySettingsScreen(
                  vaultState = state,
                  settings = securitySettings,
                  onSelectAutoLock = viewModel::updateAutoLockDuration,
                  onToggleLockOnBackground = viewModel::updateLockOnBackground,
                  onToggleScreenshotShield = viewModel::updateScreenshotShield,
                  onSelectThemeMode = viewModel::updateThemeMode,
                  onRelocateSdFolder = onRelocateSdFolder,
                  onExportEncryptedCopy = onExportEncryptedCopy,
                  onRotateCredentials = viewModel::rotateSecurityCredentials,
                  onLockNow = viewModel::lockVault,
                )
            }
          }
        }
      }
    }
  }

  if (showEditor) {
    AccountEditorSheet(
      existingEntry = editingEntry,
      prefilledPassword = prefilledPassword,
      onDismiss = {
        showEditor = false
        editingEntry = null
        prefilledPassword = null
      },
      onSave = { entry, isNew -> viewModel.saveAccount(entry, isNew) },
      onDelete = { id -> viewModel.deleteAccount(id) },
    )
  }
}

@Composable
private fun VaultTopBar(
  state: VaultSessionState.Unlocked,
  autoLockDuration: AutoLockDuration,
  onLockClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(horizontal = 16.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = stringResource(R.string.app_name),
        style = MaterialTheme.typography.headlineSmall,
      )
      Text(
        text = state.folderInfo.displayLabel,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
      )
    }

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (autoLockDuration != AutoLockDuration.NEVER) {
        val mins = (state.autoLockSecondsRemaining / 60).coerceAtLeast(0)
        val secs = (state.autoLockSecondsRemaining % 60).coerceAtLeast(0)
        Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Timer,
              contentDescription = "Auto-lock timer",
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = "%02d:%02d".format(mins, secs),
              style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
            )
          }
        }
      }

      IconButton(
        onClick = onLockClick,
        modifier = Modifier.testTag("top_lock_vault_button"),
      ) {
        Icon(
          imageVector = Icons.Filled.Lock,
          contentDescription = stringResource(R.string.lock_vault_action),
          tint = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}

private fun tabIcon(tab: VaultTab) =
  when (tab) {
    VaultTab.VAULT -> Icons.Filled.Shield
    VaultTab.GENERATOR -> Icons.Filled.Password
    VaultTab.SECURITY -> Icons.Filled.Security
  }

@Composable
private fun tabLabel(tab: VaultTab): String =
  when (tab) {
    VaultTab.VAULT -> stringResource(R.string.nav_vault)
    VaultTab.GENERATOR -> stringResource(R.string.nav_generator)
    VaultTab.SECURITY -> stringResource(R.string.nav_security)
  }
