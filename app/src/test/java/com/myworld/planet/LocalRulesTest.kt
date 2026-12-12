package com.myworld.planet

import com.myworld.planet.ai.LocalRules
import com.myworld.planet.data.EventType
import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocalRulesTest {

    private val today = LocalDate.of(2026, 9, 19)

    @Test
    fun `从中文文本提取金额 物品 地点 待办`() {
        val text = "今天在北京买了一台咖啡机，花费 1299 元，放在厨房，保修两年，下个月记得买清洁剂。"
        val draft = LocalRules.extract(text, today)
        assertEquals(129_900L, draft.amountFen)
        assertEquals("咖啡机", draft.itemName)
        assertEquals("厨房", draft.itemStorage)
        assertTrue(draft.itemWarranty.contains("两年"))
        assertNotNull(draft.intentTitle)
        assertTrue(draft.intentTitle.contains("清洁剂"))
        assertEquals("北京", draft.locationText)
        assertEquals(39.9042, draft.locationLat)
        assertEquals(EventType.SHOPPING, draft.eventType)
        assertEquals("今天", draft.timeText)
        assertNotNull(draft.eventDate)
    }

    @Test
    fun `本地规则结果明确标注为非 AI`() {
        val draft = LocalRules.extract("买了一台咖啡机，花费 1299 元", today)
        assertTrue(draft.warnings.any { it.contains("非 AI") })
    }

    @Test
    fun `未知城市不会生成经纬度`() {
        val draft = LocalRules.extract("在一个没有内置坐标的地方买了一本书，花了 50 元", today)
        assertEquals("", draft.locationText)
        assertNull(draft.locationLat)
        assertNull(draft.locationLon)
        assertEquals("text", draft.coordinateSource)
    }

    @Test
    fun `没有金额时不生成消费草稿`() {
        val draft = LocalRules.extract("今天去公园散步", today)
        assertNull(draft.amountFen)
    }

    @Test
    fun `相对时间保留原文且不编造日期`() {
        val draft = LocalRules.extract("下个月记得买清洁剂", today)
        assertEquals("下个月", draft.timeText)
        assertNull(draft.eventDate)
    }
}
