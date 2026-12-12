package com.myworld.planet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.myworld.planet.AppViewModel
import com.myworld.planet.data.DetailBundle
import com.myworld.planet.data.EventType
import com.myworld.planet.data.Money
import com.myworld.planet.ui.components.GlassCard
import com.myworld.planet.ui.components.GradientTitle
import com.myworld.planet.ui.components.LocalImage
import com.myworld.planet.ui.components.SectionTitle
import com.myworld.planet.ui.components.Tag
import com.myworld.planet.ui.components.epochOfLocalDate
import com.myworld.planet.ui.components.formatDate
import com.myworld.planet.ui.components.formatDateTime
import com.myworld.planet.ui.theme.AuroraTeal
import com.myworld.planet.ui.theme.DangerRed
import com.myworld.planet.ui.theme.NebulaPurple
import com.myworld.planet.ui.theme.PlanetBlue
import com.myworld.planet.ui.theme.SoftYellow
import com.myworld.planet.ui.theme.TextPrimary
import com.myworld.planet.ui.theme.TextSecondary
import com.myworld.planet.ui.theme.WarmOrange
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    viewModel: AppViewModel,
    eventId: String,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var bundle by remember { mutableStateOf<DetailBundle?>(null) }
    var showEdit by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var showRawDraft by remember { mutableStateOf(false) }

    LaunchedEffect(eventId) {
        bundle = viewModel.detail(eventId)
    }

    val data = bundle
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                Spacer(Modifier.width(4.dp))
                Text("返回")
            }
            Spacer(Modifier.weight(1f))
            data?.let {
                IconButton(onClick = { showEdit = true }) {
                    Icon(Icons.Filled.Edit, contentDescription = "编辑记录", tint = TextSecondary)
                }
                IconButton(onClick = { showDelete = true }) {
                    Icon(Icons.Filled.Delete, contentDescription = "删除记录", tint = DangerRed)
                }
            }
        }

        if (data == null) {
            Text("记录不存在或已被删除。", color = TextSecondary, modifier = Modifier.padding(vertical = 24.dp))
            return@Column
        }

        GradientTitle(data.event.title)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tag(data.event.eventType.label, PlanetBlue)
            if (data.event.isSample) {
                Spacer(Modifier.width(6.dp))
                Tag("示例数据", SoftYellow)
            }
        }
        Spacer(Modifier.height(10.dp))

        data.record?.imagePath?.let { path ->
            LocalImage(
                path = path,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                maxSide = 1024,
            )
            Spacer(Modifier.height(10.dp))
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                InfoLine("时间", formatDate(data.event.eventTime))
                data.event.timeText.takeIf { it.isNotBlank() }?.let { InfoLine("时间原文", it) }
                InfoLine("地点", data.place?.name?.ifBlank { "未填写" } ?: "未定位")
                data.place?.let { place ->
                    if (place.latitude != null && place.longitude != null) {
                        InfoLine(
                            "坐标",
                            "%.4f, %.4f（${coordinateSourceLabel(place.coordinateSource)}，${accuracyLabel(place.accuracy)}）"
                                .format(place.latitude, place.longitude),
                        )
                    } else {
                        InfoLine("坐标", "无可靠坐标（不会显示在地球上）")
                    }
                }
                if (data.event.summary.isNotBlank()) {
                    InfoLine("摘要", data.event.summary)
                }
                InfoLine("创建时间", formatDateTime(data.event.createdAt))
                InfoLine("修改时间", formatDateTime(data.event.updatedAt))
            }
        }

        if (data.record?.imagePath != null) {
            Spacer(Modifier.height(12.dp))
            SectionTitle("图片识别")
            Spacer(Modifier.height(8.dp))
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        "画面内容",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary,
                    )
                    Text(
                        data.event.summary.ifBlank { "暂无画面描述" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                    )
                    Text(
                        "图片中的文字",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary,
                    )
                    Text(
                        data.record.modelText?.takeIf { it.isNotBlank() }
                            ?: "未识别到文字（可在记录页用 AI 重新整理）",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                    )
                }
            }
        }

        data.expense?.let { expense ->
            Spacer(Modifier.height(12.dp))
            SectionTitle("关联消费")
            Spacer(Modifier.height(8.dp))
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            Money.formatFen(expense.amountFen, expense.currency),
                            style = MaterialTheme.typography.headlineSmall,
                            color = WarmOrange,
                        )
                        Text(
                            "${expense.kind.label} · ${expense.category} · ${formatDate(expense.occurredAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
            }
        }

        data.item?.let { item ->
            Spacer(Modifier.height(12.dp))
            SectionTitle("物品档案")
            Spacer(Modifier.height(8.dp))
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(item.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    if (item.brandModel.isNotBlank()) Text("型号：${item.brandModel}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    item.priceFen?.let { Text("价格：${Money.formatFen(it)}", style = MaterialTheme.typography.bodySmall, color = TextSecondary) }
                    if (item.storageLocation.isNotBlank()) Text("存放：${item.storageLocation}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    if (item.warrantyText.isNotBlank()) Text("保修：${item.warrantyText}", style = MaterialTheme.typography.bodySmall, color = AuroraTeal)
                }
            }
        }

        if (data.intents.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            SectionTitle("关联待办")
            Spacer(Modifier.height(8.dp))
            data.intents.forEach { intent ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                intent.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            Tag(intent.status.label, NebulaPurple)
                        }
                        Text(
                            "分类：${intent.type} · 截止：${intent.dueText.ifBlank { formatDate(intent.dueAt) }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        data.record?.let { record ->
            Spacer(Modifier.height(12.dp))
            SectionTitle("原始记录")
            Spacer(Modifier.height(8.dp))
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("用户原始输入", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                    Text(
                        record.rawText.ifBlank { "（无文字输入）" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                    )
                    record.modelText?.takeIf { it.isNotBlank() }?.let { text ->
                        Text("模型提取的文字", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                        Text(text, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    }
                    if (record.draftJson != null) {
                        TextButton(onClick = { showRawDraft = !showRawDraft }) {
                            Text(if (showRawDraft) "收起模型原始输出" else "查看模型原始输出")
                        }
                        if (showRawDraft) {
                            Text(
                                record.draftJson,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
    }

    if (showEdit && data != null) {
        EventEditDialog(
            bundle = data,
            onDismiss = { showEdit = false },
            onSave = { title, summary, type, time, timeText, placeName, lat, lon, confirmed ->
                scope.launch {
                    val result = viewModel.updateEvent(
                        eventId = eventId,
                        title = title,
                        summary = summary,
                        eventType = type,
                        eventTime = time,
                        timeText = timeText,
                        placeName = placeName,
                        latitude = lat,
                        longitude = lon,
                        coordinateSource = "user",
                        accuracy = if (lat != null) "city" else "text",
                        placeConfirmed = confirmed,
                    )
                    showEdit = false
                    result.onFailure { viewModel.postMessage("更新失败：${it.message ?: "未知错误"}") }
                    if (result.isSuccess) bundle = viewModel.detail(eventId)
                }
            },
        )
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("删除这条记录？") },
            text = { Text("会同时删除与它关联的消费、物品和待办；如该记录被其他记录引用，图片不会误删。此操作不可撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        viewModel.deleteEvent(eventId)
                        showDelete = false
                        onBack()
                    }
                }) { Text("删除", color = DangerRed) }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            modifier = Modifier.width(76.dp),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = TextPrimary,
            fontWeight = FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun coordinateSourceLabel(source: String): String = when (source) {
    "city_center" -> "城市级大致位置"
    "exif" -> "照片 EXIF"
    "user" -> "用户填写"
    else -> "仅文字地点"
}

private fun accuracyLabel(accuracy: String): String = when (accuracy) {
    "exact" -> "精确坐标"
    "city" -> "城市级"
    else -> "无坐标"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventEditDialog(
    bundle: DetailBundle,
    onDismiss: () -> Unit,
    onSave: (
        String, String, EventType, Long?, String, String, Double?, Double?, Boolean,
    ) -> Unit,
) {
    var title by remember { mutableStateOf(bundle.event.title) }
    var summary by remember { mutableStateOf(bundle.event.summary) }
    var type by remember { mutableStateOf(bundle.event.eventType) }
    var time by remember { mutableStateOf(bundle.event.eventTime) }
    var timeText by remember { mutableStateOf(bundle.event.timeText) }
    var placeName by remember { mutableStateOf(bundle.place?.name.orEmpty()) }
    var lat by remember { mutableStateOf(bundle.place?.latitude) }
    var lon by remember { mutableStateOf(bundle.place?.longitude) }
    var confirmed by remember { mutableStateOf(bundle.place?.confirmed ?: false) }
    var showTypeMenu by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑记录") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("标题 *") }, singleLine = true)
                OutlinedTextField(summary, { summary = it }, label = { Text("摘要") }, minLines = 2)
                Column {
                    OutlinedButton(
                        onClick = { showTypeMenu = true },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("类型：${type.label}", modifier = Modifier.weight(1f), color = TextPrimary)
                        Text("▾", color = TextSecondary)
                    }
                    DropdownMenu(expanded = showTypeMenu, onDismissRequest = { showTypeMenu = false }) {
                        EventType.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                onClick = {
                                    type = option
                                    showTypeMenu = false
                                },
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { showDatePicker = true }, shape = RoundedCornerShape(50)) {
                        Text(if (time == null) "选择日期" else formatDate(time))
                    }
                    if (time != null) {
                        TextButton(onClick = { time = null }) { Text("清除") }
                    }
                }
                OutlinedTextField(
                    timeText,
                    { timeText = it },
                    label = { Text("时间原文") },
                    singleLine = true,
                )
                OutlinedTextField(
                    placeName,
                    { placeName = it },
                    label = { Text("地点名称") },
                    singleLine = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = lat?.toString().orEmpty(),
                        onValueChange = { lat = it.toDoubleOrNull() },
                        label = { Text("纬度") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = lon?.toString().orEmpty(),
                        onValueChange = { lon = it.toDoubleOrNull() },
                        label = { Text("经度") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = confirmed, onCheckedChange = { confirmed = it })
                    Text(
                        "确认坐标可用（仅确认后才会显示在地球）",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank() &&
                    (lat?.let { it in -90.0..90.0 } ?: true) &&
                    (lon?.let { it in -180.0..180.0 } ?: true),
                onClick = {
                    onSave(title, summary, type, time, timeText, placeName, lat, lon, confirmed)
                },
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )

    if (showDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = time?.let { millis ->
                Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            },
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val selected = state.selectedDateMillis
                    if (selected != null) {
                        val date = Instant.ofEpochMilli(selected).atZone(ZoneOffset.UTC).toLocalDate()
                        time = epochOfLocalDate(date.year, date.monthValue, date.dayOfMonth)
                    }
                    showDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("取消") } },
        ) { DatePicker(state = state) }
    }
}
