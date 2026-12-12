package com.myworld.planet.globe

import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import com.myworld.planet.data.GlobeMarker

/**
 * 本地 3D 地球容器：
 * - 所有 JS/纹理来自 APK assets（WebViewAssetLoader，受限 https 域），不加载远程页面；
 * - 只暴露最小 JS 桥，并对回调 id 做白名单校验；
 * - WebView 可由 [provider] 跨标签保留：切走只暂停渲染，切回立即显示；
 * - 未提供 provider 时退化为“随页面创建与销毁”。
 */
@Composable
fun GlobeView(
    markers: List<GlobeMarker>,
    autoRotate: Boolean = true,
    focusEventId: String? = null,
    onReady: () -> Unit = {},
    onMarkerClick: (String) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
    provider: GlobeWebViewProvider? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentMarkerClick = rememberUpdatedState(onMarkerClick)
    val currentError = rememberUpdatedState(onError)
    val currentReady = rememberUpdatedState(onReady)
    val holder = remember(provider) {
        provider?.get() ?: GlobeWebViewHolder(context, lifecycleOwner.lifecycle)
    }
    var pageReady by remember(holder) { mutableStateOf(holder.pageReady) }
    val webView = holder.webView
    if (webView == null) {
        // 设备无法创建 WebView：通知上层切换为平面地图降级。
        LaunchedEffect(holder) { currentError.value("当前设备无法创建 WebView") }
        DisposableEffect(holder) {
            onDispose { if (provider == null) holder.destroy() }
        }
        return
    }

    DisposableEffect(holder) {
        val token = holder.acquire(object : GlobeWebViewHolder.Listener {
            override fun onMarkerClick(id: String) {
                currentMarkerClick.value(id)
            }

            override fun onError(message: String) {
                currentError.value(message.take(200))
            }

            override fun onReady() {
                pageReady = true
                currentReady.value()
            }
        })
        if (holder.pageReady) {
            pageReady = true
            currentReady.value()
        }
        onDispose {
            holder.release(token)
            if (provider == null) holder.destroy()
        }
    }

    LaunchedEffect(markers, pageReady) {
        if (pageReady) holder.setMarkers(markers)
    }
    LaunchedEffect(autoRotate, pageReady) {
        if (pageReady) holder.setAutoRotate(autoRotate)
    }
    LaunchedEffect(focusEventId, pageReady) {
        if (pageReady && !focusEventId.isNullOrBlank()) holder.focusMarker(focusEventId)
    }

    AndroidView(
        factory = {
            // 保留的 WebView 可能仍在退出动画的旧容器里，先摘除再挂载。
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView
        },
        modifier = modifier.fillMaxSize(),
    )
}
