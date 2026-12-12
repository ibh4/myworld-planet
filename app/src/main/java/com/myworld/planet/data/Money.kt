package com.myworld.planet.data

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/** 金额工具：解析与格式化全部以“分”为整数单位，避免浮点累加误差。 */
object Money {

    private val looseAmount = Regex(
        """(?:¥|￥|RMB|CNY)?\s*([0-9]{1,3}(?:,[0-9]{3})+(?:\.[0-9]{1,2})?|[0-9]{1,9}(?:\.[0-9]{1,2})?)\s*(元|块|RMB|CNY)?""",
        RegexOption.IGNORE_CASE,
    )

    /** 从文本中提取金额（元）并转为分。优先选择带货币标记或“元/块”的匹配。 */
    fun parseYuanToFen(text: String?): Long? {
        if (text.isNullOrBlank()) return null
        val candidates = looseAmount.findAll(text).toList()
        if (candidates.isEmpty()) return null
        val preferred = candidates.firstOrNull { match ->
            val prefix = text.substring(maxOf(0, match.range.first - 2), match.range.first)
            val suffix = match.groupValues[2]
            suffix.isNotBlank() || prefix.contains('¥') || prefix.contains('￥')
        } ?: candidates.first()
        val normalized = preferred.groupValues[1].replace(",", "")
        return yuanToFen(normalized)
    }

    fun yuanToFen(yuan: String): Long? {
        val value = yuan.toBigDecimalOrNull() ?: return null
        if (value < BigDecimal.ZERO) return null
        return value.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toLong()
    }

    fun yuanToFen(yuan: BigDecimal): Long =
        yuan.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toLong()

    fun fenToYuan(fen: Long): BigDecimal =
        BigDecimal(fen).divide(BigDecimal(100), 2, RoundingMode.HALF_UP)

    /** 格式化为 ¥1,299.00；未知币种时回退为金额 + 币种。 */
    fun formatFen(fen: Long, currency: String = "CNY"): String {
        val amount = fenToYuan(fen)
        return if (currency.equals("CNY", ignoreCase = true) || currency.isBlank()) {
            val format = NumberFormat.getNumberInstance(Locale.CHINA)
            format.minimumFractionDigits = 2
            format.maximumFractionDigits = 2
            "¥" + format.format(amount)
        } else {
            "${amount.toPlainString()} $currency"
        }
    }

    /** 只接受有限、非负的金额文本，供草稿校验使用。 */
    fun isValidAmountText(text: String?): Boolean {
        if (text.isNullOrBlank()) return true
        val fen = parseYuanToFen(text) ?: return false
        return fen in 0..999_999_999_999L
    }
}
