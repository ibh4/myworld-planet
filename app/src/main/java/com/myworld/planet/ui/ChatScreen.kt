package com.myworld.planet.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myworld.planet.AppViewModel
import com.myworld.planet.ai.ChatDraft
import com.myworld.planet.ai.ChatDraftBuilder
import com.myworld.planet.ai.ChatRecordCue
import com.myworld.planet.ai.ModelLoadStatus
import com.myworld.planet.data.ChatMessage
import com.myworld.planet.data.ImageStore
import com.myworld.planet.data.Money
import com.myworld.planet.ui.components.GlassCard
import com.myworld.planet.ui.components.GradientTitle
import com.myworld.planet.ui.components.KeepScreenOn
import com.myworld.planet.ui.components.LocalImage
import com.myworld.planet.ui.components.Tag
import com.myworld.planet.ui.components.formatDate
import com.myworld.planet.ui.components.formatDateTime
import com.myworld.planet.ui.theme.AuroraTeal
import com.myworld.planet.ui.theme.DangerRed
import com.myworld.planet.ui.theme.PlanetBlue
import com.myworld.planet.ui.theme.SoftGreen
import com.myworld.planet.ui.theme.SoftYellow
import com.myworld.planet.ui.theme.SpaceSurfaceHigh
import com.myworld.planet.ui.theme.TextPrimary
import com.myworld.planet.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 端侧对话页：MiniCPM-V 在本机生成，消息保存在本地数据库。 */
@Composable
fun ChatScreen(
    viewModel: AppViewModel,
    onOpenDetail: (String) -> Unit,
    onOpenModel: () -> Unit,
    scrollToTopTick: Int = 0,
) {
    val modelState by viewModel.modelManager.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    var input by rememberSaveable { mutableStateOf("") }
    var showClear by remember { mutableStateOf(false) }
    var elapsedSeconds by remember { mutableStateOf(0) }
    var hasNewReply by remember { mutableStateOf(false) }
    var pendingImage by remember { mutableStateOf<ImageStore.Saved?>(null) }
    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = viewModel.importImage(uri)
                if (saved == null) {
                    viewModel.postMessage("无法读取所选图片。")
                } else {
                    pendingImage = saved
                }
            }
        }
    }
    val messages = viewModel.chatMessages
    val busy = viewModel.chatBusy
    val chatError = viewModel.chatError
    val imageResults = viewModel.chatImageResults
    val streaming = viewModel.chatStreaming
    val modelLoaded = modelState.loadStatus == ModelLoadStatus.LOADED

    // 生成期间保持亮屏，避免用户盯着进度时屏幕自动熄灭
    KeepScreenOn(busy)

    LaunchedEffect(messages.size, busy, streaming.length) {
        if (messages.isEmpty()) return@LaunchedEffect
        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        val nearBottom = lastVisible >= messages.size - 2
        val sentByUser = messages.lastOrNull()?.role == "user"
        if (nearBottom || sentByUser) {
            listState.scrollToItem(if (busy) messages.size else messages.lastIndex)
            hasNewReply = false
        } else if (!busy) {
            hasNewReply = true
        }
    }

    LaunchedEffect(busy) {
        if (busy) {
            val startedAt = System.currentTimeMillis()
            while (true) {
                elapsedSeconds = ((System.currentTimeMillis() - startedAt) / 1000).toInt()
                delay(1000)
            }
        } else {
            elapsedSeconds = 0
        }
    }

    LaunchedEffect(scrollToTopTick) {
        if (scrollToTopTick > 0 && messages.isNotEmpty()) {
            listState.animateScrollToItem(0)
        }
    }

    fun send(text: String = input) {
        val image = pendingImage
        if ((text.isBlank() && image == null) || busy) return
        val recordLike = image != null || ChatRecordCue.looksLikeRecord(text)
        if (!modelLoaded && !recordLike) {
            viewModel.searchChatImages(text)
            viewModel.postMessage("本机模型尚未加载；已先为你检索本地图片。")
            return
        }
        viewModel.sendChat(text, image?.fullPath, image?.thumbPath)
        input = ""
        pendingImage = null
        keyboard?.hide()
    }

    Column(modifier = Modifier.fillMaxSize().imePadding()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp),
        ) {
            GradientTitle("对话", modifier = Modifier.weight(1f))
            Text(
                if (modelLoaded) "本机模型已连接" else "本机模型未连接",
                style = MaterialTheme.typography.labelSmall,
                color = if (modelLoaded) SoftGreen else TextSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onOpenModel)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
            if (messages.isNotEmpty()) {
                IconButton(onClick = { showClear = true }) {
                    Icon(Icons.Filled.Delete, contentDescription = "清空对话", tint = DangerRed)
                }
            }
        }

        if (!modelLoaded) {
            GlassCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        if (modelState.loadStatus == ModelLoadStatus.LOADING) "MiniCPM-V 正在加载…" else "加载 MiniCPM-V 后即可在本机对话",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    if (modelState.loadStatus == ModelLoadStatus.LOADING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = PlanetBlue,
                        )
                    } else {
                        Button(
                            onClick = { scope.launch { viewModel.modelManager.loadModel() } },
                            colors = ButtonDefaults.buttonColors(containerColor = PlanetBlue),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) { Text("加载模型") }
                    }
                }
            }
        }

        if (imageResults.isNotEmpty()) {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(
                    "找到 ${imageResults.size} 张相关图片",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(imageResults, key = { it.eventId }) { hit ->
                        GlassCard(
                            modifier = Modifier
                                .width(132.dp)
                                .clickable { onOpenDetail(hit.eventId) },
                        ) {
                            Column {
                                LocalImage(
                                    path = hit.thumbPath ?: hit.imagePath,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(76.dp),
                                )
                                Column(Modifier.padding(8.dp)) {
                                    Text(
                                        hit.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        hit.ocrText.ifBlank { hit.summary }
                                            .ifBlank { "图片" }
                                            .take(28),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        if (messages.isEmpty()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 24.dp),
            ) {
                Text("你好，我是小万。", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    "可以问我今天该联系谁、帮你写一条消息，或者直接说「帮我记一下…」，我会生成记录卡片。",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(14.dp))
                listOf(
                    "帮我记一下明天7点起来",
                    "帮我看看今天该联系谁",
                    "给我写一条给周宁的问候消息",
                    "总结一下我的人脉",
                ).forEach { prompt ->
                    TextButton(onClick = { send(prompt) }) {
                        Text("「$prompt」")
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(messages, key = { it.id }) { message ->
                    ChatBubble(
                        message = message,
                        onSaveDraft = { viewModel.saveChatDraft(message.id) },
                        onDismissDraft = { viewModel.dismissChatDraft(message.id) },
                        onOpenDetail = onOpenDetail,
                    )
                }
                if (busy) {
                    item(key = "streaming") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (streaming.isNotBlank()) {
                                // 实时输出：模型每生成一段就立即显示
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.86f)
                                        .clip(
                                            RoundedCornerShape(
                                                topStart = 16.dp,
                                                topEnd = 16.dp,
                                                bottomStart = 4.dp,
                                                bottomEnd = 16.dp,
                                            ),
                                        )
                                        .background(SpaceSurfaceHigh)
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                ) {
                                    Text(
                                        streaming,
                                        color = TextPrimary,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(SpaceSurfaceHigh)
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = AuroraTeal,
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                "${viewModel.chatPhase.ifBlank { "正在本机生成" }} · ${elapsedSeconds} 秒",
                                                color = TextSecondary,
                                            )
                                        }
                                    }
                                }
                            }
                            TextButton(onClick = { viewModel.cancelChat() }) { Text("停止生成") }
                        }
                    }
                }
            }
        }

        if (hasNewReply && messages.isNotEmpty()) {
            TextButton(
                onClick = {
                    scope.launch {
                        listState.scrollToItem(if (busy) messages.size else messages.lastIndex)
                        hasNewReply = false
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("查看新回复") }
        }

        chatError?.let { error ->
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    val stopped = error == "已停止生成。"
                    Text(
                        if (stopped) "已停止生成" else "生成失败：$error",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (stopped) TextSecondary else DangerRed,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { viewModel.retryChat() }) { Text("重试") }
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        pendingImage?.let { image ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                LocalImage(
                    path = image.thumbPath ?: image.fullPath,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "已添加图片，可补充一句话或直接发送",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { pendingImage = null }) { Text("移除") }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            IconButton(
                onClick = {
                    imagePicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                enabled = !busy,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(SpaceSurfaceHigh),
            ) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = "添加图片",
                    tint = if (busy) TextSecondary else PlanetBlue,
                )
            }
            Spacer(Modifier.width(8.dp))
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("和小万说点什么…") },
                maxLines = 4,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            val canSend = (input.isNotBlank() || pendingImage != null) && !busy
            IconButton(
                onClick = { send() },
                enabled = canSend,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (canSend) PlanetBlue else SpaceSurfaceHigh),
            ) {
                Icon(
                    Icons.Filled.Send,
                    contentDescription = "发送",
                    tint = if (canSend) Color.White else TextSecondary,
                )
            }
        }
    }

    if (showClear) {
        AlertDialog(
            onDismissRequest = { showClear = false },
            title = { Text("清空对话？") },
            text = { Text("会删除本机保存的全部对话消息，且无法恢复。生活记录和人脉不会受影响。") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearChat()
                    showClear = false
                }) { Text("清空", color = DangerRed) }
            },
            dismissButton = {
                TextButton(onClick = { showClear = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessage,
    onSaveDraft: () -> Unit,
    onDismissDraft: () -> Unit,
    onOpenDetail: (String) -> Unit,
) {
    val isUser = message.role == "user"
    val draft = remember(message.draftJson) { ChatDraftBuilder.decode(message.draftJson) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Column(
            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
            modifier = Modifier.fillMaxWidth(0.86f),
        ) {
            message.imagePath?.let { path ->
                LocalImage(
                    path = path,
                    modifier = Modifier
                        .width(180.dp)
                        .height(180.dp)
                        .clip(RoundedCornerShape(14.dp)),
                )
                Spacer(Modifier.height(6.dp))
            }
            if (message.text.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .clip(
                            RoundedCornerShape(
                                topStart = 16.dp,
                                topEnd = 16.dp,
                                bottomStart = if (isUser) 16.dp else 4.dp,
                                bottomEnd = if (isUser) 4.dp else 16.dp,
                            ),
                        )
                        .background(if (isUser) PlanetBlue else SpaceSurfaceHigh)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    Text(
                        message.text,
                        color = if (isUser) Color.White else TextPrimary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (draft != null) {
                Spacer(Modifier.height(8.dp))
                ChatDraftCard(
                    draft = draft,
                    savedEventId = message.savedEventId,
                    onSave = onSaveDraft,
                    onDismiss = onDismissDraft,
                    onOpenDetail = onOpenDetail,
                )
            }
        }
    }
}

/** 只有日期时不显示 00:00。 */
private fun timeLabel(draft: ChatDraft, epoch: Long): String =
    if (draft.hasClock) formatDateTime(epoch) else formatDate(epoch)

/** 对话里的记录卡片：确认后才会写入正式数据。 */
@Composable
private fun ChatDraftCard(
    draft: ChatDraft,
    savedEventId: String?,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    onOpenDetail: (String) -> Unit,
) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(
                draft.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimary,
            )
            Spacer(Modifier.height(6.dp))
            val rows = buildList {
                if (draft.eventDate != null) {
                    add("时间 ${timeLabel(draft, draft.eventDate)}" + if (draft.timeText.isNotBlank()) "（${draft.timeText}）" else "")
                } else if (draft.timeText.isNotBlank()) {
                    add("时间 ${draft.timeText}")
                }
                draft.amountFen?.let {
                    add("消费 ${Money.formatFen(it)} · ${draft.expenseCategory.ifBlank { "其他" }}")
                }
                if (draft.itemName.isNotBlank()) {
                    add("物品 ${draft.itemName}" + if (draft.itemStorage.isNotBlank()) " · ${draft.itemStorage}" else "")
                }
                if (draft.intentTitle.isNotBlank()) {
                    val due = draft.intentDueAt?.let { timeLabel(draft, it) } ?: draft.intentDueText
                    add("待办 ${draft.intentTitle}" + if (due.isNotBlank()) " · $due" else "")
                }
                if (draft.locationText.isNotBlank()) add("地点 ${draft.locationText}")
            }
            rows.forEach { row ->
                Text(row, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Spacer(Modifier.height(2.dp))
            }
            Spacer(Modifier.height(6.dp))
            Tag(
                if (draft.isAi) "端侧模型整理" else "本地规则（非 AI）",
                if (draft.isAi) SoftGreen else SoftYellow,
            )
            draft.notes.take(2).forEach { note ->
                Spacer(Modifier.height(4.dp))
                Text("· $note", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
            Spacer(Modifier.height(10.dp))
            if (savedEventId != null) {
                TextButton(onClick = { onOpenDetail(savedEventId) }) { Text("已保存 · 查看记录") }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onSave,
                        colors = ButtonDefaults.buttonColors(containerColor = PlanetBlue),
                        shape = RoundedCornerShape(50),
                    ) { Text("确认保存") }
                    TextButton(onClick = onDismiss) { Text("不保存") }
                }
            }
        }
    }
}
