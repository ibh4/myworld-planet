package com.myworld.planet.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.myworld.planet.AppViewModel
import com.myworld.planet.data.Categories
import com.myworld.planet.data.Intent
import com.myworld.planet.data.IntentStatus
import com.myworld.planet.ui.components.EmptyState
import com.myworld.planet.ui.components.GlassCard
import com.myworld.planet.ui.components.GradientTitle
import com.myworld.planet.ui.components.SectionTitle
import com.myworld.planet.ui.components.Tag
import com.myworld.planet.ui.components.epochOfLocalDate
import com.myworld.planet.ui.components.formatDate
import com.myworld.planet.ui.components.isExpired
import com.myworld.planet.ui.theme.AuroraTeal
import com.myworld.planet.ui.theme.DangerRed
import com.myworld.planet.ui.theme.NebulaPurple
import com.myworld.planet.ui.theme.PlanetBlue
import com.myworld.planet.ui.theme.SoftGreen
import com.myworld.planet.ui.theme.SoftYellow
import com.myworld.planet.ui.theme.SpaceBorder
import com.myworld.planet.ui.theme.SpaceSurfaceHigh
import com.myworld.planet.ui.theme.TextPrimary
import com.myworld.planet.ui.theme.TextSecondary
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IntentScreen(
    viewModel: AppViewModel,
    onOpenDetail: (String) -> Unit,
    scrollToTopTick: Int = 0,
) {
    val listState = rememberLazyListState()
    val context = LocalContext.current
    var statusFilter by remember { mutableStateOf<IntentStatus?>(null) }
    var editing by remember { mutableStateOf<Intent?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Intent?>(null) }
    var pendingReminder by remember { mutableStateOf<Intent?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val target = pendingReminder
        pendingReminder = null
        if (granted && target != null) {
            viewModel.toggleReminder(target, true)
        } else if (!granted) {
            viewModel.updateIntent(target?.copy(reminderAt = null) ?: return@rememberLauncherForActivityResult)
        }
    }

    val all = viewModel.intents
    val filtered = if (statusFilter == null) all else all.filter { it.status == statusFilter }
    val overdue = filtered.filter {
        it.status != IntentStatus.DONE && it.status != IntentStatus.EXPIRED &&
            isExpired(it.dueAt)
    }
    val upcoming = filtered.filter {
        it.status != IntentStatus.DONE && it.status != IntentStatus.EXPIRED &&
            !isExpired(it.dueAt) && it.dueAt != null
    }
    val noDate = filtered.filter {
        it.status != IntentStatus.DONE && it.status != IntentStatus.EXPIRED && it.dueAt == null
    }
    val closed = filtered.filter {
        it.status == IntentStatus.DONE || it.status == IntentStatus.EXPIRED
    }

    LaunchedEffect(scrollToTopTick) {
        if (scrollToTopTick > 0) listState.animateScrollToItem(0)
    }

    LazyColumn(
        state = listState,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        item {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                GradientTitle("意图银行")
            }
        }
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                StatusChip("全部", statusFilter == null) { statusFilter = null }
                IntentStatus.entries.take(4).forEach { status ->
                    StatusChip(status.label, statusFilter == status) { statusFilter = status }
                }
            }
        }
        item {
            Button(
                onClick = { creating = true },
                colors = ButtonDefaults.buttonColors(containerColor = NebulaPurple),
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("新建待办")
            }
        }

        if (all.isEmpty()) {
            item {
                EmptyState(
                    "还没有待办",
                    "可以从记录中生成，或手动添加一条。所有提醒都必须由你主动开启。",
                )
            }
        } else {
            if (overdue.isNotEmpty()) {
                item { SectionTitle("已过期 · ${overdue.size}") }
                items(overdue, key = { "overdue-${it.id}" }) { intent ->
                    IntentCard(
                        intent = intent,
                        onOpenSource = {
                            viewModel.timeline.firstOrNull { it.event.sourceRecordId == intent.sourceRecordId }
                                ?.let { onOpenDetail(it.event.id) }
                        },
                        onEdit = { editing = intent },
                        onDelete = { deleting = intent },
                        onToggle = { enabled ->
                            if (enabled) {
                                val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    ) != PackageManager.PERMISSION_GRANTED
                                if (needsPermission) {
                                    pendingReminder = intent
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.toggleReminder(intent, true)
                                }
                            } else {
                                viewModel.toggleReminder(intent, false)
                            }
                        },
                        onStatus = { viewModel.updateIntentStatus(intent, it) },
                    )
                }
            }
            if (upcoming.isNotEmpty()) {
                item { SectionTitle("有截止日期 · ${upcoming.size}") }
                items(upcoming, key = { it.id }) { intent ->
                    IntentCard(
                        intent = intent,
                        onOpenSource = {
                            viewModel.timeline.firstOrNull { it.event.sourceRecordId == intent.sourceRecordId }
                                ?.let { onOpenDetail(it.event.id) }
                        },
                        onEdit = { editing = intent },
                        onDelete = { deleting = intent },
                        onToggle = { enabled ->
                            if (enabled) {
                                val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    ) != PackageManager.PERMISSION_GRANTED
                                if (needsPermission) {
                                    pendingReminder = intent
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.toggleReminder(intent, true)
                                }
                            } else {
                                viewModel.toggleReminder(intent, false)
                            }
                        },
                        onStatus = { viewModel.updateIntentStatus(intent, it) },
                    )
                }
            }
            if (noDate.isNotEmpty()) {
                item { SectionTitle("无日期 · ${noDate.size}") }
                items(noDate, key = { it.id }) { intent ->
                    IntentCard(
                        intent = intent,
                        onOpenSource = {
                            viewModel.timeline.firstOrNull { it.event.sourceRecordId == intent.sourceRecordId }
                                ?.let { onOpenDetail(it.event.id) }
                        },
                        onEdit = { editing = intent },
                        onDelete = { deleting = intent },
                        onToggle = { enabled ->
                            if (enabled) {
                                val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    ) != PackageManager.PERMISSION_GRANTED
                                if (needsPermission) {
                                    pendingReminder = intent
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.toggleReminder(intent, true)
                                }
                            } else {
                                viewModel.toggleReminder(intent, false)
                            }
                        },
                        onStatus = { viewModel.updateIntentStatus(intent, it) },
                    )
                }
            }
            if (closed.isNotEmpty()) {
                item { SectionTitle("已关闭 · ${closed.size}") }
                items(closed, key = { it.id }) { intent ->
                    IntentCard(
                        intent = intent,
                        onOpenSource = {
                            viewModel.timeline.firstOrNull { it.event.sourceRecordId == intent.sourceRecordId }
                                ?.let { onOpenDetail(it.event.id) }
                        },
                        onEdit = { editing = intent },
                        onDelete = { deleting = intent },
                        onToggle = { enabled ->
                            if (enabled) {
                                val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    ) != PackageManager.PERMISSION_GRANTED
                                if (needsPermission) {
                                    pendingReminder = intent
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.toggleReminder(intent, true)
                                }
                            } else {
                                viewModel.toggleReminder(intent, false)
                            }
                        },
                        onStatus = { viewModel.updateIntentStatus(intent, it) },
                    )
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    if (creating || editing != null) {
        IntentEditDialog(
            original = editing,
            onDismiss = {
                creating = false
                editing = null
            },
            onSave = { intent ->
                if (editing == null) viewModel.addIntent(intent) else viewModel.updateIntent(intent)
                creating = false
                editing = null
            },
        )
    }

    deleting?.let { intent ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除待办？") },
            text = { Text("将删除“${intent.title}”。来源记录不会被删除。") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteIntent(intent)
                    deleting = null
                }) { Text("删除", color = DangerRed) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun StatusChip(text: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text) },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = SpaceSurfaceHigh.copy(alpha = 0.7f),
            labelColor = TextSecondary,
            selectedContainerColor = NebulaPurple,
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
private fun IntentCard(
    intent: Intent,
    onOpenSource: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onStatus: (IntentStatus) -> Unit,
) {
    val accent = when (intent.status) {
        IntentStatus.DONE -> SoftGreen
        IntentStatus.EXPIRED -> TextSecondary
        IntentStatus.IN_PROGRESS -> PlanetBlue
        IntentStatus.PENDING_CONFIRM -> SoftYellow
        IntentStatus.TODO -> if (isExpired(intent.dueAt)) DangerRed else AuroraTeal
    }
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    intent.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (intent.status == IntentStatus.EXPIRED) TextSecondary else TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (intent.isSample) Tag("示例", SoftYellow)
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Tag(intent.status.label, accent)
                Spacer(Modifier.width(6.dp))
                Tag(intent.type, NebulaPurple)
                if (intent.dueAt != null) {
                    Spacer(Modifier.width(6.dp))
                    Tag(formatDate(intent.dueAt), WarmOrangeColor)
                }
            }
            if (intent.dueText.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    "截止时间原文：${intent.dueText}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
            if (intent.notes.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(intent.notes, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "提醒",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Switch(
                    checked = intent.reminderAt != null,
                    onCheckedChange = onToggle,
                    modifier = Modifier.padding(start = 8.dp),
                )
                Spacer(Modifier.weight(1f))
                if (intent.sourceRecordId != null) {
                    TextButton(onClick = onOpenSource) { Text("来源") }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Filled.Edit, contentDescription = "编辑待办", tint = TextSecondary)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "删除待办", tint = TextSecondary)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (intent.status) {
                    IntentStatus.TODO, IntentStatus.PENDING_CONFIRM -> {
                        TextButton(onClick = { onStatus(IntentStatus.IN_PROGRESS) }) { Text("开始") }
                    }
                    IntentStatus.IN_PROGRESS -> {
                        TextButton(onClick = { onStatus(IntentStatus.DONE) }) { Text("完成") }
                    }
                    else -> Unit
                }
                if (intent.status != IntentStatus.DONE && intent.status != IntentStatus.EXPIRED) {
                    TextButton(onClick = { onStatus(IntentStatus.EXPIRED) }) {
                        Text("标记失效", color = TextSecondary)
                    }
                }
                if (intent.status == IntentStatus.DONE || intent.status == IntentStatus.EXPIRED) {
                    TextButton(onClick = { onStatus(IntentStatus.TODO) }) { Text("重新打开") }
                }
            }
        }
    }
}

private val WarmOrangeColor = com.myworld.planet.ui.theme.WarmOrange

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IntentEditDialog(
    original: Intent?,
    onDismiss: () -> Unit,
    onSave: (Intent) -> Unit,
) {
    var title by remember { mutableStateOf(original?.title.orEmpty()) }
    var type by remember { mutableStateOf(original?.type ?: "其他") }
    var status by remember { mutableStateOf(original?.status ?: IntentStatus.TODO) }
    var dueText by remember { mutableStateOf(original?.dueText.orEmpty()) }
    var notes by remember { mutableStateOf(original?.notes.orEmpty()) }
    var dueAt by remember { mutableStateOf(original?.dueAt) }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (original == null) "新建待办" else "编辑待办") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("标题 *") },
                    singleLine = true,
                )
                DropdownRow("分类", type, Categories.intent) { type = it }
                DropdownRow("状态", status.label, IntentStatus.entries.map { it.label }) { label ->
                    status = IntentStatus.entries.first { it.label == label }
                }
                OutlinedTextField(
                    value = dueText,
                    onValueChange = { dueText = it },
                    label = { Text("截止时间原文（可留空）") },
                    singleLine = true,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { showDatePicker = true }, shape = RoundedCornerShape(50)) {
                        Text(dueAt?.let { formatDate(it) } ?: "选择截止日期")
                    }
                    if (dueAt != null) {
                        TextButton(onClick = { dueAt = null }) { Text("清除") }
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("备注") },
                    minLines = 2,
                )
                Text(
                    "提醒不会默认开启；需要你回到列表后手动打开。",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank(),
                onClick = {
                    onSave(
                        Intent(
                            id = original?.id ?: UUID.randomUUID().toString(),
                            title = title,
                            type = type,
                            status = status,
                            dueAt = dueAt,
                            dueText = dueText,
                            notes = notes,
                            sourceRecordId = original?.sourceRecordId,
                            reminderAt = original?.reminderAt,
                            isSample = original?.isSample ?: false,
                        ),
                    )
                },
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )

    if (showDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = dueAt?.let { millis ->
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
                        dueAt = epochOfLocalDate(date.year, date.monthValue, date.dayOfMonth)
                    }
                    showDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("取消") } },
        ) { DatePicker(state = state) }
    }
}

@Composable
private fun DropdownRow(
    label: String,
    value: String,
    options: List<String>,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        OutlinedButton(
            onClick = { expanded = true },
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("$label：$value", color = TextPrimary, modifier = Modifier.weight(1f))
            Text("▾", color = TextSecondary)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}
