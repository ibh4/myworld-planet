package com.myworld.planet.data

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 人脉 AI 的提示词：只使用用户已记录的事实，不编造关系与事件。 */
object PeoplePrompts {

    val systemPrompt: String = """
        你是 MyWorld 的私人关系助手，帮助用户写一条自然、真诚、简短的中文消息。
        只能使用用户提供的人物档案与联系记录；不要编造共同经历、承诺或事实。
        不要提及“AI”“模型”“数据”等词。只输出消息正文，不要引号、Markdown 或解释。
        输出必须是“可以直接发给对方的消息”，而不是对人物的描述、分析或第三人称陈述。
        如果信息不足，就写一条通用但不过分亲密的问候。
    """.trimIndent()

    private val dateFormat = DateTimeFormatter.ofPattern("yyyy年M月d日")

    fun messagePrompt(
        detail: PersonDetail,
        scenario: ContactScenario,
        extra: String,
        now: Long = System.currentTimeMillis(),
    ): String {
        val person = detail.person
        val days = person.lastContactAt?.let { PeopleDates.daysBetween(PeopleDates.startOfDay(it), now) }
        val last = detail.interactions.firstOrNull()
        val context = buildString {
            appendLine("今天：${formatDate(now)}")
            appendLine("对方：${person.name}（${person.relation.label}）")
            if (person.tags.isNotEmpty()) appendLine("标签：${person.tags.joinToString("、")}")
            if (person.note.isNotBlank()) appendLine("备注：${person.note}")
            if (days != null) appendLine("上次联系：${days} 天前")
            if (last != null && last.note.isNotBlank()) {
                appendLine("上次联系内容：${last.kind.label} · ${last.note}")
            }
            PeopleDates.nextBirthday(person, now)?.let {
                val d = PeopleDates.daysUntil(it, now)
                if (d in 0..30) appendLine("生日：${if (d == 0) "今天" else "还有 $d 天"}")
            }
            if (extra.isNotBlank()) appendLine("用户补充：$extra")
        }
        val instruction = when (scenario) {
            ContactScenario.GREETING ->
                "写一条问候近况的微信消息。要求：以“${person.name}，”开头；包含一个具体问题；1-2 句，不超过 50 字。示例语气：周宁，好久没聊了，最近在成都怎么样？"
            ContactScenario.BIRTHDAY ->
                "写一条生日祝福。要求：以“生日快乐，${person.name}！”开头；真诚简短；1-2 句，不超过 40 字。示例语气：生日快乐，周宁！新的一岁一切顺利，改天一起吃饭。"
            ContactScenario.FOLLOW_UP ->
                "接着上次联系的内容跟进。要求：以“${person.name}，”开头；提到上次的事并问一个具体问题；1-2 句，不超过 60 字。示例语气：周宁，上次说的成都之行后来怎么样？有空跟我说说。"
            ContactScenario.MEET ->
                "写一条约见面的消息。要求：以“${person.name}，”开头；提出一个轻量、具体的见面建议（咖啡或吃饭），并问对方时间；1-2 句，不超过 60 字。示例语气：周宁，最近有空吗？想约你周末喝杯咖啡。"
            ContactScenario.THANKS ->
                "写一条表达感谢的消息。要求：以“${person.name}，”开头；说明感谢的原因（只能引用已有记录）；1-2 句，不超过 50 字。示例语气：周宁，上次的事真的谢谢你，改天我请你吃饭。"
            ContactScenario.CUSTOM ->
                "根据用户补充的要求写一条消息。要求：可以直接发送；包含一个自然的问题或行动；1-3 句，不超过 80 字。"
        }
        return "$context\n任务：$instruction\n只输出消息正文。"
    }

    fun summarizePrompt(person: Person, chatText: String): String = """
        下面是用户与「${person.name}」的聊天记录或聊天要点。请提取 3-5 条要点：
        对方近况、需要跟进的事、约定的时间或承诺、情绪/关系变化。
        只保留原文有依据的信息，不推测；用简短中文条目输出，每条一行，以“-”开头。
        如果内容不足，输出“- 聊天内容较少，暂无可提取的要点”。

        聊天记录：
        ${chatText.take(4000)}
    """.trimIndent()

    fun nextStepPrompt(detail: PersonDetail, now: Long = System.currentTimeMillis()): String {
        val person = detail.person
        val days = person.lastContactAt?.let { PeopleDates.daysBetween(PeopleDates.startOfDay(it), now) }
        val context = buildString {
            appendLine("今天：${formatDate(now)}")
            appendLine("对方：${person.name}（${person.relation.label}）")
            if (person.tags.isNotEmpty()) appendLine("标签：${person.tags.joinToString("、")}")
            if (person.note.isNotBlank()) appendLine("备注：${person.note}")
            if (days != null) appendLine("上次联系：${days} 天前")
            detail.interactions.take(3).forEach { interaction ->
                appendLine("- ${PeopleDates.formatDate(interaction.occurredAt)} ${interaction.kind.label}：${interaction.note}")
            }
            PeopleDates.nextBirthday(person, now)?.let {
                appendLine("生日：${PeopleDates.formatMonthDay(it)}（${PeopleDates.daysUntil(it, now)} 天后）")
            }
            detail.anniversaries.take(3).forEach {
                appendLine("- 纪念日：${it.title} ${it.dateText}")
            }
        }
        return """
            $context
            任务：给用户一个今天就能执行的具体动作，必须包含“做什么 + 说什么/问什么”。
            例如：“给周宁发消息，问他成都最近降温了没，顺便约下个月见面。”
            不要空泛地说“可以联系/关心一下”，不要复述人物资料，不要编造事实，不要输出多条。
            用第二人称，不超过 50 字，只输出这一条建议。
        """.trimIndent()
    }

    private fun formatDate(epoch: Long): String =
        Instant.ofEpochMilli(epoch).atZone(ZoneId.systemDefault()).format(dateFormat)
}
