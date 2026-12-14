package com.anes.tv.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

/** Asks for the PIN of a protected server (the "pin" field of the JSON config). */
@Composable
fun PinDialog(onSubmit: (String) -> Boolean, onDismiss: () -> Unit) {
    val ar = LocalConfiguration.current.locales[0].language == "ar"
    var value by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (ar) "رقم سري مطلوب" else "PIN required") },
        text = {
            Column {
                Text(if (ar) "أدخل الرقم السري لفتح هذا السيرفر" else "Enter the PIN to open this server")
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it; wrong = false },
                    singleLine = true,
                    isError = wrong,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                if (wrong) Text(if (ar) "الرقم السري غير صحيح" else "Wrong PIN", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { TextButton(onClick = { wrong = !onSubmit(value) }) { Text(if (ar) "دخول" else "Enter") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (ar) "إلغاء" else "Cancel") } },
    )
}
