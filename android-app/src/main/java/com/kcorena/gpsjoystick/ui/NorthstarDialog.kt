package com.kcorena.gpsjoystick.ui

import com.kcorena.gpsjoystick.tr
import com.kcorena.gpsjoystick.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kcorena.gpsjoystick.domain.GeoPoint
import java.util.Locale

@Composable
internal fun Coordinates(point: GeoPoint) {
    Text(
        String.format(Locale.US, "%.6f°,  %.6f°", point.latitude, point.longitude),
        color = Pine, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
    )
}

@Composable
internal fun NorthstarDialog(
    icon: Int, title: String, dismiss: () -> Unit,
    action: String? = null, confirm: () -> Unit = {},
    enabled: Boolean = true, destructive: Boolean = false,
    cancel: String = tr(R.string.cancel), body: @Composable ColumnScope.() -> Unit,
) {
    KeepDialogClear()
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            shape = RoundedCornerShape(30.dp), color = Color(0xFFFAFFFC),
            border = BorderStroke(1.dp, Color(0xFFD5E7DE)), shadowElevation = 8.dp,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DialBadge(icon = icon)
                    Spacer(Modifier.width(12.dp))
                    Text(title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp)
                }
                CompositionLocalProvider(LocalContentColor provides Muted) {
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 21.sp)) {
                        Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp), content = body)
                    }
                }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val style = MaterialTheme.typography.labelLarge
                    val left = textWidth(cancel, style) + 20.dp
                    val right = textWidth(action.orEmpty(), style) + 20.dp
                    @Composable fun CancelButton(modifier: Modifier) {
                        ActionButton(dismiss, modifier, color = Color(0xFFE5F1EA), ink = Pine) { Text(cancel) }
                    }
                    @Composable fun ConfirmButton(modifier: Modifier) {
                        ActionButton(confirm, modifier, enabled = enabled,
                            color = if (destructive) Color(0xFFB13E30) else Pine) { Text(action.orEmpty()) }
                    }
                    if (action == null) CancelButton(Modifier.fillMaxWidth())
                    else if (left + right + 10.dp > maxWidth) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ConfirmButton(Modifier.fillMaxWidth())
                            CancelButton(Modifier.fillMaxWidth())
                        }
                    } else {
                        val free = maxWidth - 10.dp
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CancelButton(Modifier.width((free * .4f).coerceIn(left, maxOf(left, free - right))))
                            ConfirmButton(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
