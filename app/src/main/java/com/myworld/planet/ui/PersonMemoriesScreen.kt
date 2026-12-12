package com.myworld.planet.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myworld.planet.AppViewModel
import com.myworld.planet.data.EventType
import com.myworld.planet.data.PersonDetail
import com.myworld.planet.ui.components.EmptyState
import com.myworld.planet.ui.components.GlassCard
import com.myworld.planet.ui.components.GradientTitle
import com.myworld.planet.ui.components.LocalImage
import com.myworld.planet.ui.components.Tag
import com.myworld.planet.ui.components.formatDate
import com.myworld.planet.ui.people.PersonAvatar
import com.myworld.planet.ui.people.relationColor
import com.myworld.planet.ui.theme.AuroraTeal
import com.myworld.planet.ui.theme.SoftYellow
import com.myworld.planet.ui.theme.TextPrimary
import com.myworld.planet.ui.theme.TextSecondary

/** 只展示某个人物的共同记忆，作为图谱/详情与实际记忆之间的中间层。 */
@Composable
fun PersonMemoriesScreen(
    viewModel: AppViewModel,
    personId: String,
    onBack: () -> Unit,
    onOpenEvent: (String) -> Unit,
) {
    var detail by remember(personId) { mutableStateOf<PersonDetail?>(null) }
    LaunchedEffect(personId) { detail = viewModel.personDetail(personId) }

    val data = detail
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
            TextButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                Spacer(Modifier.width(4.dp))
                Text("返回")
            }
        }
        Column(Modifier.padding(horizontal = 16.dp)) {
            GradientTitle("共同记忆")
            Spacer(Modifier.height(4.dp))
            if (data == null) {
                Text("正在读取记忆…", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PersonAvatar(data.person.avatarPath, data.person.name, 32.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${data.person.name} · ${data.memories.size} 条",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.weight(1f))
                    Tag(data.person.relationText, relationColor(data.person.relation))
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (data != null && data.memories.isEmpty()) {
            EmptyState(
                "还没有共同记忆",
                "回到人物详情，点“关联”把地图照片和事件放到 TA 身上。",
            )
        } else {
            LazyColumn(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 16.dp, end = 16.dp, bottom = 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(data?.memories.orEmpty(), key = { it.eventId }) { memory ->
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenEvent(memory.eventId) },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(12.dp),
                        ) {
                            LocalImage(
                                path = memory.thumbPath ?: memory.imagePath,
                                modifier = Modifier
                                    .size(84.dp)
                                    .clip(RoundedCornerShape(14.dp)),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        memory.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (memory.isSample) Tag("示例", SoftYellow)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "${formatDate(memory.eventTime)} · ${memory.placeName ?: "未定位"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Tag(EventType.fromKey(memory.eventType).label, AuroraTeal)
                                    if (memory.latitude != null && memory.longitude != null) {
                                        Tag("可定位", AuroraTeal)
                                    }
                                }
                            }
                            Text("›", color = TextSecondary, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }
        }
    }
}
