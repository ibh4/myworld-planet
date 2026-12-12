package com.myworld.planet

import com.myworld.planet.data.Money
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MoneyTest {

    @Test
    fun `解析带元的金额`() {
        assertEquals(129_900L, Money.parseYuanToFen("花费 1299 元"))
        assertEquals(8_800L, Money.parseYuanToFen("88块"))
        assertEquals(129_950L, Money.parseYuanToFen("¥1,299.50"))
    }

    @Test
    fun `小数金额不会产生浮点误差`() {
        assertEquals(10L, Money.parseYuanToFen("0.10元"))
        assertEquals(20L, Money.parseYuanToFen("0.20元"))
        assertEquals(30L, Money.parseYuanToFen("0.30元"))
        assertEquals("¥0.30", Money.formatFen(30))
    }

    @Test
    fun `无金额文本返回空`() {
        assertNull(Money.parseYuanToFen("今天去公园散步"))
        assertNull(Money.parseYuanToFen(""))
        assertNull(Money.parseYuanToFen("价格为 abc"))
    }

    @Test
    fun `格式化千分位`() {
        assertEquals("¥1,299.00", Money.formatFen(129_900))
        assertEquals("¥0.00", Money.formatFen(0))
    }
}
