package com.kcorena.gpsjoystick.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import com.kcorena.gpsjoystick.R

// Match the text in Settings even when Northstar uses a different app language.
internal class MockLocationLabels(context: Context) {
    private val system = if (Build.VERSION.SDK_INT >= 33) {
        val locales = context.getSystemService(android.app.LocaleManager::class.java).systemLocales
        context.createConfigurationContext(Configuration().apply { setLocales(locales) })
    } else context.applicationContext
    private val name = context.applicationInfo.loadLabel(context.packageManager)
    val path = system.getString(R.string.mock_settings_path, name)
    val section = system.getString(R.string.mock_section)
    val fullPath = "$section → $path"
}

// AOSP Settings reads this preference key from fragment arguments or the intent.
// The Settings page must handle the picker result itself to apply the choice.
private const val ARG_KEY = ":settings:fragment_args_key"
private const val SHOW_ARGS = ":settings:show_fragment_args"
private const val MOCK_APP = "mock_location_app"

internal fun openMockLocationSettings(launch: (Intent) -> Unit): Boolean {
    fun attempt(intent: Intent): Boolean = try {
        launch(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }

    val targeted = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        .putExtra(ARG_KEY, MOCK_APP)
        .putExtra(SHOW_ARGS, Bundle().apply { putString(ARG_KEY, MOCK_APP) })
    return attempt(targeted) || attempt(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
}
