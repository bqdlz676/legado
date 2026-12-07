package io.legado.app.core.typescale.rem

import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * 取整误差分摊（纯计算，整数口径守恒）。
 *
 * 〔为什么需要〕行高 / 段距 / 缩进派生量落到整数像素时，若逐项四舍五入，各项误差累加会让
 * 整列基线偏移；这里用最大余数法：先取整，再把余量按小数部分从大到小轮流补 1，保证整数份
 * 之和严格等于目标总量，不漂移。
 */
object RemRound {

    /**
     * 把整数 [total] 均分为 [parts] 份：每份 = total/parts，余数依次分给前若干份。
     *
     * @param parts 份数；≤0 返回空表（调用方按空态兜底，不猜份数）。
     * @return 各份整数；元素之和等于 [total]（parts>0 且 total≥0 时）。
     */
    fun allocate(total: Int, parts: Int): List<Int> {
        if (parts <= 0 || total < 0) return emptyList()
        val base = total / parts
        val rem = total % parts
        return List(parts) { i -> if (i < rem) base + 1 else base }
    }

    /**
     * 按占比把 [total] 分摊到各分量；占比为 0 的项取 0。
     *
     * 〔规则〕
     *  - 先按比例求浮点份额，向下取整得基底；余量 = 总量 − 基底和。
     *  - 余量逐份补 1，优先补给小数部分最大的项（最大余数法）。
     *  - 分量列表为空、总量非正返回空表；占比和为 0 时不做除法，整组归零。
     */
    fun roundProportional(values: List<Float>, total: Int): List<Int> {
        if (values.isEmpty() || total <= 0) return emptyList()
        val sum = values.filter { it > 0f }.sum()
        if (sum <= 0f) return List(values.size) { 0 }

        val raw = values.map { v -> if (v > 0f) total * v / sum else 0f }
        val base = raw.map { floor(it).toInt() }
        var remainder = total - base.sum()

        // 按小数部分降序排下标，余量补给出尾差最大的项
        val order = raw.indices.sortedByDescending { raw[it] - floor(raw[it]) }
        val out = base.toMutableList()
        var cursor = 0
        while (remainder > 0 && order.isNotEmpty()) {
            val idx = order[cursor % order.size]
            out[idx] += 1
            remainder -= 1
            cursor += 1
        }
        return out
    }

    /** 兜底口径：单个派生量取整；公开仅作参照，成组派生请走 [allocate] / [roundProportional]。 */
    fun single(value: Float): Int = value.roundToInt().coerceAtLeast(0)
}
