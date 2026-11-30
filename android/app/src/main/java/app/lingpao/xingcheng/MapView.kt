package app.lingpao.xingcheng

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import org.json.JSONObject

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TrackMap(points: List<TrackPoint>, modifier: Modifier = Modifier) {
    val payload = pointsJson(points)
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                setBackgroundColor(0xFF1A2118.toInt())
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.loadsImagesAutomatically = true
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                settings.userAgentString = "LingpaoTrips/0.1 (Android; personal trip viewer)"
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        evaluateJavascript("showTrack($payload)", null)
                    }
                }
                loadUrl("file:///android_asset/map/index.html")
            }
        },
        update = { webView ->
            webView.evaluateJavascript("showTrack($payload)", null)
        },
        onRelease = { webView -> webView.destroy() },
    )
}

private fun pointsJson(points: List<TrackPoint>): String {
    val array = JSONArray()
    points.forEach { point ->
        array.put(
            JSONObject()
                .put("lat", point.lat)
                .put("lon", point.lon),
        )
    }
    return array.toString()
}
