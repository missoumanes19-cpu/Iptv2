package com.anes.tv

import android.os.Bundle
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
        button("إيقاف / تشغيل") { mediaPlayer?.let { if (it.isPlaying) it.pause() else it.play() } }
        button("⏭") { play(index + 1) }
        button("خروج") { finish() }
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

    override fun onStop() { super.onStop(); mediaPlayer?.pause() }

    override fun onDestroy() {
        mediaPlayer?.let { it.stop(); it.vlcVout.detachViews(); it.release() }
        mediaPlayer = null
        libVlc?.release()
        libVlc = null
        super.onDestroy()
    }
}
