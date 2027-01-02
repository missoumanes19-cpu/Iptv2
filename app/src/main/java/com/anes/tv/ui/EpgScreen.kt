package com.anes.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anes.tv.MainViewModel
import com.anes.tv.data.Store
import com.anes.tv.features.EpgSources
import java.text.DateFormat
import java.util.Date

@Composable
fun EpgPage(vm: MainViewModel) {
    val context = LocalContext.current
    val lang = remember { Store(context).language }
    fun tr(ar: String, en: String, fr: String) = pick(lang, ar, en, fr)
    val downloading by vm.epgDownloads.collectAsStateWithLifecycle()
    var version by remember { mutableStateOf(0) } // re-reads the files after enable/delete

    Text(tr("الأدلة المفعلة لها الأولوية على دليل السيرفر.",
        "Enabled guides take priority over the server's guide.",
        "Les guides activés sont prioritaires sur celui du serveur."))

    SrvGrid(EpgSources.all, minCell = 220, maxColumns = 4) { source, cell ->
        val busy = source.id in downloading
        val file = EpgSources.file(context, source.id)
        val saved = remember(source.id, version, busy) { file.exists() }
        val on = remember(source.id, version, busy) { EpgSources.isEnabled(context, source.id) }
        Column(cell.srvPanel(if (saved && on) SrvGreen else Color(0x26FFFFFF)), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(source.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            SrvChip(
                when {
                    busy -> tr("جارٍ التحميل…", "Downloading…", "Téléchargement…")
                    !saved -> tr("غير محمّل", "Not downloaded", "Non téléchargé")
                    else -> (if (on) tr("مفعّل", "Enabled", "Activé") else tr("متوقف", "Disabled", "Désactivé")) +
                        " • " + DateFormat.getDateInstance().format(Date(file.lastModified()))
                },
                if (saved && on) SrvGreen else SrvAccent,
            )
            SrvButton(
                if (saved) tr("تحديث", "Update", "Mettre à jour") else tr("تحميل", "Download", "Télécharger"),
                Icons.Default.Refresh, filled = true, enabled = !busy,
            ) { vm.downloadGuide(source) }
            if (saved && !busy) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SrvButton(
                        if (on) tr("إيقاف", "Disable", "Désactiver") else tr("تفعيل", "Enable", "Activer"),
                        Icons.Default.Check, Modifier.weight(1f),
                    ) { vm.setGuideEnabled(source.id, !on); version++ }
                    SrvButton(tr("حذف", "Delete", "Supprimer"), Icons.Default.Delete, Modifier.weight(1f), tint = SrvRed) {
                        vm.deleteGuide(source.id); version++
                    }
                }
            }
        }
    }
}
