package com.myworld.planet.ui.people

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.myworld.planet.data.Anniversary
import com.myworld.planet.data.CalendarType
import com.myworld.planet.data.GiftDirection
import com.myworld.planet.data.Interaction
import com.myworld.planet.data.InteractionKind
import com.myworld.planet.data.Money
import com.myworld.planet.data.PersonMemory
import com.myworld.planet.data.PeopleDates
import com.myworld.planet.ui.components.LocalImage
import com.myworld.planet.ui.components.formatDate
import com.myworld.planet.ui.theme.DangerRed
import com.myworld.planet.ui.theme.SoftYellow
import com.myworld.planet.ui.theme.TextPrimary
import com.myworld.planet.ui.theme.TextSecondary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 见面 / 电话 / 消息记录对话框，也可用于编辑已有记录。 */
@Composable
fun InteractionLogDialog(
    personName: String,
    initial: Interaction? = null,
    onDismiss: () -> Unit,
    onSave: (kind: InteractionKind, occurredAt: Long, note: String) -> Unit,
) {
    var kind by remember { mutableStateOf(initial?.kind ?: InteractionKind.MESSAGE) }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    val occurredAt = initial?.occurredAt ?: System.currentTimeMillis()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "记一下 · $personName" else "编辑联系记录") },
        text = {
            Column {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    InteractionKind.entries.forEach { item ->
                        PillChip(item.label, kind == item) { kind = item }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "时间：${formatDate(occurredAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("聊了什么 / 发生了什么") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = note.isNotBlank(),
                onClick = { onSave(kind, occurredAt, note.trim()) },
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 新增纪念日。 */
@Composable
fun AnniversaryEditorDialog(
    personName: String,
    onDismiss: () -> Unit,
    onSave: (title: String, calendar: CalendarType, year: Int?, month: Int, day: Int, note: String) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var calendar by remember { mutableStateOf(CalendarType.SOLAR) }
    var yearText by remember { mutableStateOf("") }
    var monthText by remember { mutableStateOf("") }
    var dayText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加纪念日 · $personName") },
        text = {
            Column {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    CalendarType.entries.forEach { item ->
                        PillChip(item.label, calendar == item) { calendar = item }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("纪念日名称，如 认识纪念日 / 合作一周年") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = monthText,
                        onValueChange = { monthText = it.filter(Char::isDigit).take(2) },
                        label = { Text("月") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = dayText,
                        onValueChange = { dayText = it.filter(Char::isDigit).take(2) },
                        label = { Text("日") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = yearText,
                        onValueChange = { yearText = it.filter(Char::isDigit).take(4) },
                        label = { Text("年份（可选）") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1.4f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = DangerRed, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val month = monthText.toIntOrNull()
                val day = dayText.toIntOrNull()
                val maxDay = if (calendar == CalendarType.LUNAR) 30 else 31
                if (month == null || month !in 1..12 || day == null || day !in 1..maxDay) {
                    error = "请填写有效的月和日"
                    return@TextButton
                }
                onSave(title.ifBlank { "纪念日" }, calendar, yearText.toIntOrNull(), month, day, note)
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 礼金记录对话框。 */
@Composable
fun GiftEditorDialog(
    personName: String,
    onDismiss: () -> Unit,
    onSave: (direction: GiftDirection, amountFen: Long, occasion: String, note: String) -> Unit,
) {
    var direction by remember { mutableStateOf(GiftDirection.GIVEN) }
    var amountText by remember { mutableStateOf("") }
    var occasion by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("人情往来 · $personName") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GiftDirection.entries.forEach { item ->
                        PillChip(item.label, direction == item) { direction = item }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("金额（元）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = occasion,
                    onValueChange = { occasion = it },
                    label = { Text("场合，如 婚礼 / 生日 / 乔迁") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（可选）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = DangerRed, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val fen = Money.parseYuanToFen(amountText)
                if (fen == null || fen <= 0) {
                    error = "请填写有效金额"
                    return@TextButton
                }
                onSave(direction, fen, occasion.ifBlank { "人情往来" }, note)
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 从已有地图记忆中选择照片/事件关联到人物。 */
@Composable
fun MemoryPickerDialog(
    memories: List<PersonMemory>,
    linkedIds: Set<String>,
    onDismiss: () -> Unit,
    onPick: (PersonMemory) -> Unit,
) {
    val candidates = memories.filter { it.eventId !in linkedIds }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("关联照片 / 事件") },
        text = {
            if (candidates.isEmpty()) {
                Text("没有可关联的记忆，请先在「记录」中创建带地点或照片的记忆。", color = TextSecondary)
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(candidates, key = { it.eventId }) { memory ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .padding(4.dp),
                        ) {
                            LocalImage(
                                path = memory.thumbPath ?: memory.imagePath,
                                modifier = Modifier
                                    .size(width = 54.dp, height = 54.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(memory.title, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${formatDate(memory.eventTime)} · ${memory.placeName ?: "未定位"}",
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            TextButton(onClick = { onPick(memory) }) { Text("关联") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

/** 选择联系节奏或生日日期时复用的日期文本。 */
fun monthDayLabel(month: Int, day: Int, calendar: CalendarType): String =
    PeopleDates.formatMonthDay(month, day, calendar)

fun todayText(): String {
    val today = Instant.now().atZone(ZoneId.systemDefault()).toLocalDate()
    return "${today.year}年${today.monthValue}月${today.dayOfMonth}日"
}

fun nowAtNoonToday(): Long {
    val today = LocalDate.now()
    return today.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
}
