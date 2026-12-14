package com.anes.tv.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.unit.sp
import com.anes.tv.features.CrashLog

/** Shows the report of the last crash (saved by [CrashLog]), so it can be copied and sent. */
@Composable
fun CrashReportDialog() {
    val context = LocalContext.current
    val ar = LocalConfiguration.current.locales[0].language == "ar"
    var report by remember { mutableStateOf(CrashLog.read(context)) }
    report?.let { text ->
        AlertDialog(
            onDismissRequest = { CrashLog.clear(context); report = null },
            title = { Text(if (ar) "حدث عطل في المرة السابقة" else "The app crashed last time") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(text, fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("ANES crash report", text))
                }) { Text(if (ar) "نسخ التفاصيل" else "Copy details") }
            },
            dismissButton = {
                TextButton(onClick = { CrashLog.clear(context); report = null }) {
                    Text(if (ar) "إغلاق" else "Close")
                }
            },
        )
    }
}
