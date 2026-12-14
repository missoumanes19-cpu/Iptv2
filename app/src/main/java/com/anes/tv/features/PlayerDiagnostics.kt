package com.anes.tv.features

import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.util.concurrent.TimeUnit

data class PlaybackDiagnosis(val internet: Boolean, val hostReachable: Boolean?, val suggestion: String)

class PlayerDiagnostics {
    fun diagnose(streamUrl: String): PlaybackDiagnosis {
        val internet = try { InetAddress.getByName("1.1.1.1").isReachable(1800) } catch (ignored: Exception) { false }
        val host = try { java.net.URL(streamUrl).host.takeIf { it.isNotBlank() } } catch (ignored: Exception) { null }
        val reachable = host?.let { try { InetAddress.getByName(it).isReachable(1800) } catch (ignored: Exception) { false } }
        val suggestion = when {
            !internet -> "تحقق من اتصال الإنترنت أو DNS"
            reachable == false -> "تعذر الوصول إلى خادم البث؛ تحقق من الرابط أو حالة الخادم"
            else -> "تحقق من صلاحية الاشتراك ونوع الرابط والترميز ومسارات الصوت"
        }
        return PlaybackDiagnosis(internet, reachable, suggestion)
    }
}
