package com.myworld.planet.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myworld.planet.AppViewModel
import com.myworld.planet.PlanetCategory
import com.myworld.planet.data.EventType
import com.myworld.planet.data.TimeBounds
import com.myworld.planet.data.TimeRange
import com.myworld.planet.data.TimelineEntry
import com.myworld.planet.globe.GlobeView
import com.myworld.planet.globe.GlobeWebViewProvider
import com.myworld.planet.ui.components.EmptyState
import com.myworld.planet.ui.components.FlatWorldMap
import com.myworld.planet.ui.components.GlassCard
import com.myworld.planet.ui.components.GradientTitle
import com.myworld.planet.ui.components.LocalImage
import com.myworld.planet.ui.components.SectionTitle
import com.myworld.planet.ui.components.StatTile
import com.myworld.planet.ui.components.Tag
import com.myworld.planet.ui.components.formatDate
import com.myworld.planet.ui.theme.AuroraTeal
import com.myworld.planet.ui.theme.MarkerIntent
import com.myworld.planet.ui.theme.MarkerLife
import com.myworld.planet.ui.theme.MarkerMemory
import com.myworld.planet.ui.theme.MarkerOther
import com.myworld.planet.ui.theme.MarkerSpend
import com.myworld.planet.ui.theme.MarkerTravel
import com.myworld.planet.ui.theme.NebulaPurple
import com.myworld.planet.ui.theme.PlanetBlue
import com.myworld.planet.ui.theme.SoftYellow
import com.myworld.planet.ui.theme.SpaceBorder
import com.myworld.planet.ui.theme.SpaceSurface
import com.myworld.planet.ui.theme.SpaceSurfaceHigh
import com.myworld.planet.ui.theme.TextPrimary
import com.myworld.planet.ui.theme.TextSecondary
import com.myworld.planet.ui.theme.WarmOrange
import kotlinx.coroutines.delay

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PlanetScreen(
    viewModel: AppViewModel,
    onOpenDetail: (String) -> Unit,
    onAddRecord: () -> Unit,
    onOpenModel: () -> Unit,
    onOpenExpenses: () -> Unit,
    scrollToTopTick: Int = 0,
    globeProvider: GlobeWebViewProvider? = null,
) {
    val listState = rememberLazyListState()
    var timeRange by rememberSaveable { mutableStateOf(TimeRange.ALL) }
    var category by rememberSaveable { mutableStateOf(PlanetCategory.ALL) }
    var globeError by remember { mutableStateOf<String?>(null) }
    var globeReady by rememberSaveable { mutableStateOf(false) }
    var showHint by rememberSaveable { mutableStateOf(true) }
    var showUnlocated by remember { mutableStateOf(false) }
    var showPlaces by remember { mutableStateOf(false) }
    var selectedPlaceName by rememberSaveable { mutableStateOf<String?>(null) }
    var showPlaceSheet by rememberSaveable { mutableStateOf(false) }
    var focusedEventId by rememberSaveable { mutableStateOf<String?>(null) }
    var reopenPlaceOnReturn by rememberSaveable { mutableStateOf(false) }
    val placeSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)

    val filteredEntries = remember(viewModel.timeline, timeRange, category) {
        val from = when (timeRange) {
            TimeRange.THIS_MONTH -> TimeBounds.startOfMonth()
            TimeRange.THIS_YEAR -> TimeBounds.startOfYear()
            TimeRange.ALL -> null
        }
        viewModel.timeline.filter { entry ->
            val time = entry.event.eventTime ?: entry.event.createdAt
            val timeOk = from == null || time >= from
            val categoryOk = when (category) {
                PlanetCategory.ALL, PlanetCategory.MEMORY -> true
                PlanetCategory.TRAVEL -> entry.event.eventType == EventType.TRAVEL
                PlanetCategory.SPEND -> entry.hasExpense
                PlanetCategory.INTENT -> entry.hasIntent
            }
            timeOk && categoryOk
        }
    }
    val locatedGroups = remember(filteredEntries) {
        filteredEntries
            .filter {
                it.place?.latitude != null && it.place.longitude != null && it.place.confirmed
            }
            .groupBy { it.place?.name?.trim()?.ifBlank { "未命名地点" } ?: "未命名地点" }
            .toList()
            .sortedByDescending { it.second.size }
    }
    val markers = remember(viewModel.timeline, timeRange, category) {
        viewModel.globeMarkers(timeRange, category)
    }
    val globeAlpha by animateFloatAsState(
        targetValue = if (globeReady) 1f else 0f,
        animationSpec = tween(180),
        label = "globeAlpha",
    )

    LaunchedEffect(Unit) {
        val pending = viewModel.consumeGlobeFocus()
        if (pending != null) {
            timeRange = TimeRange.ALL
            category = PlanetCategory.ALL
            showHint = false
            selectedPlaceName = pending.placeName
            showPlaceSheet = true
            focusedEventId = viewModel.timeline.firstOrNull {
                it.place?.name?.trim() == pending.placeName
            }?.event?.id
            reopenPlaceOnReturn = false
        } else if (reopenPlaceOnReturn && selectedPlaceName != null) {
            showPlaceSheet = true
            reopenPlaceOnReturn = false
        }
    }
    LaunchedEffect(showHint) {
        if (showHint) {
            delay(9000)
            showHint = false
        }
    }
    LaunchedEffect(scrollToTopTick) {
        if (scrollToTopTick > 0) listState.animateScrollToItem(0)
    }
    // WebView 迟迟没有就绪（例如设备没有 WebGL）时自动降级为平面地图，避免首页空白。
    // 只有页面里的地球贴图加载完成（JS 调用 onReady）才算就绪。
    LaunchedEffect(globeError) {
        if (globeError == null && !globeReady) {
            delay(8000)
            if (!globeReady && globeError == null) globeError = "地球加载超时"
        }
    }

    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        item {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GradientTitle("MyWorld 万物星球", modifier = Modifier.weight(1f))
                    if (viewModel.showSample) {
                        Tag("含示例", SoftYellow)
                    }
                }
            }
        }
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(360.dp)
                            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                            .background(
                                Brush.radialGradient(
                                    listOf(Color(0xFFEEF7EE), Color(0xFFF7F1E4)),
                                ),
                            ),
                    ) {
                        if (globeError != null) {
                            FlatWorldMap(
                                markers = markers,
                                onMarkerClick = { eventId ->
                                    val entry = viewModel.timeline.firstOrNull { it.event.id == eventId }
                                    selectedPlaceName = entry?.place?.name?.trim()?.ifBlank { "未命名地点" }
                                        ?: "未命名地点"
                                    focusedEventId = eventId
                                    showPlaceSheet = true
                                    showHint = false
                                },
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(10.dp),
                            ) {
                                Text(
                                    "3D 地球不可用，已切换为平面地图",
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                                TextButton(
                                    onClick = {
                                        globeError = null
                                        globeReady = false
                                    },
                                ) { Text("重试 3D") }
                            }
                        } else {
                            if (!globeReady) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.align(Alignment.Center),
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.dp,
                                        color = PlanetBlue,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        "地球加载中…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                    )
                                }
                            }
                            GlobeView(
                                markers = markers,
                                autoRotate = !showPlaceSheet,
                                focusEventId = focusedEventId,
                                onReady = { globeReady = true },
                                onMarkerClick = { eventId ->
                                    val entry = viewModel.timeline.firstOrNull { it.event.id == eventId }
                                    selectedPlaceName = entry?.place?.name?.trim()?.ifBlank { "未命名地点" }
                                        ?: "未命名地点"
                                    focusedEventId = eventId
                                    showPlaceSheet = true
                                    showHint = false
                                },
                                onError = { globeError = it },
                                provider = globeProvider,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = globeAlpha },
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(12.dp),
                        ) {
                            LegendDot(MarkerTravel, "旅行")
                            LegendDot(MarkerSpend, "消费")
                            LegendDot(MarkerLife, "生活")
                            LegendDot(MarkerMemory, "记忆")
                            LegendDot(MarkerIntent, "待办")
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Text(
                            if (showHint) {
                                "拖动旋转 · 双指缩放 · 点击地点查看记忆"
                            } else {
                                "拖动旋转 · 双指缩放"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { showPlaces = true }) {
                            Text(
                                "地点 ${locatedGroups.size}",
                                color = PlanetBlue,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        TextButton(onClick = { showUnlocated = true }) {
                            Text(
                                "未定位 ${viewModel.unlocated.size}",
                                color = AuroraTeal,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("记忆", "${viewModel.stats.memoryCount}", PlanetBlue, Modifier.weight(1f))
                StatTile("到访地点", "${viewModel.stats.placeCount}", AuroraTeal, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(
                    "未完成意图",
                    "${viewModel.stats.openIntentCount}",
                    NebulaPurple,
                    Modifier.weight(1f),
                )
                StatTile(
                    "本月消费",
                    formatMoney(viewModel.stats.monthExpenseFen),
                    WarmOrange,
                    Modifier.weight(1f).clickableNoRipple(onOpenExpenses),
                )
            }
        }

        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                TimeRange.entries.forEach { range ->
                    ChoiceChip(
                        text = range.label,
                        selected = timeRange == range,
                        onClick = { timeRange = range },
                    )
                }
            }
        }
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                PlanetCategory.entries.forEach { item ->
                    ChoiceChip(
                        text = item.label,
                        selected = category == item,
                        onClick = { category = item },
                    )
                }
            }
        }


        item {
            Button(
                onClick = onAddRecord,
                colors = ButtonDefaults.buttonColors(containerColor = PlanetBlue),
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("添加记忆")
            }
        }

        item {
            SectionTitle(
                if (timeRange == TimeRange.ALL && category == PlanetCategory.ALL) {
                    "最近记忆"
                } else {
                    "${timeRange.label}${if (category != PlanetCategory.ALL) " · ${category.label}" else ""}" +
                        " · ${filteredEntries.size} 条"
                },
            )
        }

        if (filteredEntries.isEmpty()) {
            item {
                EmptyState(
                    title = if (viewModel.timeline.isEmpty()) "还没有记忆" else "当前条件下没有记忆",
                    hint = if (viewModel.timeline.isEmpty()) {
                        "从「记录」开始，或先体验示例世界。"
                    } else {
                        "换一个时间范围或分类试试。"
                    },
                )
            }
        } else {
            items(filteredEntries.take(8), key = { it.event.id }) { entry ->
                MemoryEntryCard(entry = entry, showDate = true) { onOpenDetail(entry.event.id) }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showPlaceSheet && selectedPlaceName != null) {
        val placeName = selectedPlaceName ?: ""
        val group = locatedGroups.firstOrNull { it.first == placeName }
        ModalBottomSheet(
            onDismissRequest = {
                showPlaceSheet = false
                selectedPlaceName = null
                focusedEventId = null
            },
            sheetState = placeSheetState,
            containerColor = SpaceSurface,
        ) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            placeName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                        )
                        Text(
                            "${group?.second?.size ?: 0} 条记忆 · 点一条查看照片与详情",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                    Tag("地点", PlanetBlue)
                }
                Spacer(Modifier.height(10.dp))
                if (group == null || group.second.isEmpty()) {
                    Text(
                        "当前筛选下这里没有记录，换一个时间范围或分类试试。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(vertical = 18.dp),
                    )
                } else {
                    Column(
                        Modifier
                            .heightIn(max = 460.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        group.second.forEach { entry ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showPlaceSheet = false
                                        focusedEventId = null
                                        reopenPlaceOnReturn = true
                                        onOpenDetail(entry.event.id)
                                    }
                                    .padding(vertical = 9.dp),
                            ) {
                                LocalImage(
                                    path = entry.thumbPath,
                                    modifier = Modifier
                                        .size(58.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            entry.event.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (entry.event.isSample) Tag("示例", SoftYellow)
                                    }
                                    Text(
                                        "${formatDate(entry.event.eventTime)} · ${entry.event.eventType.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                    )
                                }
                                Text("›", color = TextSecondary, style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
        LaunchedEffect(showPlaceSheet) {
            if (showPlaceSheet) {
                runCatching { placeSheetState.partialExpand() }
            }
        }
    }

    if (showPlaces) {
        ModalBottomSheet(onDismissRequest = { showPlaces = false }) {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text("地点聚合", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    "同一地点的记录会聚合显示。城市级坐标仅表示大致范围。",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(12.dp))
                if (locatedGroups.isEmpty()) {
                    Text("暂无可定位地点。", color = TextSecondary)
                } else {
                    locatedGroups.forEach { (name, group) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickableNoRipple {
                                    showPlaces = false
                                    selectedPlaceName = name
                                    focusedEventId = group.firstOrNull()?.event?.id
                                    showPlaceSheet = true
                                }
                                .padding(vertical = 10.dp),
                        ) {
                            Icon(
                                Icons.Filled.Place,
                                contentDescription = null,
                                tint = PlanetBlue,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(name, color = TextPrimary)
                                Text(
                                    "${group.size} 条记录",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                            Text("›", color = TextSecondary)
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showUnlocated) {
        ModalBottomSheet(onDismissRequest = { showUnlocated = false }) {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(
                    "未定位记忆",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "这些记录没有可靠坐标，因此不会出现在地球上；记录本身仍可搜索和查看。",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(12.dp))
                if (viewModel.unlocated.isEmpty()) {
                    Text("暂无未定位记录。", color = TextSecondary)
                } else {
                    viewModel.unlocated.take(12).forEach { entry ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickableNoRipple {
                                    showUnlocated = false
                                    onOpenDetail(entry.event.id)
                                }
                                .padding(vertical = 10.dp),
                        ) {
                            Icon(
                                Icons.Filled.Place,
                                contentDescription = null,
                                tint = MarkerOther,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(entry.event.title, color = TextPrimary)
                                Text(
                                    entry.place?.name?.ifBlank { "无地点" } ?: "无地点",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                            Text(formatDate(entry.event.eventTime), color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text) },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = SpaceSurfaceHigh.copy(alpha = 0.7f),
            labelColor = TextSecondary,
            selectedContainerColor = PlanetBlue,
            selectedLabelColor = Color.White,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = SpaceBorder,
            selectedBorderColor = Color.Transparent,
        ),
    )
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 10.dp)) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

private fun formatMoney(fen: Long): String =
    com.myworld.planet.data.Money.formatFen(fen).replace(".00", "")

/** 无涟漪点击（保持卡片视觉简洁）。 */
private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    clickable(
        interactionSource = MutableInteractionSource(),
        indication = null,
        onClick = onClick,
    )
