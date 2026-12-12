package com.myworld.planet

import com.myworld.planet.ai.ChatDraftBuilder
import com.myworld.planet.ai.ChatRecordCue
import com.myworld.planet.ai.ExtractedDraft
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChatRecordTest {

    private val now = LocalDateTime.of(2026, 12, 12, 10, 0)

    private fun millis(dateTime: LocalDateTime): Long =
        dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test
    fun `记录意图识别`() {
        assertTrue(ChatRecordCue.looksLikeRecord("帮我记一下明天7点起来"))
        assertTrue(ChatRecordCue.looksLikeRecord("提醒我下周三交报告"))
        assertTrue(ChatRecordCue.looksLikeRecord("今天在星巴克花了35元"))
        assertFalse(ChatRecordCue.looksLikeRecord("今天该联系谁"))
        assertFalse(ChatRecordCue.looksLikeRecord("总结一下我的人脉"))
        assertFalse(ChatRecordCue.looksLikeRecord("给我写一条给周宁的问候消息"))
    }

    @Test
    fun `记一下生成带时间和待办的卡片`() {
        val draft = ChatDraftBuilder.fromText("帮我记一下明天7点起来", now = now)
        assertEquals("明天7点起来", draft.title)
        assertEquals("local", draft.source)
        assertEquals(millis(LocalDateTime.of(2026, 12, 13, 7, 0)), draft.eventDate)
        assertEquals("明天7点", draft.timeText)
        assertTrue(draft.intentTitle.isNotBlank())
        assertEquals(millis(LocalDateTime.of(2026, 12, 13, 7, 0)), draft.intentDueAt)
        assertTrue(draft.notes.any { it.contains("非 AI") })
    }

    @Test
    fun `卡片可以序列化成 JSON 并还原`() {
        val draft = ChatDraftBuilder.fromText("帮我记一下明天7点起来", now = now)
        val restored = ChatDraftBuilder.decode(ChatDraftBuilder.encode(draft))
        assertNotNull(restored)
        assertEquals(draft.title, restored.title)
        assertEquals(draft.eventDate, restored.eventDate)
        assertEquals(draft.intentTitle, restored.intentTitle)
        assertNull(ChatDraftBuilder.decode(null))
        assertNull(ChatDraftBuilder.decode("不是 JSON"))
    }

    @Test
    fun `卡片转成保存请求时通过校验`() {
        val draft = ChatDraftBuilder.fromText("帮我记一下明天7点起来", now = now)
        val request = draft.toSaveRequest()
        assertNull(request.validate())
        assertTrue(request.includeIntent)
        assertFalse(request.placeConfirmed)
        assertEquals("manual", request.source)
    }

    @Test
    fun `消费类记录带金额且不生成待办`() {
        val draft = ChatDraftBuilder.fromText("今天在星巴克买了一杯拿铁花了35元", now = now)
        assertEquals(3500L, draft.amountFen)
        assertEquals("", draft.intentTitle)
        assertNull(request(draft))
    }

    @Test
    fun `模型草稿会补上相对时间并标注为 AI`() {
        val extracted = ExtractedDraft(
            title = "起床",
            summary = "明天7点起床",
            eventType = com.myworld.planet.data.EventType.LIFE,
            timeText = "明天7点",
        )
        val draft = ChatDraftBuilder.fromModel(extracted, "帮我记一下明天7点起来", now = now)
        assertTrue(draft.isAi)
        assertEquals("ai", draft.source)
        assertEquals(millis(LocalDateTime.of(2026, 12, 13, 7, 0)), draft.eventDate)
        assertEquals("明天7点", draft.timeText)
        assertTrue(draft.intentTitle.isNotBlank())
        assertEquals("ai", draft.toSaveRequest().source)
    }

    @Test
    fun `只有日期的记录不标记钟点`() {
        val withClock = ChatDraftBuilder.fromText("帮我记一下明天7点起来", now = now)
        assertTrue(withClock.hasClock)
        val dateOnly = ChatDraftBuilder.fromText("帮我记一下下周三交报告", now = now)
        assertFalse(dateOnly.hasClock)
        assertEquals(millis(LocalDateTime.of(2026, 12, 16, 0, 0)), dateOnly.eventDate)
    }

    private fun request(draft: com.myworld.planet.ai.ChatDraft) = draft.intentDueAt
}
