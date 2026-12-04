package com.example

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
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
import com.example.model.DeviceBindingType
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
import com.example.util.AppLanguage
import com.example.util.AppLocaleHelper
import com.example.viewmodel.GeneratorUiState
import com.example.viewmodel.VaultViewModel
import com.example.viewmodel.VaultViewModelFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  override fun attachBaseContext(newBase: Context) {
    super.attachBaseContext(AppLocaleHelper.wrapContext(newBase))
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    window.decorView.filterTouchesWhenObscured = true
    enableEdgeToEdge()
    setContent {
      val context = LocalContext.current
      val view = LocalView.current
      val vaultViewModel: VaultViewModel =
        viewModel(factory = remember(context) { VaultViewModelFactory(context.applicationContext) })
      val sessionState by vaultViewModel.sessionState.collectAsStateWithLifecycle()
      val securitySettings by vaultViewModel.securitySettings.collectAsStateWithLifecycle()
      val generatorState by vaultViewModel.generatorState.collectAsStateWithLifecycle()
      val lockEventCounter by vaultViewModel.lockEventCounter.collectAsStateWithLifecycle()
      val currentLanguage = remember { AppLocaleHelper.getSelectedLanguage(this@MainActivity) }
      var isActivityPaused by remember { mutableStateOf(false) }

      val onSelectLanguage: (AppLanguage) -> Unit = { language ->
        if (language != currentLanguage) {
          AppLocaleHelper.setSelectedLanguage(this@MainActivity, language)
          recreate()
        }
      }
      val onCycleLanguage: () -> Unit = {
        val entries = AppLanguage.entries
        val next = entries[(currentLanguage.ordinal + 1) % entries.size]
        onSelectLanguage(next)
      }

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

      val lifecycleOwner = LocalLifecycleOwner.current
      DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
          when (event) {
            Lifecycle.Event.ON_PAUSE -> isActivityPaused = true
            Lifecycle.Event.ON_RESUME -> isActivityPaused = false
            Lifecycle.Event.ON_STOP -> vaultViewModel.onAppBackgrounded()
            else -> Unit
          }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
      }

      KryptonVaultTheme(themeMode = securitySettings.themeMode) {
        KryptonVaultApp(
          sessionState = sessionState,
          securitySettings = securitySettings,
          appLanguage = currentLanguage,
          isActivityPaused = isActivityPaused,
          lockEventCounter = lockEventCounter,
          onSelectLanguage = onSelectLanguage,
          onCycleLanguage = onCycleLanguage,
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
  appLanguage: AppLanguage,
  isActivityPaused: Boolean,
  lockEventCounter: Long,
  onSelectLanguage: (AppLanguage) -> Unit,
  onCycleLanguage: () -> Unit,
  generatorState: GeneratorUiState,
  viewModel: VaultViewModel,
) {
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  var lastCopiedSecret by remember { mutableStateOf<String?>(null) }
  var clipboardClearJob by remember { mutableStateOf<Job?>(null) }

  LaunchedEffect(lockEventCounter) {
    if (lockEventCounter > 0L) {
      clipboardClearJob?.cancel()
      clipboardClearJob = null
      clearClipboardIfMatching(context, lastCopiedSecret)
      lastCopiedSecret = null
    }
  }

  val permDeniedMsg = stringResource(R.string.msg_perm_denied_imei)
  val dialerHintMsg = stringResource(R.string.msg_dialer_hint)
  val dialerFallbackMsg = stringResource(R.string.msg_dialer_fallback)
  val aboutPhoneFallbackMsg = stringResource(R.string.msg_about_phone_fallback)
  val generatedCopyLabel = stringResource(R.string.copy_label_generated)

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
          snackbarHostState.showSnackbar(permDeniedMsg)
        }
      }
    }

  val openDialerForImei: () -> Unit = {
    val intent = Intent(Intent.ACTION_DIAL)
    runCatching { context.startActivity(intent) }
      .onSuccess {
        scope.launch {
          snackbarHostState.showSnackbar(dialerHintMsg)
        }
      }
      .onFailure {
        scope.launch {
          snackbarHostState.showSnackbar(dialerFallbackMsg)
        }
      }
  }

  val openAboutPhoneForImei: () -> Unit = {
    val intent = Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)
    runCatching { context.startActivity(intent) }.onFailure {
      scope.launch {
        snackbarHostState.showSnackbar(aboutPhoneFallbackMsg)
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
                  text = stringResource(R.string.inspecting_vault_loading),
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
            appLanguage = appLanguage,
            onCycleThemeMode = viewModel::cycleThemeMode,
            onCycleLanguage = onCycleLanguage,
            onSelectSdFolder = { folderPickerLauncher.launch(null) },
          )
        }

        is VaultSessionState.Locked -> {
          LockScreen(
            state = currentState,
            themeMode = securitySettings.themeMode,
            appLanguage = appLanguage,
            onCycleThemeMode = viewModel::cycleThemeMode,
            onCycleLanguage = onCycleLanguage,
            onCreateVault = { imei, ownerPin, recPin ->
              viewModel.createNewVault(imei, ownerPin, recPin)
            },
            onUnlockVault = { imei, ownerPin -> viewModel.unlockVault(imei, ownerPin) },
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
            onCompleteMigration = { newImei, newRecPin, newOwnerPin, autoLock, lockBg ->
              viewModel.completeDeviceMigration(
                newImeiInput = newImei,
                newRecoveryPinInput = newRecPin,
                newOwnerPinInput = newOwnerPin,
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
            appLanguage = appLanguage,
            onSelectLanguage = onSelectLanguage,
            generatorState = generatorState,
            generatedCopyLabel = generatedCopyLabel,
            snackbarHostState = snackbarHostState,
            viewModel = viewModel,
            onRelocateSdFolder = { folderPickerLauncher.launch(null) },
            onExportEncryptedCopy = { exportFileLauncher.launch(SafVaultStore.VAULT_FILE_NAME) },
            onCopyText = { label, value ->
              copySensitiveText(context, label, value)
              lastCopiedSecret = value
              clipboardClearJob?.cancel()
              clipboardClearJob =
                scope.launch {
                  delay(45_000L)
                  clearClipboardIfMatching(context, value)
                  if (lastCopiedSecret == value) {
                    lastCopiedSecret = null
                  }
                }
              viewModel.recordUserInteraction()
              val copiedMsg = context.getString(R.string.copied_snackbar, label)
              scope.launch { snackbarHostState.showSnackbar(copiedMsg) }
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

    if (
      isActivityPaused &&
        (sessionState is VaultSessionState.Unlocked ||
          sessionState is VaultSessionState.NeedsDeviceMigration)
    ) {
      PrivacyVeilOverlay()
    }
  }
}

@Composable
private fun PrivacyVeilOverlay() {
  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
      modifier = Modifier.padding(24.dp),
    ) {
      Icon(
        imageVector = Icons.Filled.Shield,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(48.dp),
      )
      Text(
        text = stringResource(R.string.privacy_veil_title),
        style = MaterialTheme.typography.headlineSmall,
      )
      Text(
        text = stringResource(R.string.privacy_veil_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

private fun copySensitiveText(context: Context, label: String, value: String) {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
  val clip =
    ClipData.newPlainText(label, value).apply {
      description.extras =
        PersistableBundle().apply {
          putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
  clipboard.setPrimaryClip(clip)
}

private fun clearClipboardIfMatching(context: Context, expectedSecret: String?) {
  if (expectedSecret == null) return
  runCatching {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = clipboard.primaryClip ?: return
    if (clip.itemCount > 0 && clip.getItemAt(0).text?.toString() == expectedSecret) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        clipboard.clearPrimaryClip()
      } else {
        clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
      }
    }
  }
}

@Composable
private fun UnlockedVaultScaffold(
  state: VaultSessionState.Unlocked,
  securitySettings: SecuritySettings,
  appLanguage: AppLanguage,
  onSelectLanguage: (AppLanguage) -> Unit,
  generatorState: GeneratorUiState,
  generatedCopyLabel: String,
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
                  onCopyPassword = { pwd -> onCopyText(generatedCopyLabel, pwd) },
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
                  appLanguage = appLanguage,
                  targetBindingType =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                      DeviceBindingType.ANDROID_KEYSTORE
                    } else {
                      DeviceBindingType.IMEI
                    },
                  onSelectAutoLock = viewModel::updateAutoLockDuration,
                  onToggleLockOnBackground = viewModel::updateLockOnBackground,
                  onToggleScreenshotShield = viewModel::updateScreenshotShield,
                  onSelectThemeMode = viewModel::updateThemeMode,
                  onSelectLanguage = onSelectLanguage,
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
            contentDescription = stringResource(R.string.auto_lock_timer_cd),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = "%02d:%02d".format(mins, secs),
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
          )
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
