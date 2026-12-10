package io.legado.app.core.a2.fontsize2

import kotlin.math.abs

/**
 * 字号阶梯（纯 JVM 内核，零平台依赖）。
 * 为什么阶梯与缩放分件：阶梯回答「用户点档位落到哪一档」，缩放回答「基准字号被系数放大多少」；
 * 一个是离散档位映射、一个是连续几何伸缩，混在一件里会让 clamped 与 capped 两种标记串账。
 */
object Ladder {

    /** 六档可选字号（px）；档位取阅读字号常模间隔，再密会让档位失去区分度。 */
    val STEPS: List<Float> = listOf(12f, 14f, 16f, 18f, 20f, 24f)

    /**
     * 阶梯命中回执（不可变纯数据）。
     * @param input 入参字号；[invalid] 为 true 时原样带回便于排障。
     * @param step 命中档位字号；invalid 时为 0。
     * @param index 命中档位下标 0..5；invalid 时为 -1。
     * @param clamped 输入落在最低档以下或最高档以上，已就近钳到端点档。
     * @param invalid 字号非有限（NaN / 无穷）或非正；没有可落档的纸面字号。
     */
    data class LadderHit(
        val input: Float,
        val step: Float,
        val index: Int,
        val clamped: Boolean,
        val invalid: Boolean,
    )

    /**
     * 收口阶梯映射。
     * @param size 字号（px）；非有限或 ≤0 判 [LadderHit.invalid]。
     */
    fun resolve(size: Float): LadderHit {
        if (!size.isFinite() || size <= 0f) {
            return LadderHit(input = size, step = 0f, index = -1, clamped = false, invalid = true)
        }
        var best = 0
        var bestDiff = abs(size - STEPS[0])
        for (i in 1 until STEPS.size) {
            val diff = abs(size - STEPS[i])
            // 等距并列取靠前档：两次点档在等距两档间来回跳，取低档可避免档位抖动。
            if (diff < bestDiff) {
                best = i
                bestDiff = diff
            }
        }
        val clamped = size < STEPS.first() || size > STEPS.last()
        return LadderHit(input = size, step = STEPS[best], index = best, clamped = clamped, invalid = false)
    }
}
