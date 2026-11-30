package app.lingpao.xingcheng

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class TripRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = openPrefs(appContext)
    private val lock = Any()
    private val http = OkHttpClient.Builder()
        .callTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
    private var cache: Pair<Long, HaSnapshot>? = null

    fun baseUrl(): String {
        val saved = synchronized(lock) { prefs.getString(KEY_URL, null) }?.trim().orEmpty()
        return saved.ifBlank { BuildConfig.DEFAULT_BASE_URL }
    }

    fun hasToken(): Boolean = token() != null

    fun isReady(): Boolean = baseUrl().isNotBlank() && hasToken()

    fun missingMessage(): String {
        val urlMissing = baseUrl().isBlank()
        val tokenMissing = !hasToken()
        return when {
            urlMissing && tokenMissing -> "请先在设置里填写 Home Assistant 地址和长期访问令牌。"
            tokenMissing -> "请先在设置里填写 Home Assistant 长期访问令牌。令牌只保存在这台手机上。"
            else -> "请先在设置里填写 Home Assistant 地址。"
        }
    }

    fun save(url: String, token: String) {
        val normalized = normalizeBaseUrl(url)
        synchronized(lock) {
            val editor = prefs.edit().putString(KEY_URL, normalized)
            val trimmed = token.trim()
            if (trimmed.isNotEmpty()) editor.putString(KEY_TOKEN, trimmed)
            editor.commit()
        }
        cache = null
    }

    fun clearToken() {
        synchronized(lock) { prefs.edit().remove(KEY_TOKEN).commit() }
        cache = null
    }

    fun home(): Pair<Summary, List<TripRow>> {
        val snapshot = load(force = true)
        return mapSummary(snapshot) to mapTrips(snapshot)
    }

    fun detail(id: String): Pair<TripDetail, Track?> {
        val snapshot = load(force = false)
        val detail = mapDetail(snapshot, id)
        val track = if (detail.hasTrack) mapTrack(snapshot) else null
        return detail to track
    }

    fun checkConnection(): String {
        val summary = mapSummary(load(force = true))
        val km = summary.todayKm?.let { trimNumber(it) } ?: "—"
        return "已连上 Home Assistant，今日 $km km"
    }

    private fun load(force: Boolean): HaSnapshot {
        if (!isReady()) throw ApiException(missingMessage())
        val now = System.currentTimeMillis()
        val cached = cache
        if (!force && cached != null && now - cached.first < CACHE_MS) return cached.second
        val snapshot = HaSnapshot(
            stats = fetch(ENTITY_STATS),
            latest = fetch(ENTITY_LATEST),
            track = fetch(ENTITY_TRACK),
        )
        cache = System.currentTimeMillis() to snapshot
        return snapshot
    }

    private fun fetch(entityId: String): JSONObject {
        val secret = token() ?: throw ApiException(missingMessage())
        val url = baseUrl().trimEnd('/') + "/api/states/" + entityId
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $secret")
            .header("Accept", "application/json")
            .get()
            .build()
        return try {
            http.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                when (response.code) {
                    200 -> JSONObject(text.ifBlank { "{}" })
                    401 -> throw ApiException("Home Assistant 拒绝了长期访问令牌")
                    404 -> throw ApiException("Home Assistant 里没有实体 $entityId")
                    else -> throw ApiException("读取 Home Assistant 失败（HTTP ${response.code}）")
                }
            }
        } catch (error: ApiException) {
            throw error
        } catch (_: org.json.JSONException) {
            throw ApiException("Home Assistant 返回了无法识别的内容")
        } catch (_: Exception) {
            throw ApiException("没有连上 Home Assistant。请检查地址，或确认服务已启动。")
        }
    }

    private fun token(): String? = synchronized(lock) {
        prefs.getString(KEY_TOKEN, null)?.trim()?.ifBlank { null }
    }

    companion object {
        private const val KEY_URL = "ha_base_url"
        private const val KEY_TOKEN = "ha_token"
        private const val CACHE_MS = 15_000L

        fun normalizeBaseUrl(raw: String): String {
            var url = raw.trim().trimEnd('/')
            if (url.endsWith("/api")) url = url.removeSuffix("/api")
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                throw ApiException("地址需要以 http:// 或 https:// 开头")
            }
            return url
        }

        private fun openPrefs(context: Context): SharedPreferences {
            return try {
                val masterKey = MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    context,
                    "lingpao_ha",
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
                )
            } catch (_: Exception) {
                context.getSharedPreferences("lingpao_ha_private", Context.MODE_PRIVATE)
            }
        }
    }
}
