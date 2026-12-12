package com.myworld.planet.ui.people

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myworld.planet.AppViewModel
import com.myworld.planet.data.ContactReasonType
import com.myworld.planet.data.ContactSuggestion
import com.myworld.planet.data.GiftDirection
import com.myworld.planet.data.Money
import com.myworld.planet.data.Person
import com.myworld.planet.data.RelationCategory
import com.myworld.planet.ui.components.EmptyState
import com.myworld.planet.ui.components.GlassCard
import com.myworld.planet.ui.components.GradientTitle
import com.myworld.planet.ui.components.Tag
import com.myworld.planet.ui.components.formatDate
import com.myworld.planet.ui.theme.AuroraTeal
import com.myworld.planet.ui.theme.NebulaPurple
import com.myworld.planet.ui.theme.PlanetBlue
import com.myworld.planet.ui.theme.SoftGreen
import com.myworld.planet.ui.theme.SoftYellow
import com.myworld.planet.ui.theme.TextPrimary
import com.myworld.planet.ui.theme.TextSecondary
import com.myworld.planet.ui.theme.WarmOrange
import kotlinx.coroutines.launch

@Composable
fun PeopleScreen(
    viewModel: AppViewModel,
    onOpenPerson: (String) -> Unit,
    onAddPerson: () -> Unit,
    onContact: (String) -> Unit,
    onOpenMemories: (String) -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(0) }
    var search by rememberSaveable { mutableStateOf("") }
    var relationFilter by rememberSaveable { mutableStateOf<RelationCategory?>(null) }
    var logTarget by remember { mutableStateOf<Person?>(null) }
    val scope = rememberCoroutineScope()
    val people = viewModel.people
    val suggestions = viewModel.contactSuggestions
    val filtered = remember(people, search, relationFilter) {
        people.filter { person ->
            (relationFilter == null || person.relation == relationFilter) &&
                (search.isBlank() || person.searchable().contains(search.trim().lowercase()))
        }
    }
    val tabs = listOf(
        "今天" to suggestions.size,
        "名录" to people.size,
        "图谱" to 0,
        "纪念日" to viewModel.celebrations.size,
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GradientTitle("人脉", modifier = Modifier.weight(1f))
                TextButton(onClick = onAddPerson) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("添加")
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                tabs.forEachIndexed { index, item ->
                    val label = if (item.second > 0 && index != 2) "${item.first} ${item.second}" else item.first
                    PillChip(label, tab == index) { tab = index }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        when (tab) {
            0 -> TodayTab(
                suggestions = suggestions,
                onOpenPerson = onOpenPerson,
                onContact = onContact,
                onLog = { logTarget = it },
                onAddPerson = onAddPerson,
            )
            1 -> DirectoryTab(
                people = filtered,
                total = people.size,
                search = search,
                onSearch = { search = it },
                relationFilter = relationFilter,
                onRelation = { relationFilter = it },
                onOpenPerson = onOpenPerson,
                onAddPerson = onAddPerson,
            )
            2 -> GraphTab(
                viewModel = viewModel,
                people = people,
                onOpenPerson = onOpenPerson,
                onOpenMemories = onOpenMemories,
                onContact = onContact,
            )
            else -> CelebrationsTab(
                viewModel = viewModel,
                onOpenPerson = onOpenPerson,
            )
        }
    }

    logTarget?.let { person ->
        InteractionLogDialog(
            personName = person.name,
            onDismiss = { logTarget = null },
            onSave = { kind, occurredAt, note ->
                scope.launch {
                    viewModel.addInteraction(person.id, kind, occurredAt, note)
                        .onFailure { viewModel.postMessage(it.message ?: "保存失败") }
                    logTarget = null
                }
            },
        )
    }
}

@Composable
private fun TodayTab(
    suggestions: List<ContactSuggestion>,
    onOpenPerson: (String) -> Unit,
    onContact: (String) -> Unit,
    onLog: (Person) -> Unit,
    onAddPerson: () -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(16.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("今天可以联系", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "${suggestions.size} 位",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (suggestions.isEmpty()) TextPrimary else AuroraTeal,
                        )
                        Text(
                            "生日、纪念日、约好的下次联系与联系节奏都会在这里提醒。",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(PlanetBlue.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Favorite, contentDescription = null, tint = NebulaPurple)
                    }
                }
            }
        }
        if (suggestions.isEmpty()) {
            item {
                EmptyState(
                    "今天没有必须联系的人",
                    "可以到名录里挑一位，或为重要的人设置联系节奏。",
                )
            }
            item {
                Button(
                    onClick = onAddPerson,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = PlanetBlue),
                ) { Text("添加人脉") }
            }
        } else {
            items(suggestions, key = { it.person.id }) { suggestion ->
                SuggestionCard(
                    suggestion = suggestion,
                    onOpen = { onOpenPerson(suggestion.person.id) },
                    onContact = { onContact(suggestion.person.id) },
                    onLog = { onLog(suggestion.person) },
                )
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun SuggestionCard(
    suggestion: ContactSuggestion,
    onOpen: () -> Unit,
    onContact: () -> Unit,
    onLog: () -> Unit,
) {
    val person = suggestion.person
    GlassCard(modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PersonAvatar(person.avatarPath, person.name, 48.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            person.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary,
                        )
                        Spacer(Modifier.width(6.dp))
                        Tag(person.relationText, relationColor(person.relation))
                        if (person.isSample) {
                            Spacer(Modifier.width(4.dp))
                            Tag("示例", SoftYellow)
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        lastContactText(person, suggestion),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text("›", color = TextSecondary, style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                suggestion.reasons.forEach { reason ->
                    Tag(reason.label, reasonColor(reason.type))
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onContact,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = PlanetBlue),
                ) { Text("联系TA") }
                OutlinedButton(onClick = onLog, modifier = Modifier.weight(1f)) { Text("记一下") }
            }
        }
    }
}

@Composable
private fun DirectoryTab(
    people: List<Person>,
    total: Int,
    search: String,
    onSearch: (String) -> Unit,
    relationFilter: RelationCategory?,
    onRelation: (RelationCategory?) -> Unit,
    onOpenPerson: (String) -> Unit,
    onAddPerson: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = search,
                onValueChange = onSearch,
                placeholder = { Text("搜索姓名、拼音、标签或电话") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                PillChip("全部", relationFilter == null) { onRelation(null) }
                RelationCategory.entries.forEach { relation ->
                    PillChip(relation.label, relationFilter == relation) { onRelation(relation) }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("共 $total 位 · 当前 ${people.size} 位", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (people.isEmpty()) {
                item { EmptyState("没有找到人脉", "换个关键词，或添加一位新朋友。") }
            } else {
                items(people, key = { it.id }) { person ->
                    PersonRow(person, onClick = { onOpenPerson(person.id) })
                }
            }
            item {
                OutlinedButton(
                    onClick = onAddPerson,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("添加人脉")
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun PersonRow(person: Person, onClick: () -> Unit) {
    GlassCard(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp),
        ) {
            PersonAvatar(person.avatarPath, person.name, 44.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        person.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.width(6.dp))
                    Tag(person.relationText, relationColor(person.relation))
                    if (person.isSample) {
                        Spacer(Modifier.width(4.dp))
                        Tag("示例", SoftYellow)
                    }
                }
                if (person.tags.isNotEmpty()) {
                    Text(
                        person.tags.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    person.lastContactAt?.let { "上次联系 ${formatDate(it)}" } ?: "还没有联系记录",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                )
            }
            Text("›", color = TextSecondary, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun GraphTab(
    viewModel: AppViewModel,
    people: List<Person>,
    onOpenPerson: (String) -> Unit,
    onOpenMemories: (String) -> Unit,
    onContact: (String) -> Unit,
) {
    var scale by rememberSaveable { mutableStateOf(1f) }
    var offsetX by rememberSaveable { mutableStateOf(0f) }
    var offsetY by rememberSaveable { mutableStateOf(0f) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var memoryCount by remember { mutableStateOf<Int?>(null) }
    val selected = people.firstOrNull { it.id == selectedId }

    LaunchedEffect(selectedId) {
        memoryCount = selectedId?.let { viewModel.personMemoryCount(it) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.padding(8.dp)) {
                PeopleGraph(
                    people = people,
                    selectedId = selectedId,
                    scale = scale,
                    offset = Offset(offsetX, offsetY),
                    onSelectPerson = { selectedId = it },
                    onTransform = { nextScale, nextOffset ->
                        scale = nextScale
                        offsetX = nextOffset.x
                        offsetY = nextOffset.y
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(400.dp),
                )
                if (scale != 1f || offsetX != 0f || offsetY != 0f) {
                    TextButton(
                        onClick = {
                            scale = 1f
                            offsetX = 0f
                            offsetY = 0f
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp),
                    ) { Text("复位") }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "双指缩放 · 拖动平移 · 点按头像聚焦；点空白处取消。紫色虚线表示谁介绍了谁。",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            RelationCategory.entries.forEach { relation ->
                LegendDot(relationColor(relation), relation.label)
            }
        }

        AnimatedVisibility(
            visible = selected != null,
            enter = fadeIn(tween(160)) + slideInVertically(tween(220)) { it / 4 },
            exit = fadeOut(tween(120)),
        ) {
            selected?.let { person ->
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PersonAvatar(person.avatarPath, person.name, 46.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    person.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary,
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Tag(person.relationText, relationColor(person.relation))
                                    if (person.isSample) {
                                        Spacer(Modifier.width(4.dp))
                                        Tag("示例", SoftYellow)
                                    }
                                }
                            }
                            TextButton(onClick = { selectedId = null }) { Text("收起") }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            buildString {
                                append(
                                    person.lastContactAt?.let { "上次联系 ${formatDate(it)}" }
                                        ?: "还没有联系记录",
                                )
                                memoryCount?.let { append(" · 共同记忆 $it 条") }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onOpenPerson(person.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = PlanetBlue),
                                modifier = Modifier.weight(1f),
                            ) { Text("查看人物") }
                            OutlinedButton(
                                onClick = { onOpenMemories(person.id) },
                                modifier = Modifier.weight(1f),
                            ) { Text("共同记忆") }
                        }
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { onContact(person.id) },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("联系 TA") }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CelebrationsTab(
    viewModel: AppViewModel,
    onOpenPerson: (String) -> Unit,
) {
    val celebrations = viewModel.celebrations
    val gifts = viewModel.recentGifts
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item { PeopleSectionHeader("近期生日与纪念日") }
        if (celebrations.isEmpty()) {
            item { EmptyState("近期没有纪念日", "在人物详情中添加生日或纪念日后，会在这里提醒。") }
        } else {
            items(celebrations, key = { "${it.personId}-${it.title}-${it.month}-${it.day}" }) { item ->
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenPerson(item.personId) },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(12.dp),
                    ) {
                        PersonAvatar(item.avatarPath, item.personName, 42.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${item.personName} · ${item.title}",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                "${item.calendar.label} ${item.month}月${item.day}日",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                        Tag(
                            daysLabel(item.daysUntil),
                            if (item.daysUntil <= 1) WarmOrange else NebulaPurple,
                        )
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(8.dp))
            PeopleSectionHeader("人情往来")
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GiftStat("我送出", viewModel.giftSummary.givenFen, WarmOrange, Modifier.weight(1f))
                GiftStat("我收到", viewModel.giftSummary.receivedFen, SoftGreen, Modifier.weight(1f))
            }
        }
        if (gifts.isEmpty()) {
            item { EmptyState("还没有礼金记录", "在人物详情中记录我送出或收到的礼金。") }
        } else {
            items(gifts, key = { it.gift.id }) { entry ->
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenPerson(entry.gift.personId) },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(12.dp),
                    ) {
                        PersonAvatar(entry.avatarPath, entry.personName, 36.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${entry.personName} · ${entry.gift.occasion}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                            )
                            Text(
                                formatDate(entry.gift.occurredAt),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                        Text(
                            (if (entry.gift.direction == GiftDirection.GIVEN) "-" else "+") +
                                Money.formatFen(entry.gift.amountFen),
                            color = if (entry.gift.direction == GiftDirection.GIVEN) WarmOrange else SoftGreen,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun GiftStat(label: String, amountFen: Long, color: Color, modifier: Modifier = Modifier) {
    GlassCard(modifier = modifier) {
        Column(Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Text(
                Money.formatFen(amountFen).replace(".00", ""),
                style = MaterialTheme.typography.titleLarge,
                color = color,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

private fun lastContactText(person: Person, suggestion: ContactSuggestion): String {
    val last = suggestion.lastInteraction
    if (last != null && last.note.isNotBlank()) {
        return "上次 ${last.kind.label}：${last.note}"
    }
    val days = suggestion.daysSinceContact
    return when {
        days != null -> "上次联系：$days 天前"
        person.lastContactAt != null -> "上次联系：${formatDate(person.lastContactAt)}"
        else -> "还没有联系记录"
    }
}

private fun reasonColor(type: ContactReasonType): Color = when (type) {
    ContactReasonType.BIRTHDAY -> WarmOrange
    ContactReasonType.ANNIVERSARY -> NebulaPurple
    ContactReasonType.SCHEDULED -> PlanetBlue
    ContactReasonType.OVERDUE -> SoftYellow
}
