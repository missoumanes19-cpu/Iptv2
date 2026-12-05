package com.anes.tv

import android.content.Context
import android.content.Intent
import com.anes.tv.data.Channel

/** In-process hand-off of the playlist to [PlayerActivity] (lists can be too large for an Intent). */
object PlaybackQueue {
    @Volatile var items: List<Channel> = emptyList()
    @Volatile var index: Int = 0
}

fun startPlayback(ctx: Context, items: List<Channel>, index: Int) {
    if (items.isEmpty()) return
    PlaybackQueue.items = items
    PlaybackQueue.index = index.coerceIn(0, items.lastIndex)
    val target = if (com.anes.tv.data.Store(ctx).playerEngine == "LIBVLC") VlcPlayerActivity::class.java else PlayerActivity::class.java
    ctx.startActivity(Intent(ctx, target))
}
