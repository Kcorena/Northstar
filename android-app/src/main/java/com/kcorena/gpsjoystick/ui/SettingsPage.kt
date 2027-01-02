package com.kcorena.gpsjoystick.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.kcorena.gpsjoystick.AppLanguage
import com.kcorena.gpsjoystick.Language
import com.kcorena.gpsjoystick.NorthstarApplication
import com.kcorena.gpsjoystick.location.LocationMode
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kcorena.gpsjoystick.R
import com.kcorena.gpsjoystick.tr

private const val Repository = "https://github.com/Kcorena/Northstar"

@Composable
internal fun SettingsPage(close: () -> Unit) {
    KeepDialogClear()
    val context = LocalContext.current
    val appUri = Uri.fromParts("package", context.packageName, null)
    val version = remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
    val app = context.applicationContext as NorthstarApplication
    val mode by app.locationMode.collectAsStateWithLifecycle()
    val allowed = mockAccess()
    var modeOpen by rememberSaveable { mutableStateOf(false) }
    var languageOpen by rememberSaveable { mutableStateOf(false) }
    var overlayAllowed by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    LifecycleResumeEffect(context) {
        overlayAllowed = Settings.canDrawOverlays(context)
        onPauseOrDispose { }
    }
    fun open(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, tr(R.string.open_error), Toast.LENGTH_SHORT).show()
        } catch (_: SecurityException) {
            Toast.makeText(context, tr(R.string.open_error), Toast.LENGTH_SHORT).show()
        }
    }

    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFFF3F8F5)) {
            Column(
                Modifier.safeDrawingPadding().widthIn(max = 600.dp).fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Row(Modifier.heightIn(min = 62.dp), verticalAlignment = Alignment.CenterVertically) {
                    ToolIcon(R.drawable.ic_back, tr(R.string.back_map), close)
                    Text(tr(R.string.settings), color = Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 22.dp)) {
                    SettingsGroup {
                        val modeLabel = when {
                            mode == LocationMode.ROOT -> R.string.mode_root
                            allowed -> R.string.mode_android
                            else -> R.string.mode_pending
                        }
                        SettingsRow(R.drawable.ic_focus, tr(R.string.location_mode), tr(modeLabel)) { modeOpen = true }
                        SettingsDivider()
                        val value = when (AppLanguage.choice) {
                            Language.SYSTEM -> tr(R.string.follow_system)
                            Language.CHINESE -> "简体中文"
                            Language.ENGLISH -> "English"
                        }
                        SettingsRow(R.drawable.ic_language, tr(R.string.language), value) { languageOpen = true }
                    }
                    SettingsGroup(tr(R.string.permissions)) {
                        SettingsRow(R.drawable.ic_dial, tr(R.string.overlay_access),
                            tr(if (overlayAllowed) R.string.overlay_on else R.string.overlay_off)) {
                            open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, appUri))
                        }
                        SettingsDivider()
                        SettingsRow(R.drawable.ic_shield, tr(R.string.app_settings)) {
                            open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appUri))
                        }
                    }
                    SettingsGroup(tr(R.string.about_app)) {
                        SettingsRow(R.drawable.ic_course, tr(R.string.release_notes), "Northstar $version", external = true) {
                            open(Intent(Intent.ACTION_VIEW, Uri.parse("$Repository/releases")))
                        }
                        SettingsDivider()
                        SettingsRow(R.drawable.ic_star, tr(R.string.project_page), external = true) {
                            open(Intent(Intent.ACTION_VIEW, Uri.parse(Repository)))
                        }
                    }
                }
            }
        }
        if (modeOpen) LocationModeDialog { modeOpen = false }
        if (languageOpen) LanguageDialog { languageOpen = false }
    }
}

@Composable
private fun SettingsGroup(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    if (title != null) Text(title, Modifier.padding(start = 14.dp, top = 24.dp, bottom = 9.dp),
        color = Pine, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    Surface(shape = RoundedCornerShape(24.dp), color = Color.White) {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), content = content)
    }
}

@Composable
private fun SettingsDivider() = HorizontalDivider(
    Modifier.padding(start = 66.dp, end = 18.dp), color = Color(0xFFE2EBE6),
)

@Composable
private fun SettingsRow(icon: Int, title: String, detail: String? = null, external: Boolean = false, click: () -> Unit) {
    PressSurface(click, Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).background(Color(0xFFE5F4ED), CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(icon), null, Modifier.size(21.dp), tint = Pine)
            }
            Column(Modifier.weight(1f).padding(start = 12.dp, end = 5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, color = Ink, fontSize = 16.sp, letterSpacing = 0.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
                if (detail != null) Text(detail, color = Muted, fontSize = 13.sp, lineHeight = 18.sp)
            }
            Icon(painterResource(if (external) R.drawable.ic_external else R.drawable.ic_disclose), null,
                Modifier.size(18.dp).rotate(if (external) 0f else 180f), tint = Muted)
        }
    }
}
