package com.myworld.planet.ai

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.myworld.planet.data.ModelSettings
import com.myworld.planet.data.WorldRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

enum class ModelKind { MAIN, VISION_PROJECTION }

enum class ModelFileStatus(val label: String) {
    NOT_IMPORTED("未导入"),
    IMPORTING("导入中"),
    IMPORTED("已导入"),
    INVALID("文件无效"),
}

enum class ModelLoadStatus(val label: String) {
    NOT_LOADED("未加载"),
    LOADING("加载中"),
    LOADED("已加载"),
    FAILED("加载失败"),
    UNAVAILABLE("不可用"),
}

data class ImportProgress(
    val kind: ModelKind,
    val copiedBytes: Long,
    val totalBytes: Long?, // null 表示系统未提供大小
    val done: Boolean = false,
) {
    val fraction: Float?
        get() = totalBytes?.takeIf { it > 0 }?.let { (copiedBytes.toFloat() / it).coerceIn(0f, 1f) }
}

data class ModelUiState(
    val mainStatus: ModelFileStatus = ModelFileStatus.NOT_IMPORTED,
    val visionStatus: ModelFileStatus = ModelFileStatus.NOT_IMPORTED,
    val loadStatus: ModelLoadStatus = ModelLoadStatus.NOT_LOADED,
    val mainSize: Long = 0,
    val visionSize: Long = 0,
    val mainSha256: String? = null,
    val visionSha256: String? = null,
    val importProgress: ImportProgress? = null,
    val message: String = "",
    val engineIntegrated: Boolean = false,
    val freeStorageBytes: Long = 0,
    /** APK 内是否带有内置模型。 */
    val bundledAvailable: Boolean = false,
    /** 正在把内置模型复制到应用私有目录时的提示文案；null 表示未在安装。 */
    val bundledInstalling: String? = null,
    val bundledFraction: Float? = null,
)

/**
 * 模型管理：本地文件导入、校验、状态持久化与生命周期。
 * - 不把模型打进 APK；
 * - 模型只在用户主动点击“加载”时加载，重启后不会自动加载；
 * - 推理在后台线程执行，页面退出时可取消；
 * - 当前构建没有原生推理后端，因此加载会如实失败并给出原因。
 */
class ModelManager(
    private val context: Context,
    private val repository: WorldRepository,
    private val engine: MultimodalInferenceEngine = LlamaCppEngine(),
) {

    private val _state = MutableStateFlow(ModelUiState(engineIntegrated = engine.integrated))
    val state: StateFlow<ModelUiState> = _state.asStateFlow()

    private val modelDir: File
        get() = File(context.filesDir, "models").apply { mkdirs() }

    fun mainModelFile(): File = File(modelDir, "MiniCPM-V-4_7-1B-Q4_K_M.gguf")
    fun visionModelFile(): File = File(modelDir, "mmproj-model-f16.gguf")

    /** 启动或进入页面时刷新：识别已导入文件，不自动加载模型。 */
    fun refresh() {
        val settings = repository.modelSettings()
        val mainFile = mainModelFile()
        val visionFile = visionModelFile()
        val mainStatus = statusFor(mainFile, settings.mainSha256 != null)
        val visionStatus = statusFor(visionFile, settings.mmprojSha256 != null)
        _state.value = _state.value.copy(
            mainStatus = mainStatus,
            visionStatus = visionStatus,
            mainSize = if (mainFile.exists()) mainFile.length() else 0L,
            visionSize = if (visionFile.exists()) visionFile.length() else 0L,
            mainSha256 = settings.mainSha256,
            visionSha256 = settings.mmprojSha256,
            freeStorageBytes = modelDir.usableSpace,
            engineIntegrated = engine.integrated,
            bundledAvailable = hasBundledModel(BUNDLED_MAIN) && hasBundledModel(BUNDLED_VISION),
            loadStatus = if (engine.integrated) {
                _state.value.loadStatus
            } else {
                ModelLoadStatus.NOT_LOADED
            },
            message = when {
                engine.integrated && _state.value.message.isNotBlank() -> _state.value.message
                engine.integrated -> "端侧推理已集成（llama.cpp + mtmd）；导入模型后可加载。"
                else -> "模型导入可用；当前构建未集成端侧推理运行时，无法执行真实推理。"
            },
        )
    }

    private fun statusFor(file: File, importedBefore: Boolean): ModelFileStatus = when {
        file.exists() && file.length() > 0 -> ModelFileStatus.IMPORTED
        importedBefore -> ModelFileStatus.INVALID
        else -> ModelFileStatus.NOT_IMPORTED
    }

    /**
     * APK 内置模型：首次启动把 assets 里的 GGUF 复制到应用私有目录。
     * 已存在且大小一致时直接跳过；复制过程逐段上报进度，失败会删除临时文件。
     */
    suspend fun installBundledModelsIfNeeded(): Boolean = withContext(Dispatchers.IO) {
        val items = listOf(
            Bundled(BUNDLED_MAIN, mainModelFile(), "主模型"),
            Bundled(BUNDLED_VISION, visionModelFile(), "视觉投影"),
        ).mapNotNull { item ->
            val total = bundledLength(item.assetPath)
            if (total <= 0) return@mapNotNull null
            if (item.target.exists() && item.target.length() == total) return@mapNotNull null
            item to total
        }
        if (items.isEmpty()) return@withContext false

        val required = items.sumOf { (item, total) ->
            total - item.target.length().coerceIn(0L, total)
        }
        if (modelDir.usableSpace < required + 256L * 1024 * 1024) {
            _state.value = _state.value.copy(
                message = "安装内置模型需要 ${formatBytes(required)} 空间，当前可用 " +
                    "${formatBytes(modelDir.usableSpace)}；清理存储后重新打开应用即可。",
            )
            return@withContext false
        }

        items.forEach { (item, total) ->
            if (!copyBundledModel(item, total)) return@withContext false
        }
        _state.value = _state.value.copy(bundledInstalling = null, bundledFraction = null)
        refresh()
        true
    }

    private fun copyBundledModel(item: Bundled, total: Long): Boolean {
        val temp = File(item.target.parentFile, "${item.target.name}.part")
        temp.delete()
        _state.value = _state.value.copy(
            bundledInstalling = "正在安装${item.label}…",
            bundledFraction = 0f,
        )
        return try {
            context.assets.open(item.assetPath).use { input ->
                FileOutputStream(temp).use { output ->
                    val buffer = ByteArray(1024 * 1024)
                    var copied = 0L
                    var reported = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        if (copied - reported >= 32L * 1024 * 1024) {
                            reported = copied
                            _state.value = _state.value.copy(
                                bundledInstalling = "${item.label} ${formatBytes(copied)} / ${formatBytes(total)}",
                                bundledFraction = (copied.toFloat() / total).coerceIn(0f, 1f),
                            )
                        }
                    }
                    output.fd.sync()
                }
            }
            if (item.target.exists()) item.target.delete()
            if (!temp.renameTo(item.target)) {
                temp.delete()
                _state.value = _state.value.copy(
                    bundledInstalling = null,
                    bundledFraction = null,
                    message = "无法写入模型文件，请检查存储空间。",
                )
                false
            } else {
                true
            }
        } catch (error: Exception) {
            temp.delete()
            _state.value = _state.value.copy(
                bundledInstalling = null,
                bundledFraction = null,
                message = "安装内置模型失败：${error.message ?: "未知错误"}",
            )
            false
        }
    }

    private fun hasBundledModel(assetPath: String): Boolean =
        runCatching { context.assets.openFd(assetPath).close() }.isSuccess

    private fun bundledLength(assetPath: String): Long =
        runCatching { context.assets.openFd(assetPath).use { it.length } }.getOrDefault(-1L)

    private data class Bundled(
        val assetPath: String,
        val target: File,
        val label: String,
    )

    /**
     * 通过系统文件选择器导入模型文件。复制过程在 IO 线程，支持取消。
     * 校验：GGUF 魔数 + 非空大小；保存 SHA-256 与文件大小便于追溯。
     */
    suspend fun import(uri: Uri, kind: ModelKind) = withContext(Dispatchers.IO) {
        val target = if (kind == ModelKind.MAIN) mainModelFile() else visionModelFile()
        val displayName = queryDisplayName(uri) ?: target.name
        val total = querySize(uri)
        if (total != null && total > modelDir.usableSpace) {
            failImport(kind, "可用存储空间不足：需要 ${formatBytes(total)}，当前可用 ${formatBytes(modelDir.usableSpace)}")
            return@withContext
        }

        _state.value = _state.value.copy(
            importProgress = ImportProgress(kind, 0, total),
            mainStatus = if (kind == ModelKind.MAIN) ModelFileStatus.IMPORTING else _state.value.mainStatus,
            visionStatus = if (kind == ModelKind.VISION_PROJECTION) ModelFileStatus.IMPORTING else _state.value.visionStatus,
            message = "正在导入 $displayName",
        )

        val temp = File(target.parentFile, "${target.name}.part")
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("无法读取所选文件")
            input.use { source ->
                FileOutputStream(temp).use { output ->
                    val buffer = ByteArray(1024 * 1024)
                    var copied = 0L
                    while (true) {
                        val read = source.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        if (copied % (1024 * 1024) < read) {
                            _state.value = _state.value.copy(
                                importProgress = ImportProgress(kind, copied, total),
                            )
                        }
                    }
                    output.fd.sync()
                }
            }
            val valid = hasGgufMagic(temp)
            if (!valid) {
                temp.delete()
                failImport(kind, "文件不是有效的 GGUF 模型（缺少 GGUF 文件头）")
                return@withContext
            }
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                throw IllegalStateException("无法保存模型文件到应用私有目录")
            }
            val sha = sha256(target)
            val settings = repository.modelSettings()
            val updated = if (kind == ModelKind.MAIN) {
                settings.copy(
                    mainPath = target.absolutePath,
                    mainSize = target.length(),
                    mainSha256 = sha,
                    importedAt = System.currentTimeMillis(),
                )
            } else {
                settings.copy(
                    mmprojPath = target.absolutePath,
                    mmprojSize = target.length(),
                    mmprojSha256 = sha,
                    importedAt = System.currentTimeMillis(),
                )
            }
            repository.saveModelSettings(updated)
            _state.value = _state.value.copy(
                importProgress = ImportProgress(kind, target.length(), target.length(), done = true),
                mainStatus = if (kind == ModelKind.MAIN) ModelFileStatus.IMPORTED else _state.value.mainStatus,
                visionStatus = if (kind == ModelKind.VISION_PROJECTION) ModelFileStatus.IMPORTED else _state.value.visionStatus,
                mainSize = if (kind == ModelKind.MAIN) target.length() else _state.value.mainSize,
                visionSize = if (kind == ModelKind.VISION_PROJECTION) target.length() else _state.value.visionSize,
                mainSha256 = if (kind == ModelKind.MAIN) sha else _state.value.mainSha256,
                visionSha256 = if (kind == ModelKind.VISION_PROJECTION) sha else _state.value.visionSha256,
                message = "$displayName 导入成功，已复制到应用私有目录。",
            )
        } catch (error: kotlinx.coroutines.CancellationException) {
            temp.delete()
            _state.value = _state.value.copy(
                importProgress = null,
                mainStatus = if (kind == ModelKind.MAIN) statusFor(mainModelFile(), repository.modelSettings().mainSha256 != null) else _state.value.mainStatus,
                visionStatus = if (kind == ModelKind.VISION_PROJECTION) statusFor(visionModelFile(), repository.modelSettings().mmprojSha256 != null) else _state.value.visionStatus,
                message = "已取消导入。",
            )
            throw error
        } catch (error: Exception) {
            temp.delete()
            failImport(kind, error.message ?: "导入失败")
        }
    }

    private fun failImport(kind: ModelKind, reason: String) {
        _state.value = _state.value.copy(
            importProgress = null,
            mainStatus = if (kind == ModelKind.MAIN) ModelFileStatus.INVALID else _state.value.mainStatus,
            visionStatus = if (kind == ModelKind.VISION_PROJECTION) ModelFileStatus.INVALID else _state.value.visionStatus,
            message = reason,
        )
    }

    /** 用户主动加载模型；主模型必需，视觉投影可选。失败会给出可执行建议，不影响手工记录。 */
    suspend fun loadModel(): EngineLoadResult {
        val main = mainModelFile()
        val vision = visionModelFile()
        if (!main.exists() || main.length() == 0L) {
            _state.value = _state.value.copy(
                loadStatus = ModelLoadStatus.FAILED,
                message = "主模型尚未导入，请先导入主模型文件。",
            )
            return EngineLoadResult.Failure("主模型尚未导入")
        }
        val visionFile = vision.takeIf { it.exists() && it.length() > 0L }
        _state.value = _state.value.copy(loadStatus = ModelLoadStatus.LOADING, message = "正在加载模型…")
        val result = withContext(Dispatchers.IO) { engine.load(main, visionFile) }
        return when (result) {
            is EngineLoadResult.Success -> {
                _state.value = _state.value.copy(
                    loadStatus = ModelLoadStatus.LOADED,
                    message = if (visionFile == null) {
                        "模型已加载：${result.backend}。未导入视觉投影，图片理解不可用。"
                    } else {
                        "模型已加载：${result.backend}"
                    },
                )
                result
            }
            is EngineLoadResult.Failure -> {
                _state.value = _state.value.copy(
                    loadStatus = ModelLoadStatus.FAILED,
                    message = result.reason,
                )
                result
            }
        }
    }

    suspend fun testText(text: String): EngineResult {
        val prompt = PromptBuilder.systemPrompt + "\n\n" + PromptBuilder.buildUserPrompt(
            text,
            java.time.OffsetDateTime.now().toString(),
            java.util.TimeZone.getDefault().id,
        )
        return withContext(Dispatchers.IO) { engine.analyze(prompt, null) }
    }

    suspend fun testImage(imagePath: String): EngineResult {
        val prompt = PromptBuilder.systemPrompt + "\n\n" +
            PromptBuilder.buildUserPrompt("请描述这张图片中可见的内容，并提取可见文字。", java.time.OffsetDateTime.now().toString(), java.util.TimeZone.getDefault().id)
        return withContext(Dispatchers.IO) { engine.analyze(prompt, imagePath) }
    }

    /** 记录整理等通用推理入口：文本或图片，均在本机执行。 */
    suspend fun analyze(
        prompt: String,
        imagePath: String?,
        maxTokens: Int = 512,
        temperature: Float = 0.2f,
        onToken: ((String) -> Unit)? = null,
    ): EngineResult {
        if (_state.value.loadStatus != ModelLoadStatus.LOADED) {
            return EngineResult.Failure("端侧模型尚未加载，请先在「我的 → 端侧模型」中加载 MiniCPM-V。")
        }
        return withContext(Dispatchers.IO) {
            when (val result = engine.analyze(prompt, imagePath, maxTokens, temperature, onToken)) {
                is EngineResult.Success -> EngineResult.Success(
                    cleanGeneratedText(result.text),
                    result.elapsedMs,
                )
                is EngineResult.Cancelled -> result
                is EngineResult.Failure -> result
            }
        }
    }

    /** 人脉 AI 等自由文本生成：走同一个端侧模型，不经过云端。 */
    suspend fun generateText(
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int = 256,
        temperature: Float = 0.7f,
        onToken: ((String) -> Unit)? = null,
    ): EngineResult {
        if (_state.value.loadStatus != ModelLoadStatus.LOADED) {
            return EngineResult.Failure("端侧模型尚未加载，请先在「我的 → 端侧模型」中加载 MiniCPM-V。")
        }
        return withContext(Dispatchers.IO) {
            when (val result = engine.analyze("$systemPrompt\n\n$userPrompt", null, maxTokens, temperature, onToken)) {
                is EngineResult.Success -> EngineResult.Success(
                    cleanGeneratedText(result.text),
                    result.elapsedMs,
                )
                is EngineResult.Cancelled -> result
                is EngineResult.Failure -> result
            }
        }
    }

    /** 请求停止当前这一次生成。 */
    fun cancelGeneration() {
        engine.cancel()
    }

    /** 去掉模型输出的思维链标签，只保留最终回复。 */
    private fun cleanGeneratedText(text: String): String =
        text.replace(Regex("(?s)<think\\b[^>]*>.*?</think>"), "")
            .replace(Regex("(?s)</?think>"), "")
            .trim()

    fun unload() {
        engine.close()
        _state.value = _state.value.copy(loadStatus = ModelLoadStatus.NOT_LOADED)
    }

    /** 卸载模型：删除私有目录文件并清空设置，不影响用户生活记录。 */
    fun uninstall() {
        unload()
        mainModelFile().delete()
        visionModelFile().delete()
        repository.saveModelSettings(
            ModelSettings(
                mainPath = null, mainSize = 0, mainSha256 = null,
                mmprojPath = null, mmprojSize = 0, mmprojSha256 = null,
                name = "MiniCPM-V 4.7 1B", version = "4.7", importedAt = null,
            ),
        )
        refresh()
        _state.value = _state.value.copy(message = "模型文件已卸载（生活记录不受影响）。")
    }

    private fun hasGgufMagic(file: File): Boolean {
        if (!file.exists() || file.length() < 8) return false
        return runCatching {
            file.inputStream().use { input ->
                val magic = ByteArray(4)
                input.read(magic)
                magic.contentEquals(byteArrayOf(0x47, 0x47, 0x55, 0x46))
            }
        }.getOrDefault(false)
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun queryDisplayName(uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

    private fun querySize(uri: Uri): Long? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null }

    companion object {
        const val BUNDLED_MAIN = "models/MiniCPM-V-4_7-1B-Q4_K_M.gguf"
        const val BUNDLED_VISION = "models/mmproj-model-f16.gguf"

        fun formatBytes(bytes: Long): String = when {
            bytes >= 1L shl 30 -> "%.2f GB".format(bytes / (1L shl 30).toDouble())
            bytes >= 1L shl 20 -> "%.1f MB".format(bytes / (1L shl 20).toDouble())
            bytes >= 1L shl 10 -> "%.0f KB".format(bytes / (1L shl 10).toDouble())
            else -> "$bytes B"
        }
    }
}
