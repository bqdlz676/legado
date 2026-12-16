package io.legado.app.core.text.layout.gloss

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 注疏层级参数与字号阶梯裁决。
 *
 * 为什么层级钳 1..3：古籍注疏最多三级（经注、注中疏、疏之疏），再深一层缩进与字号
 * 同时下探，缩进吃掉半屏、字号跌破可读下限；越界不抛异常，钳到边界并留 [clamped]
 * 供统计与上层告警，不静默吞掉坏输入。
 *
 * @property requestedDepth 调用方请求层级；不保证落在 1..3。
 * @property indentPerLevelPx 每级缩进增量（px）；绝对缩进由级联层按层级累加。
 * @property sizeRatioPerLevel 每深一级的字号折减系数（1.0 不折减，<1 递减）。
 * @property minSizePx 字号下限（px）；跌破即钳到此值。
 */
data class GlossLevel(
    val requestedDepth: Int,
    val indentPerLevelPx: Int,
    val sizeRatioPerLevel: Double,
    val minSizePx: Int,
) {
    /** 钳后层级：<1 落 [MIN_DEPTH]、>3 落 [MAX_DEPTH]。 */
    val depth: Int = requestedDepth.coerceIn(MIN_DEPTH, MAX_DEPTH)

    /** 请求层级与钳后层级不一致即为越界被钳。 */
    val clamped: Boolean = requestedDepth != depth

    /**
     * 按层级裁决字号：每深一级乘一次 [sizeRatioPerLevel]；结果低于 [minSizePx] 钳到下限。
     *
     * @param baseSizePx 一级注疏基准字号（由上层正文字号派生）；非正不抛，按 1 起算。
     */
    fun resolveSize(baseSizePx: Int): LevelSize {
        val base = baseSizePx.coerceAtLeast(1)
        val raw = (base * sizeRatioPerLevel.pow(depth - 1)).roundToInt()
        val size = raw.coerceAtLeast(minSizePx)
        return LevelSize(sizePx = size, clamped = raw < minSizePx)
    }

    companion object {
        const val MIN_DEPTH = 1
        const val MAX_DEPTH = 3
    }
}

/**
 * 裁决后的字号。
 *
 * @property sizePx 实际采用字号（px）；已钳过下限。
 * @property clamped 原始递减值跌破 [GlossLevel.minSizePx]、已钳到下限；true 时上层不得
 *   再按 ratio 继续下探，须换更大基准字号或合并层级。
 */
data class LevelSize(val sizePx: Int, val clamped: Boolean)
