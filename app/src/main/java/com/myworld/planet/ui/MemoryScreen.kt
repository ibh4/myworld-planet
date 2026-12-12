package com.myworld.planet.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myworld.planet.AppViewModel
import com.myworld.planet.data.EventType
import com.myworld.planet.data.ExpenseRow
import com.myworld.planet.data.Item
import com.myworld.planet.data.Money
import com.myworld.planet.data.TimeBounds
import com.myworld.planet.data.TimeRange
import com.myworld.planet.data.TimelineEntry
import com.myworld.planet.ui.components.GlassCard
import com.myworld.planet.ui.components.GradientTitle
import com.myworld.planet.ui.components.LocalImage
import com.myworld.planet.ui.components.SectionTitle
import com.myworld.planet.ui.components.Tag
import com.myworld.planet.ui.components.formatDate
import com.myworld.planet.ui.theme.NebulaPurple
import com.myworld.planet.ui.theme.PlanetBlue
import com.myworld.planet.ui.theme.SoftYellow
import com.myworld.planet.ui.theme.SpaceBackgroundDeep
import com.myworld.planet.ui.theme.SpaceBorder
import com.myworld.planet.ui.theme.SpaceSurface
import com.myworld.planet.ui.theme.SpaceSurfaceHigh
import com.myworld.planet.ui.theme.TextPrimary
import com.myworld.planet.ui.theme.TextSecondary
import com.myworld.planet.ui.theme.TextTertiary
import com.myworld.planet.ui.theme.WarmOrange
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.hypot

private val MEMORY_TABS = listOf("时间线", "事件", "物品", "消费")
private val ChipTypeBg = Color(0xFFEEF1F9)
private val ChipTypeFg = Color(0xFF4A5B86)
private val ChipPlaceBg = Color(0xFFEAF5EE)
private val ChipTodoBg = Color(0xFFF5EDF9)

/**
 * 时空记忆：两行吸顶头部（标题 + 搜索 + 筛选；四个等宽视图），
 * 底部筛选面板先预览数量再应用，时间线按日分组，滚动位置按视图分别保留。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MemoryScreen(
    viewModel: AppViewModel,
    onOpenDetail: (String) -> Unit,
    onOpenExpenses: () -> Unit,
    scrollToTopTick: Int = 0,
) {
    var tab by rememberSaveable { mutableStateOf(0) }
    var typeFilter by rememberSaveable { mutableStateOf<EventType?>(null) }
    var timeRange by rememberSaveable { mutableStateOf(TimeRange.ALL) }
    var placeFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var searchOpen by rememberSaveable { mutableStateOf(viewModel.searchQuery.isNotBlank()) }
    var searchText by rememberSaveable { mutableStateOf(viewModel.searchQuery) }
    var showFilter by remember { mutableStateOf(false) }
    var filterSession by remember { mutableStateOf(0) }
    var editingItem by remember { mutableStateOf<Item?>(null) }
    var isNewItem by remember { mutableStateOf(false) }
    var deletingItem by remember { mutableStateOf<Item?>(null) }
    var closedDays by remember { mutableStateOf(setOf<String>()) }
    var pendingOverride by rememberSaveable { mutableStateOf(-1) }

    val timelineState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val eventsState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val itemsState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val expensesState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val activeState = when (tab) {
        0 -> timelineState
        1 -> eventsState
        2 -> itemsState
        else -> expensesState
    }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    // 输入防抖：避免每敲一个字都触发数据库刷新。
    LaunchedEffect(searchText) {
        delay(250)
        viewModel.updateSearchQuery(searchText)
    }
    LaunchedEffect(searchOpen) {
        if (searchOpen) {
            delay(80)
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        } else {
            keyboard?.hide()
        }
    }
    LaunchedEffect(scrollToTopTick) {
        if (scrollToTopTick > 0) activeState.animateScrollToItem(0)
    }

    val filters = MemFilters(typeFilter, timeRange, placeFilter, viewModel.showSample)
    val summary = filters.summary()
    val query = viewModel.searchQuery.trim()

    val entriesAll = viewModel.timeline
    val entries = remember(entriesAll, filters) { entriesAll.filter(filters::matches) }
    val itemList = remember(viewModel.items, entriesAll, filters, query) {
        filterItems(viewModel.items, entriesAll, filters, query)
    }
    val expenses = remember(viewModel.expenses, entriesAll, filters, query) {
        filterExpenses(viewModel.expenses, entriesAll, filters, query)
    }
    val confirmedEntries = remember(entries) { entries.filter { it.event.eventTime != null } }
    val pendingEntries = remember(entries) { entries.filter { it.event.eventTime == null } }
    val dayGroups = remember(confirmedEntries) {
        val zone = ZoneId.systemDefault()
        confirmedEntries
            .groupBy { Instant.ofEpochMilli(it.event.eventTime!!).atZone(zone).toLocalDate() }
            .toList()
            .sortedByDescending { it.first }
    }
    val typeGroups = remember(entries) { entries.groupBy { it.event.eventType } }

    fun scrollTop() {
        scope.launch { activeState.scrollToItem(0) }
    }

    fun clearFilters() {
        typeFilter = null
        timeRange = TimeRange.ALL
        placeFilter = null
        scrollTop()
    }

    LazyColumn(
        state = activeState,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        stickyHeader(key = "memory-header") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(SpaceBackgroundDeep.copy(alpha = 0.97f))
                    .padding(top = 4.dp, bottom = 2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    if (searchOpen) {
                        IconButton(onClick = {
                            searchOpen = false
                            searchText = ""
                            viewModel.updateSearchQuery("")
                        }) {
                            Icon(Icons.Filled.ArrowBack, contentDescription = "退出搜索")
                        }
                        MemorySearchField(
                            value = searchText,
                            onValueChange = { searchText = it },
                            focusRequester = focusRequester,
                            onDone = { keyboard?.hide() },
                            modifier = Modifier.weight(1f),
                        )
                        if (searchText.isNotEmpty()) {
                            IconButton(onClick = {
                                searchText = ""
                                viewModel.updateSearchQuery("")
                            }) {
                                Icon(Icons.Filled.Clear, contentDescription = "清空搜索", tint = TextSecondary)
                            }
                        }
                    } else {
                        GradientTitle("时空记忆", Modifier.weight(1f))
                        IconButton(onClick = { searchOpen = true }) {
                            Icon(Icons.Filled.Search, contentDescription = "搜索", tint = TextSecondary)
                        }
                        MemoryFilterButton(count = filters.activeCount) {
                            filterSession += 1
                            showFilter = true
                        }
                    }
                }
                MemoryTabRow(selected = tab, onSelect = { tab = it })
            }
        }

        item(key = "filter-summary") {
            if (summary.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                ) {
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "× 清除",
                        style = MaterialTheme.typography.bodySmall,
                        color = PlanetBlue,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { clearFilters() }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }

        when (tab) {
            0 -> {
                if (entries.isEmpty()) {
                    item(key = "empty") {
                        MemoryEmptyState(
                            kind = "记忆",
                            hint = emptyHint(query, summary, viewModel.showSample),
                            showClear = query.isNotBlank() || summary.isNotBlank(),
                            onClear = {
                                if (query.isNotBlank()) {
                                    searchText = ""
                                    viewModel.updateSearchQuery("")
                                }
                                clearFilters()
                            },
                        )
                    }
                } else {
                    dayGroups.forEach { (date, list) ->
                        val key = date.toString()
                        val open = key !in closedDays
                        item(key = "day-$key") {
                            Box(Modifier.padding(horizontal = 16.dp)) {
                                MemoryDayHeader(
                                    label = formatDate(list.first().event.eventTime),
                                    count = list.size,
                                    open = open,
                                    onToggle = {
                                        closedDays = if (open) closedDays + key else closedDays - key
                                    },
                                )
                            }
                        }
                        if (open) {
                            items(list, key = { "e-${it.event.id}" }) { entry ->
                                Box(Modifier.padding(horizontal = 16.dp)) {
                                    MemoryEntryCard(entry) { onOpenDetail(entry.event.id) }
                                }
                            }
                        }
                    }
                    if (pendingEntries.isNotEmpty()) {
                        val open = when (pendingOverride) {
                            1 -> true
                            0 -> false
                            else -> confirmedEntries.isEmpty()
                        }
                        item(key = "day-pending") {
                            Box(Modifier.padding(horizontal = 16.dp)) {
                                MemoryDayHeader(
                                    label = "时间待确认",
                                    count = pendingEntries.size,
                                    open = open,
                                    onToggle = { pendingOverride = if (open) 0 else 1 },
                                )
                            }
                        }
                        if (open) {
                            items(pendingEntries, key = { "p-${it.event.id}" }) { entry ->
                                Box(Modifier.padding(horizontal = 16.dp)) {
                                    MemoryEntryCard(entry) { onOpenDetail(entry.event.id) }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                if (typeGroups.isEmpty()) {
                    item(key = "empty") {
                        MemoryEmptyState(
                            kind = "事件",
                            hint = emptyHint(query, summary, viewModel.showSample),
                            showClear = query.isNotBlank() || summary.isNotBlank(),
                            onClear = {
                                if (query.isNotBlank()) {
                                    searchText = ""
                                    viewModel.updateSearchQuery("")
                                }
                                clearFilters()
                            },
                        )
                    }
                } else {
                    EventType.entries.forEach { type ->
                        val list = typeGroups[type] ?: return@forEach
                        item(key = "type-${type.key}") {
                            Box(Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
                                SectionTitle("${type.label} · ${list.size}")
                            }
                        }
                        items(list, key = { "t-${it.event.id}" }) { entry ->
                            Box(Modifier.padding(horizontal = 16.dp)) {
                                MemoryEntryCard(entry, showDate = true) { onOpenDetail(entry.event.id) }
                            }
                        }
                    }
                }
            }

            2 -> {
                item(key = "add-item") {
                    OutlinedButton(
                        onClick = {
                            isNewItem = true
                            editingItem = Item(
                                id = java.util.UUID.randomUUID().toString(),
                                name = "",
                                brandModel = "",
                                purchaseAt = null,
                                priceFen = null,
                                storageLocation = "",
                                warrantyText = "",
                                imagePath = null,
                                thumbPath = null,
                                sourceRecordId = null,
                                isSample = false,
                            )
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("新增物品档案")
                    }
                }
                if (itemList.isEmpty()) {
                    item(key = "empty") {
                        MemoryEmptyState(
                            kind = "物品",
                            hint = emptyHint(query, summary, viewModel.showSample),
                            showClear = query.isNotBlank() || summary.isNotBlank(),
                            onClear = {
                                if (query.isNotBlank()) {
                                    searchText = ""
                                    viewModel.updateSearchQuery("")
                                }
                                clearFilters()
                            },
                        )
                    }
                } else {
                    items(itemList, key = { "i-${it.id}" }) { item ->
                        Box(Modifier.padding(horizontal = 16.dp)) {
                            MemoryItemCard(
                                item = item,
                                onEdit = {
                                    isNewItem = false
                                    editingItem = item
                                },
                                onDelete = { deletingItem = item },
                                onOpenSource = {
                                    val sourceId = item.sourceRecordId
                                    entriesAll.firstOrNull { it.event.sourceRecordId == sourceId }
                                        ?.let { onOpenDetail(it.event.id) }
                                },
                            )
                        }
                    }
                }
            }

            else -> {
                item(key = "expense-summary") {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clickable { onOpenExpenses() },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "本月支出 ${Money.formatFen(viewModel.stats.monthExpenseFen)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "当前视图 ${expenses.size} 笔",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                )
                            }
                            Text("›", color = TextSecondary, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
                if (expenses.isEmpty()) {
                    item(key = "empty") {
                        MemoryEmptyState(
                            kind = "消费",
                            hint = emptyHint(query, summary, viewModel.showSample),
                            showClear = query.isNotBlank() || summary.isNotBlank(),
                            onClear = {
                                if (query.isNotBlank()) {
                                    searchText = ""
                                    viewModel.updateSearchQuery("")
                                }
                                clearFilters()
                            },
                        )
                    }
                } else {
                    items(expenses, key = { "x-${it.expense.id}" }) { row ->
                        Box(Modifier.padding(horizontal = 16.dp)) {
                            MemoryExpenseCard(row) { onOpenExpenses() }
                        }
                    }
                }
            }
        }

        item(key = "bottom-space") { Spacer(Modifier.height(20.dp)) }
    }

    if (showFilter) {
        MemoryFilterSheet(
            session = filterSession,
            initial = filters,
            placeGroupsProvider = { showSample ->
                buildPlaceGroups(entriesAll, showSample)
            },
            countProvider = { draft ->
                when (tab) {
                    0, 1 -> entriesAll.count(draft::matches)
                    2 -> filterItems(viewModel.items, entriesAll, draft, query).size
                    else -> filterExpenses(viewModel.expenses, entriesAll, draft, query).size
                }
            },
            onDismiss = { showFilter = false },
            onApply = { draft ->
                typeFilter = draft.type
                timeRange = draft.time
                placeFilter = draft.place
                if (draft.showSample != viewModel.showSample) {
                    viewModel.updateShowSample(draft.showSample)
                }
                scrollTop()
            },
        )
    }

    editingItem?.let { item ->
        ItemEditDialog(
            item = item,
            isNew = isNewItem,
            onDismiss = { editingItem = null },
            onSave = {
                if (isNewItem) viewModel.addItem(it) else viewModel.updateItem(it)
                editingItem = null
            },
        )
    }
    deletingItem?.let { item ->
        AlertDialog(
            onDismissRequest = { deletingItem = null },
            title = { Text("删除物品档案？") },
            text = { Text("会删除“${item.name}”的档案；原始记录与消费记录不会被删除。") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteItem(item)
                    deletingItem = null
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deletingItem = null }) { Text("取消") } },
        )
    }
}

// ---------------------------------------------------------------------------
// 头部
// ---------------------------------------------------------------------------

@Composable
private fun MemorySearchField(
    value: String,
    onValueChange: (String) -> Unit,
    focusRequester: FocusRequester,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
        cursorBrush = SolidColor(PlanetBlue),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onDone() }),
        modifier = modifier.focusRequester(focusRequester),
        decorationBox = { inner ->
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(50))
                    .background(SpaceSurfaceHigh.copy(alpha = 0.7f))
                    .padding(horizontal = 14.dp),
            ) {
                if (value.isEmpty()) {
                    Text(
                        "搜索标题、原文、地点、物品、待办",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                inner()
            }
        },
    )
}

@Composable
private fun MemoryFilterButton(count: Int, onClick: () -> Unit) {
    val active = count > 0
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(SpaceSurface)
            .border(
                1.dp,
                if (active) PlanetBlue.copy(alpha = 0.45f) else SpaceBorder,
                RoundedCornerShape(50),
            )
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = if (active) 7.dp else 10.dp, top = 7.dp, bottom = 7.dp),
    ) {
        Icon(
            Icons.Filled.List,
            contentDescription = null,
            tint = if (active) PlanetBlue else TextSecondary,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            "筛选",
            style = MaterialTheme.typography.bodySmall,
            color = if (active) PlanetBlue else TextSecondary,
        )
        if (active) {
            Spacer(Modifier.width(5.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(17.dp)
                    .clip(CircleShape)
                    .background(PlanetBlue),
            ) {
                Text("$count", color = Color.White, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun MemoryTabRow(selected: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
    ) {
        MEMORY_TABS.forEachIndexed { index, label ->
            val active = selected == index
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelect(index) },
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        label,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) PlanetBlue else TextSecondary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier
                            .width(18.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (active) PlanetBlue else Color.Transparent),
                    )
                }
            }
        }
    }
}

@Composable
private fun MemoryDayHeader(label: String, count: Int, open: Boolean, onToggle: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onToggle)
            .padding(vertical = 8.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
        )
        Text("$count 条", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        val rotation by animateFloatAsState(
            targetValue = if (open) 180f else 0f,
            animationSpec = tween(160),
            label = "dayChevron",
        )
        Icon(
            Icons.Filled.KeyboardArrowDown,
            contentDescription = if (open) "收起" else "展开",
            tint = TextSecondary,
            modifier = Modifier
                .size(20.dp)
                .rotate(rotation),
        )
    }
}

// ---------------------------------------------------------------------------
// 卡片
// ---------------------------------------------------------------------------

@Composable
internal fun MemoryEntryCard(
    entry: TimelineEntry,
    showDate: Boolean = false,
    onClick: () -> Unit,
) {
    val event = entry.event
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(modifier = Modifier.padding(11.dp)) {
            if (entry.thumbPath != null) {
                LocalImage(
                    path = entry.thumbPath,
                    modifier = Modifier
                        .size(62.dp)
                        .clip(RoundedCornerShape(11.dp)),
                    maxSide = 256,
                )
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Row {
                    Text(
                        event.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (event.isSample) {
                        Spacer(Modifier.width(4.dp))
                        Tag("示例", SoftYellow)
                    }
                    entry.amountFen?.let { amount ->
                        Spacer(Modifier.width(6.dp))
                        Text(
                            Money.formatFen(amount),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = WarmOrange,
                        )
                    }
                }
                if (event.summary.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        event.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (showDate) {
                        MemChip(
                            text = event.eventTime?.let { formatDate(it) }
                                ?: event.timeText.ifBlank { "时间待确认" },
                            background = SpaceSurfaceHigh,
                            color = TextSecondary,
                        )
                    }
                    entry.place?.name?.takeIf { it.isNotBlank() }?.let {
                        MemChip(it, ChipPlaceBg, PlanetBlue)
                    }
                    MemChip(event.eventType.label, ChipTypeBg, ChipTypeFg)
                    if (entry.hasIntent) MemChip("待办", ChipTodoBg, NebulaPurple)
                    if (event.eventTime == null && event.timeText.isNotBlank()) {
                        MemChip(event.timeText, SpaceSurfaceHigh, TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryItemCard(
    item: Item,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenSource: () -> Unit,
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit),
    ) {
        Row(modifier = Modifier.padding(11.dp)) {
            if (item.thumbPath != null) {
                LocalImage(
                    path = item.thumbPath,
                    modifier = Modifier
                        .size(62.dp)
                        .clip(RoundedCornerShape(11.dp)),
                    maxSide = 256,
                )
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Row {
                    Text(
                        item.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (item.isSample) {
                        Spacer(Modifier.width(4.dp))
                        Tag("示例", SoftYellow)
                    }
                    item.priceFen?.let { price ->
                        Spacer(Modifier.width(6.dp))
                        Text(
                            Money.formatFen(price),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = WarmOrange,
                        )
                    }
                }
                if (item.storageLocation.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "存放于 ${item.storageLocation}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = PlanetBlue,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (item.brandModel.isNotBlank()) {
                        MemChip(item.brandModel, SpaceSurfaceHigh, TextSecondary)
                    }
                    if (item.warrantyText.isNotBlank()) {
                        MemChip("保修 ${item.warrantyText}", ChipTypeBg, ChipTypeFg)
                    }
                    item.purchaseAt?.let { MemChip(formatDate(it), SpaceSurfaceHigh, TextSecondary) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onOpenSource, enabled = item.sourceRecordId != null) {
                        Text(
                            "来源",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "删除物品",
                            tint = TextTertiary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryExpenseCard(row: ExpenseRow, onClick: () -> Unit) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    Money.formatFen(row.expense.amountFen, row.expense.currency),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = WarmOrange,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    formatDate(row.expense.occurredAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
            row.eventTitle?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(3.dp))
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                MemChip(row.expense.category, ChipTypeBg, ChipTypeFg)
                row.placeName?.takeIf { it.isNotBlank() }?.let {
                    MemChip(it, ChipPlaceBg, PlanetBlue)
                }
                if (row.expense.isSample) Tag("示例", SoftYellow)
            }
        }
    }
}

@Composable
private fun MemChip(text: String, background: Color, color: Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
private fun MemoryEmptyState(
    kind: String,
    hint: String,
    showClear: Boolean,
    onClear: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 34.dp),
    ) {
        Text("没有符合条件的$kind", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
        Spacer(Modifier.height(6.dp))
        Text(
            hint,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            textAlign = TextAlign.Center,
        )
        if (showClear) {
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onClear) { Text("清除筛选") }
        }
    }
}

private fun emptyHint(query: String, summary: String, showSample: Boolean): String = when {
    query.isNotBlank() -> "搜索“$query”没有结果，换个关键词试试。"
    summary.isNotBlank() -> "$summary 下没有内容。"
    !showSample -> "示例数据已隐藏，可在筛选面板中重新显示。"
    else -> "从「记录」添加一条，或在筛选面板中调整条件。"
}

// ---------------------------------------------------------------------------
// 筛选面板
// ---------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun MemoryFilterSheet(
    session: Int,
    initial: MemFilters,
    placeGroupsProvider: (Boolean) -> List<PlaceGroup>,
    countProvider: (MemFilters) -> Int,
    onDismiss: () -> Unit,
    onApply: (MemFilters) -> Unit,
) {
    var type by remember(session) { mutableStateOf(initial.type) }
    var time by remember(session) { mutableStateOf(initial.time) }
    var place by remember(session) { mutableStateOf(initial.place) }
    var showSample by remember(session) { mutableStateOf(initial.showSample) }
    var page by remember(session) { mutableStateOf(0) }
    var placeSearch by remember(session) { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    fun hideThenDismiss() {
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }

    BackHandler(enabled = page == 1) {
        page = 0
        placeSearch = ""
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SpaceSurface,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.86f).imePadding()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "筛选",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                    )
                    Text(
                        "编辑时先预览数量，点击查看后生效",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                IconButton(onClick = { hideThenDismiss() }) {
                    Icon(Icons.Filled.Close, contentDescription = "关闭")
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (page == 0) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp),
                    ) {
                        FilterSection("类型") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                SheetChip("全部", type == null) { type = null }
                                EventType.entries.forEach { option ->
                                    SheetChip(option.label, type == option) { type = option }
                                }
                            }
                        }
                        HorizontalDivider(color = SpaceBorder.copy(alpha = 0.45f))
                        FilterSection("时间") {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(TimeRange.ALL, TimeRange.THIS_MONTH, TimeRange.THIS_YEAR).forEach { option ->
                                    SheetChip(option.label, time == option) { time = option }
                                }
                            }
                        }
                        HorizontalDivider(color = SpaceBorder.copy(alpha = 0.45f))
                        FilterSection("地点") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SpaceSurfaceHigh.copy(alpha = 0.5f))
                                    .clickable {
                                        page = 1
                                        placeSearch = ""
                                    }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                            ) {
                                Text(
                                    place ?: "全部地点",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (place == null) TextSecondary else PlanetBlue,
                                    modifier = Modifier.weight(1f),
                                )
                                Text("›", color = TextSecondary)
                            }
                        }
                        HorizontalDivider(color = SpaceBorder.copy(alpha = 0.45f))
                        FilterSection("显示示例数据") {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "示例记录带浅色标记，可随时隐藏",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                    )
                                }
                                Switch(checked = showSample, onCheckedChange = { showSample = it })
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                } else {
                    PlacePickerPage(
                        placeSearch = placeSearch,
                        onPlaceSearchChange = { placeSearch = it },
                        selected = place,
                        groups = placeGroupsProvider(showSample),
                        onBack = {
                            page = 0
                            placeSearch = ""
                        },
                        onPick = {
                            place = it
                            page = 0
                            placeSearch = ""
                        },
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        type = null
                        time = TimeRange.ALL
                        place = null
                        page = 0
                        placeSearch = ""
                    },
                    modifier = Modifier.width(96.dp),
                ) { Text("重置") }
                Button(
                    onClick = {
                        onApply(MemFilters(type, time, place, showSample))
                        hideThenDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PlanetBlue),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        "查看 ${countProvider(MemFilters(type, time, place, showSample))} 条结果",
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun FilterSection(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(title, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun SheetChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) PlanetBlue else SpaceSurface)
            .border(
                1.dp,
                if (selected) Color.Transparent else SpaceBorder,
                RoundedCornerShape(50),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) Color.White else TextSecondary,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlacePickerPage(
    placeSearch: String,
    onPlaceSearchChange: (String) -> Unit,
    selected: String?,
    groups: List<PlaceGroup>,
    onBack: () -> Unit,
    onPick: (String?) -> Unit,
) {
    val query = placeSearch.trim()
    val filtered = remember(groups, query) {
        groups.mapNotNull { group ->
            if (query.isNotBlank() && group.city.contains(query, true)) {
                group
            } else {
                val options = group.options.filter { it.name.contains(query, true) }
                if (options.isEmpty()) null else group.copy(options = options)
            }
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回筛选")
            }
            Text(
                "选择地点",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
                modifier = Modifier.weight(1f),
            )
        }
        OutlinedTextField(
            value = placeSearch,
            onValueChange = onPlaceSearchChange,
            placeholder = { Text("搜索地点或城市") },
            singleLine = true,
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.fillMaxSize()) {
            item(key = "all-places") {
                PlaceOptionRow(
                    name = "全部地点",
                    count = null,
                    selected = selected == null,
                    onClick = { onPick(null) },
                )
            }
            filtered.forEach { group ->
                item(key = "city-${group.city}") {
                    Text(
                        group.city,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextTertiary,
                        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
                    )
                }
                items(group.options, key = { "place-${group.city}-${it.name}" }) { option ->
                    PlaceOptionRow(
                        name = option.name,
                        count = option.count,
                        selected = selected == option.name,
                        onClick = { onPick(option.name) },
                    )
                }
            }
            if (filtered.isEmpty()) {
                item(key = "no-place") {
                    Text(
                        "没有匹配的地点",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            }
            item(key = "place-bottom") { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun PlaceOptionRow(
    name: String,
    count: Int?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) PlanetBlue.copy(alpha = 0.1f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
    ) {
        Text(
            name,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) PlanetBlue else TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (count != null) {
            Text("$count", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}

// ---------------------------------------------------------------------------
// 数据筛选
// ---------------------------------------------------------------------------

private data class MemFilters(
    val type: EventType? = null,
    val time: TimeRange = TimeRange.ALL,
    val place: String? = null,
    val showSample: Boolean = true,
) {
    val activeCount: Int
        get() = listOfNotNull(type, place).size + if (time != TimeRange.ALL) 1 else 0

    fun matches(entry: TimelineEntry): Boolean {
        val event = entry.event
        if (!showSample && event.isSample) return false
        if (type != null && event.eventType != type) return false
        val from = timeStart(time)
        if (from != null && (event.eventTime ?: event.createdAt) < from) return false
        if (place != null && entry.place?.name != place) return false
        return true
    }

    fun summary(): String = listOfNotNull(
        when (time) {
            TimeRange.THIS_MONTH -> "本月"
            TimeRange.THIS_YEAR -> "本年"
            TimeRange.ALL -> null
        },
        type?.label,
        place,
    ).joinToString(" · ")
}

private fun timeStart(range: TimeRange): Long? = when (range) {
    TimeRange.THIS_MONTH -> TimeBounds.startOfMonth()
    TimeRange.THIS_YEAR -> TimeBounds.startOfYear()
    TimeRange.ALL -> null
}

private fun filterItems(
    items: List<Item>,
    entries: List<TimelineEntry>,
    filters: MemFilters,
    query: String,
): List<Item> {
    val entryBySource = entries
        .filter { it.event.sourceRecordId != null }
        .associateBy { it.event.sourceRecordId!! }
    val from = timeStart(filters.time)
    val q = query.trim()
    return items.filter { item ->
        val entry = item.sourceRecordId?.let { entryBySource[it] }
        val event = entry?.event
        val placeName = entry?.place?.name
        if (!filters.showSample && item.isSample) return@filter false
        if (filters.type != null && event?.eventType != filters.type) return@filter false
        if (filters.place != null && placeName != filters.place) return@filter false
        if (from != null) {
            val time = event?.eventTime ?: item.purchaseAt ?: event?.createdAt ?: 0L
            if (time < from) return@filter false
        }
        if (q.isNotBlank()) {
            val haystack = listOf(
                item.name,
                item.brandModel,
                item.storageLocation,
                item.warrantyText,
                event?.title.orEmpty(),
                placeName.orEmpty(),
            )
            if (haystack.none { it.contains(q, true) }) return@filter false
        }
        true
    }
}

private fun filterExpenses(
    rows: List<ExpenseRow>,
    entries: List<TimelineEntry>,
    filters: MemFilters,
    query: String,
): List<ExpenseRow> {
    val entryByEvent = entries.associateBy { it.event.id }
    val from = timeStart(filters.time)
    val q = query.trim()
    return rows.filter { row ->
        val expense = row.expense
        val entry = expense.eventId?.let { entryByEvent[it] }
        val event = entry?.event
        val placeName = row.placeName ?: entry?.place?.name
        if (!filters.showSample && expense.isSample) return@filter false
        if (filters.type != null && event?.eventType != filters.type) return@filter false
        if (filters.place != null && placeName != filters.place) return@filter false
        if (from != null) {
            val time = expense.occurredAt ?: event?.eventTime ?: 0L
            if (time < from) return@filter false
        }
        if (q.isNotBlank()) {
            val haystack = listOf(
                expense.category,
                placeName.orEmpty(),
                event?.title.orEmpty(),
                expense.amountFen.toString(),
            )
            if (haystack.none { it.contains(q, true) }) return@filter false
        }
        true
    }
}

// ---------------------------------------------------------------------------
// 地点分组（按城市）
// ---------------------------------------------------------------------------

private data class PlaceOption(
    val name: String,
    val count: Int,
    val latitude: Double?,
    val longitude: Double?,
)

private data class PlaceGroup(val city: String, val options: List<PlaceOption>)

private data class CityCoord(val name: String, val latitude: Double, val longitude: Double)

private val CITY_COORDS = listOf(
    CityCoord("北京", 39.9042, 116.4074),
    CityCoord("上海", 31.2304, 121.4737),
    CityCoord("广州", 23.1291, 113.2644),
    CityCoord("深圳", 22.5431, 114.0579),
    CityCoord("杭州", 30.2741, 120.1551),
    CityCoord("成都", 30.5728, 104.0668),
    CityCoord("重庆", 29.5630, 106.5516),
    CityCoord("武汉", 30.5928, 114.3055),
    CityCoord("西安", 34.3416, 108.9398),
    CityCoord("南京", 32.0603, 118.7969),
    CityCoord("苏州", 31.2989, 120.5853),
    CityCoord("天津", 39.3434, 117.3616),
    CityCoord("长沙", 28.2282, 112.9388),
    CityCoord("郑州", 34.7466, 113.6254),
    CityCoord("青岛", 36.0671, 120.3826),
    CityCoord("厦门", 24.4798, 118.0894),
    CityCoord("昆明", 25.0389, 102.7183),
    CityCoord("大连", 38.9140, 121.6147),
    CityCoord("济南", 36.6512, 117.1201),
    CityCoord("福州", 26.0745, 119.2965),
    CityCoord("合肥", 31.8206, 117.2272),
    CityCoord("宁波", 29.8683, 121.5440),
    CityCoord("无锡", 31.4912, 120.3119),
    CityCoord("佛山", 23.0215, 113.1214),
    CityCoord("东莞", 23.0207, 113.7518),
    CityCoord("沈阳", 41.8057, 123.4315),
    CityCoord("哈尔滨", 45.8038, 126.5349),
    CityCoord("长春", 43.8171, 125.3235),
    CityCoord("石家庄", 38.0428, 114.5149),
    CityCoord("太原", 37.8706, 112.5489),
    CityCoord("南昌", 28.6820, 115.8579),
    CityCoord("贵阳", 26.6470, 106.6302),
    CityCoord("南宁", 22.8170, 108.3665),
    CityCoord("兰州", 36.0611, 103.8343),
    CityCoord("乌鲁木齐", 43.8256, 87.6168),
    CityCoord("海口", 20.0442, 110.1999),
    CityCoord("三亚", 18.2528, 109.5119),
    CityCoord("拉萨", 29.6520, 91.1721),
    CityCoord("银川", 38.4872, 106.2309),
    CityCoord("西宁", 36.6171, 101.7782),
    CityCoord("呼和浩特", 40.8426, 111.7492),
)

private val OVERSEAS_CITY_NAMES = listOf(
    "巴黎", "东京", "悉尼", "伦敦", "纽约", "新加坡", "首尔", "曼谷", "吉隆坡",
)

private fun placeCity(name: String, latitude: Double?, longitude: Double?): String {
    CITY_COORDS.firstOrNull { name.contains(it.name) }?.let { return it.name }
    OVERSEAS_CITY_NAMES.firstOrNull { name.contains(it) }?.let { return it }
    if (latitude != null && longitude != null) {
        var best: String? = null
        var bestDistance = 70.0
        CITY_COORDS.forEach { city ->
            val distance = hypot(
                (latitude - city.latitude) * 111.0,
                (longitude - city.longitude) * 111.0 * cos(Math.toRadians(latitude)),
            )
            if (distance <= 70.0 && distance < bestDistance) {
                best = city.name
                bestDistance = distance
            }
        }
        if (best != null) return best!!
    }
    return "其他地点"
}

private fun buildPlaceGroups(entries: List<TimelineEntry>, showSample: Boolean): List<PlaceGroup> {
    val counts = LinkedHashMap<String, PlaceOption>()
    entries.forEach { entry ->
        if (!showSample && entry.event.isSample) return@forEach
        val place = entry.place ?: return@forEach
        val name = place.name.trim()
        if (name.isBlank()) return@forEach
        val previous = counts[name]
        counts[name] = PlaceOption(
            name = name,
            count = (previous?.count ?: 0) + 1,
            latitude = previous?.latitude ?: place.latitude,
            longitude = previous?.longitude ?: place.longitude,
        )
    }
    return counts.values
        .groupBy { placeCity(it.name, it.latitude, it.longitude) }
        .entries
        .sortedWith(
            compareBy<Map.Entry<String, List<PlaceOption>>>(
                { it.key == "其他地点" },
                { -it.value.sumOf { option -> option.count } },
                { it.key },
            ),
        )
        .map { (city, options) ->
            PlaceGroup(
                city = city,
                options = options.sortedWith(
                    compareByDescending<PlaceOption> { it.count }.thenBy { it.name },
                ),
            )
        }
}

// ---------------------------------------------------------------------------
// 物品档案编辑
// ---------------------------------------------------------------------------

@Composable
private fun ItemEditDialog(
    item: Item,
    isNew: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (Item) -> Unit,
) {
    var name by remember(item.id) { mutableStateOf(item.name) }
    var brand by remember(item.id) { mutableStateOf(item.brandModel) }
    var storage by remember(item.id) { mutableStateOf(item.storageLocation) }
    var warranty by remember(item.id) { mutableStateOf(item.warrantyText) }
    var price by remember(item.id) {
        mutableStateOf(item.priceFen?.let { Money.fenToYuan(it).toPlainString() } ?: "")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "新增物品档案" else "编辑物品档案") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("名称") }, singleLine = true)
                OutlinedTextField(brand, { brand = it }, label = { Text("品牌型号") }, singleLine = true)
                OutlinedTextField(
                    price, { price = it },
                    label = { Text("价格（元）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(storage, { storage = it }, label = { Text("存放位置") }, singleLine = true)
                OutlinedTextField(warranty, { warranty = it }, label = { Text("保修说明") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        item.copy(
                            name = name,
                            brandModel = brand,
                            storageLocation = storage,
                            warrantyText = warranty,
                            priceFen = Money.parseYuanToFen(price),
                        ),
                    )
                },
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
