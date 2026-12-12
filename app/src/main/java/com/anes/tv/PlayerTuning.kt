package com.anes.tv

import android.content.Context
import androidx.media3.exoplayer.DefaultLoadControl

/**
 * ExoPlayer equivalent of the Flutter/MPV PlaybackTuning policy.
 * MPV's cache-secs is represented by ExoPlayer's maxBufferMs; cache-pause-wait
 * is represented by the playback/rebuffer start thresholds.
 */
internal object PlayerTuning {
    private const val MAX_LEVEL = 3

    data class BufferPlan(val waitSeconds: Int, val aheadSeconds: Int)

    data class Config(
        val minBufferMs: Int,
        val maxBufferMs: Int,
        val playbackMs: Int,
        val rebufferMs: Int,
        val targetBufferBytes: Int,
        val backBufferMs: Int,
    )

    fun constrained(context: Context, lite: Boolean): Boolean {
        val cores = Runtime.getRuntime().availableProcessors()
        return lite || cores in 1..2 || context.resources.configuration.smallestScreenWidthDp < 320
    }

    fun base(live: Boolean, prebufferSeconds: Int): BufferPlan {
        val pre = prebufferSeconds.coerceIn(0, 30)
        val wait = if (pre <= 0) 1 else if (live && pre > 4) 4 else pre
        val ahead = if (live) 30 else (pre * 3).coerceIn(30, 300)
        return BufferPlan(wait, ahead)
    }

    fun boosted(live: Boolean, prebufferSeconds: Int, level: Int): BufferPlan {
        val base = base(live, prebufferSeconds)
        val l = level.coerceIn(0, MAX_LEVEL)
        if (l == 0) return base
        return BufferPlan(
            (base.waitSeconds + l * 2).coerceIn(1, if (live) 10 else 20),
            (base.aheadSeconds + l * 15).coerceIn(30, if (live) 75 else 300),
        )
    }

    fun levelForStalls(stallsInLastThreeMinutes: Int): Int = when {
        stallsInLastThreeMinutes >= 6 -> 3
        stallsInLastThreeMinutes >= 4 -> 2
        stallsInLastThreeMinutes >= 2 -> 1
        else -> 0
    }

    fun decay(level: Int, calmForMinutes: Long): Int =
        if (level > 0 && calmForMinutes >= 4) level - 1 else level.coerceIn(0, MAX_LEVEL)

    fun config(
        context: Context,
        live: Boolean,
        prebufferSeconds: Int,
        cacheMb: Int,
        weakDevice: Boolean,
        adaptiveLevel: Int = 0,
    ): Config {
        val weak = constrained(context, weakDevice)
        val plan = boosted(live, prebufferSeconds, adaptiveLevel)
        // MPV's original Flutter config caps demuxer cache at 64 MB (32 MB on weak devices).
        val memoryMb = cacheMb.coerceIn(8, if (weak) 32 else 64)
        val maxMs = (plan.aheadSeconds * 1_000).coerceAtLeast(30_000)
        val minMs = minOf(maxMs, if (live) 15_000 else 30_000)
        val thresholdMs = (plan.waitSeconds * 1_000).coerceIn(1_000, maxMs)
        return Config(
            minBufferMs = minMs,
            maxBufferMs = maxMs,
            playbackMs = thresholdMs,
            rebufferMs = thresholdMs,
            targetBufferBytes = memoryMb * 1024 * 1024,
            backBufferMs = if (weak || live) 0 else 30_000,
        )
    }

    fun buildLoadControl(config: Config): DefaultLoadControl =
        DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                config.minBufferMs,
                config.maxBufferMs,
                config.playbackMs,
                config.rebufferMs,
            )
            .setTargetBufferBytes(config.targetBufferBytes)
            .setPrioritizeTimeOverSizeThresholds(false)
            .setBackBuffer(config.backBufferMs, true)
            .build()
}
