package com.anes.tv.ui

import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesignSettingsScreen(onBack: () -> Unit, fallbackPalette: String, fallbackStyle: String) {
    val context = LocalContext.current
    var screen by remember { mutableStateOf("home") }
    var palette by remember(screen) { mutableStateOf(ScreenDesigns.palette(context, screen, fallbackPalette)) }
    var style by remember(screen) { mutableStateOf(ScreenDesigns.style(context, screen, fallbackStyle)) }
    val ar = remember { context.resources.configuration.locales[0].language == "ar" }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState()).padding(LocalResponsiveMetrics.current.contentPadding), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { SkinIcon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null) }
            Text(if (ar) "نظام تصميم مستقل" else "Independent design system", style = MaterialTheme.typography.headlineSmall)
        }
        Text(if (ar) "اختر الواجهة التي تريد تخصيصها. التغييرات محفوظة لكل واجهة بشكل منفصل." else "Choose a screen. Its visual settings are saved independently.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ScreenDesigns.screens.forEach { (key, label) ->
                FilterChip(selected = screen == key, onClick = { screen = key }, label = { Text(label) }, leadingIcon = if (screen == key) ({ SkinIcon(Icons.Default.Check, null) }) else null)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (ar) "هوية الألوان" else "Color identity", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    allPalettes.forEach { item ->
                        FilterChip(selected = palette == item.id, onClick = { palette = item.id; ScreenDesigns.save(context, screen, item.id, style) }, label = { Text(if (ar) item.labelAr else item.labelEn) }, leadingIcon = { Box(Modifier.size(16.dp).clip(RoundedCornerShape(50)).background(Brush.horizontalGradient(listOf(item.accent, item.accent2)))) })
                    }
                }
                HorizontalDivider()
                Text(if (ar) "طابع الواجهة" else "Layout personality", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    allSkins.forEach { sk ->
                        FilterChip(
                            selected = style == sk.id,
                            onClick = { style = sk.id; palette = sk.palette; ScreenDesigns.save(context, screen, sk.palette, sk.id) },
                            label = { Text(if (ar) sk.ar else sk.en) },
                        )
                    }
                }
                CompositionLocalProvider(LocalUiStyle provides style) {
                    Row(
                        Modifier.fillMaxWidth().clip(skinShape()).background(MaterialTheme.colorScheme.surfaceVariant).padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listOf(Icons.Default.Home, Icons.Default.LiveTv, Icons.Default.Movie, Icons.Default.Radio, Icons.Default.Search, Icons.Default.Settings)
                            .forEach { SkinIcon(it, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary) }
                    }
                }
                Text(
                    if (ar) "كل طابع له ألوانه وأيقونات وخط وأشكال خاصة به. يمكنك بعدها تغيير الألوان وحدها."
                    else "Each style ships its own colors, icons, font and shapes. You can still change the colors afterwards.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { ScreenDesigns.save(context, screen, palette, style) }) { Text(if (ar) "حفظ" else "Save") }
                    OutlinedButton(onClick = { ScreenDesigns.reset(context, screen); palette = fallbackPalette; style = fallbackStyle }) { Text(if (ar) "إعادة الافتراضي" else "Reset") }
                }
            }
        }
        Text(if (ar) "المعاينة تتبع ألوان وطابع الواجهة المختارة، ولا تغيّر إعدادات الواجهات الأخرى." else "The selected screen keeps its own colors and layout preset; other screens are unaffected.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
