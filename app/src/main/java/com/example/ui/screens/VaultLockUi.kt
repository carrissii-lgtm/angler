package com.example.ui.screens

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.VaultLockState

@Composable
fun ZeroKnowledgeLockOverlay(
  lockState: VaultLockState,
  onVerifyPin: (String) -> Boolean,
  onDeviceCredentialSuccess: () -> Unit,
  onClearError: () -> Unit,
) {
  val context = LocalContext.current
  var enteredPin by remember { mutableStateOf("") }

  val keyguardManager =
    remember(context) { context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager }
  val deviceLockSupported = remember(keyguardManager) { keyguardManager?.isDeviceSecure == true }

  val deviceCredentialLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      if (result.resultCode == Activity.RESULT_OK) {
        onDeviceCredentialSuccess()
      }
    }

  Surface(
    color = MaterialTheme.colorScheme.background,
    modifier = Modifier.fillMaxSize().testTag("zk_vault_lock_overlay"),
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .statusBarsPadding()
          .navigationBarsPadding()
          .padding(horizontal = 24.dp, vertical = 20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Spacer(Modifier.height(12.dp))
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = CircleShape,
          modifier = Modifier.size(68.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Lock,
              contentDescription = "Zero-Knowledge Vault Locked",
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.size(32.dp),
            )
          }
        }
        Text(
          text = "Zero-Knowledge Vault Locked",
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center,
        )
        Text(
          text =
            "Your secret fishing spots, GPX pins, and catch logs are protected locally. Enter your PIN to unlock.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(12.dp))

        // PIN Dots
        Row(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val slots = maxOf(4, enteredPin.length).coerceAtMost(6)
          repeat(slots) { idx ->
            val filled = idx < enteredPin.length
            Box(
              modifier =
                Modifier.size(16.dp)
                  .clip(CircleShape)
                  .background(
                    if (filled) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant
                  )
            )
          }
        }

        if (!lockState.errorMessage.isNullOrBlank()) {
          Text(
            text = lockState.errorMessage,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.error,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }

      // Tactile Numeric Keypad
      Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))
        rows.forEach { rowDigits ->
          Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            rowDigits.forEach { digit ->
              VaultPinKey(
                label = digit,
                onClick = {
                  onClearError()
                  if (enteredPin.length < 6) {
                    enteredPin += digit
                  }
                },
              )
            }
          }
        }
        Row(
          horizontalArrangement = Arrangement.spacedBy(18.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            onClick = {
              onClearError()
              if (enteredPin.isNotEmpty()) {
                enteredPin = enteredPin.dropLast(1)
              }
            },
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = CircleShape,
            modifier = Modifier.size(68.dp).testTag("zk_pin_backspace"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.Backspace,
                contentDescription = "Delete digit",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          VaultPinKey(
            label = "0",
            onClick = {
              onClearError()
              if (enteredPin.length < 6) {
                enteredPin += "0"
              }
            },
          )
          Surface(
            onClick = {
              if (enteredPin.length >= 4) {
                val ok = onVerifyPin(enteredPin)
                if (!ok) {
                  enteredPin = ""
                }
              }
            },
            color =
              if (enteredPin.length >= 4) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.surfaceVariant,
            shape = CircleShape,
            modifier = Modifier.size(68.dp).testTag("zk_pin_submit"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.LockOpen,
                contentDescription = "Unlock vault",
                tint =
                  if (enteredPin.length >= 4) MaterialTheme.colorScheme.onPrimary
                  else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (lockState.allowDeviceCredential && deviceLockSupported) {
          FilledTonalButton(
            onClick = {
              @Suppress("DEPRECATION")
              val intent =
                keyguardManager?.createConfirmDeviceCredentialIntent(
                  "Unlock Angler Command Vault",
                  "Confirm your device screen lock or biometric to view private waypoints & catches.",
                )
              if (intent != null) {
                deviceCredentialLauncher.launch(intent)
              }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("zk_device_biometric_btn"),
          ) {
            Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Unlock with Biometric / Device Lock")
          }
        }
        Text(
          text = "Zero-Knowledge • Salted SHA-256 PIN stays 100% on this device",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}

@Composable
private fun VaultPinKey(label: String, onClick: () -> Unit) {
  Surface(
    onClick = onClick,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = CircleShape,
    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.size(68.dp).testTag("zk_pin_key_$label"),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = label,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultLockSettingsSheet(
  lockState: VaultLockState,
  onConfigurePin: (pin: String, lockOnLaunch: Boolean, allowDeviceCred: Boolean) -> Boolean,
  onSetLockOnLaunch: (Boolean) -> Unit,
  onSetAllowDeviceCredential: (Boolean) -> Unit,
  onLockNow: () -> Unit,
  onDisableLock: (currentPin: String) -> Boolean,
  onDismiss: () -> Unit,
) {
  var pinDraft by remember { mutableStateOf("") }
  var confirmPinDraft by remember { mutableStateOf("") }
  var disablePinDraft by remember { mutableStateOf("") }
  var localFormError by remember { mutableStateOf<String?>(null) }
  var showDisableConfirm by remember { mutableStateOf(false) }

  ModalBottomSheet(onDismissRequest = onDismiss) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Shield,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(26.dp),
        )
        Column {
          Text(
            text = "Zero-Knowledge Privacy Lock",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "100% on-device salted SHA-256 PIN — zero cloud escrow or recovery.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Surface(
        color =
          if (lockState.isPinConfigured) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
          else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector =
              if (lockState.isPinConfigured) Icons.Rounded.CheckCircle else Icons.Rounded.LockOpen,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text =
                if (lockState.isPinConfigured) "Vault Lock Armed"
                else "Vault Lock Not Configured",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text =
                if (lockState.isPinConfigured) {
                  "Private honey-holes, GPX pins & logs lock automatically on launch or with 1 tap."
                } else {
                  "Set a 4–6 digit device-only PIN to shield secret spots even if someone borrows your phone."
                },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      if (lockState.isPinConfigured) {
        Button(
          onClick = {
            onDismiss()
            onLockNow()
          },
          modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("zk_lock_now_btn"),
        ) {
          Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("Lock Vault Now", fontWeight = FontWeight.Bold)
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Auto-Lock on App Launch", style = MaterialTheme.typography.titleSmall)
            Text(
              "Require PIN or Biometric every time Angler Command opens.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(
            checked = lockState.lockOnLaunch,
            onCheckedChange = onSetLockOnLaunch,
            modifier = Modifier.testTag("zk_lock_on_launch_switch"),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Allow Biometric / Screen Lock", style = MaterialTheme.typography.titleSmall)
            Text(
              "Let Android's local biometric or screen lock unlock your vault.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(
            checked = lockState.allowDeviceCredential,
            onCheckedChange = onSetAllowDeviceCredential,
            modifier = Modifier.testTag("zk_biometric_switch"),
          )
        }

        if (!showDisableConfirm) {
          OutlinedButton(
            onClick = { showDisableConfirm = true },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("zk_open_disable_btn"),
          ) {
            Text("Disable Privacy Lock")
          }
        } else {
          OutlinedTextField(
            value = disablePinDraft,
            onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) disablePinDraft = it },
            label = { Text("Enter current PIN to disable") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("zk_disable_pin_input"),
          )
          if (!localFormError.isNullOrBlank() || !lockState.errorMessage.isNullOrBlank()) {
            Text(
              text = localFormError ?: lockState.errorMessage.orEmpty(),
              color = MaterialTheme.colorScheme.error,
              style = MaterialTheme.typography.labelMedium,
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            TextButton(
              onClick = {
                showDisableConfirm = false
                disablePinDraft = ""
                localFormError = null
              },
              modifier = Modifier.weight(1f),
            ) {
              Text("Cancel")
            }
            Button(
              onClick = {
                val ok = onDisableLock(disablePinDraft)
                if (ok) {
                  showDisableConfirm = false
                  disablePinDraft = ""
                  onDismiss()
                } else {
                  localFormError = "Incorrect PIN."
                }
              },
              colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
              modifier = Modifier.weight(1f).testTag("zk_confirm_disable_btn"),
            ) {
              Text("Confirm Disable")
            }
          }
        }
      } else {
        OutlinedTextField(
          value = pinDraft,
          onValueChange = {
            if (it.length <= 6 && it.all(Char::isDigit)) {
              pinDraft = it
              localFormError = null
            }
          },
          label = { Text("Create 4–6 Digit Vault PIN") },
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("zk_new_pin_input"),
        )
        OutlinedTextField(
          value = confirmPinDraft,
          onValueChange = {
            if (it.length <= 6 && it.all(Char::isDigit)) {
              confirmPinDraft = it
              localFormError = null
            }
          },
          label = { Text("Confirm Vault PIN") },
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("zk_confirm_pin_input"),
        )
        if (!localFormError.isNullOrBlank()) {
          Text(
            text = localFormError!!,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.labelMedium,
          )
        }
        Button(
          onClick = {
            when {
              pinDraft.length !in 4..6 -> localFormError = "Enter 4 to 6 digits."
              pinDraft != confirmPinDraft -> localFormError = "PINs do not match."
              else -> {
                if (onConfigurePin(pinDraft, true, true)) {
                  onDismiss()
                }
              }
            }
          },
          modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("zk_save_pin_btn"),
        ) {
          Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("Enable Zero-Knowledge Lock", fontWeight = FontWeight.Bold)
        }
      }

      Spacer(Modifier.height(16.dp))
    }
  }
}
