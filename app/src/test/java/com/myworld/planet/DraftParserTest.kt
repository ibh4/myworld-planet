package com.myworld.planet

import com.myworld.planet.ai.DraftParseResult
import com.myworld.planet.ai.DraftParser
import com.myworld.planet.data.EventType
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DraftParserTest {

    @Test
    fun `解析合法 JSON 并校验字段`() {
        val raw = """
            {
              "title": "购买咖啡机",
              "summary": "购买家用咖啡机一台",
              "visible_text": "咖啡机 ¥1299",
              "event_type": "购物",
              "time_text": "昨天",
              "event_date": "2026-09-18",
              "location_text": "北京",
              "expense": {"amount_text": "1299元", "currency": "CNY", "category": "家居"},
              "item": {"name": "咖啡机", "brand_model": "", "storage_location": "厨房", "warranty_text": "两年"},
              "intent": {"title": "购买清洁剂", "due_text": "下个月", "due_date": null, "checklist": []},
              "evidence": [{"field": "amount", "source_text": "1299元"}],
              "uncertainties": ["保修起算时间待确认"]
            }
        """.trimIndent()
        val result = DraftParser.parse(raw)
        assertIs<DraftParseResult.Success>(result)
        val draft = result.draft
        assertEquals("购买咖啡机", draft.title)
        assertEquals(EventType.SHOPPING, draft.eventType)
        assertEquals(129_900L, draft.amountFen)
        assertEquals("咖啡机", draft.itemName)
        assertEquals("厨房", draft.itemStorage)
        assertEquals("购买清洁剂", draft.intentTitle)
        assertNotNull(draft.eventDate)
        assertTrue(draft.uncertainties.any { it.contains("保修") })
    }

    @Test
    fun `兼容代码块包裹的 JSON`() {
        val raw = """
            ```json
            {"title": "旅行", "event_type": "旅行", "expense": {"amount_text": ""}}
            ```
        """.trimIndent()
        val result = DraftParser.parse(raw)
        assertIs<DraftParseResult.Success>(result)
        assertEquals(EventType.TRAVEL, result.draft.eventType)
        assertNull(result.draft.amountFen)
    }

    @Test
    fun `无法解析时返回失败且保留原始文本`() {
        val raw = "抱歉，我无法识别这张图片。"
        val result = DraftParser.parse(raw)
        assertIs<DraftParseResult.Failure>(result)
        assertEquals(raw, result.raw)
    }

    @Test
    fun `非法金额被忽略并给出提示`() {
        val raw = """{"title":"测试","expense":{"amount_text":"很多钱"}}"""
        val result = DraftParser.parse(raw)
        assertIs<DraftParseResult.Success>(result)
        assertNull(result.draft.amountFen)
        assertTrue(result.draft.warnings.any { it.contains("金额") })
    }

    @Test
    fun `缺失日期不会被编造`() {
        val raw = """{"title":"比赛","time_text":"下个月","event_date":null,"intent":{"title":"准备投稿","due_text":"下个月"}}"""
        val result = DraftParser.parse(raw)
        assertIs<DraftParseResult.Success>(result)
        assertNull(result.draft.eventDate)
        assertNull(result.draft.intentDueAt)
        assertTrue(result.draft.uncertainties.isNotEmpty())
    }

    @Test
    fun `忽略 JSON 后追加的解释文字`() {
        val raw = """
            {"title": "购买咖啡机", "expense": {"amount_text": "1299元"}}
            以上就是整理结果，希望对你有帮助。
            {"unexpected": true}
        """.trimIndent()
        val result = DraftParser.parse(raw)
        assertIs<DraftParseResult.Success>(result)
        assertEquals("购买咖啡机", result.draft.title)
        assertEquals(129_900L, result.draft.amountFen)
    }

    @Test
    fun `字符串中的大括号不影响配对`() {
        val raw = """{"title":"买了 {咖啡机}","summary":"备注 } 不是结尾","expense":{"amount_text":"1299"}}"""
        val result = DraftParser.parse(raw)
        assertIs<DraftParseResult.Success>(result)
        assertEquals("买了 {咖啡机}", result.draft.title)
        assertEquals(129_900L, result.draft.amountFen)
    }

    @Test
    fun `未知事件类型回退到关键词规则`() {
        val raw = """{"title":"参加摄影比赛","event_type":"未知类型"}"""
        val result = DraftParser.parse(raw)
        assertIs<DraftParseResult.Success>(result)
        assertEquals(EventType.COMPETITION, result.draft.eventType)
    }
}
