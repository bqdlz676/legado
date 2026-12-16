package io.legado.app.core.text.layout.hairline

import kotlin.math.roundToInt

/**
 * 单根发丝线吸附回执：像素格对齐后的坐标、线宽（px）与位移留痕。
 *
 * @property axis 吸附轴向（决定坐标取 x 还是 y）。
 * @property xPx 横向坐标；竖线吸附后为对齐像素列，横线保留原值。
 * @property yPx 纵向坐标；横线吸附后为对齐像素行，竖线保留原值。
 * @property widthPx 经最小宽 / 防灰带两道守卫后的线宽（px）。
 * @property phase 法向上「吸附后 − 吸附前」的位移；绝对值恒 <1px（落点在像素格内）。
 * @property invalid 规格非法回落默认时为真。
 * @property zeroWidth 零宽不画时为真；此时 [widthPx]=0，不产出可见线。
 * @property raised 原始宽不足一个像素、抬到最小可渲染宽时为真。
 * @property fat 线宽超过原始宽两倍、被钳回带宽时为真。
 */
data class HairSnap(
    val axis: HairAxis,
    val xPx: Float,
    val yPx: Float,
    val widthPx: Int,
    val phase: Float,
    val invalid: Boolean,
    val zeroWidth: Boolean,
    val raised: Boolean,
    val fat: Boolean,
) {
    companion object {
        /** 最小可渲染线宽（px）：低于此值屏幕上不成线。 */
        const val MIN_RENDERABLE_PX: Int = 1

        /** 防灰带倍率：对齐宽超过原始宽此倍数即钳回，防 0.5dp 糊成 2px 灰带。 */
        const val FAT_RATIO: Float = 2f

        /**
         * 把线宽与线位置吸附到可渲染像素格。
         *
         * 流程：dp×密度得原始 px → 法向坐标就近对齐像素边界 → 线宽就近取整；
         * 不足一个像素抬到 [MIN_RENDERABLE_PX]（[raised]）；超过原始两倍钳回（[fat]）。
         * 零宽线直接不画，不参与宽度守卫。
         */
        fun snap(spec: HairSpec, xPx: Float, yPx: Float): HairSnap {
            if (spec.zeroWidth) {
                return HairSnap(
                    axis = spec.axis,
                    xPx = xPx,
                    yPx = yPx,
                    widthPx = 0,
                    phase = 0f,
                    invalid = spec.invalid,
                    zeroWidth = true,
                    raised = false,
                    fat = false,
                )
            }

            val rawPx = spec.widthDp * spec.density
            val alignedWidth = rawPx.roundToInt()

            val raised = rawPx > 0f && rawPx < MIN_RENDERABLE_PX
            val raisedWidth = if (raised) MIN_RENDERABLE_PX else alignedWidth

            val fat = rawPx > 0f && raisedWidth > rawPx * FAT_RATIO
            val widthPx = if (fat) {
                val cap = (rawPx * FAT_RATIO).roundToInt().coerceAtLeast(MIN_RENDERABLE_PX)
                minOf(raisedWidth, cap)
            } else {
                raisedWidth
            }

            return when (spec.axis) {
                // 横线吸 y：x 保留原值，位移记在 y 上。
                HairAxis.HORIZONTAL -> {
                    val snappedY = yPx.roundToInt().toFloat()
                    HairSnap(
                        axis = spec.axis,
                        xPx = xPx,
                        yPx = snappedY,
                        widthPx = widthPx,
                        phase = snappedY - yPx,
                        invalid = spec.invalid,
                        zeroWidth = false,
                        raised = raised,
                        fat = fat,
                    )
                }
                // 竖线吸 x：y 保留原值，位移记在 x 上。
                HairAxis.VERTICAL -> {
                    val snappedX = xPx.roundToInt().toFloat()
                    HairSnap(
                        axis = spec.axis,
                        xPx = snappedX,
                        yPx = yPx,
                        widthPx = widthPx,
                        phase = snappedX - xPx,
                        invalid = spec.invalid,
                        zeroWidth = false,
                        raised = raised,
                        fat = fat,
                    )
                }
            }
        }
    }
}
