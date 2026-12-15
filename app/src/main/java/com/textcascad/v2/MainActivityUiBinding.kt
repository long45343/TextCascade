/*
 * TextCascade Android v2 - Native clipboard sync client
 * Copyright (C) 2026  Manet Kirby
 *
 * This program is based on ClipCascade
 * Copyright (C) 2024  Sathvik-Rao <https://github.com/Sathvik-Rao/ClipCascade>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 */

package com.textcascad.v2

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.View
import android.widget.Button
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import com.google.android.material.textfield.TextInputLayout

internal class MainActivityUiBinding(
    val root: View,
    val serverUrlInput: EditText,
    val usernameInput: EditText,
    val passwordInput: EditText,
    val passwordInputLayout: TextInputLayout?,
    val passwordSavedIndicator: TextView,
    val hashRoundsInput: EditText,
    val saltInput: EditText,
    val localLimitInput: EditText,
    val pinnedCertInput: EditText,
    val cipherCheck: CompoundButton,
    val savePasswordCheck: CompoundButton,
    val relaunchCheck: CompoundButton,
    val statusNotificationCheck: CompoundButton,
    val trustAllCertsCheck: CompoundButton,
    val statusText: TextView,
    val backgroundStatusText: TextView,
    val batteryStatusText: TextView,
    val loginButton: Button,
    val logoutButton: Button,
    val overlayButton: Button,
    val batteryButton: Button
) {
    var suppressTrustAllListener = false

    fun loadSettings(settings: SettingsStore) {
        serverUrlInput.setText(settings.serverUrl)
        usernameInput.setText(settings.username)
        hashRoundsInput.setText(settings.hashRounds.toString())
        saltInput.setText(settings.salt)
        localLimitInput.setText(settings.localMaxClipboardBytes.toString())
        pinnedCertInput.setText(settings.pinnedCertSha256)
        cipherCheck.isChecked = settings.cipherEnabled
        savePasswordCheck.isChecked = settings.savePassword
        updatePasswordSavedIndicator(settings)
        relaunchCheck.isChecked = settings.relaunchOnBoot
        statusNotificationCheck.isChecked = settings.websocketStatusNotification
        suppressTrustAllListener = true
        trustAllCertsCheck.isChecked = settings.trustAllCerts
        suppressTrustAllListener = false
    }

    fun revertTrustAllCerts(settings: SettingsStore) {
        suppressTrustAllListener = true
        trustAllCertsCheck.isChecked = false
        suppressTrustAllListener = false
        settings.trustAllCerts = false
    }

    fun updatePasswordSavedIndicator(settings: SettingsStore) {
        val context = root.context
        val saved = settings.savePassword && settings.savedEncryptedPassword.isNotBlank()
        passwordInput.hint = context.getString(R.string.hint_password)
        if (saved) {
            passwordInputLayout?.helperText = context.getString(R.string.indicator_password_saved)
            passwordInputLayout?.setHelperTextColor(ColorStateList.valueOf(Color.parseColor("#2E7D32")))
            passwordSavedIndicator.text = context.getString(R.string.indicator_password_saved)
            passwordSavedIndicator.setTextColor(Color.parseColor("#2E7D32"))
            passwordSavedIndicator.visibility = View.GONE
        } else {
            passwordInputLayout?.helperText = null
            passwordSavedIndicator.visibility = View.GONE
        }
    }

    fun saveEditableSettings(settings: SettingsStore, onValidationError: (String) -> Unit): Boolean {
        val context = root.context
        val serverUrl = serverUrlInput.text.toString().trim().trimEnd('/')
        if (!serverUrl.startsWith("https://")) {
            onValidationError(context.getString(R.string.status_invalid_server_url))
            return false
        }
        val rounds = hashRoundsInput.text.toString().toIntOrNull()
        if (rounds == null || rounds < ClipConfig.MIN_HASH_ROUNDS || rounds > ClipConfig.MAX_HASH_ROUNDS) {
            onValidationError(
                context.getString(
                    R.string.status_invalid_hash_rounds,
                    ClipConfig.MIN_HASH_ROUNDS,
                    ClipConfig.MAX_HASH_ROUNDS
                )
            )
            return false
        }
        val localLimit = localLimitInput.text.toString().toLongOrNull()
        if (localLimit == null || localLimit !in ClipConfig.MIN_CLIPBOARD_BYTES..ClipConfig.MAX_CLIPBOARD_BYTES) {
            onValidationError(context.getString(R.string.status_invalid_local_limit))
            return false
        }
        settings.serverUrl = serverUrl
        settings.username = usernameInput.text.toString()
        settings.hashRounds = rounds
        settings.salt = saltInput.text.toString()
        settings.localMaxClipboardBytes = localLimit
        settings.pinnedCertSha256 = pinnedCertInput.text.toString().trim()
        settings.cipherEnabled = cipherCheck.isChecked
        settings.savePassword = savePasswordCheck.isChecked
        if (!savePasswordCheck.isChecked) {
            settings.savedEncryptedPassword = ""
        }
        settings.relaunchOnBoot = relaunchCheck.isChecked
        settings.websocketStatusNotification = statusNotificationCheck.isChecked
        settings.trustAllCerts = trustAllCertsCheck.isChecked
        return true
    }

    fun updateStatus(
        settings: SettingsStore,
        sessionPersistenceFailed: Boolean,
        serviceRunningUiOverride: Boolean?
    ) {
        val context = root.context
        val isSessionValid = !sessionPersistenceFailed && settings.hasSession && settings.token.isNotBlank()
        val isServiceRunning = serviceRunningUiOverride ?: settings.serviceRunning
        val connMessage = settings.connectionStatusMessage.ifBlank { settings.statusMessage }.ifBlank {
            context.getString(R.string.status_idle)
        }
        val isConnected = isHealthyConnectionMessage(connMessage, context)
        val isSecure = !settings.securityDegraded

        val isAllNormal = isServiceRunning && isSessionValid && isConnected && isSecure

        if (isAllNormal) {
            if (isTransientActionMessage(connMessage, context)) {
                statusText.text = context.getString(R.string.status_prefix_connection, connMessage)
            } else {
                statusText.text = context.getString(R.string.status_all_normal)
            }
        } else {
            val abnormalParts = mutableListOf<String>()
            if (!isServiceRunning) {
                abnormalParts.add(context.getString(R.string.status_prefix_service, context.getString(R.string.service_stopped)))
            }
            if (!isSessionValid) {
                abnormalParts.add(context.getString(R.string.status_prefix_session, context.getString(R.string.session_not_logged_in)))
            }
            if (!isConnected) {
                abnormalParts.add(context.getString(R.string.status_prefix_connection, connMessage))
            } else if (!isServiceRunning || !isSessionValid) {
                abnormalParts.add(context.getString(R.string.status_prefix_connection, connMessage))
            }
            if (!isSecure) {
                abnormalParts.add(context.getString(R.string.status_security_degraded))
            }
            statusText.text = abnormalParts.joinToString("\n")
        }

        val bgStatusName = settings.backgroundStatus
        val bgText = when (bgStatusName) {
            BackgroundStatus.ACTIVE.name -> context.getString(R.string.background_status_active)
            BackgroundStatus.SYSTEM_ALLOWLISTED.name -> context.getString(R.string.background_status_system_allowlisted)
            BackgroundStatus.INACTIVE.name -> context.getString(R.string.background_status_inactive)
            BackgroundStatus.READ_LOGS_NOT_GRANTED.name -> context.getString(R.string.background_status_read_logs_not_granted)
            BackgroundStatus.DETECTING.name, "" -> context.getString(R.string.background_status_detecting)
            else -> bgStatusName
        }
        backgroundStatusText.text = context.getString(R.string.background_status_summary, bgText)

        val statusIcon = root.findViewById<ImageView?>(R.id.status_icon)
        if (isAllNormal) {
            statusIcon?.setImageResource(R.drawable.ic_check_circle)
            statusIcon?.imageTintList = ColorStateList.valueOf(Color.parseColor("#2E7D32"))
        } else {
            statusIcon?.setImageResource(R.drawable.ic_warning)
            statusIcon?.imageTintList = ColorStateList.valueOf(Color.parseColor("#E65100"))
        }
    }

    /** 电池优化白名单行：状态文案 + 未豁免时的国产 ROM 手动引导副文案。 */
    fun updateBatteryStatus(exempted: Boolean) {
        val context = root.context
        batteryStatusText.text = if (exempted) {
            context.getString(R.string.battery_status_exempted)
        } else {
            context.getString(R.string.battery_status_not_exempted)
        }
        batteryButton.text = context.getString(
            if (exempted) R.string.button_open_battery_settings else R.string.button_request_battery_whitelist
        )
    }

    fun setBusy(
        busy: Boolean,
        message: String,
        settings: SettingsStore,
        sessionPersistenceFailed: Boolean,
        serviceRunningUiOverride: Boolean?
    ) {
        loginButton.isEnabled = !busy
        settings.statusMessage = message
        if (busy) {
            settings.connectionStatusMessage = message
        }
        updateStatus(settings, sessionPersistenceFailed, serviceRunningUiOverride)
    }

    fun typedPassword(): String = passwordInput.text.toString()

    fun clearPasswordInput() {
        passwordInput.setText("")
    }

    companion object {
        fun inflate(
            activity: Activity,
            versionName: String,
            onTrustAllCertsChanged: (Boolean) -> Unit
        ): MainActivityUiBinding {
            val root = activity.layoutInflater.inflate(R.layout.activity_main, null)

            val titleView = root.findViewById<TextView>(R.id.app_title)
            if (versionName.isNotBlank() && titleView != null) {
                titleView.text = activity.getString(R.string.title_with_version, versionName)
            }

            val serverUrlInput = root.findViewById<EditText>(R.id.server_url_input)
            val usernameInput = root.findViewById<EditText>(R.id.username_input)
            val passwordInput = root.findViewById<EditText>(R.id.password_input)
            val passwordInputLayout = root.findViewById<TextInputLayout>(R.id.password_input_layout)
            val passwordSavedIndicator = root.findViewById<TextView>(R.id.password_saved_indicator)
            val hashRoundsInput = root.findViewById<EditText>(R.id.hash_rounds_input)
            val saltInput = root.findViewById<EditText>(R.id.salt_input)
            val localLimitInput = root.findViewById<EditText>(R.id.local_limit_input)
            val pinnedCertInput = root.findViewById<EditText>(R.id.pinned_cert_input)

            val cipherCheck = root.findViewById<CompoundButton>(R.id.cipher_check)
            val savePasswordCheck = root.findViewById<CompoundButton>(R.id.save_password_check)
            val relaunchCheck = root.findViewById<CompoundButton>(R.id.relaunch_check)
            val statusNotificationCheck = root.findViewById<CompoundButton>(R.id.status_notification_check)
            val trustAllCertsCheck = root.findViewById<CompoundButton>(R.id.trust_all_certs_check)

            val loginButton = root.findViewById<Button>(R.id.login_button)
            val logoutButton = root.findViewById<Button>(R.id.logout_button)
            val overlayButton = root.findViewById<Button>(R.id.overlay_button)
            val batteryButton = root.findViewById<Button>(R.id.battery_button)
            val statusText = root.findViewById<TextView>(R.id.status_text)
            val backgroundStatusText = root.findViewById<TextView>(R.id.background_status_text)
            val batteryStatusText = root.findViewById<TextView>(R.id.battery_status_text)

            val binding = MainActivityUiBinding(
                root = root,
                serverUrlInput = serverUrlInput,
                usernameInput = usernameInput,
                passwordInput = passwordInput,
                passwordInputLayout = passwordInputLayout,
                passwordSavedIndicator = passwordSavedIndicator,
                hashRoundsInput = hashRoundsInput,
                saltInput = saltInput,
                localLimitInput = localLimitInput,
                pinnedCertInput = pinnedCertInput,
                cipherCheck = cipherCheck,
                savePasswordCheck = savePasswordCheck,
                relaunchCheck = relaunchCheck,
                statusNotificationCheck = statusNotificationCheck,
                trustAllCertsCheck = trustAllCertsCheck,
                statusText = statusText,
                backgroundStatusText = backgroundStatusText,
                batteryStatusText = batteryStatusText,
                loginButton = loginButton,
                logoutButton = logoutButton,
                overlayButton = overlayButton,
                batteryButton = batteryButton
            )

            trustAllCertsCheck.setOnCheckedChangeListener { _, isChecked ->
                if (!binding.suppressTrustAllListener) {
                    onTrustAllCertsChanged(isChecked)
                }
            }
            return binding
        }

        internal fun isHealthyConnectionMessage(message: String, context: android.content.Context): Boolean {
            return message == "Connected" ||
                message == context.getString(R.string.status_connected) ||
                isTransientActionMessage(message, context)
        }

        internal fun isTransientActionMessage(message: String, context: android.content.Context): Boolean {
            return message == "Connected - broadcasting" ||
                message == context.getString(R.string.status_connected_broadcasting) ||
                message == "Remote text copied" ||
                message == context.getString(R.string.status_remote_text_copied)
        }
    }
}
