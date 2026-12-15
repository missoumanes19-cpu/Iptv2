package com.anes.tv.ui

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anes.tv.data.Channel
import com.anes.tv.data.Kind
import com.anes.tv.data.Store
import com.anes.tv.features.CcAi

private fun String.pick(ar: String, en: String, fr: String) = when (this) {
    "ar" -> ar
    "fr" -> fr
    else -> en
}

/** "CC AI": translates the movie's subtitle in advance (with a percentage), so Play starts with it ready. */
@Composable
internal fun CcAiButton(item: Channel, expanded: Boolean) {
    if (item.kind != Kind.VOD) return
    val context = LocalContext.current
    val lang = context.resources.configuration.locale.language
    val store = remember(context) { Store(context) }
    val target = store.translateLang
    val key = CcAi.key(item.name, target)
    val states by CcAi.state.collectAsStateWithLifecycle()
    val saved = remember(key) { CcAi.isDone(context, item.name, target) }
    val st = states[key]
    val running = st != null && st in 0..99
    val done = st == CcAi.DONE || (st == null && saved)
    val failed = st == CcAi.FAILED
    var ask by remember { mutableStateOf(false) }

    val label = when {
        running -> "$st%"
        done -> lang.pick("جاهزة", "Ready", "Prête")
        failed -> lang.pick("إعادة", "Retry", "Réessayer")
        else -> "CC AI"
    }
    val description = lang.pick("ترجمة الفيلم مسبقاً", "Translate the movie subtitles in advance", "Traduire les sous-titres à l'avance")

    TvCard(
        onClick = {
            when {
                running -> {
                    CcAi.cancel(context, item.name)
                    Toast.makeText(context, lang.pick("أُوقفت الترجمة، ما تُرجم بقي محفوظاً", "Stopped. Translated lines are kept", "Arrêté. Les lignes traduites sont conservées"), Toast.LENGTH_SHORT).show()
                }
                done -> Toast.makeText(context, lang.pick("الترجمة جاهزة، اضغط تشغيل", "Translation ready, press Play", "Traduction prête, appuyez sur Lecture"), Toast.LENGTH_SHORT).show()
                store.translateConsent -> CcAi.start(context, item.name)
                else -> ask = true
            }
        },
        modifier = Modifier.height(48.dp).widthIn(min = 48.dp, max = if (expanded) 120.dp else 86.dp),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(Modifier.align(Alignment.Center).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(if (done) Icons.Outlined.CheckCircle else Icons.Outlined.Translate, "$description: ${item.name}", Modifier.size(19.dp))
            if (expanded || running || done || failed) {
                Spacer(Modifier.width(4.dp))
                Text(label, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (running) {
            val bar = Modifier.align(Alignment.BottomCenter).width(if (expanded) 84.dp else 62.dp).height(3.dp)
            LinearProgressIndicator(progress = { (st ?: 0) / 100f }, modifier = bar)
        }
    }

    if (ask) {
        AlertDialog(
            onDismissRequest = { ask = false },
            title = { Text(lang.pick("ترجمة تلقائية", "Auto-translation", "Traduction automatique")) },
            text = {
                Text(
                    lang.pick(
                        "سيُرسل نص الترجمة إلى Google، وعند تعذّر الترجمة إلى MyMemory مع بريد الترجمة إن أضفته. قد تنطبق حدود استخدام. هل توافق؟",
                        "Subtitle text goes to Google and, on failure, to MyMemory with your optional translation email. Usage limits may apply. Continue?",
                        "Le texte des sous-titres est envoyé à Google puis, en cas d'échec, à MyMemory avec votre e-mail de traduction facultatif. Des limites d'utilisation peuvent s'appliquer. Continuer ?",
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    store.translateConsent = true
                    ask = false
                    CcAi.start(context, item.name)
                }) { Text(lang.pick("موافق", "Agree", "Accepter")) }
            },
            dismissButton = { TextButton(onClick = { ask = false }) { Text(lang.pick("إلغاء", "Cancel", "Annuler")) } },
        )
    }
}
