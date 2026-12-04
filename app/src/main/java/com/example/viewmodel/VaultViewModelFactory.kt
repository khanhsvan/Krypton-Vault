package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.crypto.AesVaultCryptoEngine
import com.example.crypto.HardwareDeviceKeyManager
import com.example.device.DeviceImeiProvider
import com.example.storage.SafVaultStore
import com.example.storage.VaultPreferencesStore

class VaultViewModelFactory(private val appContext: Context) : ViewModelProvider.Factory {
  @Suppress("UNCHECKED_CAST")
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    val cryptoEngine = AesVaultCryptoEngine()
    val safStore = SafVaultStore(appContext, cryptoEngine)
    val prefsStore = VaultPreferencesStore(appContext)
    val imeiProvider = DeviceImeiProvider(appContext)
    val hardwareKeyManager = HardwareDeviceKeyManager()
    return VaultViewModel(
      appContext = appContext,
      cryptoEngine = cryptoEngine,
      safStore = safStore,
      prefsStore = prefsStore,
      imeiProvider = imeiProvider,
      hardwareKeyManager = hardwareKeyManager,
    ) as T
  }
}
