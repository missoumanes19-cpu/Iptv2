package com.anes.tv

import android.app.AlertDialog
import android.net.Uri
import android.os.Bundle
import android.widget.EditText
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.anes.tv.features.SubtitleHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.view.Gravity
import android.view.SurfaceView
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.anes.tv.data.Channel
import com.anes.tv.data.Store
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.MediaPlayer
import java.util.ArrayList

/** Native LibVLC playback screen, selectable independently from the Media3 player. */
class VlcPlayerActivity : ComponentActivity() {
    private var libVlc: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null
    private lateinit var store: Store
    private var queue: List<Channel> = emptyList()
    private var index = 0
    private lateinit var titleView: TextView
    private var pickTranslate = false
    private val pickSubtitle = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) loadSubtitle(null, uri, pickTranslate)
    }

    override fun attachBaseContext(newBase: android.content.Context) = super.attachBaseContext(newBase.withAppLocale())

    private fun tr(ar: String, en: String) = if (store.language == "ar") ar else en

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        queue = PlaybackQueue.items
        if (queue.isEmpty()) { finish(); return }
        index = PlaybackQueue.index.coerceIn(0, queue.lastIndex)
        store = Store(this)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).hide(WindowInsetsCompat.Type.systemBars())

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(android.graphics.Color.BLACK) }
        val video = SurfaceView(this)
        root.addView(video, LinearLayout.LayoutParams(-1, 0, 1f))
        titleView = TextView(this).apply { setTextColor(android.graphics.Color.WHITE); textSize = 16f; gravity = Gravity.CENTER; setPadding(12, 8, 12, 8) }
        root.addView(titleView, LinearLayout.LayoutParams(-1, -2))
        val controls = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        fun button(label: String, action: () -> Unit) { controls.addView(Button(this).apply { text = label; setOnClickListener { action() } }) }
        button("⏮") { play(index - 1) }
        button(tr("إيقاف / تشغيل", "Play / Pause")) { mediaPlayer?.let { if (it.isPlaying) it.pause() else it.play() } }
        button("⏭") { play(index + 1) }
        button(tr("ترجمة", "Subtitles")) { showSubtitleMenu() }
        button(tr("خروج", "Exit")) { finish() }
        root.addView(controls, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)

        val options = ArrayList<String>().apply { add("--network-caching=${(store.bufferSeconds * 1000).coerceIn(5000, 120000)}") }
        val vlc = LibVLC(this, options)
        libVlc = vlc
        mediaPlayer = MediaPlayer(vlc).also { player ->
            player.vlcVout.setVideoView(video)
            player.vlcVout.attachViews()
        }
        play(index)
    }

    private fun play(next: Int) {
        if (queue.isEmpty()) return
        index = next.coerceIn(0, queue.lastIndex)
        val channel = queue[index]
        titleView.text = channel.name
        store.addHistory(channel)
        val vlc = libVlc ?: return
        val media = Media(vlc, android.net.Uri.parse(channel.url)).apply {
            addOption(":http-user-agent=${store.userAgent}")
            addOption(":network-caching=${(store.bufferSeconds * 1000).coerceIn(5000, 120000)}")
        }
        mediaPlayer?.media = media
        media.release()
        mediaPlayer?.play()
    }

    private fun showSubtitleMenu() {
        val player = mediaPlayer ?: return
        val labels = ArrayList<String>()
        val actions = ArrayList<() -> Unit>()
        labels += tr("إيقاف", "Off"); actions += { player.setSpuTrack(-1) }
        player.spuTracks?.filter { it.id != -1 }?.forEach { t ->
            labels += t.name; actions += { player.setSpuTrack(t.id) }
        }
        labels += tr("تحميل ترجمة من رابط", "Load subtitle from URL"); actions += { askUrl(false) }
        labels += tr("تحميل ترجمة من ملف", "Load subtitle from file"); actions += { pickTranslate = false; pickSubtitle.launch(arrayOf("*/*")) }
        labels += tr("ترجمة تلقائية من رابط", "Auto-translate from URL"); actions += { translateFlow(1) }
        labels += tr("ترجمة تلقائية من ملف", "Auto-translate from file"); actions += { translateFlow(2) }
        AlertDialog.Builder(this).setTitle(tr("الترجمة", "Subtitles"))
            .setItems(labels.toTypedArray()) { _, i -> actions[i]() }.show()
    }

    private fun askUrl(translate: Boolean) {
        val input = EditText(this).apply { hint = "URL (SRT / VTT)"; setSingleLine() }
        AlertDialog.Builder(this).setTitle(tr("رابط الترجمة", "Subtitle URL")).setView(input)
            .setPositiveButton(tr("تحميل", "Load")) { _, _ ->
                input.text.toString().trim().takeIf { it.isNotEmpty() }?.let { loadSubtitle(it, null, translate) }
            }
            .setNegativeButton(tr("إلغاء", "Cancel"), null).show()
    }

    private fun translateFlow(kind: Int) {
        val proceed = { if (kind == 1) askUrl(true) else { pickTranslate = true; pickSubtitle.launch(arrayOf("*/*")) } }
        if (store.translateConsent) proceed() else {
            AlertDialog.Builder(this).setTitle(tr("ترجمة تلقائية", "Auto-translation"))
                .setMessage(tr(
                    "سيتم إرسال نص الترجمة إلى خدمة MyMemory الخارجية لترجمته. الخدمة المجانية لها حصة يومية محدودة. هل توافق؟",
                    "The subtitle text will be sent to the external MyMemory service for translation. The free service has a limited daily quota. Continue?",
                ))
                .setPositiveButton(tr("موافق", "Agree")) { _, _ -> store.translateConsent = true; proceed() }
                .setNegativeButton(tr("إلغاء", "Cancel"), null).show()
        }
    }

    private fun loadSubtitle(url: String?, uri: Uri?, translate: Boolean) {
        lifecycleScope.launch {
            val name = queue.getOrNull(index)?.name.orEmpty()
            try {
                val target = if (translate) store.translateLang else null
                val r = SubtitleHelper.prepare(this@VlcPlayerActivity, url, uri, target, store.language == "ar") { msg ->
                    runOnUiThread { titleView.text = msg }
                }
                mediaPlayer?.addSlave(IMedia.Slave.Type.Subtitle, Uri.fromFile(r.file), true)
                titleView.text = r.note ?: tr("تمت إضافة الترجمة", "Subtitle added")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                titleView.text = e.message ?: tr("فشل تحميل الترجمة", "Subtitle failed")
            }
            delay(3000)
            titleView.text = name
        }
    }

    override fun onStop() { super.onStop(); mediaPlayer?.pause() }

    override fun onDestroy() {
        mediaPlayer?.let { it.stop(); it.vlcVout.detachViews(); it.release() }
        mediaPlayer = null
        libVlc?.release()
        libVlc = null
        super.onDestroy()
    }
}
