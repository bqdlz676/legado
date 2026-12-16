package io.legado.app.core.text.layout.luma

import kotlin.math.roundToInt

/**
 * 单样本映射结果：输出亮度与退化标记。
 *
 * 〔退化口径〕端点相同（跨度为 0）时除法无定义，判 degenerate 并原样返回样本亮度，
 * 不除以零、不强行压成端点值。
 * 〔钳制口径〕输出一律夹回 0..255；低于 low 的样本落 0、高于 high 的落 255。
 */
data class MappedLuma(
    val value: Int,
    val degenerate: Boolean,
)

/**
 * 单样本亮度线性映射：把端点区间 [low, high] 拉伸到 0..255 输出。
 *
 * 〔可复现口径〕本件为纯函数：同一份 [StretchEnds] 与同一输入亮度，多次调用必得同一输出，
 * 不持有可变状态，保证同页两次排版映射参数一致、翻页不闪。
 */
object LumaMap {

    /** 按拉伸端点映射单个样本亮度；端点退化时返原值并标 degenerate。 */
    fun map(ends: StretchEnds, sampleLum: Int): MappedLuma {
        val span = ends.high - ends.low
        if (span <= 0) {
            return MappedLuma(sampleLum, degenerate = true)
        }
        val sample = sampleLum.coerceIn(0, 255)
        val t = (sample - ends.low).toDouble() / span
        val out = (t * 255.0).roundToInt()
        return MappedLuma(out.coerceIn(0, 255), degenerate = false)
    }
}
