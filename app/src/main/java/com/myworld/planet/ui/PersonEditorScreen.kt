package com.myworld.planet.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.myworld.planet.AppViewModel
import com.myworld.planet.data.CalendarType
import com.myworld.planet.data.ContactCadence
import com.myworld.planet.data.PeopleDates
import com.myworld.planet.data.PeopleTags
import com.myworld.planet.data.Person
import com.myworld.planet.data.RelationCategory
import com.myworld.planet.ui.components.GlassCard
import com.myworld.planet.ui.components.GradientTitle
import com.myworld.planet.ui.components.Tag
import com.myworld.planet.ui.people.PersonAvatar
import com.myworld.planet.ui.people.PeopleSectionHeader
import com.myworld.planet.ui.people.PillChip
import com.myworld.planet.ui.people.relationColor
import com.myworld.planet.ui.theme.DangerRed
import com.myworld.planet.ui.theme.PlanetBlue
import com.myworld.planet.ui.theme.TextPrimary
import com.myworld.planet.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonEditorScreen(
    viewModel: AppViewModel,
    personId: String?,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val existing = remember(personId, viewModel.people) {
        personId?.let { id -> viewModel.people.firstOrNull { it.id == id } }
    }
    var name by remember(existing) { mutableStateOf(existing?.name ?: "") }
    var avatarPath by remember(existing) { mutableStateOf(existing?.avatarPath) }
    var relation by remember(existing) { mutableStateOf(existing?.relation ?: RelationCategory.FRIEND) }
    var relationDetail by remember(existing) { mutableStateOf(existing?.relationDetail ?: "") }
    var tags by remember(existing) { mutableStateOf(existing?.tags?.joinToString("，") ?: "") }
    var phone by remember(existing) { mutableStateOf(existing?.phone ?: "") }
    var note by remember(existing) { mutableStateOf(existing?.note ?: "") }
    var calendar by remember(existing) { mutableStateOf(existing?.birthdayCalendar ?: CalendarType.SOLAR) }
    var birthdayYear by remember(existing) { mutableStateOf(existing?.birthdayYear?.toString() ?: "") }
    var birthdayMonth by remember(existing) { mutableStateOf(existing?.birthdayMonth?.toString() ?: "") }
    var birthdayDay by remember(existing) { mutableStateOf(existing?.birthdayDay?.toString() ?: "") }
    var meetAt by remember(existing) { mutableStateOf(existing?.meetAt) }
    var cadence by remember(existing) { mutableStateOf(existing?.cadenceDays ?: 30) }
    var introducerId by remember(existing) { mutableStateOf(existing?.introducerId) }
    var aiOptOut by remember(existing) { mutableStateOf(existing?.aiOptOut ?: false) }
    var showMeetPicker by remember { mutableStateOf(false) }
    var showIntroducerMenu by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = viewModel.importImage(uri)
                if (saved != null) avatarPath = saved.thumbPath
                else viewModel.postMessage("头像导入失败")
            }
        }
    }

    val introducer = viewModel.people.firstOrNull { it.id == introducerId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                Spacer(Modifier.width(4.dp))
                Text("返回")
            }
            Spacer(Modifier.weight(1f))
            if (existing != null) {
                TextButton(onClick = { showDelete = true }) {
                    Icon(Icons.Filled.Delete, contentDescription = null, tint = DangerRed)
                    Text("删除", color = DangerRed)
                }
            }
        }
        GradientTitle(if (existing == null) "添加人脉" else "编辑人脉")
        Spacer(Modifier.height(12.dp))

        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PersonAvatar(avatarPath, name.ifBlank { "?" }, 84.dp)
                Row {
                    TextButton(onClick = { avatarPicker.launch("image/*") }) { Text("选择头像") }
                    if (avatarPath != null) {
                        TextButton(onClick = { avatarPath = null }) { Text("移除", color = DangerRed) }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))

        PeopleSectionHeader("基本信息")
        Spacer(Modifier.height(8.dp))
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("姓名 *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("关系类别", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    RelationCategory.entries.forEach { item ->
                        PillChip(item.label, relation == item) { relation = item }
                    }
                }
                OutlinedTextField(
                    value = relationDetail,
                    onValueChange = { relationDetail = it },
                    label = { Text("具体关系（可选），如 大学室友 / 工作同事 / 铁哥们 / 家人") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("标签（用逗号分隔，如 咖啡，摄影）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("电话（可选）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注：怎么认识的、喜欢什么、最近在忙什么") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (tags.isNotBlank()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                    ) {
                        PeopleTags.parse(tags).forEach { Tag(it, PlanetBlue) }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        PeopleSectionHeader("生日与纪念日")
        Spacer(Modifier.height(8.dp))
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CalendarType.entries.forEach { item ->
                        PillChip(item.label, calendar == item) { calendar = item }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = birthdayYear,
                        onValueChange = { birthdayYear = it.filter(Char::isDigit).take(4) },
                        label = { Text("年（可选）") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1.2f),
                    )
                    OutlinedTextField(
                        value = birthdayMonth,
                        onValueChange = { birthdayMonth = it.filter(Char::isDigit).take(2) },
                        label = { Text("月") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = birthdayDay,
                        onValueChange = { birthdayDay = it.filter(Char::isDigit).take(2) },
                        label = { Text("日") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                val month = birthdayMonth.toIntOrNull()
                val day = birthdayDay.toIntOrNull()
                if (month != null && day != null && month in 1..12) {
                    Text(
                        "生日：${PeopleDates.formatMonthDay(month, day, calendar)}" +
                            (birthdayYear.takeIf { it.isNotBlank() }?.let { "（$it 年）" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                OutlinedButton(onClick = { showMeetPicker = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(meetAt?.let { "认识纪念日：${PeopleDates.formatDate(it)}" } ?: "选择认识纪念日（可选）")
                }
                if (meetAt != null) {
                    TextButton(onClick = { meetAt = null }) { Text("清除认识纪念日", color = DangerRed) }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        PeopleSectionHeader("联系节奏")
        Spacer(Modifier.height(8.dp))
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "为重要的人设置联系节奏，到时间会在「今天联系谁」和本地通知中提醒。",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                ) {
                    ContactCadence.options.forEach { days ->
                        PillChip(ContactCadence.label(days), cadence == days) { cadence = days }
                    }
                }
                Box {
                    OutlinedButton(onClick = { showIntroducerMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(introducer?.let { "介绍人：${it.name}" } ?: "介绍人：未设置")
                    }
                    DropdownMenu(
                        expanded = showIntroducerMenu,
                        onDismissRequest = { showIntroducerMenu = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("未设置") },
                            onClick = { introducerId = null; showIntroducerMenu = false },
                        )
                        viewModel.people.filter { it.id != existing?.id }.forEach { person ->
                            DropdownMenuItem(
                                text = { Text(person.name) },
                                onClick = { introducerId = person.id; showIntroducerMenu = false },
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("不把 TA 用于 AI", color = TextPrimary)
                        Text(
                            "关闭后，AI 写消息、整理聊天和下一步建议都不会使用这个人的资料。",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                    Switch(checked = aiOptOut, onCheckedChange = { aiOptOut = it })
                }
            }
        }

        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = DangerRed, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                val person = Person(
                    id = existing?.id ?: "",
                    name = name.trim(),
                    avatarPath = avatarPath,
                    relation = relation,
                    relationDetail = relationDetail.trim().takeIf { it.isNotEmpty() },
                    tags = PeopleTags.parse(tags),
                    phone = phone.trim(),
                    note = note.trim(),
                    birthdayYear = birthdayYear.toIntOrNull(),
                    birthdayMonth = birthdayMonth.toIntOrNull(),
                    birthdayDay = birthdayDay.toIntOrNull(),
                    birthdayCalendar = calendar,
                    meetAt = meetAt,
                    cadenceDays = cadence,
                    lastContactAt = existing?.lastContactAt,
                    introducerId = introducerId,
                    aiOptOut = aiOptOut,
                    isSample = existing?.isSample ?: false,
                    createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                )
                scope.launch {
                    viewModel.savePerson(person)
                        .onSuccess {
                            viewModel.postMessage("人脉已保存")
                            onSaved(it)
                        }
                        .onFailure { error = it.message ?: "保存失败" }
                }
            },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = PlanetBlue),
        ) { Text(if (existing == null) "添加人脉" else "保存修改") }
        Spacer(Modifier.height(32.dp))
    }

    if (showMeetPicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = meetAt)
        DatePickerDialog(
            onDismissRequest = { showMeetPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    meetAt = pickerState.selectedDateMillis
                    showMeetPicker = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showMeetPicker = false }) { Text("取消") } },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("删除人脉？") },
            text = { Text("会删除 ${existing.name} 的联系记录、纪念日、礼金和记忆关联；地图记忆本身不会被删除。") },
            confirmButton = {
                TextButton(onClick = {
                    showDelete = false
                    scope.launch {
                        viewModel.deletePerson(existing.id)
                            .onSuccess { onBack() }
                            .onFailure { error = it.message ?: "删除失败" }
                    }
                }) { Text("删除", color = DangerRed) }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("取消") } },
        )
    }
}
