package com.myworld.planet.globe

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat
import com.myworld.planet.data.EventType
import com.myworld.planet.data.GlobeMarker
import com.myworld.planet.ui.theme.MarkerLife
import com.myworld.planet.ui.theme.MarkerMemory
import com.myworld.planet.ui.theme.MarkerOther
import com.myworld.planet.ui.theme.MarkerSpend
import com.myworld.planet.ui.theme.MarkerTravel
import org.json.JSONArray
import org.json.JSONObject

internal const val GLOBE_URL = "https://appassets.androidplatform.net/assets/globe/index.html"

/**
 * 地球 WebView 的持有者：页面只在首次进入星球页时加载，之后跨标签保留。
 * 不可见或应用切后台时只暂停渲染，避免每次切回都重新加载贴图（约 1 秒的卡顿）。
 */
@SuppressLint("SetJavaScriptEnabled")
class GlobeWebViewHolder(
    context: Context,
    private val lifecycle: Lifecycle? = null,
) {
    interface Listener {
        fun onMarkerClick(id: String)
        fun onError(message: String)
        fun onReady()
    }

    private var listener: Listener? = null
    private var leaseToken: Any? = null

    @Volatile
    var pageReady: Boolean = false
        private set

    private val allowedIds = mutableSetOf<String>()
    private var visible = false
    private var appActive = true

    private val assetLoader = WebViewAssetLoader.Builder()
        .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
        .build()

    val webView: WebView? = runCatching {
        WebView(context).apply {
        setBackgroundColor(Color.TRANSPARENT)
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = false
            allowFileAccess = false
            allowContentAccess = false
            cacheMode = WebSettings.LOAD_NO_CACHE
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = true
        }
        isHorizontalScrollBarEnabled = false
        isVerticalScrollBarEnabled = false
        webViewClient = object : WebViewClientCompat() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest,
            ): WebResourceResponse? = assetLoader.shouldInterceptRequest(request.url)

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest,
            ): Boolean = !request.url.toString().startsWith("https://appassets.androidplatform.net/")
        }
        webChromeClient = object : android.webkit.WebChromeClient() {
            override fun onConsoleMessage(message: android.webkit.ConsoleMessage): Boolean {
                android.util.Log.i(
                    "MyWorldGlobe",
                    "${message.messageLevel()} ${message.sourceId()}:${message.lineNumber()} ${message.message()}",
                )
                return true
            }
        }
        addJavascriptInterface(
            GlobeBridge(
                onMarker = { id ->
                    if (allowedIds.contains(id)) listener?.onMarkerClick(id)
                },
                onError = { message -> listener?.onError(message.take(200)) },
                ready = { notifyReady() },
            ),
            "Android",
        )
        loadUrl(GLOBE_URL)
        }
    }.getOrNull()

    // 必须在 webView 初始化完成后再注册：Lifecycle 会立刻回调当前状态。
    private val lifecycleObserver: LifecycleEventObserver? = lifecycle?.let { owner ->
        LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    appActive = false
                    applyPaused()
                }
                Lifecycle.Event.ON_RESUME -> {
                    appActive = true
                    applyPaused()
                }
                else -> Unit
            }
        }.also { owner.addObserver(it) }
    }

    fun setMarkers(markers: List<GlobeMarker>) {
        allowedIds.clear()
        markers.forEach { allowedIds += it.eventId }
        webView?.evaluateJavascript("window.setMarkers(${markersToJson(markers)});", null)
    }

    fun setAutoRotate(enabled: Boolean) {
        webView?.evaluateJavascript(
            "window.setAutoRotate && window.setAutoRotate($enabled);",
            null,
        )
    }

    fun focusMarker(id: String) {
        if (id.isBlank()) return
        webView?.evaluateJavascript(
            "window.focusMarker && window.focusMarker(${JSONObject.quote(id)});",
            null,
        )
    }

    /**
     * 星球页“租约”：退出动画期间旧页面与新页面会短暂同时存在，
     * 用租约避免旧页面销毁时把新页面的监听和渲染状态清掉。
     */
    fun acquire(listener: Listener): Any {
        val token = Any()
        leaseToken = token
        this.listener = listener
        visible = true
        applyPaused()
        return token
    }

    fun release(token: Any) {
        if (leaseToken !== token) return
        leaseToken = null
        listener = null
        visible = false
        applyPaused()
    }

    private fun applyPaused() {
        webView?.evaluateJavascript(
            "window.setPaused && window.setPaused(${!visible || !appActive});",
            null,
        )
    }

    private fun notifyReady() {
        pageReady = true
        listener?.onReady()
    }

    fun destroy() {
        leaseToken = null
        listener = null
        lifecycleObserver?.let { lifecycle?.removeObserver(it) }
        webView?.let { view ->
            runCatching {
                view.removeJavascriptInterface("Android")
                view.stopLoading()
                view.loadUrl("about:blank")
                view.destroy()
            }
        }
    }

    private class GlobeBridge(
        private val onMarker: (String) -> Unit,
        private val onError: (String) -> Unit,
        private val ready: () -> Unit,
    ) {
        private val mainHandler = Handler(Looper.getMainLooper())

        @JavascriptInterface
        fun onMarkerClick(id: String?) {
            if (id.isNullOrBlank() || id.length > 64) return
            mainHandler.post { onMarker(id) }
        }

        @JavascriptInterface
        fun onError(message: String?) {
            mainHandler.post { onError(message?.take(200) ?: "地球渲染失败") }
        }

        @JavascriptInterface
        fun onReady() {
            mainHandler.post { ready() }
        }
    }
}

/** 懒创建 + 跨标签保留；由根组合在销毁时统一释放。 */
class GlobeWebViewProvider(private val appContext: Context, private val lifecycle: Lifecycle) {
    private var holder: GlobeWebViewHolder? = null

    fun get(): GlobeWebViewHolder =
        holder ?: GlobeWebViewHolder(appContext, lifecycle).also { holder = it }

    fun destroy() {
        holder?.destroy()
        holder = null
    }
}

private fun markersToJson(markers: List<GlobeMarker>): String {
    val array = JSONArray()
    markers.forEach { marker ->
        array.put(
            JSONObject().apply {
                put("id", marker.eventId)
                put("lat", marker.latitude)
                put("lon", marker.longitude)
                put("color", colorFor(marker.category))
                put("count", marker.count)
                put("label", marker.label)
                put("sample", marker.isSample)
            },
        )
    }
    return array.toString()
}

private fun colorFor(category: String): String {
    val color = when (EventType.fromKey(category)) {
        EventType.TRAVEL -> MarkerTravel
        EventType.SHOPPING -> MarkerSpend
        EventType.LIFE -> MarkerLife
        EventType.COMPETITION -> MarkerMemory
        EventType.WORK, EventType.STUDY -> MarkerMemory
        EventType.OTHER -> MarkerOther
    }
    return "#%06X".format(color.toArgb() and 0xFFFFFF)
}
