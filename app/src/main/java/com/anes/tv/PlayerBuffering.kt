package com.anes.tv

import androidx.media3.exoplayer.DefaultLoadControl
import com.anes.tv.data.Store

/** One buffering policy for the preview and the full-screen player, which can share an engine. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
fun playerLoadControl(store: Store): DefaultLoadControl {
    val bufferMs = store.bufferSeconds.coerceIn(5, 120) * 1000
    val preMs = store.prebufferSeconds.coerceIn(0, 30) * 1000
    val minMs = maxOf(bufferMs, preMs, 6000)
    val cacheMb = if (store.weakDevice) minOf(store.cacheMb, 32) else store.cacheMb
    return DefaultLoadControl.Builder()
        .setBufferDurationsMs(minMs, maxOf(bufferMs * 2, minMs), maxOf(3000, preMs), maxOf(6000, preMs))
        .setTargetBufferBytes(cacheMb.coerceIn(8, 512) * 1024 * 1024)
        .setPrioritizeTimeOverSizeThresholds(false)
        .build()
}
