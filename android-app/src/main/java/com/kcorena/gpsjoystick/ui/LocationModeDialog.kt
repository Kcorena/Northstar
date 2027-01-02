package com.kcorena.gpsjoystick.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kcorena.gpsjoystick.NorthstarApplication
import com.kcorena.gpsjoystick.R
import com.kcorena.gpsjoystick.SessionMode
import com.kcorena.gpsjoystick.location.DeliveryStatus
import com.kcorena.gpsjoystick.location.LocationMode
import com.kcorena.gpsjoystick.location.canMockLocation
import com.kcorena.gpsjoystick.tr

@Composable
internal fun mockAccess(): Boolean {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(context.canMockLocation()) }
    LifecycleResumeEffect(context) {
        allowed = context.canMockLocation()
        onPauseOrDispose { }
    }
    return allowed
}

@Composable
internal fun LocationModeDialog(dismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as NorthstarApplication
    val mode by app.locationMode.collectAsStateWithLifecycle()
    val status by app.deliveryStatus.collectAsStateWithLifecycle()
    val locked = (status != DeliveryStatus.Inactive && status !is DeliveryStatus.Error) ||
        app.sessionMode != SessionMode.OFF
    val allowed = mockAccess()
    fun openOptions() {
        try {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, tr(R.string.developer_manual), Toast.LENGTH_LONG).show()
        } catch (_: SecurityException) {
            Toast.makeText(context, tr(R.string.developer_manual), Toast.LENGTH_LONG).show()
        }
    }
    LocationModeContent(mode, allowed, locked, app::chooseMode, ::openOptions, dismiss)
}

@Composable
internal fun LocationModeContent(
    mode: LocationMode, allowed: Boolean, locked: Boolean,
    choose: (LocationMode) -> Unit, openOptions: () -> Unit, dismiss: () -> Unit,
) {
    NorthstarDialog(R.drawable.ic_focus, tr(R.string.location_mode), dismiss,
        action = if (mode == LocationMode.ANDROID && !allowed) tr(R.string.open_developer) else null,
        confirm = openOptions, cancel = tr(R.string.done)) {
        LocationMode.entries.forEach { option ->
            val active = mode == option
            val android = option == LocationMode.ANDROID
            PressSurface(
                onClick = { if (!active) choose(option) },
                enabled = !locked || active,
                modifier = Modifier.fillMaxWidth().semantics { role = Role.RadioButton; selected = active },
                shape = RoundedCornerShape(18.dp),
                color = if (active) Color(0xFFDCF3E9) else Color(0xFFF0F6F3),
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(tr(if (android) R.string.mode_android else R.string.mode_root),
                            color = if (active) Pine else Ink, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text(tr(if (android) R.string.mode_android_hint else R.string.mode_root_hint),
                            fontSize = 13.sp, lineHeight = 18.sp, color = Muted)
                    }
                    if (active) Icon(painterResource(R.drawable.ic_confirm), null,
                        Modifier.padding(start = 8.dp).size(20.dp), tint = Pine)
                }
            }
        }
        if (locked) Text(tr(R.string.mode_locked), color = Ink)
        if (mode == LocationMode.ANDROID) {
            if (allowed) Text(tr(R.string.mock_ready), color = Pine)
            else {
                Text(tr(R.string.mock_permission), color = Ink)
                Text(tr(R.string.developer_manual), fontSize = 13.sp, lineHeight = 19.sp)
            }
        }
    }
}
