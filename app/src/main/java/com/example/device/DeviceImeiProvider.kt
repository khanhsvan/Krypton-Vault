package com.example.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.crypto.ImeiValidator
import com.example.model.DeviceBindingType
import com.example.model.ImeiAcquisitionMode

data class ImeiProbeResult(
  val preferredBindingType: DeviceBindingType,
  val mode: ImeiAcquisitionMode,
  val autoReadImei: String?,
)

class DeviceImeiProvider(private val context: Context) {

  @SuppressLint("HardwareIds", "MissingPermission")
  fun probeDeviceImei(): ImeiProbeResult {
    // Android 10+ (API 29+): use hardware-backed Android Keystore instead of IMEI
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      return ImeiProbeResult(
        preferredBindingType = DeviceBindingType.ANDROID_KEYSTORE,
        mode = ImeiAcquisitionMode.ANDROID_KEYSTORE_HARDWARE,
        autoReadImei = null,
      )
    }

    // Android 9 and below (API < 29): keep reading hardware IMEI via TelephonyManager
    val hasPermission =
      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
        PackageManager.PERMISSION_GRANTED

    if (!hasPermission) {
      return ImeiProbeResult(
        preferredBindingType = DeviceBindingType.IMEI,
        mode = ImeiAcquisitionMode.AUTO_READ_NEEDS_PERMISSION,
        autoReadImei = null,
      )
    }

    val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    val read = readImeiSafely(telephony)
    return if (read != null) {
      ImeiProbeResult(
        preferredBindingType = DeviceBindingType.IMEI,
        mode = ImeiAcquisitionMode.AUTO_READ_AVAILABLE,
        autoReadImei = read,
      )
    } else {
      ImeiProbeResult(
        preferredBindingType = DeviceBindingType.IMEI,
        mode = ImeiAcquisitionMode.MANUAL_VERIFICATION_FALLBACK,
        autoReadImei = null,
      )
    }
  }

  @Suppress("DEPRECATION")
  @SuppressLint("HardwareIds", "MissingPermission")
  private fun readImeiSafely(telephony: TelephonyManager?): String? {
    if (telephony == null) return null
    return try {
      val raw =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          telephony.imei
        } else {
          telephony.deviceId
        }
      val normalized = raw?.let { ImeiValidator.normalize(it) }
      if (normalized != null && ImeiValidator.isValidImei(normalized)) normalized else null
    } catch (_: SecurityException) {
      null
    } catch (_: Exception) {
      null
    }
  }
}
