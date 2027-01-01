package com.kcorena.gpsjoystick.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.kcorena.gpsjoystick.AppLanguage
import com.kcorena.gpsjoystick.Language
import com.kcorena.gpsjoystick.R
import com.kcorena.gpsjoystick.tr

@Composable
internal fun LanguageDialog(dismiss: () -> Unit) {
    val context = LocalContext.current
    NorthstarDialog(R.drawable.ic_language, tr(R.string.language), dismiss, cancel = tr(R.string.done)) {
        Language.entries.forEach { language ->
            val active = language == AppLanguage.choice
            val name = when (language) {
                Language.SYSTEM -> tr(R.string.follow_system)
                Language.ENGLISH -> "English"
                Language.CHINESE -> "简体中文"
            }
            PressSurface(
                onClick = {
                    if (!active) AppLanguage.select(context, language)
                    dismiss()
                },
                modifier = Modifier.fillMaxWidth().semantics {
                    role = Role.RadioButton
                    selected = active
                },
                shape = RoundedCornerShape(18.dp),
                color = if (active) Color(0xFFDCF3E9) else Color(0xFFF0F6F3),
            ) {
                Row(Modifier.heightIn(min = 54.dp).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), color = if (active) Pine else Ink,
                        fontSize = 16.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                    if (active) Icon(painterResource(R.drawable.ic_confirm), null, Modifier.size(20.dp), tint = Pine)
                }
            }
        }
        Text(tr(R.string.language_hint), Modifier.padding(top = 4.dp), fontSize = 13.sp, color = Muted)
    }
}
