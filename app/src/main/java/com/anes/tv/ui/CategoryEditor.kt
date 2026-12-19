package com.anes.tv.ui

import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VerticalAlignTop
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.anes.tv.MainViewModel
import com.anes.tv.data.CategoryOrganizer
import com.anes.tv.data.CategoryPrefs
import com.anes.tv.data.Channel
import com.anes.tv.data.Kind

/**
 * Edit the packages (categories) of the current list: order, pinning, hiding, renaming,
 * and "packages of my language first". Everything is saved per server and per section.
 */
@Composable
internal fun CategoryEditorDialog(
    vm: MainViewModel,
    kind: Kind,
    rawItems: List<Channel>,
    visibleNames: List<String>,
    counts: Map<String, Int>,
    prefs: CategoryPrefs,
    lang: String,
    onDismiss: () -> Unit,
) {
    var renaming by remember { mutableStateOf<String?>(null) }
    val hiddenNames = remember(rawItems, prefs) { CategoryOrganizer.serverOrder(rawItems).filter { it in prefs.hidden } }
    val edit: ((CategoryPrefs) -> CategoryPrefs) -> Unit = { vm.editCategories(kind, it) }

    renaming?.let { name ->
        var text by remember(name) { mutableStateOf(CategoryOrganizer.label(name, prefs)) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text(pick(lang, "إعادة تسمية الباقة", "Rename package", "Renommer le paquet")) },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = { edit { CategoryOrganizer.rename(it, name, text) }; renaming = null }) {
                    Text(pick(lang, "حفظ", "Save", "Enregistrer"))
                }
            },
            dismissButton = {
                TextButton(onClick = { renaming = null }) { Text(pick(lang, "إلغاء", "Cancel", "Annuler")) }
            },
        )
    }

    var big by remember { mutableStateOf(false) }
    val frac = if (big) 0.6f else 0.4f
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(frac).fillMaxHeight(frac),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            // One LazyColumn holds the whole dialog, so the package list always gets real height.
            LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            pick(lang, "تعديل الباقات", "Edit packages", "Modifier les paquets"),
                            Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        )
                        IconButton(onClick = { big = !big }) {
                            Icon(
                                if (big) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                contentDescription = pick(lang, "تكبير / تصغير", "Resize", "Agrandir / réduire"),
                            )
                        }
                    }
                }
                item {
                    TextButton(onClick = { edit { it.copy(languageFirst = !it.languageFirst) } }) {
                        Text(
                            (if (prefs.languageFirst) "✓ " else "○ ") + pick(
                                lang,
                                "باقات لغة التطبيق أولاً",
                                "Packages in the app language first",
                                "Paquets de la langue de l'application en premier",
                            ),
                            fontSize = 14.sp,
                        )
                    }
                }
                items(visibleNames.size) { i ->
                    val name = visibleNames[i]
                    val pinned = name in prefs.order
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        // Type a number and press Done to move this package to that position.
                        PositionField(i + 1, visibleNames.size) { target ->
                            edit { CategoryOrganizer.moveTo(it, visibleNames, name, target - 1) }
                        }
                        Text(
                            (if (pinned) "📌 " else "") + CategoryOrganizer.label(name, prefs) + "  (${counts[name] ?: 0})",
                            Modifier.weight(1f), fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        RowButton(Icons.Default.VerticalAlignTop, pick(lang, "تثبيت في الأعلى", "Pin to top", "Épingler en haut")) {
                            edit { CategoryOrganizer.pinTop(it, name) }
                        }
                        RowButton(Icons.Default.ArrowUpward, pick(lang, "أعلى", "Move up", "Monter")) {
                            edit { CategoryOrganizer.move(it, visibleNames, name, -1) }
                        }
                        RowButton(Icons.Default.ArrowDownward, pick(lang, "أسفل", "Move down", "Descendre")) {
                            edit { CategoryOrganizer.move(it, visibleNames, name, 1) }
                        }
                        RowButton(Icons.Default.Edit, pick(lang, "إعادة تسمية", "Rename", "Renommer")) { renaming = name }
                        RowButton(Icons.Default.VisibilityOff, pick(lang, "إخفاء", "Hide", "Masquer")) {
                            edit { CategoryOrganizer.setHidden(it, name, true) }
                        }
                    }
                }
                if (hiddenNames.isNotEmpty()) {
                    item {
                        Text(
                            pick(lang, "الباقات المخفية", "Hidden packages", "Paquets masqués"),
                            Modifier.padding(top = 10.dp), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(hiddenNames.size) { i ->
                        val name = hiddenNames[i]
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(CategoryOrganizer.label(name, prefs), Modifier.weight(1f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            RowButton(Icons.Default.Visibility, pick(lang, "إظهار", "Show", "Afficher")) {
                                edit { CategoryOrganizer.setHidden(it, name, false) }
                            }
                        }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (prefs.order.isNotEmpty()) TextButton(onClick = { edit { CategoryOrganizer.resetOrder(it) } }) {
                            Text(pick(lang, "ترتيب تلقائي", "Automatic order", "Ordre automatique"), fontSize = 13.sp)
                        }
                        if (!prefs.isDefault) TextButton(onClick = { edit { CategoryPrefs(languageFirst = it.languageFirst) } }) {
                            Text(pick(lang, "إعادة الضبط", "Reset all", "Tout réinitialiser"), fontSize = 13.sp)
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = onDismiss) { Text(pick(lang, "تم", "Done", "Terminé")) }
                    }
                }
            }
        }
    }
}

/** Small number box showing the package's position. Typing a number and pressing Done moves it there. */
@Composable
private fun PositionField(current: Int, total: Int, onMove: (Int) -> Unit) {
    var text by remember(current, total) { mutableStateOf(current.toString()) }
    OutlinedTextField(
        value = text,
        onValueChange = { v -> if (v.length <= 4 && v.all { it in '0'..'9' }) text = v },
        singleLine = true,
        modifier = Modifier.width(72.dp).padding(end = 6.dp),
        textStyle = TextStyle(fontSize = 14.sp, textAlign = TextAlign.Center),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            val n = text.toIntOrNull()?.coerceIn(1, total) ?: current
            text = n.toString()
            if (n != current) onMove(n)
        }),
    )
}

@Composable
private fun RowButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    TvCard(onClick, Modifier.padding(start = 3.dp).size(38.dp)) {
        AppIcon(icon, description, Modifier.align(Alignment.Center).size(18.dp))
    }
}

/** Long-press on a channel / movie / series: favourite, hide from the list, or move it to another package. */
@Composable
internal fun ItemEditDialog(
    vm: MainViewModel,
    kind: Kind,
    item: Channel,
    originalGroup: String,
    packages: List<String>,
    isFavorite: Boolean,
    lang: String,
    onDismiss: () -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    if (!picking) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 17.sp) },
            text = {
                Column {
                    TextButton(onClick = { vm.toggleFavorite(item); onDismiss() }) {
                        Text(if (isFavorite) pick(lang, "إزالة من المفضلة", "Remove from favorites", "Retirer des favoris")
                        else pick(lang, "أضف للمفضلة", "Add to favorites", "Ajouter aux favoris"))
                    }
                    TextButton(onClick = { picking = true }) {
                        Text(pick(lang, "نقل إلى باقة…", "Move to a package…", "Déplacer vers un paquet…"))
                    }
                    TextButton(onClick = { vm.editCategories(kind) { CategoryOrganizer.hideItem(it, item.favKey, true) }; onDismiss() }) {
                        Text(pick(lang, "إخفاء من القائمة", "Hide from the list", "Masquer de la liste"))
                    }
                    if (item.group != originalGroup) TextButton(onClick = {
                        vm.editCategories(kind) { CategoryOrganizer.moveItem(it, item.favKey, originalGroup, originalGroup) }
                        onDismiss()
                    }) { Text(pick(lang, "إرجاع إلى باقته الأصلية", "Back to its original package", "Remettre dans son paquet d'origine")) }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = onDismiss) { Text(pick(lang, "إغلاق", "Close", "Fermer")) } },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(pick(lang, "نقل إلى باقة", "Move to package", "Déplacer vers le paquet")) },
        text = {
            Column {
                OutlinedTextField(
                    value = newName, onValueChange = { newName = it }, singleLine = true,
                    label = { Text(pick(lang, "باقة جديدة (مثال: الجزائر)", "New package (e.g. Algeria)", "Nouveau paquet (ex. Algérie)")) },
                )
                TextButton(
                    onClick = {
                        vm.editCategories(kind) { p ->
                            val target = newName.trim()
                            // A new package is pinned to the top so it is easy to find.
                            CategoryOrganizer.pinTop(CategoryOrganizer.moveItem(p, item.favKey, originalGroup, target), target)
                        }
                        onDismiss()
                    },
                    enabled = newName.isNotBlank(),
                ) { Text(pick(lang, "إنشاء ونقل", "Create and move", "Créer et déplacer")) }
                LazyColumn(Modifier.heightIn(max = 260.dp)) {
                    items(packages.size) { i ->
                        val name = packages[i]
                        TextButton(onClick = {
                            vm.editCategories(kind) { CategoryOrganizer.moveItem(it, item.favKey, originalGroup, name) }
                            onDismiss()
                        }) { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp) }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { picking = false }) { Text(pick(lang, "رجوع", "Back", "Retour")) } },
    )
}
