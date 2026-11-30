package app.lingpao.xingcheng

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class TripRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("lingpao", Context.MODE_PRIVATE)
    private val http = OkHttpClient.Builder()
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    fun baseUrl(): String {
        val saved = prefs.getString(KEY_URL, null)?.trim().orEmpty()
        return saved.ifBlank { BuildConfig.DEFAULT_BASE_URL }
    }

    fun saveBaseUrl(raw: String) {
        prefs.edit().putString(KEY_URL, normalizeBaseUrl(raw)).commit()
    }

    fun summary(refresh: Boolean): Summary = parseSummary(get("/api/summary", refresh))

    fun trips(refresh: Boolean): List<TripRow> = parseTrips(get("/api/trips", refresh))

    fun trip(id: String): TripDetail = parseDetail(get("/api/trips/${android.net.Uri.encode(id)}", false))

    fun track(): Track = parseTrack(get("/api/trips/latest/track", false))

    fun checkConnection(): String {
        getRaw("/api/health")
        return try {
            val summary = summary(refresh = true)
            val km = summary.todayKm?.let { trimNumber(it) } ?: "—"
            "已连上后端，今日 ${km} km"
        } catch (error: ApiException) {
            "后端在线，但读行程失败：${error.message}"
        }
    }

    private fun get(path: String, refresh: Boolean): JSONObject {
        val suffix = if (refresh) "?refresh=true" else ""
        return JSONObject(getRaw(path + suffix))
    }

    private fun getRaw(path: String): String {
        val request = Request.Builder().url(endpoint(path)).get().build()
        return try {
            http.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = runCatching { JSONObject(text).optString("detail") }.getOrDefault("")
                    throw ApiException(detail.ifBlank { "后端返回 HTTP ${response.code}" })
                }
                text.ifBlank { "{}" }
            }
        } catch (error: ApiException) {
            throw error
        } catch (_: Exception) {
            throw ApiException("没有连上后端。请检查地址，或确认服务已启动。")
        }
    }

    private fun endpoint(path: String): String = baseUrl().trimEnd('/') + path

    companion object {
        private const val KEY_URL = "base_url"

        fun normalizeBaseUrl(raw: String): String {
            var url = raw.trim().trimEnd('/')
            if (url.endsWith("/api")) url = url.removeSuffix("/api")
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                throw ApiException("地址需要以 http:// 或 https:// 开头")
            }
            return url
        }
    }
}
