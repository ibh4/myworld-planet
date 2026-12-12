package com.myworld.planet.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.myworld.planet.data.EventType
import com.myworld.planet.data.GlobeMarker
import com.myworld.planet.ui.theme.MarkerLife
import com.myworld.planet.ui.theme.MarkerMemory
import com.myworld.planet.ui.theme.MarkerOther
import com.myworld.planet.ui.theme.MarkerSpend
import com.myworld.planet.ui.theme.MarkerTravel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val EARTH_ASSET = "globe/textures/earth-blue-marble.jpg"

/**
 * 平面地图降级：3D 地球（WebView/WebGL）不可用或加载超时时使用。
 * 用安装包内的地球贴图绘制等距圆柱投影，标记按经纬度落点，支持拖动、双指缩放和点选。
 */
@Composable
fun FlatWorldMap(
    markers: List<GlobeMarker>,
    onMarkerClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.assets.open(EARTH_ASSET).use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / sample > 1440) sample *= 2
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                context.assets.open(EARTH_ASSET).use { input ->
                    BitmapFactory.decodeStream(input, null, options)?.asImageBitmap()
                }
            }.getOrNull()
        }
    }
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val tapRadius = with(density) { 24.dp.toPx() }

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(markers) {
                    detectTapGestures { tap ->
                        val mapSize = fitMapSize(size.width.toFloat(), size.height.toFloat())
                        val w = mapSize.width * scale
                        val h = mapSize.height * scale
                        val left = (size.width - w) / 2 + offset.x
                        val top = (size.height - h) / 2 + offset.y
                        var best: GlobeMarker? = null
                        var bestDistance = tapRadius
                        markers.forEach { marker ->
                            val point = project(marker, left, top, w, h)
                            val distance = (point - tap).getDistance()
                            if (distance < bestDistance) {
                                best = marker
                                bestDistance = distance
                            }
                        }
                        best?.let { onMarkerClick(it.eventId) }
                    }
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 4f)
                        offset += pan
                    }
                },
        ) {
            val mapSize = fitMapSize(size.width, size.height)
            val w = mapSize.width * scale
            val h = mapSize.height * scale
            val left = (size.width - w) / 2 + offset.x
            val top = (size.height - h) / 2 + offset.y
            val image = bitmap
            if (image != null) {
                drawImage(
                    image = image,
                    dstOffset = IntOffset(left.toInt(), top.toInt()),
                    dstSize = IntSize(w.toInt(), h.toInt()),
                )
            } else {
                drawRect(Color(0xFFEAF3EE), topLeft = Offset(left, top), size = Size(w, h))
            }
            markers.forEach { marker ->
                val point = project(marker, left, top, w, h)
                val radius = (5f + marker.count.coerceAtMost(9) * 0.8f) * scale.coerceAtMost(2f)
                drawCircle(Color.White.copy(alpha = 0.9f), radius = radius + 3f, center = point)
                drawCircle(markerColor(marker), radius = radius, center = point)
            }
        }
    }
}

private fun fitMapSize(canvasWidth: Float, canvasHeight: Float): Size {
    val width = minOf(canvasWidth, canvasHeight * 2f)
    return Size(width, width / 2f)
}

private fun project(marker: GlobeMarker, left: Float, top: Float, width: Float, height: Float): Offset =
    Offset(
        left + ((marker.longitude + 180.0) / 360.0).toFloat() * width,
        top + ((90.0 - marker.latitude) / 180.0).toFloat() * height,
    )

private fun markerColor(marker: GlobeMarker): Color = when (EventType.fromKey(marker.category)) {
    EventType.TRAVEL -> MarkerTravel
    EventType.SHOPPING -> MarkerSpend
    EventType.LIFE -> MarkerLife
    EventType.COMPETITION -> MarkerMemory
    EventType.WORK, EventType.STUDY -> MarkerMemory
    EventType.OTHER -> MarkerOther
}
