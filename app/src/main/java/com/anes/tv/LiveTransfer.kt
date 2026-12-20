package com.anes.tv

import android.os.Handler
import android.os.Looper
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.anes.tv.data.Channel
import com.anes.tv.data.Kind

/** Main-thread ownership transfer. The preview may be disposed before PlayerActivity is created. */
internal object LiveTransfer {
    const val EXTRA = "com.anes.tv.LIVE_TRANSFER"
    private val handler = Handler(Looper.getMainLooper())
    private var nextId = 0L
    private var preview: Session? = null
    private val pending = mutableMapOf<Long, Session>()

    class Session(val engine: ExoPlayer) {
        var url: String? = null
        var transferred = false
    }

    private var returning: Session? = null
    private var select: ((Channel) -> Boolean)? = null
    val returnGeneration = androidx.compose.runtime.mutableIntStateOf(0)

    fun listen(callback: (Channel) -> Boolean): () -> Unit {
        select = callback
        return { if (select === callback) select = null }
    }

    private fun usable(engine: ExoPlayer) = engine.playWhenReady && engine.playerError == null &&
        (engine.playbackState == Player.STATE_READY || engine.playbackState == Player.STATE_BUFFERING)

    fun returnToPreview(channel: Channel, engine: ExoPlayer): Boolean {
        if (channel.kind != Kind.LIVE || !usable(engine) || select?.invoke(channel) != true) return false
        returning?.engine?.release()
        val session = Session(engine).also { it.url = channel.url }
        returning = session
        returnGeneration.intValue++
        // If the home screen disappears during the transition, do not keep playing in the background.
        handler.postDelayed({
            if (returning === session) {
                returning = null
                session.engine.release()
            }
        }, 2500L)
        return true
    }

    fun reclaim(channel: Channel): Session? {
        val session = returning ?: return null
        returning = null
        if (channel.kind == Kind.LIVE && session.url == channel.url && usable(session.engine)) return session
        session.engine.release()
        return null
    }

    fun register(session: Session) { preview = session }

    fun dispose(session: Session) {
        if (preview === session) preview = null
        if (!session.transferred) session.engine.release()
    }

    fun reserve(channel: Channel): Long {
        val session = preview ?: return 0L
        val engine = session.engine
        if (channel.kind != Kind.LIVE || session.url != channel.url || !usable(engine)) return 0L
        preview = null
        session.transferred = true
        val id = ++nextId
        pending[id] = session
        handler.postDelayed({ pending.remove(id)?.engine?.release() }, 10000L)
        return id
    }

    fun cancel(id: Long) {
        val session = pending.remove(id) ?: return
        session.transferred = false
        preview = session
    }

    fun take(id: Long, channel: Channel): ExoPlayer? {
        val session = pending.remove(id) ?: return null
        val engine = session.engine
        if (channel.kind != Kind.LIVE || channel.url != session.url || engine.playerError != null ||
            engine.playbackState == Player.STATE_IDLE || engine.playbackState == Player.STATE_ENDED) {
            engine.release()
            return null
        }
        return engine
    }
}
