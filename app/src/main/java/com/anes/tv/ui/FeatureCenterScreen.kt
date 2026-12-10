package com.anes.tv.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.anes.tv.features.DownloadQueue
import com.anes.tv.features.FfmpegRunner
import com.anes.tv.features.ParentalGate
import com.anes.tv.features.RadioService
import com.anes.tv.features.SecureBackup
import com.anes.tv.features.StalkerClient
import com.anes.tv.features.SubtitleService
import com.anes.tv.features.UpdateService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun FeatureCenterScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("جاهز") }
    var pin by remember { mutableStateOf("") }
    var radioQuery by remember { mutableStateOf("") }
    var downloadUrl by remember { mutableStateOf("") }
    var downloadName by remember { mutableStateOf("video.mp4") }
    var subtitleUrl by remember { mutableStateOf("") }
    var portal by remember { mutableStateOf("") }
    var mac by remember { mutableStateOf("00:1A:79:00:00:00") }
    var updateText by remember { mutableStateOf("") }
    val stations = remember { mutableStateListOf<String>() }
    val channels = remember { mutableStateListOf<String>() }

    val backupExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        if (uri != null) scope.launch {
            status = try {
                withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri)?.use { SecureBackup(ctx).exportEncrypted(it) } ?: error("تعذر فتح الملف") }
                "تم إنشاء نسخة احتياطية مشفرة على هذا الجهاز"
            } catch (e: Exception) { "فشل النسخ: ${e.message}" }
        }
    }
    val backupImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            status = try {
                withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)?.use { SecureBackup(ctx).importEncrypted(it) } ?: error("تعذر قراءة الملف") }
                "تمت استعادة النسخة. أعد فتح التطبيق لتحديث القوائم"
            } catch (e: Exception) { "فشل الاسترجاع: ${e.message}" }
        }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("مركز ميزات ANES TV", onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(LocalResponsiveMetrics.current.contentPadding), verticalArrangement = Arrangement.spacedBy(LocalResponsiveMetrics.current.cardGap)) {
            item {
                FeatureCard("النسخ الاحتياطي المشفر", "تشفير AES-GCM بمفتاح محفوظ داخل Android Keystore. النسخة قابلة للاستعادة على نفس الجهاز.") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryButton("إنشاء نسخة") { backupExport.launch("ANES-TV-backup.anesbk") }
                        PrimaryButton("استعادة نسخة") { backupImport.launch(arrayOf("application/octet-stream", "*/*")) }
                    }
                }
            }
            item {
                FeatureCard("الرقابة الأبوية", "تخزين PIN كقيمة مشتقة PBKDF2 مع salt، دون حفظ الرمز نفسه.") {
                    OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(12) }, label = { Text("رمز PIN من 4 إلى 12 أرقام") }, modifier = Modifier.fillMaxWidth())
                    PrimaryButton("حفظ رمز PIN") {
                        status = try { ParentalGate(ctx).setPin(pin.toCharArray()); pin = ""; "تم إعداد PIN" } catch (e: Exception) { e.message ?: "رمز غير صالح" }
                    }
                }
            }
            item {
                FeatureCard("راديو الإنترنت", "البحث في دليل Radio Browser العام.") {
                    OutlinedTextField(radioQuery, { radioQuery = it }, label = { Text("اسم محطة أو بلد") }, modifier = Modifier.fillMaxWidth())
                    PrimaryButton("بحث عن محطات") {
                        scope.launch { try { val result = withContext(Dispatchers.IO) { RadioService().search(radioQuery) }; stations.clear(); stations.addAll(result.map { "${it.name} — ${it.country} — ${it.url}" }); status = "تم العثور على ${result.size} محطة" } catch (e: Exception) { status = e.message ?: "فشل البحث" } }
                    }
                    stations.take(12).forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
            item {
                FeatureCard("Stalker / MAG Portal", "أداة اتصال أولية للمنافذ التي تسمح بالوصول عبر MAC.") {
                    OutlinedTextField(portal, { portal = it }, label = { Text("Portal URL") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(mac, { mac = it }, label = { Text("MAC Address") }, modifier = Modifier.fillMaxWidth())
                    PrimaryButton("جلب قائمة القنوات") {
                        scope.launch { try { val result = withContext(Dispatchers.IO) { StalkerClient(portal, mac).loadChannels() }; channels.clear(); channels.addAll(result.take(80).map { it.optString("name", "Channel") }); status = "تم جلب ${result.size} قناة. ربطها بالمشغل يتطلب تنسيق Portal الخاص بالمزود." } catch (e: Exception) { status = e.message ?: "فشل الاتصال" } }
                    }
                    channels.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
            item {
                FeatureCard("التنزيلات", "إرسال روابط مباشرة إلى مدير تنزيلات Android مع إشعار النظام.") {
                    OutlinedTextField(downloadUrl, { downloadUrl = it }, label = { Text("رابط الملف") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(downloadName, { downloadName = it }, label = { Text("اسم الملف") }, modifier = Modifier.fillMaxWidth())
                    PrimaryButton("بدء التنزيل") { status = try { if (DownloadQueue.enqueue(downloadName, downloadUrl)) "أُضيف إلى قائمة التحميلات" else "هذا الرابط موجود في التحميلات" } catch (e: Exception) { e.message ?: "تعذر بدء التنزيل" } }
                }
            }
            item {
                FeatureCard("تحميل الترجمة", "تنزيل ملف ترجمة من رابط مباشر إلى مجلد التطبيق.") {
                    OutlinedTextField(subtitleUrl, { subtitleUrl = it }, label = { Text("رابط SRT / VTT") }, modifier = Modifier.fillMaxWidth())
                    PrimaryButton("تحميل الترجمة") {
                        scope.launch { status = try { withContext(Dispatchers.IO) { SubtitleService().download(subtitleUrl, File(ctx.filesDir, "subtitles/external-subtitle.srt")) }; "تم حفظ الترجمة في مساحة التطبيق" } catch (e: Exception) { e.message ?: "فشل تحميل الترجمة" } }
                    }
                }
            }
            item {
                FeatureCard("فحص تحديثات GitHub", "البحث عن أحدث إصدار منشور في مستودع التطبيق.") {
                    PrimaryButton("فحص التحديث") { scope.launch { updateText = try { withContext(Dispatchers.IO) { UpdateService().latest()?.let { "${it.tag} — ${it.title}\n${it.downloadUrl}" } ?: "لا يوجد إصدار منشور" } } catch (e: Exception) { e.message ?: "فشل الفحص" }; status = updateText } }
                    if (updateText.isNotBlank()) Text(updateText, style = MaterialTheme.typography.bodySmall)
                }
            }
            item {
                val ffmpeg = remember { FfmpegRunner(ctx).isAvailable }
                FeatureCard("أدوات FFmpeg", if (ffmpeg) "تم العثور على محرك FFmpeg محلي." else "غير مثبت حالياً. يلزم إضافة نسخة Android مرخصة؛ لم يتم تضمين ملف تنفيذي وهمي أو غير مرخص.") { Text(if (ffmpeg) "المحرك متاح عبر طبقة التشغيل" else "حالة المحرك: غير متاح", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            item { Text("الحالة: $status", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
private fun FeatureCard(title: String, description: String, content: @Composable () -> Unit) {
    TvCard(onClick = {}, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(LocalResponsiveMetrics.current.contentPadding), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}
