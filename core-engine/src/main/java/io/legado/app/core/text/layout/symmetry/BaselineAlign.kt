package io.legado.app.core.text.layout.symmetry

import kotlin.math.abs

/**
 * 基线对齐结果。
 *
 * @property leftOffsetPx 左页纵向偏移（px）；本层只动一页，左页恒 0。
 * @property rightOffsetPx 右页纵向偏移（px）；整页行格随此值平移，首末基线同时落线。
 * @property subPixel 两页可用高差不是行高整数倍：只能按最小余量平移，残留不足一行。
 * @property excess 偏移绝对值超过可注入上限；true 时上层不得硬塞，须回退整行伸缩。
 * @property invalid 坏规格或页高非正：偏移全零、不参与对齐。
 */
data class BaselineResult(
    val leftOffsetPx: Int,
    val rightOffsetPx: Int,
    val subPixel: Boolean,
    val excess: Boolean,
    val invalid: Boolean,
)

/**
 * 对开两页基线对齐：让两侧第 1 条基线与第 n 条基线同时落在同一水平线上。
 *
 * 为什么只算偏移不重排行格：行高由排版层定死，本层只在页首注入一个平移量；整页行格
 * 一起平移后，首基线对齐则末基线必然对齐。高差余量非行高整数倍时，上提与下压两个方向
 * 取绝对值更小者，避免把整页挤出边界。
 */
object BaselineAlign {

    /**
     * @param spec 对开规格；[SpreadSpec.invalid] 时退零偏移。
     * @param leftBodyH 左页正文可用高（px）；≤0 退 invalid。
     * @param rightBodyH 右页正文可用高（px）；≤0 退 invalid。
     * @param injectCapPx 可注入偏移上限（px）；默认取行高，小于 1 按 1 兜底。
     */
    fun align(
        spec: SpreadSpec,
        leftBodyH: Int,
        rightBodyH: Int,
        injectCapPx: Int = spec.lineHeight,
    ): BaselineResult {
        if (spec.invalid || leftBodyH <= 0 || rightBodyH <= 0) {
            return BaselineResult(0, 0, subPixel = false, excess = false, invalid = true)
        }

        val lh = spec.lineHeight
        val cap = injectCapPx.coerceAtLeast(1)
        val diff = rightBodyH - leftBodyH
        val rem = ((diff % lh) + lh) % lh

        if (rem == 0) {
            // 高差恰为行高整数倍：行格天然同线，无需平移。
            return BaselineResult(0, 0, subPixel = false, excess = false, invalid = false)
        }

        // 余量非零：上提 rem（-rem）或下压 lh-rem，取绝对值更小者；并列取上提，方向确定。
        val up = -rem
        val down = lh - rem
        val shift = if (abs(down) < abs(up)) down else up
        val excess = abs(shift) > cap

        return BaselineResult(
            leftOffsetPx = 0,
            rightOffsetPx = shift,
            subPixel = true,
            excess = excess,
            invalid = false,
        )
    }
}
