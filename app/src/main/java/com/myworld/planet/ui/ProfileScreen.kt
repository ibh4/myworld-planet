package com.myworld.planet.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myworld.planet.AppViewModel
import com.myworld.planet.ai.ModelFileStatus
import com.myworld.planet.ai.ModelLoadStatus
import com.myworld.planet.ai.ModelManager
import com.myworld.planet.ui.components.GlassCard
import com.myworld.planet.ui.components.GradientTitle
import com.myworld.planet.ui.components.SectionTitle
import com.myworld.planet.ui.components.Tag
import com.myworld.planet.ui.theme.AuroraTeal
import com.myworld.planet.ui.theme.DangerRed
import com.myworld.planet.ui.theme.PlanetBlue
import com.myworld.planet.ui.theme.SoftGreen
import com.myworld.planet.ui.theme.SoftYellow
import com.myworld.planet.ui.theme.TextPrimary
import com.myworld.planet.ui.theme.TextSecondary
import com.myworld.planet.ui.theme.WarmOrange
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(
    viewModel: AppViewModel,
    onOpenModel: () -> Unit,
) {
    val modelState by viewModel.modelManager.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var showPrivacy by remember { mutableStateOf(false) }
    var showFeatureList by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showClearSample by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var includeImages by remember { mutableStateOf(true) }
    var pendingExportIncludeImages by remember { mutableStateOf(true) }
    var showImportConfirm by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = viewModel.exportBackup(uri, pendingExportIncludeImages)
                result.onSuccess {
                    viewModel.postMessage("备份已导出：${it.recordCount} 条记录，图片 ${it.images} 张。")
                }.onFailure {
                    viewModel.postMessage("导出失败：${it.message ?: "未知错误"}")
                }
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = viewModel.importBackup(uri)
                result.onSuccess { summary ->
                    viewModel.postMessage("备份导入完成：新增 ${summary.imported} 项，跳过 ${summary.skipped} 项。")
                }.onFailure {
                    viewModel.postMessage("导入失败：${it.message ?: "未知错误"}")
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Column(modifier = Modifier.padding(top = 8.dp)) {
            GradientTitle("我的")
        }
        Spacer(Modifier.height(14.dp))

        SectionTitle("端侧模型")
        Spacer(Modifier.height(8.dp))
        GlassCard(modifier = Modifier.fillMaxWidth().clickable { onOpenModel() }) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Settings, contentDescription = null, tint = PlanetBlue)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("MiniCPM-V 4.7 1B", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(
                            when (modelState.loadStatus) {
                                ModelLoadStatus.LOADED -> "已加载 · 本机推理，不联网"
                                ModelLoadStatus.LOADING -> "正在加载模型…"
                                ModelLoadStatus.FAILED -> "加载失败 · 点开查看原因"
                                else -> if (modelState.bundledAvailable) {
                                    "内置模型 · 首次启动自动安装"
                                } else {
                                    "模型管理 · 导入 / 校验 / 加载"
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                    Text("›", color = TextSecondary)
                }
                Spacer(Modifier.height(8.dp))
                Row {
                    Tag(
                        if (modelState.mainStatus == ModelFileStatus.IMPORTED) "主模型已导入" else "主模型未导入",
                        if (modelState.mainStatus == ModelFileStatus.IMPORTED) SoftGreen else SoftYellow,
                    )
                    Spacer(Modifier.width(6.dp))
                    Tag(
                        if (modelState.visionStatus == ModelFileStatus.IMPORTED) "视觉投影已导入" else "视觉投影未导入",
                        if (modelState.visionStatus == ModelFileStatus.IMPORTED) SoftGreen else SoftYellow,
                    )
                    Spacer(Modifier.width(6.dp))
                    Tag(
                        when (modelState.loadStatus) {
                            ModelLoadStatus.LOADED -> "已加载"
                            ModelLoadStatus.LOADING -> "加载中"
                            ModelLoadStatus.FAILED -> "加载失败"
                            else -> "未加载"
                        },
                        when (modelState.loadStatus) {
                            ModelLoadStatus.LOADED -> SoftGreen
                            ModelLoadStatus.FAILED -> DangerRed
                            ModelLoadStatus.LOADING -> SoftYellow
                            else -> TextSecondary
                        },
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        SectionTitle("数据")
        Spacer(Modifier.height(8.dp))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp)) {
                ActionRow(
                    icon = Icons.Filled.Refresh,
                    title = "体验示例世界",
                    subtitle = "创建北京、上海、杭州、广州、成都的示例记录（带“示例”标记）",
                    onClick = { viewModel.seedSampleWorld() },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ActionRow(
                    icon = Icons.Filled.Refresh,
                    title = "清除示例数据",
                    subtitle = "只删除示例数据，不影响你创建的真实记录",
                    onClick = { showClearSample = true },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ActionRow(
                    icon = Icons.Filled.Refresh,
                    title = "导出备份",
                    subtitle = "ZIP：数据 JSON + 可选图片（不加密）",
                    onClick = { showExportDialog = true },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ActionRow(
                    icon = Icons.Filled.Refresh,
                    title = "导入备份",
                    subtitle = "只新增不覆盖；重复记录会自动跳过",
                    onClick = { showImportConfirm = true },
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        SectionTitle("关于")
        Spacer(Modifier.height(8.dp))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp)) {
                ActionRow(
                    icon = Icons.Filled.Lock,
                    title = "隐私说明",
                    subtitle = "数据如何存储、模型如何处理、如何删除",
                    onClick = { showPrivacy = true },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ActionRow(
                    icon = Icons.Filled.Info,
                    title = "功能清单",
                    subtitle = "如实列出已实现与未实现的功能",
                    onClick = { showFeatureList = true },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ActionRow(
                    icon = Icons.Filled.Info,
                    title = "开源资源与许可",
                    subtitle = "Three.js、地球纹理、字体与许可说明",
                    onClick = { showAbout = true },
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "MyWorld 万物星球 v${com.myworld.planet.BuildConfig.VERSION_NAME} · 本地优先",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
        )
        Spacer(Modifier.height(24.dp))
    }

    if (showClearSample) {
        AlertDialog(
            onDismissRequest = { showClearSample = false },
            title = { Text("清除示例数据？") },
            text = { Text("只会删除带“示例”标记的记录、消费、物品和待办；你创建的真实数据不会被删除。") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearSampleWorld()
                    showClearSample = false
                }) { Text("清除", color = DangerRed) }
            },
            dismissButton = { TextButton(onClick = { showClearSample = false }) { Text("取消") } },
        )
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("导出备份") },
            text = {
                Column {
                    Text("备份文件为 ZIP 格式，包含数据 JSON。默认包含图片副本。")
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = includeImages, onCheckedChange = { includeImages = it })
                        Text("包含图片（文件会更大）")
                    }
                    Text(
                        "备份文件未加密，请妥善保存。",
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftYellow,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingExportIncludeImages = includeImages
                    showExportDialog = false
                    exportLauncher.launch("myworld-backup-${java.time.LocalDate.now()}.zip")
                }) { Text("选择保存位置") }
            },
            dismissButton = { TextButton(onClick = { showExportDialog = false }) { Text("取消") } },
        )
    }

    if (showImportConfirm) {
        AlertDialog(
            onDismissRequest = { showImportConfirm = false },
            title = { Text("导入备份") },
            text = {
                Text("导入只会新增记录，不会覆盖你现有的数据；重复记录会按 ID 跳过。导入失败时会自动回滚。")
            },
            confirmButton = {
                TextButton(onClick = {
                    showImportConfirm = false
                    importLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                }) { Text("选择备份文件") }
            },
            dismissButton = { TextButton(onClick = { showImportConfirm = false }) { Text("取消") } },
        )
    }

    if (showPrivacy) {
        AlertDialog(
            onDismissRequest = { showPrivacy = false },
            title = { Text("隐私说明") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("· 图片和记录保存在本应用私有目录，卸载应用会删除这些数据，请先导出备份。")
                    Text("· 应用不申请网络权限，不上传图片或记录，也不读取短信、通讯录或其他应用内容。")
                    Text("· 示例图片为随安装包内置的公开照片，不含真实用户数据。")
                    Text("· 只有你主动选择的图片才会被复制到私有目录；不会扫描整个相册。")
                    Text("· 本地日志不记录图片路径或个人内容。")
                    Text("· 备份文件未加密；请自行妥善保管。")
                }
            },
            confirmButton = { TextButton(onClick = { showPrivacy = false }) { Text("知道了") } },
        )
    }

    if (showFeatureList) {
        AlertDialog(
            onDismissRequest = { showFeatureList = false },
            title = { Text("功能清单") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FeatureLine("3D 地球、拖动缩放、标记与筛选", true)
                    FeatureLine("本地数据库与记录增删改查", true)
                    FeatureLine("时间线、物品档案、意图银行", true)
                    FeatureLine("示例数据与一键清除", true)
                    FeatureLine("模型文件导入与校验", true)
                    FeatureLine("MiniCPM-V 端侧推理", true)
                    FeatureLine("端侧文字对话", true)
                    FeatureLine("独立 OCR 引擎", false)
                    FeatureLine("语音识别与视频理解", false)
                    FeatureLine("AI 语义搜索", false)
                    Text(
                        "未实现的功能不会在界面中标记为可用。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showFeatureList = false }) { Text("关闭") } },
        )
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Text("开源资源与许可") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Three.js r160 — MIT License（本地打包，不依赖 CDN）")
                    Text("three-globe 示例地球纹理（earth-blue-marble.jpg / earth-topology.png）")
                    Text("地球纹理来源：NASA Blue Marble 等公开素材，经 three-globe 示例分发。")
                    Text("AndroidX / Jetpack Compose — Apache License 2.0")
                    Text("Kotlin / kotlinx.serialization — Apache License 2.0")
                    Text("示例图片为随安装包内置的公开照片（与网页版示例同源）。")
                }
            },
            confirmButton = { TextButton(onClick = { showAbout = false }) { Text("关闭") } },
        )
    }
}

@Composable
private fun ActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = PlanetBlue, modifier = Modifier.width(22.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Text("›", color = TextSecondary)
    }
}

@Composable
private fun FeatureLine(text: String, implemented: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Tag(if (implemented) "已实现" else "未实现", if (implemented) SoftGreen else SoftYellow)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
    }
}
