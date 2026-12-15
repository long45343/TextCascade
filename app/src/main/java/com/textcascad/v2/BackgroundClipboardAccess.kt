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

import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * 原生系统后台剪贴板放行检测（无需 Xposed/LSPosed）：
 * 1. 标准系统权限 `android.permission.READ_CLIPBOARD_IN_BACKGROUND`；
 * 2. 自定义 ROM 在 `Settings.Secure` 暴露的 `clipboard_bg_allowlist` 白名单。
 */
internal object BackgroundClipboardAccess {
    const val PERMISSION_READ_CLIPBOARD_IN_BACKGROUND =
        "android.permission.READ_CLIPBOARD_IN_BACKGROUND"
    const val SETTING_CLIPBOARD_BG_ALLOWLIST = "clipboard_bg_allowlist"

    private val DELIMITER_REGEX = Regex("[,;\\s]+")

    fun isAllowlistedInValue(rawAllowlist: String?, packageName: String): Boolean {
        if (rawAllowlist.isNullOrBlank() || packageName.isBlank()) {
            return false
        }
        return rawAllowlist.split(DELIMITER_REGEX).any { it == packageName }
    }

    fun isRomAllowlisted(context: Context): Boolean {
        val raw = runCatching {
            Settings.Secure.getString(context.contentResolver, SETTING_CLIPBOARD_BG_ALLOWLIST)
        }.getOrNull()
        return isAllowlistedInValue(raw, context.packageName)
    }

    fun hasReadClipboardInBackgroundPermission(context: Context): Boolean =
        runCatching {
            ContextCompat.checkSelfPermission(
                context,
                PERMISSION_READ_CLIPBOARD_IN_BACKGROUND
            ) == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

    fun isSystemAllowlisted(context: Context): Boolean =
        hasReadClipboardInBackgroundPermission(context) || isRomAllowlisted(context)
}
