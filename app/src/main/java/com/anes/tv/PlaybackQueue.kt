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
    if (com.anes.tv.data.Store(ctx).playerEngine == "VLC") {
        ctx.startActivity(Intent(ctx, VlcPlayerActivity::class.java))
        return
    }
    val transfer = LiveTransfer.reserve(items[PlaybackQueue.index])
    try {
        ctx.startActivity(Intent(ctx, PlayerActivity::class.java).putExtra(LiveTransfer.EXTRA, transfer))
    } catch (e: RuntimeException) {
        LiveTransfer.cancel(transfer)
        throw e
    }
}
