package com.myworld.planet.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

/** 与 libmyworld_llama.so 的 JNI 接口。 */
private object NativeLlama {
    init {
        System.loadLibrary("myworld_llama")
    }

    external fun nativeLoad(
        mainPath: String,
        mmprojPath: String,
        threads: Int,
        contextSize: Int,
    ): Long

    /**
     * 阻塞直到生成结束、模型自然停止或被 [nativeCancel] 中断。
     * [sink] 需要提供 onToken([B)V 方法，原生层每生成一段就回调一次；传 null 则不输出中间结果。
     */
    external fun nativeGenerate(
        handle: Long,
        prompt: String,
        imagePath: String,
        maxTokens: Int,
        temperature: Float,
        sink: Any?,
    ): String

    external fun nativeCancel(handle: Long)

    external fun nativeReset(handle: Long)

    external fun nativeRelease(handle: Long)
}

/** 流式输出的接收端：累积所有字节，每次回调给出到目前为止的完整文本。 */
private class StreamingSink(private val emit: (String) -> Unit) {
    private val buffer = ByteArrayOutputStream()

    @Suppress("unused") // 由原生层通过 JNI 调用
    fun onToken(piece: ByteArray) {
        buffer.write(piece)
        emit(utf8TextForDisplay(buffer.toByteArray()))
    }
}

/** 截掉末尾尚未完整的 UTF-8 字符，避免流式显示时出现乱码。 */
internal fun utf8TextForDisplay(bytes: ByteArray): String {
    var end = bytes.size
    var continuation = 0
    for (index in bytes.size - 1 downTo max(0, bytes.size - 3)) {
        if (bytes[index].toInt() and 0xC0 == 0x80) continuation++ else break
    }
    if (continuation > 0) {
        val lead = bytes.size - continuation - 1
        val expected = if (lead < 0) 0 else when (bytes[lead].toInt() and 0xFF) {
            in 0xC0..0xDF -> 1
            in 0xE0..0xEF -> 2
            in 0xF0..0xF7 -> 3
            else -> 0
        }
        if (continuation != expected) end = max(0, lead)
    }
    return String(bytes, 0, end, Charsets.UTF_8)
}

/**
 * 真实端侧推理：llama.cpp + mtmd，加载用户导入的 MiniCPM-V GGUF。
 * 文本与图片都只在本机处理，不请求网络。
 */
class LlamaCppEngine : MultimodalInferenceEngine {

    override val integrated: Boolean = true

    private var handle: Long = 0L
    private val lock = Any()
    private val cancelRequested = AtomicBoolean(false)

    override suspend fun load(
        mainModel: java.io.File,
        visionProjection: java.io.File?,
    ): EngineLoadResult = withContext(Dispatchers.IO) {
        if (!mainModel.exists() || mainModel.length() <= 0) {
            return@withContext EngineLoadResult.Failure("主模型文件不存在")
        }
        if (visionProjection != null && (!visionProjection.exists() || visionProjection.length() <= 0)) {
            return@withContext EngineLoadResult.Failure("视觉投影文件无效")
        }
        synchronized(lock) {
            if (handle != 0L) {
                NativeLlama.nativeRelease(handle)
                handle = 0L
            }
            val threads = inferenceThreads()
            val loaded = runCatching {
                NativeLlama.nativeLoad(
                    mainModel.absolutePath,
                    visionProjection?.absolutePath ?: "",
                    threads,
                    2048,
                )
            }.getOrElse { error ->
                return@withContext EngineLoadResult.Failure(
                    "原生推理库加载失败：${error.message ?: error.javaClass.simpleName}",
                )
            }
            if (loaded == 0L) {
                return@withContext EngineLoadResult.Failure(
                    "模型加载失败。请确认文件是 MiniCPM-V GGUF，且设备为 arm64；" +
                        "低内存设备可只导入主模型使用文本功能。",
                )
            }
            handle = loaded
            val backend = if (visionProjection != null) {
                "llama.cpp CPU · MiniCPM-V（文本 + 视觉）"
            } else {
                "llama.cpp CPU · MiniCPM-V（文本；未加载视觉投影）"
            }
            EngineLoadResult.Success(backend)
        }
    }

    /**
     * 推理线程数：优先只用工性能核（按最高频率判断），避免小核拖慢解码；
     * 读取不到频率信息时退回可用核数。最低 2 线程，最高 8 线程。
     */
    private fun inferenceThreads(): Int {
        val available = Runtime.getRuntime().availableProcessors()
        val frequencies = (0 until available).mapNotNull { index ->
            runCatching {
                java.io.File("/sys/devices/system/cpu/cpu$index/cpufreq/cpuinfo_max_freq")
                    .takeIf { it.exists() }
                    ?.readText()
                    ?.trim()
                    ?.toLongOrNull()
            }.getOrNull()
        }
        val fastest = frequencies.maxOrNull() ?: return available.coerceIn(2, 6)
        val performance = frequencies.count { it >= fastest * 0.8 }
        return performance.coerceIn(2, 8)
    }

    override suspend fun analyze(
        prompt: String,
        imagePath: String?,
        maxTokens: Int,
        temperature: Float,
        onToken: ((String) -> Unit)?,
    ): EngineResult = coroutineScope {
        val current = synchronized(lock) { handle }
        if (current == 0L) {
            return@coroutineScope EngineResult.Failure("端侧模型尚未加载")
        }
        cancelRequested.set(false)
        val started = System.currentTimeMillis()
        val sink = onToken?.let { StreamingSink(it) }
        // 原生调用是阻塞的，放到 IO 线程；当前协程仍可随时取消或被请求停止。
        val work = async(Dispatchers.IO) {
            runCatching {
                NativeLlama.nativeGenerate(current, prompt, imagePath ?: "", maxTokens, temperature, sink)
            }
        }
        var finished = false
        val outcome = try {
            work.await().also { finished = true }
        } finally {
            if (!finished) {
                // 外层协程被取消（例如页面销毁）：同样通知原生层尽快停下
                cancelRequested.set(true)
                NativeLlama.nativeCancel(current)
            }
        }
        val elapsed = System.currentTimeMillis() - started
        outcome.fold(
            onFailure = {
                EngineResult.Failure("推理失败：${it.message ?: it.javaClass.simpleName}")
            },
            onSuccess = { raw ->
                when {
                    raw.startsWith(ERROR_PREFIX) -> EngineResult.Failure(raw.removePrefix(ERROR_PREFIX))
                    cancelRequested.get() -> EngineResult.Cancelled(raw.trim(), elapsed)
                    else -> EngineResult.Success(raw.trim(), elapsed)
                }
            },
        )
    }

    override fun cancel() {
        val current = synchronized(lock) { handle }
        if (current == 0L) return
        cancelRequested.set(true)
        NativeLlama.nativeCancel(current)
    }

    override fun close() {
        cancel()
        synchronized(lock) {
            if (handle != 0L) {
                runCatching { NativeLlama.nativeReset(handle) }
                runCatching { NativeLlama.nativeRelease(handle) }
                handle = 0L
            }
        }
    }

    companion object {
        private const val ERROR_PREFIX = "__ERROR__:"
    }
}
