/*
 * TextCascade Android v2 - Native clipboard sync client
 * Copyright (C) 2026  Manet Kirby
 */

package com.textcascad.v2

import android.Manifest
import android.app.Application
import android.provider.Settings
import androidx.core.app.NotificationCompat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
class SystemClipboardAllowlistTest {

    private lateinit var app: Application
    private lateinit var settings: SettingsStore

    @Before
    fun setUp() {
        RuntimeStateStoreHolder.resetForTest()
        TextCascadeApplication.resetForTest()
        app = RuntimeEnvironment.getApplication()
        Settings.Secure.putString(
            app.contentResolver,
            BackgroundClipboardAccess.SETTING_CLIPBOARD_BG_ALLOWLIST,
            null
        )
        settings = SettingsStore(app)
        settings.clearSession()
    }

    @After
    fun tearDown() {
        Settings.Secure.putString(
            app.contentResolver,
            BackgroundClipboardAccess.SETTING_CLIPBOARD_BG_ALLOWLIST,
            null
        )
        RuntimeStateStoreHolder.resetForTest()
        TextCascadeApplication.resetForTest()
    }

    @Test
    fun allowlistParserMatchesExactPackageAcrossDelimiters() {
        val pkg = "com.textcascad.v2"
        assertFalse(BackgroundClipboardAccess.isAllowlistedInValue(null, pkg))
        assertFalse(BackgroundClipboardAccess.isAllowlistedInValue("", pkg))
        assertFalse(BackgroundClipboardAccess.isAllowlistedInValue("   ", pkg))
        assertTrue(BackgroundClipboardAccess.isAllowlistedInValue(pkg, pkg))
        assertTrue(BackgroundClipboardAccess.isAllowlistedInValue("com.example.a,com.textcascad.v2;com.example.b", pkg))
        assertTrue(BackgroundClipboardAccess.isAllowlistedInValue("  com.example.a   com.textcascad.v2\n", pkg))
        assertFalse(BackgroundClipboardAccess.isAllowlistedInValue("com.textcascad.v2.extra,my.com.textcascad.v2", pkg))
    }

    @Test
    fun romSecureSettingAllowlistActivatesWithoutXposedAndKeepsNotificationClean() {
        Settings.Secure.putString(
            app.contentResolver,
            BackgroundClipboardAccess.SETTING_CLIPBOARD_BG_ALLOWLIST,
            "com.other.app,${app.packageName}"
        )
        shadowOf(app).denyPermissions(Manifest.permission.READ_LOGS)
        TextCascadeApplication.setActivationStateForTest(XposedActivationState.DETECTING)

        val controller = Robolectric.buildService(ClipForegroundService::class.java).create()
        val service = controller.get()

        assertEquals(BackgroundStatus.SYSTEM_ALLOWLISTED.name, settings.backgroundStatus)
        val notif = service.notificationForTest("Connected", subText = null)
        assertEquals(
            "Connected",
            notif.extras.getCharSequence(NotificationCompat.EXTRA_TEXT)?.toString()
        )
        controller.destroy()
    }

    @Test
    fun readClipboardInBackgroundPermissionAlsoSetsSystemAllowlisted() {
        shadowOf(app).grantPermissions(BackgroundClipboardAccess.PERMISSION_READ_CLIPBOARD_IN_BACKGROUND)
        TextCascadeApplication.setActivationStateForTest(XposedActivationState.INACTIVE)

        val controller = Robolectric.buildService(ClipForegroundService::class.java).create()
        assertEquals(BackgroundStatus.SYSTEM_ALLOWLISTED.name, settings.backgroundStatus)
        controller.destroy()
    }

    @Test
    fun contentObserverUpdatesStatusDynamicallyWhenAllowlistChanges() {
        shadowOf(app).denyPermissions(Manifest.permission.READ_LOGS)
        TextCascadeApplication.setActivationStateForTest(XposedActivationState.INACTIVE)

        val controller = Robolectric.buildService(ClipForegroundService::class.java).create()
        assertEquals(BackgroundStatus.READ_LOGS_NOT_GRANTED.name, settings.backgroundStatus)

        val uri = Settings.Secure.getUriFor(BackgroundClipboardAccess.SETTING_CLIPBOARD_BG_ALLOWLIST)
        Settings.Secure.putString(
            app.contentResolver,
            BackgroundClipboardAccess.SETTING_CLIPBOARD_BG_ALLOWLIST,
            app.packageName
        )
        app.contentResolver.notifyChange(uri, null)
        ShadowLooper.idleMainLooper()
        assertEquals(BackgroundStatus.SYSTEM_ALLOWLISTED.name, settings.backgroundStatus)

        Settings.Secure.putString(
            app.contentResolver,
            BackgroundClipboardAccess.SETTING_CLIPBOARD_BG_ALLOWLIST,
            ""
        )
        app.contentResolver.notifyChange(uri, null)
        ShadowLooper.idleMainLooper()
        assertEquals(BackgroundStatus.READ_LOGS_NOT_GRANTED.name, settings.backgroundStatus)

        controller.destroy()
    }

    @Test
    fun clipboardSourcesRefusesToStartLogcatWhenSystemAllowlisted() {
        Settings.Secure.putString(
            app.contentResolver,
            BackgroundClipboardAccess.SETTING_CLIPBOARD_BG_ALLOWLIST,
            app.packageName
        )
        shadowOf(app).grantPermissions(Manifest.permission.READ_LOGS)

        var launcherCalled = false
        val sources = ClipboardSources(
            context = app,
            callback = { _, _ -> },
            status = {},
            logcatProcessLauncher = {
                launcherCalled = true
                error("should not launch logcat when allowlisted")
            }
        )
        sources.startReadLogsFallback()
        assertFalse(launcherCalled)
        assertFalse(sources.isReadLogsFallbackActive())
        sources.stop()
    }

    @Test
    fun mainActivityUiBindingRendersSystemAllowlistedText() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        val binding = MainActivityUiBinding.inflate(activity, "2.6.1") {}

        settings.connectionStatusMessage = "Connected"
        settings.backgroundStatus = BackgroundStatus.SYSTEM_ALLOWLISTED.name
        binding.updateStatus(settings, sessionPersistenceFailed = false, serviceRunningUiOverride = true)

        assertEquals(
            activity.getString(
                R.string.background_status_summary,
                activity.getString(R.string.background_status_system_allowlisted)
            ),
            binding.backgroundStatusText.text.toString()
        )
    }
}
