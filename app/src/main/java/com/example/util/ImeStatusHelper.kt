package com.example.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.hardware.input.InputManager
import android.provider.Settings
import android.view.InputDevice
import android.view.inputmethod.InputMethodManager
import com.example.ime.AbdoPoliceImeService

data class ExternalKeyboardInfo(
    val id: Int,
    val name: String,
    val isExternal: Boolean
)

data class ImeSystemStatus(
    val isEnabled: Boolean,
    val isDefault: Boolean,
    val connectedExternalKeyboards: List<ExternalKeyboardInfo>
)

object ImeStatusHelper {

    fun getStatus(context: Context): ImeSystemStatus {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val expectedComponent = ComponentName(context, AbdoPoliceImeService::class.java)

        val enabledList = imm?.enabledInputMethodList.orEmpty()
        val isEnabled = enabledList.any { info ->
            info.component == expectedComponent ||
                info.packageName == context.packageName
        }

        val currentDefaultId = runCatching {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.DEFAULT_INPUT_METHOD
            )
        }.getOrNull()

        val defaultComponent = currentDefaultId?.let { ComponentName.unflattenFromString(it) }
        val isDefault = defaultComponent == expectedComponent ||
            currentDefaultId?.startsWith("${context.packageName}/") == true

        val externalKeyboards = detectExternalKeyboards(context)
        return ImeSystemStatus(
            isEnabled = isEnabled,
            isDefault = isDefault,
            connectedExternalKeyboards = externalKeyboards
        )
    }

    fun detectExternalKeyboards(context: Context): List<ExternalKeyboardInfo> {
        val inputManager = context.getSystemService(Context.INPUT_SERVICE) as? InputManager
            ?: return emptyList()

        val result = mutableListOf<ExternalKeyboardInfo>()
        for (deviceId in inputManager.inputDeviceIds) {
            val device = inputManager.getInputDevice(deviceId) ?: continue
            val hasAlphaKeyboard = device.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC
            val isKeyboardSource = (device.sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD
            val isPhysical = !device.isVirtual && device.isExternal
            if (isKeyboardSource && hasAlphaKeyboard && isPhysical) {
                result.add(
                    ExternalKeyboardInfo(
                        id = device.id,
                        name = device.name.ifBlank { "External Keyboard" },
                        isExternal = true
                    )
                )
            }
        }
        return result
    }

    fun openInputMethodSettings(context: Context) {
        val intent = Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun showInputMethodPicker(context: Context) {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showInputMethodPicker()
    }
}
