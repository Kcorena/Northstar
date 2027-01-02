package com.kcorena.gpsjoystick.ui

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
import com.kcorena.gpsjoystick.location.RootStatus
import com.kcorena.gpsjoystick.location.recommendMode
import com.kcorena.gpsjoystick.location.rootToolVisible
import com.kcorena.gpsjoystick.location.canMockLocation
import com.kcorena.gpsjoystick.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val scope = rememberCoroutineScope()
    var detected by remember { mutableStateOf(RootStatus.CHECKING) }
    LifecycleResumeEffect(context) {
        val job = scope.launch {
            val visible = withContext(Dispatchers.IO) { rootToolVisible() }
            detected = if (visible) RootStatus.VISIBLE else RootStatus.NOT_SEEN
        }
        onPauseOrDispose { job.cancel() }
    }
    val root = when {
        mode == LocationMode.ROOT && status == DeliveryStatus.Publishing -> RootStatus.RUNNING
        mode == LocationMode.ROOT && status is DeliveryStatus.Error -> RootStatus.FAILED
        else -> detected
    }
    fun openOptions() {
        val opened = openMockLocationSettings { context.startActivity(it) }
        val labels = MockLocationLabels(context)
        val hint = if (opened) labels.fullPath else tr(R.string.developer_unavailable, labels.section)
        Toast.makeText(context, hint, Toast.LENGTH_LONG).show()
    }
    LocationModeContent(mode, allowed, locked, app::chooseMode, ::openOptions, dismiss, root)
}

@Composable
internal fun LocationModeContent(
    mode: LocationMode, allowed: Boolean, locked: Boolean,
    choose: (LocationMode) -> Unit, openOptions: () -> Unit, dismiss: () -> Unit,
    root: RootStatus,
) {
    val recommended = if (locked) null else recommendMode(allowed, root)
    val needsSetup = mode == LocationMode.ANDROID && !allowed
    NorthstarDialog(R.drawable.ic_focus, tr(R.string.location_mode), dismiss,
        action = if (needsSetup) tr(R.string.open_developer) else null,
        confirm = openOptions, cancel = tr(if (needsSetup) R.string.mode_later else R.string.done)) {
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
                        val label = when {
                            recommended == option && android -> R.string.recommend_android
                            recommended == option -> R.string.recommend_root
                            android -> R.string.mode_android
                            else -> R.string.mode_root
                        }
                        val hint = when {
                            android -> if (allowed) R.string.mock_ready else R.string.mode_android_hint
                            root == RootStatus.VISIBLE -> R.string.root_visible
                            root == RootStatus.NOT_SEEN -> R.string.root_unseen
                            root == RootStatus.RUNNING -> R.string.root_running
                            root == RootStatus.FAILED -> R.string.root_failed_hint
                            else -> R.string.mode_root_hint
                        }
                        Text(tr(label),
                            color = if (active) Pine else Ink, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text(tr(hint),
                            fontSize = 13.sp, lineHeight = 18.sp, color = Muted)
                    }
                    if (active) Icon(painterResource(R.drawable.ic_confirm), null,
                        Modifier.padding(start = 8.dp).size(20.dp), tint = Pine)
                }
            }
        }
        if (locked) Text(tr(R.string.mode_locked), color = Ink)
        if (needsSetup) {
            val context = LocalContext.current
            val labels = remember(context, androidx.compose.ui.platform.LocalConfiguration.current) {
                MockLocationLabels(context)
            }
            Text(labels.path, color = Ink, fontWeight = FontWeight.Medium)
            Text(tr(R.string.mock_find, labels.section), fontSize = 13.sp, lineHeight = 19.sp)
            Text(tr(R.string.developer_manual), fontSize = 13.sp, lineHeight = 19.sp)
        }
    }
}
