package io.legado.app.core.a2.nparse2

import java.math.BigDecimal

/**
 * 数字解析核心件：单位后缀（万 / 亿 / k / K / M）、百分比、区间 a~b、溢出与空串标注。
 *
 * 口径：先剥百分号，再剥尾部后缀，剩余段必须整体是带可选符号的数字；尾部残留字符
 * 判非法；乘积越出 Long 范围判溢出非法；区间两端任一非法则区间非法，下界大于上界
 * 标 CLAMPED 并置 invalid。回执不丢原串，失败原因只留痕不参与计算。
 */
object NparseCore2 {

    /** 数字位：可选符号 + 整数 + 可选小数；分组后剩余尾串必须为空。 */
    private val NUM_RE = Regex("^([+-]?\\d+(?:\\.\\d+)?)(.*)$")

    /**
     * 解析单值。
     * @param text 待解析串，可带单位后缀与百分号
     */
    fun parse(text: String): NumOut2 {
        if (text.isBlank()) {
            return NumOut2(text, null, null, false, NparseMark2.INVALID, "空串或去空白后为空")
        }
        val trimmed = text.trim()
        val assumed = trimmed != text
        var body = trimmed

        var percent = false
        if (body.endsWith('%')) {
            percent = true
            body = body.substring(0, body.length - 1).trim()
        }

        val suffix = NparseRules2.matchSuffix(body)
        if (suffix != null) {
            body = body.substring(0, body.length - suffix.first.length).trim()
        }

        val match = NUM_RE.matchEntire(body)
            ?: return NumOut2(text, null, suffix?.first, percent, NparseMark2.INVALID, "数字位不可识别")
        val numStr = match.groupValues[1]
        val tail = match.groupValues[2]
        if (tail.isNotEmpty()) {
            return NumOut2(text, null, suffix?.first, percent, NparseMark2.INVALID, "尾部残留字符：$tail")
        }

        val bd = try {
            BigDecimal(numStr)
        } catch (e: NumberFormatException) {
            return NumOut2(text, null, suffix?.first, percent, NparseMark2.INVALID, "数字解析失败")
        }
        val scaled = if (suffix != null) bd.multiply(BigDecimal.valueOf(suffix.second)) else bd
        val value = NparseRules2.toLong(scaled)
            ?: return NumOut2(
                text, null, suffix?.first, percent,
                NparseMark2.INVALID, "超出 Long 表示范围，溢出",
            )

        val mark = if (assumed) NparseMark2.ASSUMED else NparseMark2.PLAIN
        return NumOut2(text, value, suffix?.first, percent, mark, null)
    }

    /**
     * 解析区间 a~b；分隔符支持 ~ ～ – — 到 至 -。
     */
    fun parseRange(text: String): RangeOut2 {
        if (text.isBlank()) {
            return RangeOut2(text, null, null, NparseMark2.INVALID, true, "空串或去空白后为空")
        }
        val trimmed = text.trim()
        val parts = NparseRules2.splitRange(trimmed)
            ?: return RangeOut2(text, null, null, NparseMark2.INVALID, true, "区间分隔符缺失或多于一个")

        val left = parse(parts.first)
        val right = parse(parts.second)
        if (left.value == null || right.value == null) {
            return RangeOut2(
                text, left.value, right.value,
                NparseMark2.INVALID, true, "区间端点不可解析",
            )
        }
        if (left.value > right.value) {
            return RangeOut2(
                text, left.value, right.value,
                NparseMark2.CLAMPED, true, "下界大于上界，区间反转",
            )
        }
        return RangeOut2(text, left.value, right.value, NparseMark2.PLAIN, false, null)
    }
}
