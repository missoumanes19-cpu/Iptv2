package com.anes.tv

import android.content.Context
import android.content.Intent
import com.anes.tv.data.Channel

/** In-process hand-off of the playlist to [PlayerActivity] (lists can be too large for an Intent). */
object PlaybackQueue {
    @Volatile var items: List<Channel> = emptyList()
    @Volatile var index: Int = 0
    /** Subtitle files to attach when the next (offline) item starts. */
    @Volatile var pendingSubtitles: List<String> = emptyList()
}

fun startPlayback(ctx: Context, items: List<Channel>, index: Int) {
    if (items.isEmpty()) return
    PlaybackQueue.items = items
    PlaybackQueue.index = index.coerceIn(0, items.lastIndex)
    val engine = com.anes.tv.data.Store(ctx).playerEngine
    if ((engine == "MX" || engine == "ASK") && openExternal(ctx, items[PlaybackQueue.index], engine)) return
    val transfer = LiveTransfer.reserve(items[PlaybackQueue.index])
    try {
        ctx.startActivity(Intent(ctx, PlayerActivity::class.java).putExtra(LiveTransfer.EXTRA, transfer))
    } catch (e: RuntimeException) {
        LiveTransfer.cancel(transfer)
        throw e
    }
}

/** Opens the stream in MX Player (or a chooser). Returns false so the caller can fall back to the built-in player. */
private fun openExternal(ctx: Context, ch: Channel, engine: String): Boolean {
    // Stalker links are requested at play time by the built-in player.
    if (com.anes.tv.features.StalkerLinks.isPending(ch.url)) return false
    fun view(pkg: String?) = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(android.net.Uri.parse(ch.url), "video/*")
        putExtra("title", ch.name)
        if (pkg != null) setPackage(pkg)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (engine == "MX") {
        for (pkg in listOf("com.mxtech.videoplayer.pro", "com.mxtech.videoplayer.ad")) {
            try { ctx.startActivity(view(pkg)); return true } catch (_: Exception) { }
        }
        return false
    }
    return try { ctx.startActivity(Intent.createChooser(view(null), ch.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (_: Exception) { false }
}
