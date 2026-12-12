package com.myworld.planet.ui.people

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.myworld.planet.data.Person
import com.myworld.planet.ui.components.loadLocalImage
import com.myworld.planet.ui.theme.NebulaPurple
import com.myworld.planet.ui.theme.PlanetBlue
import com.myworld.planet.ui.theme.SpaceSurface
import com.myworld.planet.ui.theme.TextPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private data class GraphNode(val person: Person, val center: Offset, val radius: Float)

/**
 * 可缩放、可平移、可选中的人物关系图谱。
 * 第一次点击只选中节点并高亮相邻关系，由外层人物卡决定下一步动作。
 */
@Composable
fun PeopleGraph(
    people: List<Person>,
    selectedId: String?,
    scale: Float,
    offset: Offset,
    onSelectPerson: (String?) -> Unit,
    onTransform: (Float, Offset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bitmaps by produceState<Map<String, ImageBitmap>>(emptyMap(), people) {
        value = withContext(Dispatchers.IO) {
            people.mapNotNull { person ->
                person.avatarPath?.takeIf { it.isNotBlank() }?.let { path ->
                    // 图谱节点很小，按 96px 解码；20 人全量头像也不会撑爆内存。
                    loadLocalImage(path, maxSide = 96)?.let { person.id to it }
                }
            }.toMap()
        }
    }
    val currentScale by rememberUpdatedState(scale)
    val currentOffset by rememberUpdatedState(offset)

    Canvas(
        modifier = modifier.pointerInput(people) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var moved = false
                var last = down.position
                var lastDistance = 0f
                var gestureScale = currentScale
                var gestureOffset = currentOffset

                while (true) {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) break
                    if (pressed.size >= 2) {
                        val a = pressed[0].position
                        val b = pressed[1].position
                        val distance = (a - b).getDistance()
                        if (lastDistance > 0f && abs(distance - lastDistance) > 1f) {
                            val zoom = (distance / lastDistance).coerceIn(0.92f, 1.08f)
                            gestureScale = (gestureScale * zoom).coerceIn(0.7f, 2.6f)
                            onTransform(gestureScale, gestureOffset)
                            moved = true
                        }
                        lastDistance = distance
                        event.changes.forEach { it.consume() }
                    } else {
                        val change = pressed.first()
                        val delta = change.position - last
                        if (delta.getDistance() > 2.5f) {
                            moved = true
                            gestureOffset += delta
                            onTransform(gestureScale, gestureOffset)
                            last = change.position
                            change.consume()
                        }
                    }
                }

                if (!moved) {
                    val hit = hitTest(people, down.position, size, currentScale, currentOffset)
                    onSelectPerson(hit?.person?.id)
                }
            }
        },
    ) {
        if (people.isEmpty()) return@Canvas
        val nodes = graphNodes(people, size)
        val byId = nodes.associateBy { it.person.id }
        val center = Offset(size.width / 2f, size.height / 2f)
        val selected = selectedId?.let { byId[it] }

        withTransform({
            translate(offset.x, offset.y)
            scale(scale, scale, center)
        }) {
            // 介绍关系虚线
            nodes.forEach { node ->
                val introducerId = node.person.introducerId ?: return@forEach
                val source = byId[introducerId] ?: return@forEach
                val related = selectedId == null ||
                    node.person.id == selectedId || introducerId == selectedId
                drawLine(
                    color = NebulaPurple.copy(alpha = if (related) 0.55f else 0.14f),
                    start = source.center,
                    end = node.center,
                    strokeWidth = 1.4.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 9f)),
                )
            }
            // 我与每个人的关系线
            nodes.forEach { node ->
                val isSelected = node.person.id == selectedId
                val related = selectedId == null || isSelected || node.person.introducerId == selectedId
                drawLine(
                    color = relationColor(node.person.relation).copy(
                        alpha = if (isSelected) 0.9f else if (related) 0.42f else 0.12f,
                    ),
                    start = center,
                    end = node.center,
                    strokeWidth = if (isSelected) 2.6.dp.toPx() else 1.6.dp.toPx(),
                )
            }

            val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = TextPrimary.toArgb()
                textAlign = Paint.Align.CENTER
                textSize = (nodes.firstOrNull()?.radius ?: 24f) * 0.62f
            }
            val initialPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.White.toArgb()
                textAlign = Paint.Align.CENTER
                textSize = (nodes.firstOrNull()?.radius ?: 24f) * 0.85f
                isFakeBoldText = true
            }
            val centerRadius = (nodes.firstOrNull()?.radius ?: 24f) * 1.08f

            // 人物节点
            nodes.forEach { node ->
                val isSelected = node.person.id == selectedId
                val related = selectedId == null || isSelected || node.person.introducerId == selectedId
                val alpha = if (related) 1f else 0.35f
                val bitmap = bitmaps[node.person.id]
                val circle = Path().apply {
                    addOval(
                        Rect(
                            left = node.center.x - node.radius,
                            top = node.center.y - node.radius,
                            right = node.center.x + node.radius,
                            bottom = node.center.y + node.radius,
                        ),
                    )
                }
                drawCircle(
                    color = relationColor(node.person.relation).copy(alpha = 0.22f * alpha),
                    radius = node.radius + 5.dp.toPx(),
                    center = node.center,
                )
                if (bitmap != null) {
                    clipPath(circle) {
                        drawImage(
                            image = bitmap,
                            dstOffset = IntOffset(
                                (node.center.x - node.radius).toInt(),
                                (node.center.y - node.radius).toInt(),
                            ),
                            dstSize = IntSize(
                                (node.radius * 2f).toInt(),
                                (node.radius * 2f).toInt(),
                            ),
                            alpha = alpha,
                        )
                    }
                } else {
                    drawCircle(
                        color = relationColor(node.person.relation).copy(alpha = 0.85f * alpha),
                        radius = node.radius,
                        center = node.center,
                    )
                    initialPaint.alpha = (255 * alpha).toInt()
                    drawContext.canvas.nativeCanvas.drawText(
                        node.person.name.take(1),
                        node.center.x,
                        node.center.y + initialPaint.textSize * 0.36f,
                        initialPaint,
                    )
                }
                drawCircle(
                    color = if (isSelected) PlanetBlue else relationColor(node.person.relation).copy(alpha = alpha),
                    radius = node.radius,
                    center = node.center,
                    style = Stroke(width = if (isSelected) 3.4.dp.toPx() else 2.2.dp.toPx()),
                )
                if (isSelected) {
                    drawCircle(
                        color = PlanetBlue.copy(alpha = 0.35f),
                        radius = node.radius + 9.dp.toPx(),
                        center = node.center,
                        style = Stroke(width = 1.4.dp.toPx()),
                    )
                    drawCircle(color = SpaceSurface, radius = node.radius + 2.5.dp.toPx(), center = node.center, style = Stroke(width = 1.2.dp.toPx()))
                }
                if (scale >= 0.95f || isSelected) {
                    namePaint.alpha = (255 * alpha).toInt()
                    drawContext.canvas.nativeCanvas.drawText(
                        node.person.name,
                        node.center.x,
                        node.center.y + node.radius + namePaint.textSize * 1.1f,
                        namePaint,
                    )
                }
            }

            // 中心「我」
            drawCircle(color = PlanetBlue, radius = centerRadius, center = center)
            drawCircle(
                color = Color.White.copy(alpha = 0.9f),
                radius = centerRadius,
                center = center,
                style = Stroke(width = 2.dp.toPx()),
            )
            val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.White.toArgb()
                textAlign = Paint.Align.CENTER
                textSize = centerRadius * 0.8f
                isFakeBoldText = true
            }
            drawContext.canvas.nativeCanvas.drawText(
                "我",
                center.x,
                center.y + centerPaint.textSize * 0.36f,
                centerPaint,
            )
        }
    }
}

private fun hitTest(
    people: List<Person>,
    tap: Offset,
    size: IntSize,
    scale: Float,
    offset: Offset,
): GraphNode? {
    if (people.isEmpty()) return null
    val center = Offset(size.width / 2f, size.height / 2f)
    val local = Offset(
        (tap.x - center.x - offset.x) / scale + center.x,
        (tap.y - center.y - offset.y) / scale + center.y,
    )
    val nodes = graphNodes(people, Size(size.width.toFloat(), size.height.toFloat()))
    val hit = nodes.minByOrNull { (it.center - local).getDistance() } ?: return null
    val distance = (hit.center - local).getDistance()
    return hit.takeIf { distance <= it.radius * 2.0f }
}

private fun graphNodes(people: List<Person>, size: Size): List<GraphNode> {
    if (people.isEmpty()) return emptyList()
    val center = Offset(size.width / 2f, size.height / 2f)
    val base = min(size.width, size.height)
    val nodeRadius = (base * 0.055f).coerceIn(18f, 46f)
    val topRing = people.take(8)
    val outerRing = people.drop(8)
    val nodes = mutableListOf<GraphNode>()
    fun place(list: List<Person>, radiusFactor: Float) {
        list.forEachIndexed { index, person ->
            val angle = -PI / 2 + index * 2 * PI / list.size
            nodes += GraphNode(
                person = person,
                center = Offset(
                    center.x + (cos(angle) * base * radiusFactor).toFloat(),
                    center.y + (sin(angle) * base * radiusFactor).toFloat(),
                ),
                radius = nodeRadius,
            )
        }
    }
    place(topRing, if (outerRing.isEmpty()) 0.33f else 0.24f)
    if (outerRing.isNotEmpty()) place(outerRing, 0.42f)
    return nodes
}
