package app.lingpao.xingcheng

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

internal fun websocketUrl(baseUrl: String): String {
    var trimmed = baseUrl.trim().trimEnd('/')
    if (trimmed.endsWith("/api")) trimmed = trimmed.removeSuffix("/api")
    val ws = when {
        trimmed.startsWith("https://") -> "wss://" + trimmed.removePrefix("https://")
        trimmed.startsWith("http://") -> "ws://" + trimmed.removePrefix("http://")
        else -> throw ApiException("地址需要以 http:// 或 https:// 开头")
    }
    return "$ws/api/websocket"
}

/**
 * One short Home Assistant WebSocket session: auth, then numbered commands.
 * Message bodies are not logged; they can contain the token and trip coordinates.
 */
internal class HaSocket(private val http: OkHttpClient) {
    fun <T> use(baseUrl: String, token: String, block: (Session) -> T): T {
        val inbox = LinkedBlockingQueue<Msg>()
        val failed = AtomicBoolean(false)
        val request = Request.Builder().url(websocketUrl(baseUrl)).build()
        val socket = http.newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                val parsed = runCatching { JSONObject(text) }.getOrNull() ?: return
                inbox.offer(Msg.Json(parsed))
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                failed.set(true)
                inbox.offer(Msg.Closed)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                inbox.offer(Msg.Closed)
            }
        })
        return try {
            val hello = next(inbox, failed, 15_000)
            if (hello.optString("type") != "auth_required") {
                throw ApiException("无法登录 Home Assistant。请检查地址和长期访问令牌。")
            }
            val auth = JSONObject().put("type", "auth").put("access_token", token)
            if (!socket.send(auth.toString())) {
                throw ApiException("没有连上 Home Assistant。请检查地址，或确认服务已启动。")
            }
            val reply = next(inbox, failed, 15_000)
            when (reply.optString("type")) {
                "auth_ok" -> Unit
                else -> throw ApiException("无法登录 Home Assistant。请检查地址和长期访问令牌。")
            }
            block(Session(socket, inbox, failed))
        } catch (error: ApiException) {
            throw error
        } catch (_: Exception) {
            throw ApiException("没有连上 Home Assistant。请检查地址，或确认服务已启动。")
        } finally {
            socket.close(1000, null)
        }
    }

    class Session internal constructor(
        private val socket: WebSocket,
        private val inbox: LinkedBlockingQueue<Msg>,
        private val failed: AtomicBoolean,
    ) {
        private val ids = AtomicInteger(0)

        fun listTrips(): JSONObject = command(
            JSONObject()
                .put("type", "leapmotor/trips/list")
                .put("limit", 30)
                .put("days", 30),
        )

        fun tripTrack(tripId: String): JSONObject = command(
            JSONObject()
                .put("type", "leapmotor/trips/track")
                .put("trip_id", tripId)
                .put("max_points", 2000),
        )

        private fun command(payload: JSONObject): JSONObject {
            val id = ids.incrementAndGet()
            payload.put("id", id)
            if (!socket.send(payload.toString())) {
                throw ApiException("没有连上 Home Assistant。请检查地址，或确认服务已启动。")
            }
            val deadline = System.currentTimeMillis() + 20_000
            while (true) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0) throw ApiException("Home Assistant 没有响应。")
                val message = next(inbox, failed, remaining)
                if (message.optString("type") == "event") continue
                if (message.optInt("id", -1) != id) continue
                if (message.optBoolean("success") && message.optString("type") == "result") {
                    return message.optJSONObject("result") ?: JSONObject()
                }
                throw ApiException("读取行程失败。请检查地址和长期访问令牌。")
            }
        }
    }
}

internal sealed class Msg {
    data class Json(val value: JSONObject) : Msg()
    data object Closed : Msg()
}

private fun next(inbox: LinkedBlockingQueue<Msg>, failed: AtomicBoolean, timeoutMs: Long): JSONObject {
    val message = inbox.poll(timeoutMs.coerceAtLeast(1), TimeUnit.MILLISECONDS)
        ?: throw ApiException(
            if (failed.get()) "没有连上 Home Assistant。请检查地址，或确认服务已启动。"
            else "Home Assistant 没有响应。",
        )
    return when (message) {
        Msg.Closed -> throw ApiException("没有连上 Home Assistant。请检查地址，或确认服务已启动。")
        is Msg.Json -> message.value
    }
}
