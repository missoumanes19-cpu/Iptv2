package com.anes.tv.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anes.tv.CrashReporter

/** Shows what made the app stop or freeze last time, so it can be photographed and sent. */
@Composable
fun CrashReportDialog() {
    val context = LocalContext.current
    val ar = LocalConfiguration.current.locales[0].language == "ar"
    var report by remember { mutableStateOf(CrashReporter.pending(context)) }
    val text = report ?: return
    val close = {
        CrashReporter.clear(context)
        report = null
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(if (ar) "توقّف التطبيق في المرة السابقة" else "The app stopped last time") },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                Text(
                    if (ar) "صوّر هذه الشاشة وأرسلها للمطوّر:" else "Take a photo of this and send it to the developer:",
                    fontSize = 13.sp,
                )
                Text(text, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
        },
        confirmButton = { TextButton(onClick = close) { Text(if (ar) "حسناً" else "OK") } },
    )
}
