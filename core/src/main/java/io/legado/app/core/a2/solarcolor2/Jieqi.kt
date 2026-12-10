package io.legado.app.core.a2.solarcolor2

/**
 * 节气取色结果。
 *
 * @param argb 插值后的 0xFF 前缀 ARGB；非法输入回落基准色，不抛异常
 * @param termIndex 取模归一后的节气序号 0..23
 * @param wrapped 节气序号越界、经取模归一才落位
 * @param invalid 序号或日进度非法（非有限值）；颜色仍按归一结果给出
 */
data class JieqiColor(
    val argb: Int,
    val termIndex: Int,
    val wrapped: Boolean,
    val invalid: Boolean,
)

/**
 * 二十四节气配色：相邻节气基准色之间按日进度线性插值。
 *
 * 为什么基准色取传统色经验值而不是天文学光色模型：本层是东方美学调色的输入，
 * 色值随观感走，后续若有标定好的节气色板可整体回调 [TERMS]，插值链路不动。
 * 插值口径：RGB 三通道分别线性混合（sRGB 空间，不做伽马校正）；23 大寒与 0 立春
 * 跨年相邻，邻节气按环形取，年尾年首不断色。
 */
object Jieqi {

    /** 二十四节气基准色（r,g,b）；顺序即历序，色值为传统色名经验值，可回调。 */
    private val TERMS: List<Triple<Int, Int, Int>> = listOf(
        Triple(108, 143, 110), // 立春 黛绿
        Triple(128, 158, 166), // 雨水 烟波青
        Triple(214, 208, 120), // 惊蛰 嫩黄
        Triple(224, 150, 158), // 春分 桃红
        Triple(196, 214, 128), // 清明 柳黄
        Triple(148, 186, 120), // 谷雨 豆绿
        Triple(200, 96, 88),   // 立夏 朱明
        Triple(216, 180, 96),  // 小满 麦黄
        Triple(122, 170, 128), // 芒种 秧青
        Triple(208, 64, 56),   // 夏至 榴红
        Triple(226, 178, 72),  // 小暑 藤黄
        Triple(222, 166, 176), // 大暑 荷粉
        Triple(198, 120, 70),  // 立秋 枫橙
        Triple(150, 124, 148), // 处暑 残荷灰紫
        Triple(226, 228, 224), // 白露 蒹葭白
        Triple(212, 166, 70),  // 秋分 桂金
        Triple(206, 178, 92),  // 寒露 菊黄
        Triple(150, 92, 66),   // 霜降 赭石
        Triple(122, 104, 92),  // 立冬 灰褐
        Triple(176, 186, 206), // 小雪 雪青
        Triple(78, 82, 86),    // 大雪 松烟
        Triple(40, 42, 52),    // 冬至 玄黑
        Triple(140, 166, 190), // 小寒 冰蓝
        Triple(128, 130, 128), // 大寒 瓦灰
    )

    /** 节气总数；序号归一的模数。 */
    const val TERM_COUNT: Int = 24

    /**
     * 取某节气在日进度上的配色。
     *
     * @param termIndex 节气序号；越界先取模归一，标 wrapped
     * @param dayProgress 距上一节气的日进度 0..1；非有限值判 invalid 归 0，越界钳回 0..1
     */
    fun color(termIndex: Int, dayProgress: Double): JieqiColor {
        val wrapped = termIndex < 0 || termIndex >= TERM_COUNT
        val normalized = ((termIndex % TERM_COUNT) + TERM_COUNT) % TERM_COUNT

        val progressInvalid = !dayProgress.isFinite()
        val t = if (progressInvalid) 0.0 else dayProgress.coerceIn(0.0, 1.0)

        val base = TERMS[normalized]
        val next = TERMS[(normalized + 1) % TERM_COUNT]
        val r = lerp(base.first, next.first, t)
        val g = lerp(base.second, next.second, t)
        val b = lerp(base.third, next.third, t)
        val argb = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

        return JieqiColor(
            argb = argb,
            termIndex = normalized,
            wrapped = wrapped,
            invalid = progressInvalid,
        )
    }

    /** 单通道线性插值；四舍五入到 0..255 整数。 */
    private fun lerp(from: Int, to: Int, t: Double): Int {
        val value = from + (to - from) * t
        return value.toInt().coerceIn(0, 255)
    }
}
