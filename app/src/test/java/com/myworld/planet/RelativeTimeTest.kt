package com.myworld.planet

import com.myworld.planet.ai.RelativeTime
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RelativeTimeTest {

    private val now = LocalDateTime.of(2026, 12, 12, 10, 0)

    private fun millis(dateTime: LocalDateTime): Long =
        dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test
    fun `明天七点换算到第二天七点`() {
        val hit = RelativeTime.resolve("帮我记一下明天7点起来", now)
        assertNotNull(hit)
        assertEquals(millis(LocalDateTime.of(2026, 12, 13, 7, 0)), hit.epochMillis)
        assertEquals("明天7点", hit.text)
        assertTrue(hit.hasClock)
    }

    @Test
    fun `后天下午三点半`() {
        val hit = RelativeTime.resolve("后天下午3点半开会", now)
        assertNotNull(hit)
        assertEquals(millis(LocalDateTime.of(2026, 12, 14, 15, 30)), hit.epochMillis)
    }

    @Test
    fun `今晚八点按晚上换算`() {
        val hit = RelativeTime.resolve("今晚8点给妈妈打电话", now)
        assertNotNull(hit)
        assertEquals(millis(LocalDateTime.of(2026, 12, 12, 20, 0)), hit.epochMillis)
    }

    @Test
    fun `下周三落到下一周的周三`() {
        val hit = RelativeTime.resolve("下周三交报告", now)
        assertNotNull(hit)
        assertEquals(millis(LocalDateTime.of(2026, 12, 16, 0, 0)), hit.epochMillis)
        assertTrue(!hit.hasClock)
    }

    @Test
    fun `具体日期可以解析`() {
        val hit = RelativeTime.resolve("12月25日聚餐", now)
        assertNotNull(hit)
        assertEquals(millis(LocalDateTime.of(2026, 12, 25, 0, 0)), hit.epochMillis)
    }

    @Test
    fun `无法确定日期的说法不换算`() {
        assertNull(RelativeTime.resolve("下个月记得买清洁剂", now))
        assertNull(RelativeTime.resolve("改天再说", now))
    }

    @Test
    fun `一点这类数量词不会被当成钟点`() {
        assertNull(RelativeTime.resolve("买了一点东西", now))
    }

    @Test
    fun `只说钟点且已过去时顺延到明天`() {
        val hit = RelativeTime.resolve("7点起来", now)
        assertNotNull(hit)
        assertEquals(millis(LocalDateTime.of(2026, 12, 13, 7, 0)), hit.epochMillis)
    }
}
