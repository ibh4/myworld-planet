package com.myworld.planet.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myworld.planet.AppViewModel
import com.myworld.planet.data.Anniversary
import com.myworld.planet.data.CalendarType
import com.myworld.planet.data.GiftDirection
import com.myworld.planet.data.Interaction
import com.myworld.planet.data.Money
import com.myworld.planet.data.PeopleDates
import com.myworld.planet.data.Person
import com.myworld.planet.data.PersonDetail
import com.myworld.planet.data.PersonMemory
import com.myworld.planet.ui.components.AiGeneratingDialog
import com.myworld.planet.ui.components.EmptyState
import com.myworld.planet.ui.components.GlassCard
import com.myworld.planet.ui.components.GradientTitle
import com.myworld.planet.ui.components.LocalImage
import com.myworld.planet.ui.components.Tag
import com.myworld.planet.ui.components.formatDate
import com.myworld.planet.ui.people.AnniversaryEditorDialog
import com.myworld.planet.ui.people.GiftEditorDialog
import com.myworld.planet.ui.people.InfoLine
import com.myworld.planet.ui.people.InteractionLogDialog
import com.myworld.planet.ui.people.MemoryPickerDialog
import com.myworld.planet.ui.people.PeopleSectionHeader
import com.myworld.planet.ui.people.PersonAvatar
import com.myworld.planet.ui.people.daysLabel
import com.myworld.planet.ui.people.relationColor
import com.myworld.planet.ui.theme.AuroraTeal
import com.myworld.planet.ui.theme.DangerRed
import com.myworld.planet.ui.theme.NebulaPurple
import com.myworld.planet.ui.theme.PlanetBlue
import com.myworld.planet.ui.theme.SoftGreen
import com.myworld.planet.ui.theme.SoftYellow
import com.myworld.planet.ui.theme.TextPrimary
import com.myworld.planet.ui.theme.TextSecondary
import com.myworld.planet.ui.theme.WarmOrange
import kotlinx.coroutines.launch

@Composable
fun PersonDetailScreen(
    viewModel: AppViewModel,
    personId: String,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onOpenEvent: (String) -> Unit,
    onContact: () -> Unit,
    onOpenPerson: (String) -> Unit,
    onOpenMemories: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var detail by remember { mutableStateOf<PersonDetail?>(null) }
    var reloadKey by remember { mutableStateOf(0) }
    var showLog by remember { mutableStateOf(false) }
    var logEditing by remember { mutableStateOf<Interaction?>(null) }
    var showAnniversary by remember { mutableStateOf(false) }
    var showGift by remember { mutableStateOf(false) }
    var showMemoryPicker by remember { mutableStateOf(false) }
    var memoryCandidates by remember { mutableStateOf<List<PersonMemory>>(emptyList()) }
    var deleteInteraction by remember { mutableStateOf<Interaction?>(null) }
    var deleteAnniversary by remember { mutableStateOf<Anniversary?>(null) }
    var deleteGiftId by remember { mutableStateOf<String?>(null) }
    var showDeletePerson by remember { mutableStateOf(false) }
    var showChatInput by remember { mutableStateOf(false) }
    var chatText by remember { mutableStateOf("") }
    var aiLoading by remember { mutableStateOf(false) }
    var aiText by remember { mutableStateOf<String?>(null) }
    var aiTitle by remember { mutableStateOf("AI 建议") }
    var aiCanSaveInteraction by remember { mutableStateOf(false) }

    LaunchedEffect(personId, reloadKey) {
        detail = viewModel.personDetail(personId)
    }
    LaunchedEffect(showMemoryPicker) {
        if (showMemoryPicker) memoryCandidates = viewModel.allMemories()
    }

    val data = detail
    if (data == null) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            TextButton(onClick = onBack) { Text("返回") }
            Text("正在读取人脉…", color = TextSecondary)
        }
        return
    }
    val person = data.person
    val nextBirthday = PeopleDates.nextBirthday(person)
    val nextMeet = PeopleDates.nextMeetAnniversary(person.meetAt)

    fun runAi(title: String, canSave: Boolean, block: suspend () -> Result<String>) {
        scope.launch {
            aiLoading = true
            val result = block()
            aiLoading = false
            result.onSuccess {
                aiTitle = title
                aiCanSaveInteraction = canSave
                aiText = it
            }.onFailure {
                viewModel.postMessage(it.message ?: "AI 生成失败")
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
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
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = "编辑人脉", tint = TextSecondary)
            }
            IconButton(onClick = { showDeletePerson = true }) {
                Icon(Icons.Filled.Delete, contentDescription = "删除人脉", tint = DangerRed)
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            PersonAvatar(person.avatarPath, person.name, 72.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                GradientTitle(person.name)
                Spacer(Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    Tag(person.relationText, relationColor(person.relation))
                    person.tags.take(4).forEach { Tag(it, PlanetBlue) }
                    if (person.isSample) Tag("示例", SoftYellow)
                    if (person.aiOptOut) Tag("AI 已停用", TextSecondary)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onContact,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = PlanetBlue),
            ) { Text("联系TA") }
            OutlinedButton(onClick = { logEditing = null; showLog = true }, modifier = Modifier.weight(1f)) {
                Text("记一下")
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                runAi("今天的下一步", false) { viewModel.aiNextStep(personId) }
            },
            enabled = !aiLoading && !person.aiOptOut,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Filled.Star, contentDescription = null, tint = NebulaPurple)
            Spacer(Modifier.width(6.dp))
            Text(if (aiLoading) "端侧模型思考中…" else "AI 帮我想下一步")
        }
        Spacer(Modifier.height(12.dp))

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                InfoLine("生日", person.birthdayText + (nextBirthday?.let { " · " + daysLabel(PeopleDates.daysUntil(it)) } ?: ""))
                if (person.birthdayYear != null) {
                    InfoLine("出生年份", "${person.birthdayYear} 年")
                }
                InfoLine(
                    "认识纪念日",
                    person.meetAt?.let { PeopleDates.formatDate(it) } ?: "未填写",
                )
                if (person.meetAt != null && nextMeet != null) {
                    InfoLine("下次纪念", "${PeopleDates.formatMonthDay(nextMeet)} · ${daysLabel(PeopleDates.daysUntil(nextMeet))}")
                }
                InfoLine("联系节奏", if (person.cadenceDays > 0) "每 ${person.cadenceDays} 天" else "未设置")
                InfoLine("上次联系", person.lastContactAt?.let { formatDate(it) } ?: "还没有记录")
                InfoLine(
                    "下次联系",
                    person.nextContactAt?.let { "${formatDate(it)} · ${daysLabel(PeopleDates.daysUntil(it))}" } ?: "未安排",
                )
                if (person.phone.isNotBlank()) {
                    InfoLine("电话", person.phone)
                }
                if (person.note.isNotBlank()) {
                    InfoLine("备注", person.note)
                }
                person.introducerId?.let { id ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        Text("介绍人", style = MaterialTheme.typography.bodySmall, color = TextSecondary, modifier = Modifier.width(78.dp))
                        TextButton(onClick = { onOpenPerson(id) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                            Text(person.introducerName ?: "查看")
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        PeopleSectionHeader("共同记忆", action = {
            Row {
                if (data.memories.isNotEmpty()) {
                    TextButton(onClick = onOpenMemories) { Text("查看全部") }
                }
                TextButton(onClick = { showMemoryPicker = true }) { Text("关联") }
            }
        })
        Spacer(Modifier.height(6.dp))
        if (data.memories.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text("还没有关联照片或事件", color = TextPrimary)
                    Text(
                        "把地图上的照片和事件关联到 TA，回忆就能按人串起来。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = { showMemoryPicker = true }) { Text("选择记忆") }
                }
            }
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(data.memories, key = { it.eventId }) { memory ->
                    Box(modifier = Modifier.width(176.dp)) {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenEvent(memory.eventId) },
                        ) {
                            Column {
                                LocalImage(
                                    path = memory.thumbPath ?: memory.imagePath,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(104.dp)
                                        .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)),
                                )
                                Column(Modifier.padding(9.dp)) {
                                    Text(
                                        memory.title,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        "${formatDate(memory.eventTime)} · ${memory.placeName ?: "未定位"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    viewModel.unlinkEvent(personId, memory.eventId)
                                    reloadKey++
                                }
                            },
                            modifier = Modifier.align(Alignment.TopEnd),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "取消关联", tint = TextSecondary)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        PeopleSectionHeader("联系记录", action = {
            Row {
                TextButton(onClick = {
                    showChatInput = true
                }) { Text("AI 整理聊天") }
                TextButton(onClick = { logEditing = null; showLog = true }) { Text("记一下") }
            }
        })
        Spacer(Modifier.height(6.dp))
        if (data.interactions.isEmpty()) {
            EmptyState("还没有联系记录", "见面、电话、消息都可以记一下，AI 建议会更准确。")
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                data.interactions.forEach { interaction ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Tag(interaction.kind.label, PlanetBlue)
                                    Spacer(Modifier.width(6.dp))
                                    Text(formatDate(interaction.occurredAt), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(interaction.note.ifBlank { "（无备注）" }, color = TextPrimary)
                                interaction.eventTitle?.let {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "关联记忆：$it",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AuroraTeal,
                                    )
                                }
                            }
                            IconButton(onClick = { logEditing = interaction; showLog = true }) {
                                Icon(Icons.Filled.Edit, contentDescription = "编辑", tint = TextSecondary)
                            }
                            IconButton(onClick = { deleteInteraction = interaction }) {
                                Icon(Icons.Filled.Delete, contentDescription = "删除", tint = DangerRed)
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        PeopleSectionHeader("纪念日", action = {
            TextButton(onClick = { showAnniversary = true }) { Text("添加") }
        })
        Spacer(Modifier.height(6.dp))
        if (data.anniversaries.isEmpty()) {
            EmptyState("还没有纪念日", "认识纪念日、合作周年等都可以添加。")
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                data.anniversaries.forEach { anniversary ->
                    val next = PeopleDates.nextAnniversary(anniversary)
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(anniversary.title, color = TextPrimary, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${anniversary.calendar.label} ${anniversary.dateText} · ${daysLabel(PeopleDates.daysUntil(next))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                            IconButton(onClick = { deleteAnniversary = anniversary }) {
                                Icon(Icons.Filled.Delete, contentDescription = "删除", tint = DangerRed)
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        PeopleSectionHeader("人情往来", action = {
            TextButton(onClick = { showGift = true }) { Text("添加") }
        })
        Spacer(Modifier.height(6.dp))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Column {
                        Text("我送出", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text(Money.formatFen(data.givenFen), color = WarmOrange, fontWeight = FontWeight.SemiBold)
                    }
                    Column {
                        Text("我收到", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text(Money.formatFen(data.receivedFen), color = SoftGreen, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (data.gifts.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    data.gifts.forEach { gift ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 4.dp),
                        ) {
                            Tag(
                                gift.direction.label,
                                if (gift.direction == GiftDirection.GIVEN) WarmOrange else SoftGreen,
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(gift.occasion, color = TextPrimary)
                                Text(formatDate(gift.occurredAt), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            Text(
                                (if (gift.direction == GiftDirection.GIVEN) "-" else "+") + Money.formatFen(gift.amountFen),
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            IconButton(onClick = { deleteGiftId = gift.id }) {
                                Icon(Icons.Filled.Delete, contentDescription = "删除", tint = DangerRed, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(32.dp))
    }

    if (showLog) {
        InteractionLogDialog(
            personName = person.name,
            initial = logEditing,
            onDismiss = { showLog = false },
            onSave = { kind, occurredAt, note ->
                scope.launch {
                    val result = if (logEditing == null) {
                        viewModel.addInteraction(personId, kind, occurredAt, note)
                    } else {
                        viewModel.updateInteraction(logEditing!!.id, kind, occurredAt, note)
                    }
                    result.onSuccess { reloadKey++ }
                        .onFailure { viewModel.postMessage(it.message ?: "保存失败") }
                    showLog = false
                    logEditing = null
                }
            },
        )
    }

    if (showAnniversary) {
        AnniversaryEditorDialog(
            personName = person.name,
            onDismiss = { showAnniversary = false },
            onSave = { title, calendar, year, month, day, note ->
                scope.launch {
                    viewModel.addAnniversary(
                        Anniversary(
                            id = "",
                            personId = personId,
                            title = title,
                            year = year,
                            month = month,
                            day = day,
                            calendar = calendar,
                            note = note,
                        ),
                    ).onSuccess { reloadKey++ }
                        .onFailure { viewModel.postMessage(it.message ?: "保存失败") }
                    showAnniversary = false
                }
            },
        )
    }

    if (showGift) {
        GiftEditorDialog(
            personName = person.name,
            onDismiss = { showGift = false },
            onSave = { direction, amountFen, occasion, note ->
                scope.launch {
                    viewModel.addGift(
                        personId, direction, amountFen, occasion,
                        System.currentTimeMillis(), note,
                    ).onSuccess { reloadKey++ }
                        .onFailure { viewModel.postMessage(it.message ?: "保存失败") }
                    showGift = false
                }
            },
        )
    }

    if (showMemoryPicker) {
        MemoryPickerDialog(
            memories = memoryCandidates,
            linkedIds = data.memories.map { it.eventId }.toSet(),
            onDismiss = { showMemoryPicker = false },
            onPick = { memory ->
                scope.launch {
                    viewModel.linkEvent(personId, memory.eventId)
                    reloadKey++
                    showMemoryPicker = false
                }
            },
        )
    }

    if (showChatInput) {
        AlertDialog(
            onDismissRequest = { showChatInput = false },
            title = { Text("AI 整理聊天记录") },
            text = {
                Column {
                    Text(
                        "粘贴你和 ${person.name} 的聊天记录或要点，端侧模型会提取近况、待跟进的事和约定。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = chatText,
                        onValueChange = { chatText = it },
                        minLines = 6,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "AI 生成，请核对后使用。若为 TA 开启了「不用于 AI」，此操作会被拒绝。",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = chatText.isNotBlank() && !aiLoading,
                    onClick = {
                        showChatInput = false
                        runAi("AI 整理的聊天要点", true) {
                            viewModel.aiSummarizeChat(personId, chatText)
                        }
                    },
                ) { Text(if (aiLoading) "提取中…" else "提取要点") }
            },
            dismissButton = { TextButton(onClick = { showChatInput = false }) { Text("取消") } },
        )
    }

    if (aiLoading) {
        AiGeneratingDialog(streaming = viewModel.aiStreaming, onStop = { viewModel.cancelAi() })
    }

    aiText?.let { text ->
        AlertDialog(
            onDismissRequest = { aiText = null },
            title = { Text("$aiTitle · AI 生成") },
            text = {
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    Text(text, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "内容由端侧 MiniCPM-V 生成，可能存在偏差，请核对后使用。",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("AI 生成", text))
                        viewModel.postMessage("已复制 AI 生成内容")
                    }) { Text("复制") }
                    if (aiCanSaveInteraction) {
                        TextButton(onClick = {
                            scope.launch {
                                viewModel.addInteraction(
                                    personId,
                                    com.myworld.planet.data.InteractionKind.MESSAGE,
                                    System.currentTimeMillis(),
                                    text,
                                ).onSuccess { reloadKey++ }
                                aiText = null
                            }
                        }) { Text("存为联系记录") }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { aiText = null }) { Text("关闭") } },
        )
    }

    deleteInteraction?.let { interaction ->
        AlertDialog(
            onDismissRequest = { deleteInteraction = null },
            title = { Text("删除这条联系记录？") },
            text = { Text("删除后会重新计算上次联系时间与下次提醒。") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        viewModel.deleteInteraction(interaction.id).onSuccess { reloadKey++ }
                        deleteInteraction = null
                    }
                }) { Text("删除", color = DangerRed) }
            },
            dismissButton = { TextButton(onClick = { deleteInteraction = null }) { Text("取消") } },
        )
    }

    deleteAnniversary?.let { anniversary ->
        AlertDialog(
            onDismissRequest = { deleteAnniversary = null },
            title = { Text("删除纪念日？") },
            text = { Text(anniversary.title) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        viewModel.deleteAnniversary(anniversary.id).onSuccess { reloadKey++ }
                        deleteAnniversary = null
                    }
                }) { Text("删除", color = DangerRed) }
            },
            dismissButton = { TextButton(onClick = { deleteAnniversary = null }) { Text("取消") } },
        )
    }

    deleteGiftId?.let { giftId ->
        AlertDialog(
            onDismissRequest = { deleteGiftId = null },
            title = { Text("删除这条礼金记录？") },
            text = { Text("删除后人情往来统计会同步更新。") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        viewModel.deleteGift(giftId).onSuccess { reloadKey++ }
                        deleteGiftId = null
                    }
                }) { Text("删除", color = DangerRed) }
            },
            dismissButton = { TextButton(onClick = { deleteGiftId = null }) { Text("取消") } },
        )
    }

    if (showDeletePerson) {
        AlertDialog(
            onDismissRequest = { showDeletePerson = false },
            title = { Text("删除 ${person.name}？") },
            text = { Text("会删除 TA 的联系记录、纪念日、礼金和记忆关联；地图记忆本身不会被删除。") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        viewModel.deletePerson(personId).onSuccess { onBack() }
                        showDeletePerson = false
                    }
                }) { Text("删除", color = DangerRed) }
            },
            dismissButton = { TextButton(onClick = { showDeletePerson = false }) { Text("取消") } },
        )
    }
}
