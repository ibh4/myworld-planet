package com.myworld.planet.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myworld.planet.AppViewModel
import com.myworld.planet.ai.ModelFileStatus
import com.myworld.planet.ai.ModelKind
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ModelScreen(
    viewModel: AppViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.modelManager.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var importJob by remember { mutableStateOf<Job?>(null) }
    var showUninstall by remember { mutableStateOf(false) }
    var showTextTest by remember { mutableStateOf(false) }
    var testText by remember { mutableStateOf("") }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.modelManager.refresh() }

    val mainPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            importJob = scope.launch {
                viewModel.modelManager.import(uri, ModelKind.MAIN)
            }
        }
    }
    val visionPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            importJob = scope.launch {
                viewModel.modelManager.import(uri, ModelKind.VISION_PROJECTION)
            }
        }
    }
    val testImagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                testing = true
                testResult = null
                val saved = viewModel.importImage(uri)
                if (saved == null) {
                    testResult = "无法读取所选图片。"
                } else {
                    when (val result = viewModel.modelManager.testImage(saved.fullPath)) {
                        is com.myworld.planet.ai.EngineResult.Success ->
                            testResult = "耗时 ${result.elapsedMs} ms\n\n${result.text}"
                        is com.myworld.planet.ai.EngineResult.Failure ->
                            testResult = "推理不可用：${result.reason}"
                        is com.myworld.planet.ai.EngineResult.Cancelled ->
                            testResult = "已停止生成\n\n${result.partialText}"
                    }
                }
                testing = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            TextButton(onClick = onBack) {
                Icons.Filled.ArrowBack.let { icon ->
                    androidx.compose.material3.Icon(icon, contentDescription = "返回")
                }
                Text("返回")
            }
        }
        GradientTitle("模型管理")
        Spacer(Modifier.height(12.dp))

        // 真实状态横幅
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Tag(
                        if (state.engineIntegrated) "推理引擎已集成" else "推理引擎未集成",
                        if (state.engineIntegrated) SoftGreen else WarmOrange,
                    )
                    Spacer(Modifier.width(8.dp))
                    Tag(state.loadStatus.label, when (state.loadStatus) {
                        ModelLoadStatus.LOADED -> SoftGreen
                        ModelLoadStatus.FAILED -> DangerRed
                        ModelLoadStatus.LOADING -> PlanetBlue
                        else -> TextSecondary
                    })
                    if (state.bundledAvailable) {
                        Spacer(Modifier.width(8.dp))
                        Tag("内置模型", AuroraTeal)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (state.engineIntegrated) {
                        "llama.cpp + mtmd 已集成到 APK；主模型与视觉投影随包内置，首次启动自动安装。" +
                            "加载后即可在本机看图、对话，模型与数据都只在本机处理。"
                    } else {
                        "当前构建未集成 MiniCPM-V 4.7 的 Android 原生推理运行时，无法执行真实模型推理；" +
                            "应用不会伪造识别结果。你仍可导入模型文件以便后续版本使用。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "可用存储：${ModelManager.formatBytes(state.freeStorageBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = AuroraTeal,
                )
                state.message.takeIf { it.isNotBlank() }?.let { message ->
                    Spacer(Modifier.height(6.dp))
                    Text(message, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        SectionTitle("模型文件")
        Spacer(Modifier.height(8.dp))

        ModelFileCard(
            title = "主模型",
            hint = "建议文件名：MiniCPM-V-4_7-1B-Q4_K_M.gguf",
            status = state.mainStatus,
            size = state.mainSize,
            sha256 = state.mainSha256,
            enabled = importJob?.isActive != true,
            onImport = { mainPicker.launch(arrayOf("application/octet-stream", "*/*")) },
        )
        Spacer(Modifier.height(10.dp))
        ModelFileCard(
            title = "视觉投影文件",
            hint = "建议文件名：mmproj-model-f16.gguf（缺此文件时图片理解不可用）",
            status = state.visionStatus,
            size = state.visionSize,
            sha256 = state.visionSha256,
            enabled = importJob?.isActive != true,
            onImport = { visionPicker.launch(arrayOf("application/octet-stream", "*/*")) },
        )

        state.importProgress?.let { progress ->
            Spacer(Modifier.height(8.dp))
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    val prefix = if (progress.kind == ModelKind.MAIN) "主模型" else "视觉投影文件"
                    val fraction = progress.fraction
                    Text(
                        if (fraction == null) {
                            "正在导入$prefix：${ModelManager.formatBytes(progress.copiedBytes)}"
                        } else {
                            "正在导入$prefix：${(fraction * 100).toInt()}%"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(6.dp))
                    if (fraction != null) {
                        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    if (!progress.done) {
                        TextButton(onClick = { importJob?.cancel() }) { Text("取消导入") }
                    }
                }
            }
        }

        state.bundledInstalling?.let { label ->
            Spacer(Modifier.height(10.dp))
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        "正在安装内置模型（只需一次）",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                    )
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { state.bundledFraction ?: 0f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Text(
                        "安装完成后即可点击「加载模型」；安装期间请不要关闭应用。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        SectionTitle("操作")
        Spacer(Modifier.height(8.dp))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            val result = viewModel.modelManager.loadModel()
                            if (result is com.myworld.planet.ai.EngineLoadResult.Failure) {
                                viewModel.postMessage("加载失败：${result.reason}")
                            }
                        }
                    },
                    enabled = state.loadStatus != ModelLoadStatus.LOADING &&
                        state.bundledInstalling == null,
                    colors = ButtonDefaults.buttonColors(containerColor = PlanetBlue),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (state.loadStatus == ModelLoadStatus.LOADING) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (state.loadStatus == ModelLoadStatus.LOADING) "正在加载…" else "加载模型")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showTextTest = true },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f),
                    ) { Text("测试文字理解") }
                    OutlinedButton(
                        onClick = {
                            testImagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f),
                    ) { Text("测试图片理解") }
                }
                OutlinedButton(
                    onClick = { showUninstall = true },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("卸载模型", color = DangerRed) }
                Text(
                    "卸载只删除模型文件，不会影响生活记录。",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        SectionTitle("导入提示")
        Spacer(Modifier.height(8.dp))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("1. 本版本已内置模型，首次启动会自动安装到应用私有目录；也可重新导入其他 GGUF。", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Text("2. 导入后会复制到应用私有目录，并计算 SHA-256 便于核对。", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Text("3. 主模型与视觉投影必须来自同一模型版本，不能互相替代。", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Text("4. 文件被判定为“文件无效”时，请确认它是 GGUF 格式且未损坏。", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Text("5. 重启应用不会自动加载模型，需要手动点击“加载模型”。", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showUninstall) {
        AlertDialog(
            onDismissRequest = { showUninstall = false },
            title = { Text("卸载模型？") },
            text = { Text("将删除应用私有目录中的主模型和视觉投影文件。生活记录不受影响。") },
            confirmButton = {
                TextButton(onClick = {
                    showUninstall = false
                    // 删除 1.7 GB 模型文件与释放原生内存很耗时，放到 IO 线程，避免界面卡死。
                    scope.launch {
                        withContext(Dispatchers.IO) { viewModel.modelManager.uninstall() }
                    }
                }) { Text("卸载", color = DangerRed) }
            },
            dismissButton = { TextButton(onClick = { showUninstall = false }) { Text("取消") } },
        )
    }

    if (showTextTest) {
        AlertDialog(
            onDismissRequest = { showTextTest = false },
            title = { Text("测试文字理解") },
            text = {
                Column {
                    OutlinedTextField(
                        value = testText,
                        onValueChange = { testText = it },
                        label = { Text("输入测试文字") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    if (testing) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("正在推理…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    testResult?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = testText.isNotBlank() && !testing,
                    onClick = {
                        scope.launch {
                            testing = true
                            testResult = null
                            when (val result = viewModel.modelManager.testText(testText)) {
                                is com.myworld.planet.ai.EngineResult.Success ->
                                    testResult = "耗时 ${result.elapsedMs} ms\n\n${result.text}"
                                is com.myworld.planet.ai.EngineResult.Failure ->
                                    testResult = "推理不可用：${result.reason}"
                                is com.myworld.planet.ai.EngineResult.Cancelled ->
                                    testResult = "已停止生成\n\n${result.partialText}"
                            }
                            testing = false
                        }
                    },
                ) { Text("开始测试") }
            },
            dismissButton = { TextButton(onClick = { showTextTest = false }) { Text("关闭") } },
        )
    }

    if (testing && !showTextTest) {
        // 图片测试进行中
        AlertDialog(
            onDismissRequest = { },
            title = { Text("正在测试图片理解") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("正在后台处理，请稍候…")
                }
            },
            confirmButton = { TextButton(onClick = { }) { Text("请稍候") } },
        )
    }
    testResult?.takeIf { !showTextTest && !testing }?.let { result ->
        AlertDialog(
            onDismissRequest = { testResult = null },
            title = { Text("图片理解测试结果") },
            text = { Text(result, style = MaterialTheme.typography.bodySmall) },
            confirmButton = { TextButton(onClick = { testResult = null }) { Text("关闭") } },
        )
    }
}

@Composable
private fun ModelFileCard(
    title: String,
    hint: String,
    status: ModelFileStatus,
    size: Long,
    sha256: String?,
    enabled: Boolean,
    onImport: () -> Unit,
) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.weight(1f))
                Tag(
                    status.label,
                    when (status) {
                        ModelFileStatus.IMPORTED -> SoftGreen
                        ModelFileStatus.INVALID -> DangerRed
                        ModelFileStatus.IMPORTING -> PlanetBlue
                        ModelFileStatus.NOT_IMPORTED -> SoftYellow
                    },
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(hint, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            if (size > 0) {
                Text(
                    "大小：${ModelManager.formatBytes(size)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                )
            }
            sha256?.let {
                Text(
                    "SHA-256：${it.take(16)}…${it.takeLast(8)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    fontWeight = FontWeight.Normal,
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onImport,
                enabled = enabled,
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (status == ModelFileStatus.NOT_IMPORTED) "选择文件导入" else "重新导入")
            }
        }
    }
}
