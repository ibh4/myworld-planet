package com.myworld.planet.ui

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.myworld.planet.AppViewModel
import com.myworld.planet.data.Categories
import com.myworld.planet.data.Expense
import com.myworld.planet.data.ExpenseKind
import com.myworld.planet.data.ExpenseRow
import com.myworld.planet.data.Money
import com.myworld.planet.data.TimeBounds
import com.myworld.planet.ui.components.EmptyState
import com.myworld.planet.ui.components.GlassCard
import com.myworld.planet.ui.components.GradientTitle
import com.myworld.planet.ui.components.LocalImage
import com.myworld.planet.ui.components.SectionTitle
import com.myworld.planet.ui.components.Tag
import com.myworld.planet.ui.components.formatDate
import com.myworld.planet.ui.theme.AuroraTeal
import com.myworld.planet.ui.theme.DangerRed
import com.myworld.planet.ui.theme.PlanetBlue
import com.myworld.planet.ui.theme.SoftYellow
import com.myworld.planet.ui.theme.TextPrimary
import com.myworld.planet.ui.theme.TextSecondary
import com.myworld.planet.ui.theme.WarmOrange

/** 消费页聚合结果：只在消费数据变化时重算一次。 */
private data class ExpenseSummary(
    val totalMonth: Long,
    val monthCount: Int,
    val byCategory: List<Pair<String, Long>>,
    val byPlace: List<Pair<String, Long>>,
    val totalCount: Int,
)

@Composable
fun ExpenseScreen(
    viewModel: AppViewModel,
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
) {
    var editing by remember { mutableStateOf<Expense?>(null) }
    var deleting by remember { mutableStateOf<Expense?>(null) }

    // 聚合只在消费数据变化时重算，滚动时不重复计算。
    val summary = remember(viewModel.expenses) {
        val cny = viewModel.expenses.filter {
            it.expense.kind == ExpenseKind.EXPENSE && it.expense.currency.equals("CNY", ignoreCase = true)
        }
        val monthStart = TimeBounds.startOfMonth()
        val month = cny.filter { (it.expense.occurredAt ?: 0) >= monthStart }
        ExpenseSummary(
            totalMonth = month.sumOf { it.expense.amountFen },
            monthCount = month.size,
            byCategory = cny.groupBy { it.expense.category }
                .mapValues { (_, rows) -> rows.sumOf { it.expense.amountFen } }
                .toList()
                .sortedByDescending { it.second },
            byPlace = cny.groupBy { it.placeName ?: "未定位消费" }
                .mapValues { (_, rows) -> rows.sumOf { it.expense.amountFen } }
                .toList()
                .sortedByDescending { it.second },
            totalCount = viewModel.expenses.size,
        )
    }

    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        item {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                        Spacer(Modifier.width(4.dp))
                        Text("返回")
                    }
                }
                GradientTitle("消费地球")
                Spacer(Modifier.height(12.dp))
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassCard(modifier = Modifier.weight(1f)) {
                    Column(Modifier.padding(14.dp)) {
                        Text("本月支出（CNY）", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text(
                            Money.formatFen(summary.totalMonth),
                            style = MaterialTheme.typography.titleLarge,
                            color = WarmOrange,
                        )
                        Text("${summary.monthCount} 笔", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
                GlassCard(modifier = Modifier.weight(1f)) {
                    Column(Modifier.padding(14.dp)) {
                        Text("全部笔数", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text(
                            "${summary.totalCount}",
                            style = MaterialTheme.typography.titleLarge,
                            color = AuroraTeal,
                        )
                        Text("不同币种分开统计", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
        }

        item {
            Column {
                Spacer(Modifier.height(6.dp))
                SectionTitle("按分类")
                Spacer(Modifier.height(8.dp))
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (summary.byCategory.isEmpty()) {
                            Text("暂无消费记录。", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        } else {
                            summary.byCategory.forEach { (category, amount) ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(category, color = TextSecondary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    Text(Money.formatFen(amount), color = TextPrimary, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Column {
                Spacer(Modifier.height(6.dp))
                SectionTitle("按地点")
                Spacer(Modifier.height(8.dp))
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (summary.byPlace.isEmpty()) {
                            Text("暂无地点数据。", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        } else {
                            summary.byPlace.forEach { (place, amount) ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(place, color = TextSecondary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    Text(Money.formatFen(amount), color = TextPrimary, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Column(modifier = Modifier.padding(top = 6.dp)) {
                SectionTitle("最近消费")
                Spacer(Modifier.height(8.dp))
            }
        }

        if (viewModel.expenses.isEmpty()) {
            item {
                EmptyState("暂无消费", "在记录中填写金额即可生成一笔消费。")
            }
        } else {
            // 懒加载：消费记录再多也只组合可见项。
            items(viewModel.expenses, key = { it.expense.id }) { row ->
                ExpenseCard(
                    row = row,
                    onOpenDetail = {
                        val eventId = row.expense.eventId
                        if (eventId != null) onOpenDetail(eventId)
                    },
                    onEdit = { editing = row.expense },
                    onDelete = { deleting = row.expense },
                )
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    editing?.let { expense ->
        ExpenseEditDialog(
            expense = expense,
            onDismiss = { editing = null },
            onSave = {
                viewModel.updateExpense(it)
                editing = null
            },
        )
    }
    deleting?.let { expense ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("删除这笔消费？") },
            text = { Text("只删除消费记录，来源记忆仍会保留。") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteExpense(expense)
                    deleting = null
                }) { Text("删除", color = DangerRed) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun ExpenseCard(
    row: ExpenseRow,
    onOpenDetail: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            LocalImage(path = row.thumbPath, modifier = Modifier.width(56.dp).height(56.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    Money.formatFen(row.expense.amountFen, row.expense.currency),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (row.expense.kind == ExpenseKind.REFUND) AuroraTeal else WarmOrange,
                )
                Text(
                    "${row.expense.category} · ${row.expense.kind.label} · ${formatDate(row.expense.occurredAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Tag(row.placeName ?: "未定位消费", if (row.placeName == null) SoftYellow else PlanetBlue)
                    row.eventTitle?.let {
                        Spacer(Modifier.width(6.dp))
                        TextButton(onClick = onOpenDetail) {
                            Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                    }
                }
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = "编辑消费", tint = TextSecondary)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "删除消费", tint = TextSecondary)
            }
        }
    }
}

@Composable
private fun ExpenseEditDialog(
    expense: Expense,
    onDismiss: () -> Unit,
    onSave: (Expense) -> Unit,
) {
    var amount by remember {
        mutableStateOf(Money.fenToYuan(expense.amountFen).toPlainString())
    }
    var category by remember { mutableStateOf(expense.category) }
    var kind by remember { mutableStateOf(expense.kind) }
    var showCategoryMenu by remember { mutableStateOf(false) }
    var showKindMenu by remember { mutableStateOf(false) }
    val parsed = Money.parseYuanToFen(amount)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑消费") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("金额（元）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Column {
                    OutlinedButton(
                        onClick = { showCategoryMenu = true },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("分类：$category", color = TextPrimary, modifier = Modifier.weight(1f))
                        Text("▾", color = TextSecondary)
                    }
                    DropdownMenu(showCategoryMenu, onDismissRequest = { showCategoryMenu = false }) {
                        Categories.expense.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option) },
                                onClick = {
                                    category = option
                                    showCategoryMenu = false
                                },
                            )
                        }
                    }
                }
                Column {
                    OutlinedButton(
                        onClick = { showKindMenu = true },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("类型：${kind.label}", color = TextPrimary, modifier = Modifier.weight(1f))
                        Text("▾", color = TextSecondary)
                    }
                    DropdownMenu(showKindMenu, onDismissRequest = { showKindMenu = false }) {
                        ExpenseKind.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                onClick = {
                                    kind = option
                                    showKindMenu = false
                                },
                            )
                        }
                    }
                }
                Text(
                    "金额会转换为整数分保存。",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = parsed != null && parsed > 0,
                onClick = {
                    onSave(
                        expense.copy(
                            amountFen = parsed ?: expense.amountFen,
                            category = category,
                            kind = kind,
                        ),
                    )
                },
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
