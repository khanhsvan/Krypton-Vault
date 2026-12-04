package com.example.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.crypto.ImeiValidator
import com.example.model.ImeiAcquisitionMode

data class ImeiProbeResult(
  val mode: ImeiAcquisitionMode,
  val autoReadImei: String?,
)

class DeviceImeiProvider(private val context: Context) {

  @SuppressLint("HardwareIds", "MissingPermission")
  fun probeDeviceImei(): ImeiProbeResult {
    val hasPermission =
      ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
        PackageManager.PERMISSION_GRANTED

    val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      if (!hasPermission) {
        return ImeiProbeResult(
          mode = ImeiAcquisitionMode.AUTO_READ_NEEDS_PERMISSION,
          autoReadImei = null,
        )
      }
      val read = readImeiSafely(telephony)
      return if (read != null) {
        ImeiProbeResult(mode = ImeiAcquisitionMode.AUTO_READ_AVAILABLE, autoReadImei = read)
      } else {
        ImeiProbeResult(
          mode = ImeiAcquisitionMode.MANUAL_VERIFICATION_ANDROID_10_PLUS,
          autoReadImei = null,
        )
      }
    }

    // Android 10+ (API 29+): attempt read only if privileged/device-owner allows, otherwise fallback
    if (hasPermission) {
      val read = readImeiSafely(telephony)
      if (read != null) {
        return ImeiProbeResult(mode = ImeiAcquisitionMode.AUTO_READ_AVAILABLE, autoReadImei = read)
      }
    }

    return ImeiProbeResult(
      mode = ImeiAcquisitionMode.MANUAL_VERIFICATION_ANDROID_10_PLUS,
      autoReadImei = null,
    )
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
