package com.auraplayer.data.repository

import android.content.Context
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

data class ArtistStat(
    val artistName: String,
    val playMinutes: Int
)

/**
 * Gestor de Estadísticas y Métricas Musicales en Tiempo Real (DaVE Insights).
 * Mide minutos reproducidos diarios, hora pico de escucha y artistas más sonados.
 */
class PlaybackStatsManager(context: Context) {

    private val prefs = context.getSharedPreferences("dave_insights_store", Context.MODE_PRIVATE)
    private var cachedYearMonthDay: Int = -1
    private var cachedDayStamp: String = ""

    private fun dayStamp(calendar: Calendar): String {
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH)
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        val stampKey = year * 10_000 + (month + 1) * 100 + day
        if (stampKey != cachedYearMonthDay || cachedDayStamp.isEmpty()) {
            cachedYearMonthDay = stampKey
            cachedDayStamp = String.format(Locale.US, "%04d%02d%02d", year, month + 1, day)
        }
        return cachedDayStamp
    }

    private fun getTodayKey(calendar: Calendar = Calendar.getInstance()): String =
        "secs_${dayStamp(calendar)}"

    /**
     * Registra segundos de reproducción activa para una pista y artista.
     * Agrupa las cuatro métricas en una sola edición asíncrona y reutiliza la fecha/hora
     * para no crear SimpleDateFormat en cada tick de reproducción.
     */
    @Synchronized
    fun recordListeningTime(artist: String, seconds: Int) {
        if (seconds <= 0) return

        val calendar = Calendar.getInstance()
        val todayKey = getTodayKey(calendar)
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val hourKey = "hour_$hour"
        val cleanArtist = artist.trim().ifEmpty { "Desconocido" }
        val artistKey = "artist_$cleanArtist"

        val editor = prefs.edit()
        editor.putInt(todayKey, prefs.getInt(todayKey, 0) + seconds)
        editor.putInt("total_secs_all_time", prefs.getInt("total_secs_all_time", 0) + seconds)
        editor.putInt(hourKey, prefs.getInt(hourKey, 0) + seconds)
        editor.putInt(artistKey, prefs.getInt(artistKey, 0) + seconds)
        editor.apply()
    }

    fun getTodayListeningMinutes(): Int {
        val todayKey = getTodayKey()
        return (prefs.getInt(todayKey, 0) / 60)
    }

    fun getTotalListeningHours(): Float {
        return (prefs.getInt("total_secs_all_time", 0) / 3600f)
    }

    /**
     * Retorna la hora pico de escucha más activa del usuario (formato "20:00 - 21:00")
     */
    fun getPeakListeningHour(): String {
        var maxHour = 20
        var maxSecs = -1
        for (h in 0..23) {
            val secs = prefs.getInt("hour_$h", 0)
            if (secs > maxSecs) {
                maxSecs = secs
                maxHour = h
            }
        }
        val endHour = (maxHour + 1) % 24
        return String.format(Locale.US, "%02d:00 - %02d:00", maxHour, endHour)
    }

    /**
     * Retorna el top de artistas más escuchados
     */
    fun getTopArtists(limit: Int = 5): List<ArtistStat> {
        val all = prefs.all
        val list = mutableListOf<ArtistStat>()
        all.forEach { (k, v) ->
            if (k.startsWith("artist_") && v is Int) {
                val artistName = k.removePrefix("artist_")
                val minutes = v / 60
                if (minutes > 0) {
                    list.add(ArtistStat(artistName, minutes))
                }
            }
        }
        return list.sortedByDescending { it.playMinutes }.take(limit)
    }

    companion object {
        @Volatile
        private var instance: PlaybackStatsManager? = null

        fun getInstance(context: Context): PlaybackStatsManager {
            return instance ?: synchronized(this) {
                instance ?: PlaybackStatsManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
