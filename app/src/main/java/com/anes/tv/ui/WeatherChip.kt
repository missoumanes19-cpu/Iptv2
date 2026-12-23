package com.anes.tv.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anes.tv.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private data class City(val name: String, val detail: String, val lat: Double, val lon: Double)

private val weatherHttp = OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()

private fun getJson(url: okhttp3.HttpUrl): JSONObject =
    weatherHttp.newCall(Request.Builder().url(url).build()).execute().use {
        check(it.isSuccessful) { "HTTP ${it.code}" }
        JSONObject(it.body!!.string())
    }

private fun findCities(query: String, language: String): List<City> {
    val url = "https://geocoding-api.open-meteo.com/v1/search".toHttpUrl().newBuilder()
        .addQueryParameter("name", query).addQueryParameter("count", "6").addQueryParameter("language", language).build()
    val results = getJson(url).optJSONArray("results") ?: return emptyList()
    return (0 until results.length()).map { i ->
        val o = results.getJSONObject(i)
        City(o.getString("name"), listOf(o.optString("admin1"), o.optString("country")).filter { it.isNotBlank() }.joinToString("، "),
            o.getDouble("latitude"), o.getDouble("longitude"))
    }
}

/** Temperature and a symbol for the current conditions. */
private fun currentWeather(city: City): String {
    val url = "https://api.open-meteo.com/v1/forecast".toHttpUrl().newBuilder()
        .addQueryParameter("latitude", city.lat.toString()).addQueryParameter("longitude", city.lon.toString())
        .addQueryParameter("current", "temperature_2m,weather_code,is_day").build()
    val now = getJson(url).getJSONObject("current")
    val symbol = when (now.getInt("weather_code")) {
        0, 1 -> if (now.optInt("is_day", 1) == 1) "☀️" else "🌙"
        2 -> "⛅"
        3 -> "☁️"
        45, 48 -> "🌫️"
        in 71..77, 85, 86 -> "❄️"
        in 95..99 -> "⛈️"
        else -> "🌧️"
    }
    return "$symbol ${now.getDouble("temperature_2m").roundToInt()}°"
}

/** Weather in the home header. The person picks the city once; no location permission is used. */
@Composable
internal fun WeatherChip() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("weather", Context.MODE_PRIVATE) }
    val ar = remember { Store(ctx).language == "ar" }
    var city by remember {
        mutableStateOf(prefs.getString("name", null)?.let {
            City(it, "", prefs.getString("lat", "0")!!.toDouble(), prefs.getString("lon", "0")!!.toDouble())
        })
    }
    var weather by remember { mutableStateOf("") }
    var choosing by remember { mutableStateOf(false) }

    LaunchedEffect(city) {
        val c = city ?: return@LaunchedEffect
        weather = ""
        while (true) {
            runCatching { withContext(Dispatchers.IO) { currentWeather(c) } }.onSuccess { weather = it }
            delay(30 * 60_000L)
        }
    }

    var time by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val format = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
        while (true) {
            format.timeZone = java.util.TimeZone.getDefault()
            time = format.format(java.util.Date())
            delay(5_000)
        }
    }
    Text(time, color = Color.White, fontSize = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, maxLines = 1)

    TvCard({ choosing = true }, Modifier.height(46.dp).widthIn(max = 190.dp), shape = RoundedCornerShape(23.dp)) {
        Row(
            Modifier.align(Alignment.Center).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val c = city
            if (c == null) Text(if (ar) "🌤️ الطقس" else "🌤️ Weather", color = Color.White, fontSize = 14.sp)
            else {
                Text(weather.ifEmpty { "…" }, color = Color.White, fontSize = 15.sp, maxLines = 1)
                Text(c.name, color = Color.White.copy(alpha = .72f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

    if (choosing) {
        var query by remember { mutableStateOf("") }
        var results by remember { mutableStateOf<List<City>>(emptyList()) }
        var message by remember { mutableStateOf("") }
        val scope = rememberCoroutineScope()
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text(if (ar) "مدينة الطقس" else "Weather city") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(query, { query = it }, singleLine = true, label = { Text(if (ar) "اسم المدينة" else "City name") })
                    TextButton(enabled = query.isNotBlank(), onClick = {
                        scope.launch {
                            message = "…"
                            runCatching { withContext(Dispatchers.IO) { findCities(query.trim(), if (ar) "ar" else "en") } }
                                .onSuccess { results = it; message = if (it.isEmpty()) (if (ar) "لا توجد نتائج" else "No results") else "" }
                                .onFailure { message = if (ar) "تعذر الاتصال" else "Connection failed" }
                        }
                    }) { Text(if (ar) "بحث" else "Search") }
                    if (message.isNotEmpty()) Text(message)
                    results.forEach { r ->
                        TextButton(onClick = {
                            prefs.edit().putString("name", r.name).putString("lat", r.lat.toString()).putString("lon", r.lon.toString()).apply()
                            city = r
                            choosing = false
                        }) { Text("${r.name} — ${r.detail}") }
                    }
                    Text("Open-Meteo.com", fontSize = 11.sp)
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { choosing = false }) { Text(if (ar) "إغلاق" else "Close") } },
        )
    }
}
