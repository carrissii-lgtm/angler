package com.example.data.local

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VaultLockState(
  val isPinConfigured: Boolean = false,
  val isLocked: Boolean = false,
  val lockOnLaunch: Boolean = true,
  val allowDeviceCredential: Boolean = true,
  val failedAttempts: Int = 0,
  val errorMessage: String? = null,
)

/**
 * Device-local Zero-Knowledge Privacy Lock.
 * The PIN hash + random salt stay strictly on-device in private SharedPreferences
 * and are never sent to any cloud server or analytics service.
 */
class ZeroKnowledgeVaultLock(appContext: Context) {
  private val prefs =
    appContext.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val _state = MutableStateFlow(loadInitialState())
  val state: StateFlow<VaultLockState> = _state.asStateFlow()

  private fun loadInitialState(): VaultLockState {
    val configured =
      !prefs.getString(KEY_HASH, null).isNullOrBlank() &&
        !prefs.getString(KEY_SALT, null).isNullOrBlank()
    val lockOnLaunch = prefs.getBoolean(KEY_LOCK_ON_LAUNCH, true)
    val allowDevice = prefs.getBoolean(KEY_ALLOW_DEVICE, true)
    return VaultLockState(
      isPinConfigured = configured,
      isLocked = configured && lockOnLaunch,
      lockOnLaunch = lockOnLaunch,
      allowDeviceCredential = allowDevice,
    )
  }

  fun configurePin(
    pin: String,
    lockOnLaunch: Boolean = true,
    allowDeviceCredential: Boolean = true,
  ): Boolean {
    val clean = pin.trim()
    if (clean.length !in 4..6 || !clean.all { it.isDigit() }) {
      _state.value = _state.value.copy(errorMessage = "PIN must be 4 to 6 digits.")
      return false
    }
    val saltBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
    val saltB64 = Base64.encodeToString(saltBytes, Base64.NO_WRAP)
    val hashB64 = computeSaltedHashBase64(saltB64, clean)

    prefs
      .edit()
      .putString(KEY_SALT, saltB64)
      .putString(KEY_HASH, hashB64)
      .putBoolean(KEY_LOCK_ON_LAUNCH, lockOnLaunch)
      .putBoolean(KEY_ALLOW_DEVICE, allowDeviceCredential)
      .apply()

    _state.value =
      VaultLockState(
        isPinConfigured = true,
        isLocked = false,
        lockOnLaunch = lockOnLaunch,
        allowDeviceCredential = allowDeviceCredential,
        failedAttempts = 0,
        errorMessage = null,
      )
    return true
  }

  fun verifyPinAndUnlock(pin: String): Boolean {
    val salt = prefs.getString(KEY_SALT, null) ?: return false
    val expectedHash = prefs.getString(KEY_HASH, null) ?: return false
    val candidateHash = computeSaltedHashBase64(salt, pin.trim())
    val match =
      MessageDigest.isEqual(
        expectedHash.toByteArray(Charsets.UTF_8),
        candidateHash.toByteArray(Charsets.UTF_8),
      )
    return if (match) {
      _state.value =
        _state.value.copy(
          isLocked = false,
          failedAttempts = 0,
          errorMessage = null,
        )
      true
    } else {
      val nextFailed = _state.value.failedAttempts + 1
      _state.value =
        _state.value.copy(
          failedAttempts = nextFailed,
          errorMessage = "Incorrect PIN. Try again ($nextFailed).",
        )
      false
    }
  }

  fun unlockViaDeviceCredential() {
    if (_state.value.allowDeviceCredential) {
      _state.value =
        _state.value.copy(
          isLocked = false,
          failedAttempts = 0,
          errorMessage = null,
        )
    }
  }

  fun lockNow() {
    if (_state.value.isPinConfigured) {
      _state.value = _state.value.copy(isLocked = true, errorMessage = null)
    }
  }

  fun setLockOnLaunch(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_LOCK_ON_LAUNCH, enabled).apply()
    _state.value = _state.value.copy(lockOnLaunch = enabled)
  }

  fun setAllowDeviceCredential(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_ALLOW_DEVICE, enabled).apply()
    _state.value = _state.value.copy(allowDeviceCredential = enabled)
  }

  fun disableLock(currentPin: String): Boolean {
    val salt = prefs.getString(KEY_SALT, null) ?: return false
    val expectedHash = prefs.getString(KEY_HASH, null) ?: return false
    val candidateHash = computeSaltedHashBase64(salt, currentPin.trim())
    val match =
      MessageDigest.isEqual(
        expectedHash.toByteArray(Charsets.UTF_8),
        candidateHash.toByteArray(Charsets.UTF_8),
      )
    if (!match) {
      _state.value = _state.value.copy(errorMessage = "Current PIN did not match.")
      return false
    }
    prefs
      .edit()
      .remove(KEY_SALT)
      .remove(KEY_HASH)
      .apply()
    _state.value =
      VaultLockState(
        isPinConfigured = false,
        isLocked = false,
        lockOnLaunch = _state.value.lockOnLaunch,
        allowDeviceCredential = _state.value.allowDeviceCredential,
      )
    return true
  }

  fun clearError() {
    if (_state.value.errorMessage != null) {
      _state.value = _state.value.copy(errorMessage = null)
    }
  }

  private fun computeSaltedHashBase64(salt: String, pin: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
    // Key stretching (10,000 rounds) for stronger local brute-force resistance
    var bytes = "$salt:$pin:angleriq-zk-v1".toByteArray(Charsets.UTF_8)
    repeat(10_000) {
      digest.reset()
      bytes = digest.digest(bytes)
    }
    return Base64.encodeToString(bytes, Base64.NO_WRAP)
  }

  companion object {
    private const val PREFS_NAME = "angleriq_zk_vault_lock"
    private const val KEY_SALT = "zk_salt_v1"
    private const val KEY_HASH = "zk_hash_v1"
    private const val KEY_LOCK_ON_LAUNCH = "zk_lock_on_launch"
    private const val KEY_ALLOW_DEVICE = "zk_allow_device_cred"
  }
}
