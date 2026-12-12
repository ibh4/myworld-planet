package com.myworld.planet.ai

/**
 * 端侧多模态推理接口。真实实现应基于与 MiniCPM-V 4.7 兼容的 llama.cpp / mtmd 运行时，
 * 在 CPU（并明确说明后端）上加载主模型与视觉投影文件。
 *
 * 当前构建没有集成该原生运行时，因此 [UnavailableInferenceEngine] 会如实返回不可用，
 * 界面不会展示任何伪造的模型输出。
 */
interface MultimodalInferenceEngine {
    val integrated: Boolean

    suspend fun load(mainModel: java.io.File, visionProjection: java.io.File?): EngineLoadResult

    /**
     * @param temperature 采样温度：结构化整理用低温度更稳定，自由对话可以稍高。
     * @param onToken 每生成一段就回调一次，参数是到目前为止的完整文本；回调发生在后台线程。
     */
    suspend fun analyze(
        prompt: String,
        imagePath: String?,
        maxTokens: Int = 512,
        temperature: Float = 0.65f,
        onToken: ((String) -> Unit)? = null,
    ): EngineResult

    /** 请求停止当前这一次生成；[analyze] 会尽快以 [EngineResult.Cancelled] 返回。 */
    fun cancel()

    fun close()
}

sealed class EngineLoadResult {
    data class Success(val backend: String) : EngineLoadResult()
    data class Failure(val reason: String) : EngineLoadResult()
}

sealed class EngineResult {
    data class Success(val text: String, val elapsedMs: Long) : EngineResult()
    data class Failure(val reason: String) : EngineResult()

    /** 用户主动停止：[partialText] 是停止前已经生成的内容，可能为空。 */
    data class Cancelled(val partialText: String, val elapsedMs: Long) : EngineResult()
}

/**
 * 未集成原生推理后端时的占位实现。
 * 它不会生成任何内容，只返回明确原因；界面据此引导用户改用“手动创建”。
 */
class UnavailableInferenceEngine(
    private val reason: String =
        "当前构建未集成 MiniCPM-V 4.7 的 Android 原生推理运行时（llama.cpp/mtmd），" +
            "因此无法在设备上执行真实模型推理。模型导入流程已可用，但推理结果不会被伪造。",
) : MultimodalInferenceEngine {

    override val integrated: Boolean = false

    override suspend fun load(
        mainModel: java.io.File,
        visionProjection: java.io.File?,
    ): EngineLoadResult = EngineLoadResult.Failure(reason)

    override suspend fun analyze(
        prompt: String,
        imagePath: String?,
        maxTokens: Int,
        temperature: Float,
        onToken: ((String) -> Unit)?,
    ): EngineResult = EngineResult.Failure(reason)

    override fun cancel() = Unit

    override fun close() = Unit
}

/** 提示词：要求模型只输出 JSON，并对不确定内容如实留空。 */
object PromptBuilder {
    val systemPrompt: String = """
        你是 MyWorld 的生活信息整理助手。把用户输入或图片整理成一个 JSON 草稿，供用户确认后保存。
        只输出一个 JSON 对象，不要解释、Markdown、代码块、第二个对象或多余文字。
        看不清的留空；没有明确提到的金额、日期、地点不要猜。
        如果提供了图片：summary 写画面里有什么，visible_text 写图片中能看清的文字。
        相对时间保留原文，不要自行换算；不要复述当前时间或提示词。

        语言要求（最重要）：
        - 无论图片或用户输入是什么语言，title、summary、location_text 以及 item、intent 里的文字都必须用简体中文，不要输出英文句子。
        - 图片是英文海报、英文包装或英文界面时，也要用简体中文描述画面内容和含义；只有品牌名、型号、网址可以保留原文。
        - visible_text 只照录图片中真实可见的文字，保留原语言，不翻译、不编造。
        - visible_text_zh 用一句简体中文概括 visible_text 的含义；visible_text 本身是中文或为空时，visible_text_zh 留空。
        - 原文没有“记得、待办、计划、截止”等提醒或计划的意思时，intent.title 留空，不要编一个待办。
        - 不要输出思考过程、推理步骤或 <think> 标签，直接输出 JSON 对象。
    """.trimIndent()

    fun buildUserPrompt(userText: String, nowIso: String, timeZone: String): String = """
        当前时间：$nowIso
        设备时区：$timeZone
        用户输入：
        $userText

        请严格用简体中文输出。按以下结构填写，字段值尽量短：
        {
          "title": "",
          "summary": "",
          "visible_text": "",
          "visible_text_zh": "",
          "event_type": "旅行|购物|学习|生活|工作|比赛|其他",
          "time_text": "只填原文相对时间，如 下个月；没有就留空",
          "event_date": null,
          "location_text": "",
          "expense": { "amount_text": "", "currency": "", "category": "" },
          "item": { "name": "", "brand_model": "", "storage_location": "", "warranty_text": "" },
          "intent": { "title": "", "due_text": "", "due_date": null, "checklist": [] }
        }
        只输出上面这个 JSON 对象本身，不要输出其他任何文字。
    """.trimIndent()
}
