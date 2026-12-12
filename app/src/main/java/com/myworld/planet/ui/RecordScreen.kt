package com.myworld.planet.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myworld.planet.AppViewModel
import com.myworld.planet.ai.EngineLoadResult
import com.myworld.planet.ai.ExtractedDraft
import com.myworld.planet.ai.LocalRules
import com.myworld.planet.ai.ModelLoadStatus
import com.myworld.planet.data.Categories
import com.myworld.planet.data.EventType
import com.myworld.planet.data.ExpenseKind
import com.myworld.planet.data.ImageStore
import com.myworld.planet.data.Money
import com.myworld.planet.data.SampleImages
import com.myworld.planet.data.SaveRequest
import com.myworld.planet.ui.components.GlassCard
import com.myworld.planet.ui.components.KeepScreenOn
import androidx.compose.ui.text.style.TextOverflow
import com.myworld.planet.ui.components.GradientTitle
import com.myworld.planet.ui.components.LocalImage
import com.myworld.planet.ui.components.SectionTitle
import com.myworld.planet.ui.components.Tag
import com.myworld.planet.ui.components.epochOfLocalDate
import com.myworld.planet.ui.components.formatDate
import com.myworld.planet.ui.theme.AuroraTeal
import com.myworld.planet.ui.theme.NebulaPurple
import com.myworld.planet.ui.theme.PlanetBlue
import com.myworld.planet.ui.theme.SoftGreen
import com.myworld.planet.ui.theme.SoftYellow
import com.myworld.planet.ui.theme.SpaceBorder
import com.myworld.planet.ui.theme.SpaceSurfaceHigh
import com.myworld.planet.ui.theme.TextPrimary
import com.myworld.planet.ui.theme.TextSecondary
import com.myworld.planet.ui.theme.WarmOrange
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

private data class DraftForm(
    val title: String = "",
    val summary: String = "",
    val visibleText: String = "",
    val eventType: EventType = EventType.LIFE,
    val eventTime: Long? = null,
    val timeText: String = "",
    val placeName: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val coordinateConfirmed: Boolean = false,
    val coordinateSource: String = "city_center",
    val coordinateAccuracy: String = "city",
    val includeExpense: Boolean = false,
    val amountText: String = "",
    val expenseCategory: String = "其他",
    val includeItem: Boolean = false,
    val itemName: String = "",
    val itemBrandModel: String = "",
    val itemStorage: String = "",
    val itemWarranty: String = "",
    val includeIntent: Boolean = false,
    val intentTitle: String = "",
    val intentType: String = "其他",
    val intentDueAt: Long? = null,
    val intentDueText: String = "",
    val warnings: List<String> = emptyList(),
    val uncertainties: List<String> = emptyList(),
) : java.io.Serializable {
    companion object {
        fun from(draft: ExtractedDraft): DraftForm = DraftForm(
            title = draft.title,
            summary = draft.summary,
            visibleText = draft.visibleText,
            eventType = draft.eventType,
            eventTime = draft.eventDate,
            timeText = draft.timeText,
            placeName = draft.locationText,
            latitude = draft.locationLat,
            longitude = draft.locationLon,
            coordinateConfirmed = false,
            coordinateSource = draft.coordinateSource,
            coordinateAccuracy = draft.coordinateAccuracy,
            includeExpense = draft.amountFen != null || draft.expenseCategory.isNotBlank(),
            amountText = draft.amountText.let { text ->
                if (text.isBlank()) {
                    draft.amountFen?.let { Money.fenToYuan(it).toPlainString() } ?: ""
                } else {
                    draft.amountFen?.let { Money.fenToYuan(it).toPlainString() } ?: text
                }
            },
            expenseCategory = draft.expenseCategory.ifBlank { "其他" },
            includeItem = draft.itemName.isNotBlank(),
            itemName = draft.itemName,
            itemBrandModel = draft.itemBrandModel,
            itemStorage = draft.itemStorage,
            itemWarranty = draft.itemWarranty,
            includeIntent = draft.intentTitle.isNotBlank(),
            intentTitle = draft.intentTitle,
            intentType = "其他",
            intentDueAt = draft.intentDueAt,
            intentDueText = draft.intentDueText,
            warnings = draft.warnings,
            uncertainties = draft.uncertainties,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordScreen(
    viewModel: AppViewModel,
    onOpenModel: () -> Unit,
    onSaved: (String) -> Unit,
    onViewOnPlanet: (String, Double?, Double?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val modelState by viewModel.modelManager.state.collectAsStateWithLifecycle()
    var rawText by rememberSaveable { mutableStateOf("") }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var savedImage by rememberSaveable { mutableStateOf<ImageStore.Saved?>(null) }
    var exif by rememberSaveable { mutableStateOf<ImageStore.ExifInfo?>(null) }
    var importingImage by remember { mutableStateOf(false) }
    var stageForm by rememberSaveable { mutableStateOf(false) }
    var form by rememberSaveable { mutableStateOf(DraftForm()) }
    var saving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var aiError by remember { mutableStateOf<String?>(null) }
    var analyzing by remember { mutableStateOf(false) }
    var elapsedSeconds by remember { mutableStateOf(0) }
    var analysisStartedAt by remember { mutableStateOf<Long?>(null) }
    var pendingAutoAnalyze by remember { mutableStateOf(false) }
    var savedEventId by remember { mutableStateOf<String?>(null) }
    var savedItemCount by remember { mutableStateOf(0) }
    var savedPlaceName by remember { mutableStateOf<String?>(null) }
    var savedLatitude by remember { mutableStateOf<Double?>(null) }
    var savedLongitude by remember { mutableStateOf<Double?>(null) }
    var savedHasCoordinate by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showIntentDatePicker by remember { mutableStateOf(false) }
    var sampleCases by remember { mutableStateOf<List<SampleImages.Case>>(emptyList()) }

    // 模型整理可能耗时较长，期间保持亮屏
    KeepScreenOn(analyzing)

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            android.util.Log.i("MyWorldImage", "picked ${uri.scheme}/${uri.authority}")
            pickedUri = uri
            importingImage = true
            scope.launch {
                exif = viewModel.readExif(uri)
                savedImage = viewModel.importImage(uri)
                importingImage = false
                if (savedImage == null) errorMessage = "图片读取失败，请换一张图片重试。"
            }
        }
    }

    fun resetAll() {
        rawText = ""
        pickedUri = null
        savedImage = null
        exif = null
        stageForm = false
        form = DraftForm()
        errorMessage = null
        aiError = null
        analyzing = false
        elapsedSeconds = 0
        analysisStartedAt = null
        pendingAutoAnalyze = false
        savedEventId = null
        savedItemCount = 0
        savedPlaceName = null
        savedLatitude = null
        savedLongitude = null
        savedHasCoordinate = false
    }

    fun startAnalysis() {
        if (rawText.isBlank() && savedImage == null) {
            errorMessage = "先写一句或选一张图片，再开始整理。"
            return
        }
        if (viewModel.modelManager.state.value.loadStatus != ModelLoadStatus.LOADED) {
            pendingAutoAnalyze = true
            aiError = null
            scope.launch {
                when (val loaded = viewModel.modelManager.loadModel()) {
                    is EngineLoadResult.Success -> {
                        pendingAutoAnalyze = false
                        startAnalysis()
                    }
                    is EngineLoadResult.Failure -> {
                        pendingAutoAnalyze = false
                        aiError = loaded.reason
                    }
                }
            }
            return
        }
        aiError = null
        errorMessage = null
        analyzing = true
        analysisStartedAt = System.currentTimeMillis()
        elapsedSeconds = 0
        scope.launch {
            val result = viewModel.organizeRecord(rawText, savedImage?.fullPath)
            analyzing = false
            result.onSuccess { draft ->
                form = DraftForm.from(draft)
                stageForm = true
                savedEventId = null
            }.onFailure { error ->
                aiError = error.message ?: "整理失败，请重试或手动填写。"
            }
        }
    }

    LaunchedEffect(analyzing) {
        if (analyzing) {
            val startedAt = analysisStartedAt ?: System.currentTimeMillis()
            while (true) {
                elapsedSeconds = ((System.currentTimeMillis() - startedAt) / 1000).toInt()
                delay(1000)
            }
        }
    }

    LaunchedEffect(Unit) {
        sampleCases = viewModel.sampleImageCases()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 16.dp),
    ) {
        Column(modifier = Modifier.padding(top = 8.dp)) {
            GradientTitle("记录生活")
        }
        Spacer(Modifier.height(14.dp))

        // 模型状态
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Filled.Info, contentDescription = null, tint = AuroraTeal, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            !modelState.engineIntegrated -> "端侧推理：未集成（当前构建）"
                            modelState.loadStatus == ModelLoadStatus.LOADED -> "端侧推理：已加载"
                            modelState.loadStatus == ModelLoadStatus.LOADING -> "端侧推理：加载中"
                            else -> "端侧推理：未加载"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                    )
                    Text(
                        "模型只在本机处理你主动提交的内容。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                TextButton(onClick = onOpenModel) { Text("模型管理") }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (sampleCases.isNotEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        "示例图片",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                    )
                    Text(
                        "点一张载入，再用「AI 帮我整理」识别画面内容和图片里的文字。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(sampleCases, key = { it.key }) { case ->
                            Column(
                                modifier = Modifier
                                    .width(116.dp)
                                    .clickable {
                                        resetAll()
                                        savedImage = ImageStore.Saved(
                                            case.saved.fullPath,
                                            case.saved.thumbPath,
                                        )
                                    },
                            ) {
                                LocalImage(
                                    path = case.saved.thumbPath,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(72.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    case.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        savedEventId?.let { eventId ->
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SoftGreen)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "已保存 $savedItemCount 项",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary,
                            )
                            Text(
                                "原始输入与图片仍保留；可以继续核对、查看记忆或再记一条。",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onSaved(eventId) },
                            colors = ButtonDefaults.buttonColors(containerColor = PlanetBlue),
                            modifier = Modifier.weight(1f),
                        ) { Text("查看记忆") }
                        OutlinedButton(
                            onClick = { resetAll() },
                            modifier = Modifier.weight(1f),
                        ) { Text("再记一条") }
                    }
                    if (savedHasCoordinate) {
                        TextButton(
                            onClick = {
                                onViewOnPlanet(
                                    savedPlaceName ?: "未命名地点",
                                    savedLatitude,
                                    savedLongitude,
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("在星球上查看") }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp)) {
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    placeholder = {
                        Text("例如：今天在北京买了一台咖啡机，花了1299元，放在厨房，保修两年，下个月记得买清洁剂。")
                    },
                    minLines = 5,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 150.dp),
                )
                Spacer(Modifier.height(12.dp))

                if (savedImage != null) {
                    Box {
                        LocalImage(
                            path = savedImage?.fullPath,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp),
                            maxSide = 1024,
                        )
                        OutlinedButton(
                            onClick = {
                                savedImage = null
                                pickedUri = null
                                exif = null
                            },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp),
                        ) {
                            Icon(Icons.Filled.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("移除")
                        }
                    }
                    exif?.let { info ->
                        Spacer(Modifier.height(6.dp))
                        Text(
                            buildString {
                                append("EXIF：拍摄时间 ")
                                append(if (info.capturedAt != null) formatDate(info.capturedAt) else "不可用")
                                append("；地点 ")
                                append(
                                    if (info.latitude != null && info.longitude != null) {
                                        "可用（需你确认后才会保存）"
                                    } else {
                                        "不可用"
                                    },
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = {
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !importingImage && !analyzing,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (importingImage) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("正在读取图片…")
                    } else {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (savedImage == null) "选择图片 / 截图" else "更换图片")
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { startAnalysis() },
                        enabled = (rawText.isNotBlank() || savedImage != null) &&
                            !importingImage && !analyzing && !pendingAutoAnalyze &&
                            modelState.loadStatus != ModelLoadStatus.LOADING,
                        colors = ButtonDefaults.buttonColors(containerColor = PlanetBlue),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f),
                    ) {
                        if (analyzing || pendingAutoAnalyze || modelState.loadStatus == ModelLoadStatus.LOADING) {
                            CircularProgressIndicator(
                                Modifier.size(15.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            when {
                                analyzing -> "正在整理 · ${elapsedSeconds}s"
                                pendingAutoAnalyze || modelState.loadStatus == ModelLoadStatus.LOADING ->
                                    "正在加载模型…"
                                modelState.loadStatus != ModelLoadStatus.LOADED -> "加载模型并继续"
                                else -> "AI 帮我整理"
                            },
                            maxLines = 1,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            form = DraftForm(
                                title = rawText.trim().substringBeforeAny("，", ",", "。", "；", ";")
                                    .take(20).ifBlank { "生活记录" },
                                summary = rawText.trim().take(100),
                                eventTime = System.currentTimeMillis(),
                                timeText = "今天",
                            )
                            stageForm = true
                            aiError = null
                            savedEventId = null
                        },
                        enabled = (rawText.isNotBlank() || savedImage != null) && !analyzing,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f),
                    ) { Text("手动填写") }
                }
                if (analyzing) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${viewModel.organizePhase.ifBlank { "正在本机整理" }} · 已用 ${elapsedSeconds} 秒",
                            style = MaterialTheme.typography.bodySmall,
                            color = AuroraTeal,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { viewModel.cancelOrganize() }) { Text("停止") }
                    }
                    // 实时显示模型正在输出的内容，等待期间不再是一片空白
                    viewModel.organizeStreaming.takeIf { it.isNotBlank() }?.let { text ->
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                aiError?.let { message ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "AI 整理失败：$message",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row {
                        TextButton(onClick = { startAnalysis() }) { Text("重试") }
                        TextButton(
                            onClick = {
                                form = DraftForm(
                                    title = rawText.trim().substringBeforeAny("，", ",", "。", "；", ";")
                                        .take(20).ifBlank { "生活记录" },
                                    summary = rawText.trim().take(100),
                                    eventTime = System.currentTimeMillis(),
                                    timeText = "今天",
                                )
                                stageForm = true
                                aiError = null
                            },
                        ) { Text("手动填写") }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "提示：模型未加载时会先加载模型再继续；模型结果必须经你确认后才会写入数据库。",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                errorMessage?.let { message ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = stageForm,
            enter = expandVertically(tween(220)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(120)),
        ) {
            Column {
                Spacer(Modifier.height(12.dp))
                DraftFormCard(
                    form = form,
                    onChange = { form = it },
                    rawText = rawText,
                    savedImage = savedImage,
                    exif = exif,
                    onLocalRules = {
                        form = DraftForm.from(LocalRules.extract(rawText))
                    },
                    onPickDate = { showDatePicker = true },
                    onClearDate = { form = form.copy(eventTime = null) },
                    onPickIntentDate = { showIntentDatePicker = true },
                    onCancel = { stageForm = false },
                    onSave = {
                        val validation = validateForm(form)
                        errorMessage = validation
                        if (validation == null && savedEventId == null) {
                            saving = true
                            scope.launch {
                                val request = SaveRequest(
                                    rawText = rawText,
                                    imagePath = savedImage?.fullPath,
                                    thumbPath = savedImage?.thumbPath,
                                    modelText = form.visibleText.takeIf { it.isNotBlank() },
                                    modelDraftJson = null,
                                    source = if (form.visibleText.isNotBlank()) "ai" else "manual",
                                    title = form.title,
                                    summary = form.summary,
                                    eventType = form.eventType,
                                    eventTime = form.eventTime,
                                    timeText = form.timeText,
                                    placeName = form.placeName,
                                    latitude = form.latitude,
                                    longitude = form.longitude,
                                    coordinateSource = form.coordinateSource,
                                    accuracy = form.coordinateAccuracy,
                                    placeConfirmed = form.coordinateConfirmed,
                                    includeExpense = form.includeExpense,
                                    amountFen = Money.parseYuanToFen(form.amountText),
                                    expenseKind = ExpenseKind.EXPENSE,
                                    expenseCategory = form.expenseCategory,
                                    includeItem = form.includeItem,
                                    itemName = form.itemName,
                                    itemBrandModel = form.itemBrandModel,
                                    itemStorage = form.itemStorage,
                                    itemWarranty = form.itemWarranty,
                                    includeIntent = form.includeIntent,
                                    intentTitle = form.intentTitle,
                                    intentType = form.intentType,
                                    intentDueAt = form.intentDueAt,
                                    intentDueText = form.intentDueText,
                                    intentNotes = "",
                                )
                                val result = viewModel.saveRecord(request)
                                saving = false
                                result.onSuccess { eventId ->
                                    val count = 1 +
                                        (if (form.includeExpense) 1 else 0) +
                                        (if (form.includeItem) 1 else 0) +
                                        (if (form.includeIntent) 1 else 0)
                                    savedItemCount = count
                                    savedPlaceName = form.placeName.ifBlank { "未命名地点" }
                                    savedLatitude = form.latitude
                                    savedLongitude = form.longitude
                                    savedHasCoordinate = form.coordinateConfirmed &&
                                        form.latitude != null && form.longitude != null
                                    savedEventId = eventId
                                    stageForm = false
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.postMessage("已保存 $count 项，可在记忆里查看。")
                                }.onFailure { error ->
                                    errorMessage = "保存失败：${error.message ?: "未知错误"}（输入内容已保留）"
                                }
                            }
                        }
                    },
                    saving = saving,
                    errorMessage = errorMessage,
                )
            }
        }

        Spacer(Modifier.height(24.dp))
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = form.eventTime
                ?.let { millis -> LocalDate.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault())
                    .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() },
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val selected = state.selectedDateMillis
                    if (selected != null) {
                        val date = Instant.ofEpochMilli(selected).atZone(ZoneOffset.UTC).toLocalDate()
                        form = form.copy(
                            eventTime = epochOfLocalDate(date.year, date.monthValue, date.dayOfMonth),
                        )
                    }
                    showDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("取消") } },
        ) { DatePicker(state = state) }
    }

    if (showIntentDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = form.intentDueAt
                ?.let { millis -> LocalDate.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault())
                    .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() },
        )
        DatePickerDialog(
            onDismissRequest = { showIntentDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val selected = state.selectedDateMillis
                    if (selected != null) {
                        val date = Instant.ofEpochMilli(selected).atZone(ZoneOffset.UTC).toLocalDate()
                        form = form.copy(
                            intentDueAt = epochOfLocalDate(date.year, date.monthValue, date.dayOfMonth),
                        )
                    }
                    showIntentDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showIntentDatePicker = false }) { Text("取消") } },
        ) { DatePicker(state = state) }
    }
}

@Composable
private fun DraftFormCard(
    form: DraftForm,
    onChange: (DraftForm) -> Unit,
    rawText: String,
    savedImage: ImageStore.Saved?,
    exif: ImageStore.ExifInfo?,
    onLocalRules: () -> Unit,
    onPickDate: () -> Unit,
    onClearDate: () -> Unit,
    onPickIntentDate: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    saving: Boolean,
    errorMessage: String?,
) {
    val saveCount = 1 +
        (if (form.includeExpense) 1 else 0) +
        (if (form.includeItem) 1 else 0) +
        (if (form.includeIntent) 1 else 0)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("确认记录内容")
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "请核对每一项；保存后才会写入正式数据。",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onLocalRules, shape = RoundedCornerShape(50)) {
                        Text("本地规则填充（非 AI）")
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = form.title,
                    onValueChange = { onChange(form.copy(title = it)) },
                    label = { Text("事件标题 *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = form.summary,
                    onValueChange = { onChange(form.copy(summary = it)) },
                    label = { Text("摘要") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                DropdownField(
                    label = "事件类型",
                    value = form.eventType.label,
                    options = EventType.entries.map { it.label },
                    onSelect = { label ->
                        onChange(form.copy(eventType = EventType.fromLabel(label)))
                    },
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = onPickDate, shape = RoundedCornerShape(50)) {
                        Text(if (form.eventTime == null) "选择事件日期" else formatDate(form.eventTime))
                    }
                    if (form.eventTime != null) {
                        TextButton(onClick = onClearDate) { Text("清除") }
                    }
                }
                OutlinedTextField(
                    value = form.timeText,
                    onValueChange = { onChange(form.copy(timeText = it)) },
                    label = { Text("时间原文（例如“下个月”，可留空）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = form.placeName,
                    onValueChange = {
                        onChange(
                            form.copy(
                                placeName = it,
                                latitude = if (it.isBlank()) null else form.latitude,
                                longitude = if (it.isBlank()) null else form.longitude,
                            ),
                        )
                    },
                    label = { Text("地点名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (form.latitude != null && form.longitude != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = form.coordinateConfirmed,
                            onCheckedChange = { onChange(form.copy(coordinateConfirmed = it)) },
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                "确认使用城市级大致坐标（%.4f, %.4f）".format(form.latitude, form.longitude),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                            )
                            Text(
                                "仅表示城市范围，不是精确商家位置；勾选后才会显示在地球上。",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                    }
                } else {
                    Text(
                        "没有可靠坐标时，记录仍可保存，但会进入“未定位记忆”。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }

                if (savedImage != null) {
                    Spacer(Modifier.height(8.dp))
                    LocalImage(
                        path = savedImage.fullPath,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp),
                    )
                }
                exif?.let { info ->
                    val capturedAt = info.capturedAt
                    val exifLat = info.latitude
                    val exifLon = info.longitude
                    if (capturedAt != null || exifLat != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "照片 EXIF：拍摄时间 ${capturedAt?.let { formatDate(it) } ?: "不可用"}；位置 ${if (exifLat != null) "可用（需确认）" else "不可用"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                        if (capturedAt != null && form.eventTime == null) {
                            TextButton(onClick = { onChange(form.copy(eventTime = capturedAt)) }) {
                                Text("使用照片拍摄时间")
                            }
                        }
                        if (exifLat != null && exifLon != null && !form.coordinateConfirmed) {
                            TextButton(
                                onClick = {
                                    onChange(
                                        form.copy(
                                            latitude = exifLat,
                                            longitude = exifLon,
                                            coordinateConfirmed = true,
                                            coordinateSource = "exif",
                                            coordinateAccuracy = "exact",
                                        ),
                                    )
                                },
                            ) { Text("使用照片 EXIF 坐标（需你确认）") }
                        }
                    }
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp)) {
                ToggleRow(
                    title = "消费",
                    subtitle = "金额以整数分为单位保存，不使用浮点计算",
                    checked = form.includeExpense,
                    onCheckedChange = { onChange(form.copy(includeExpense = it)) },
                )
                if (form.includeExpense) {
                    OutlinedTextField(
                        value = form.amountText,
                        onValueChange = { onChange(form.copy(amountText = it)) },
                        label = { Text("金额（元）") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    DropdownField(
                        label = "消费分类",
                        value = form.expenseCategory,
                        options = Categories.expense,
                        onSelect = { onChange(form.copy(expenseCategory = it)) },
                    )
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp)) {
                ToggleRow(
                    title = "物品档案",
                    subtitle = "记录购买物品的存放与保修信息",
                    checked = form.includeItem,
                    onCheckedChange = { onChange(form.copy(includeItem = it)) },
                )
                if (form.includeItem) {
                    OutlinedTextField(
                        value = form.itemName,
                        onValueChange = { onChange(form.copy(itemName = it)) },
                        label = { Text("物品名称 *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = form.itemBrandModel,
                        onValueChange = { onChange(form.copy(itemBrandModel = it)) },
                        label = { Text("品牌型号") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = form.itemStorage,
                        onValueChange = { onChange(form.copy(itemStorage = it)) },
                        label = { Text("存放位置") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = form.itemWarranty,
                        onValueChange = { onChange(form.copy(itemWarranty = it)) },
                        label = { Text("保修说明") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp)) {
                ToggleRow(
                    title = "待办",
                    subtitle = "不会自动发送邮件、报名或下单",
                    checked = form.includeIntent,
                    onCheckedChange = { onChange(form.copy(includeIntent = it)) },
                )
                if (form.includeIntent) {
                    OutlinedTextField(
                        value = form.intentTitle,
                        onValueChange = { onChange(form.copy(intentTitle = it)) },
                        label = { Text("待办标题 *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    DropdownField(
                        label = "待办分类",
                        value = form.intentType,
                        options = Categories.intent,
                        onSelect = { onChange(form.copy(intentType = it)) },
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = onPickIntentDate, shape = RoundedCornerShape(50)) {
                            Text(if (form.intentDueAt == null) "选择截止日期" else formatDate(form.intentDueAt))
                        }
                        if (form.intentDueAt != null) {
                            TextButton(onClick = { onChange(form.copy(intentDueAt = null)) }) { Text("清除") }
                        }
                    }
                    OutlinedTextField(
                        value = form.intentDueText,
                        onValueChange = { onChange(form.copy(intentDueText = it)) },
                        label = { Text("截止时间原文（例如“下个月”）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (form.visibleText.isNotBlank()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("模型提取的文字", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Text(form.visibleText, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        }
        if (form.uncertainties.isNotEmpty() || form.warnings.isNotEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("需要你确认", style = MaterialTheme.typography.titleSmall, color = SoftYellow)
                    (form.warnings + form.uncertainties).forEach { text ->
                        Text("· $text", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
        }

        errorMessage?.let { message ->
            Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Text(
            buildString {
                append("将保存：1 条记忆")
                if (form.includeExpense) append(" · 消费")
                if (form.includeItem) append(" · 物品")
                if (form.includeIntent) append(" · 待办")
                append("，共 $saveCount 项")
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onCancel,
                enabled = !saving,
                shape = RoundedCornerShape(50),
                modifier = Modifier.weight(1f),
            ) { Text("返回") }
            Button(
                onClick = onSave,
                enabled = !saving,
                colors = ButtonDefaults.buttonColors(containerColor = PlanetBlue),
                shape = RoundedCornerShape(50),
                modifier = Modifier.weight(1f),
            ) {
                if (saving) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                } else {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(if (saving) "保存中…" else "确认保存 $saveCount 项")
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "原始输入会与确认后的内容一起保留，便于回溯。",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Spacer(Modifier.width(4.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}

@Composable
private fun DropdownField(
    label: String,
    value: String,
    options: List<String>,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(
            onClick = { expanded = true },
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("$label：$value", modifier = Modifier.weight(1f), color = TextPrimary)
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

private fun validateForm(form: DraftForm): String? {
    if (form.title.isBlank()) return "请填写事件标题"
    if (form.includeExpense) {
        val fen = Money.parseYuanToFen(form.amountText)
        if (fen == null || fen <= 0) return "请填写有效的消费金额（例如 1299 或 1299.00）"
        if (fen > 100_000_000_000L) return "金额超出合理范围，请核对"
    }
    if (form.includeItem && form.itemName.isBlank()) return "请填写物品名称"
    if (form.includeIntent && form.intentTitle.isBlank()) return "请填写待办标题"
    if (form.latitude != null && form.latitude !in -90.0..90.0) return "纬度必须在 -90 到 90 之间"
    if (form.longitude != null && form.longitude !in -180.0..180.0) return "经度必须在 -180 到 180 之间"
    return null
}

private fun String.substringBeforeAny(vararg delimiters: String): String {
    var end = length
    delimiters.forEach { delimiter ->
        val index = indexOf(delimiter)
        if (index in 0 until end) end = index
    }
    return substring(0, end).trim()
}
