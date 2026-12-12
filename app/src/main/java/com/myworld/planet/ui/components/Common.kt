package com.myworld.planet.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import com.myworld.planet.ui.theme.AuroraTeal
import com.myworld.planet.ui.theme.NebulaPurple
import com.myworld.planet.ui.theme.PlanetBlue
import com.myworld.planet.ui.theme.SpaceBackground
import com.myworld.planet.ui.theme.SpaceBorder
import com.myworld.planet.ui.theme.SpaceBackgroundDeep
import com.myworld.planet.ui.theme.SpaceSurface
import com.myworld.planet.ui.theme.SpaceSurfaceHigh
import com.myworld.planet.ui.theme.TextPrimary
import com.myworld.planet.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.max
import kotlin.random.Random

/** 浅色纸感背景：奶油底 + 薄荷绿/暖黄柔光，替代深空星点。 */
@Composable
fun SpaceBackdrop(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFFF3FBF4), SpaceBackgroundDeep, Color(0xFFF4ECDD)),
                ),
            ),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xE0AEE8C3), Color.Transparent),
                    center = Offset(size.width * 0.9f, size.height * 0.02f),
                    radius = size.width * 0.9f,
                ),
                radius = size.width * 0.9f,
                center = Offset(size.width * 0.9f, size.height * 0.02f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xE6FFF0C6), Color.Transparent),
                    center = Offset(0f, 0f),
                    radius = size.width * 0.75f,
                ),
                radius = size.width * 0.75f,
                center = Offset(0f, 0f),
            )
        }
        content()
    }
}

/** 浅色纸卡：近白底、细描边、轻微投影。 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SpaceSurface.copy(alpha = 0.92f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = MaterialTheme.shapes.large,
        modifier = modifier
            .border(1.dp, SpaceBorder.copy(alpha = 0.55f), MaterialTheme.shapes.large),
    ) {
        content()
    }
}

@Composable
fun SectionTitle(text: String, trailing: (@Composable () -> Unit)? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .size(width = 3.dp, height = 16.dp)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(PlanetBlue, NebulaPurple))),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

/** 顶部标题：浅色主题下使用深墨色，保持纸感；字号紧凑，把空间留给内容。 */
@Composable
fun GradientTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge.copy(
            fontSize = 19.sp,
            lineHeight = 25.sp,
            color = TextPrimary,
            fontWeight = FontWeight.Bold,
        ),
        modifier = modifier,
    )
}

/** 条件成立期间保持屏幕常亮（例如模型生成时），离开时自动恢复。 */
@Composable
fun KeepScreenOn(active: Boolean) {
    val view = LocalView.current
    DisposableEffect(active) {
        view.keepScreenOn = active
        onDispose { view.keepScreenOn = false }
    }
}

/**
 * 端侧模型生成中的进度弹窗：显示已用时间与实时输出，可随时停止。
 * 返回键或点击遮罩等同于“停止”，已经生成的内容会保留。
 */
@Composable
fun AiGeneratingDialog(streaming: String, onStop: () -> Unit) {
    var elapsed by remember { mutableStateOf(0) }
    KeepScreenOn(true)
    LaunchedEffect(Unit) {
        val startedAt = System.currentTimeMillis()
        while (true) {
            elapsed = ((System.currentTimeMillis() - startedAt) / 1000).toInt()
            delay(1000)
        }
    }
    AlertDialog(
        onDismissRequest = onStop,
        title = { Text("本机模型生成中 · $elapsed 秒") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    streaming.ifBlank { "模型正在本机运行，生成的内容会实时显示在这里。" },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (streaming.isBlank()) TextSecondary else TextPrimary,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onStop) { Text("停止生成") }
        },
    )
}

@Composable
fun StatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    GlassCard(modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Spacer(Modifier.height(6.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                fontSize = 20.sp,
            )
        }
    }
}

@Composable
fun Tag(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = color,
        style = MaterialTheme.typography.labelSmall,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
fun LocalImage(
    path: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    maxSide: Int = 512,
) {
    val key = path?.takeIf { it.isNotBlank() }?.let { "$it@$maxSide" }
    val cached = key?.let { localImageCache.get(it) }
    val bitmap by produceState<ImageBitmap?>(initialValue = cached, key1 = key) {
        value = if (key == null) {
            null
        } else {
            cached ?: withContext(Dispatchers.IO) { loadLocalImage(path!!, maxSide) }
        }
    }
    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(SpaceSurfaceHigh),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text("图片", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}

/**
 * 按显示尺寸解码本地图片，并复用同一份 LRU 缓存。
 * 头像、关系图谱等小尺寸场景必须走这里，避免把 1600px 原图整张读进内存。
 */
internal fun loadLocalImage(path: String, maxSide: Int): ImageBitmap? {
    val key = "$path@$maxSide"
    localImageCache.get(key)?.let { return it }
    val decoded = runCatching { decodeLocalImage(path, maxSide) }.getOrNull() ?: return null
    localImageCache.put(key, decoded)
    return decoded
}

/** 本地图片解码缓存：避免滚动时反复解码缩略图造成掉帧和 GC 抖动。 */
private val localImageCache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
}

private fun decodeLocalImage(path: String, maxSide: Int): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxSide > 0 && max(bounds.outWidth, bounds.outHeight) / sample > maxSide && sample < 8) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val decoded = BitmapFactory.decodeFile(path, options) ?: return null
    return decoded.asImageBitmap()
}

@Composable
fun EmptyState(title: String, hint: String, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp, horizontal = 24.dp),
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(PlanetBlue.copy(alpha = 0.35f), Color.Transparent),
                    ),
                ),
        )
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Spacer(Modifier.height(4.dp))
        Text(
            hint,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
fun ClickableGlassCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    GlassCard(
        modifier = modifier.clickable(onClick = onClick),
        content = content,
    )
}

// ---------------------------------------------------------------------------
// 时间格式化
// ---------------------------------------------------------------------------

private val dateFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日")
private val dateTimeFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm")

fun formatDate(epoch: Long?): String {
    if (epoch == null || epoch <= 0) return "时间待确认"
    return Instant.ofEpochMilli(epoch).atZone(ZoneId.systemDefault()).format(dateFormatter)
}

fun formatDateTime(epoch: Long?): String {
    if (epoch == null || epoch <= 0) return "—"
    return Instant.ofEpochMilli(epoch).atZone(ZoneId.systemDefault()).format(dateTimeFormatter)
}

fun formatMonth(epoch: Long?): String {
    if (epoch == null || epoch <= 0) return "—"
    val date = Instant.ofEpochMilli(epoch).atZone(ZoneId.systemDefault()).toLocalDate()
    return "${date.year}年${date.monthValue}月"
}

fun localDateOf(epoch: Long): LocalDateTime =
    Instant.ofEpochMilli(epoch).atZone(ZoneId.systemDefault()).toLocalDateTime()

fun epochOfLocalDate(year: Int, month: Int, day: Int): Long =
    LocalDateTime.of(year, month, day, 12, 0)
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()

fun isExpired(dueAt: Long?): Boolean =
    dueAt != null && dueAt > 0 && dueAt < System.currentTimeMillis()
