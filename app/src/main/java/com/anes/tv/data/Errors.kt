package com.anes.tv.data

import android.content.Context
import androidx.annotation.StringRes
import com.anes.tv.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.json.JSONException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** An error whose message is a localized string resource, safe to show to the user. */
class UserError(@StringRes val res: Int, val arg: String? = null) : Exception()

/** A temporary HTTP failure (429, 5xx...): [withRetry] tries again, then the status is shown to the user. */
class HttpStatusException(val code: Int, val retryAfterMs: Long = 0L) : IOException("HTTP $code")

/** An error carrying an already-localized message that is safe to show as is. */
class MessageError(message: String) : IllegalStateException(message)

fun Throwable.userMessage(ctx: Context): String = when (this) {
    is UserError -> if (arg != null) ctx.getString(res, arg) else ctx.getString(res)
    is MessageError -> message ?: ctx.getString(R.string.err_generic)
    is HttpStatusException -> ctx.getString(R.string.err_http, code.toString())
    is SocketTimeoutException -> ctx.getString(R.string.err_timeout)
    is UnknownHostException -> ctx.getString(R.string.err_network)
    is JSONException -> ctx.getString(R.string.err_invalid_response)
    is IOException -> ctx.getString(R.string.err_network)
    else -> ctx.getString(R.string.err_generic)
}

/** Retries transient network failures; never retries [UserError] (auth, HTTP status, ...). */
suspend fun <T> withRetry(tries: Int = 3, block: suspend () -> T): T {
    var attempt = 0
    while (true) {
        try {
            return block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: UserError) {
            throw e
        } catch (e: IOException) {
            attempt++
            if (attempt >= tries) throw e
            delay(maxOf(500L * attempt, (e as? HttpStatusException)?.retryAfterMs ?: 0L).coerceAtMost(6_000L))
        }
    }
}
