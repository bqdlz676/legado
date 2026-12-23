package io.legado.app.core.typescale.step

import kotlin.math.abs

/**
 * 字号档位序列（不可变，纯 JVM 计算）。
 *
 * 〔职责〕只描述一组从小到大排列的合法字号档；对齐、越界回退分别归 [StepAlign] / [StepBounds]。
 * 〔清洗口径〕构造时剔除非正档、去重、按升序排列；调用方拿到 [isValid] 为 false 的序列应走兜底，
 * 本层不抛异常。
 *
 * 浮点容差：判重与判递增用 [DEDUPE_EPS] 绝对值容差，避免同一档经倍率复算后末位抖动被当成两档。
 */
class StepScale private constructor(val rungs: List<Float>) {

    /** 档位是否可用：非空、严格递增、全部为正。 */
    val isValid: Boolean get() = rungs.size >= 2 && rungs.zipWithNext { a, b -> b > a }.all { it }

    /** 档位数；空序列为 0。 */
    val size: Int get() = rungs.size

    /** 最小档；序列非法时返回 0。 */
    val first: Float get() = rungs.firstOrNull() ?: 0f

    /** 最大档；序列非法时返回 0。 */
    val last: Float get() = rungs.lastOrNull() ?: 0f

    /** 按下标取档；越界返回 0（调用方应先校验 [isValid]）。 */
    fun at(index: Int): Float = rungs.getOrElse(index) { 0f }

    /**
     * 找与 [target] 最接近的档下标；并列（等距）取低档。序列非法返回 -1。
     * 这里只定位下标，不做越界钳制——越界口径见 [StepBounds]。
     */
    fun nearestIndex(target: Float): Int {
        if (!isValid || target.isNaN()) return -1
        var best = 0
        var bestGap = abs(rungs[0] - target)
        for (i in 1 until rungs.size) {
            val gap = abs(rungs[i] - target)
            // 严格更小才换；并列保留靠前的低档，实现等距取低
            if (gap < bestGap) {
                best = i
                bestGap = gap
            }
        }
        return best
    }

    companion object {
        /** 判重 / 判邻接的绝对浮点容差（单位与字号一致）；小于此差视为同一档。 */
        const val DEDUPE_EPS: Float = 1e-4f

        /** 空序列工厂：供测试与上层兜底构造非法空档，绕开私有构造可见性。 */
        fun empty(): StepScale = StepScale(emptyList())

        /** 由原始档位列表清洗生成：剔除非正、按 [DEDUPE_EPS] 容差去重、升序。 */
        fun of(raw: List<Float>): StepScale {
            val sorted = raw.filter { it > 0f && !it.isNaN() }.sorted()
            val cleaned = ArrayList<Float>()
            for (r in sorted) {
                // 与已收档位之差小于容差即视为重复档，只保留先到的低档
                if (cleaned.isEmpty() || abs(r - cleaned.last()) >= DEDUPE_EPS) cleaned.add(r)
            }
            return StepScale(cleaned)
        }

        /** 等差序列：从 [min] 到 [max] 按 [step] 递增；参数非法返回空序列。 */
        fun arithmetic(min: Float, max: Float, step: Float): StepScale {
            if (min <= 0f || max <= 0f || step <= 0f || max < min) return StepScale(emptyList())
            val out = ArrayList<Float>()
            var cur = min
            while (cur <= max + DEDUPE_EPS) {
                out.add(cur)
                cur += step
            }
            return StepScale(out)
        }

        /** 倍率序列：从 [min] 起每次乘 [ratio]，直到不超过 [max]；ratio 必须大于 1。 */
        fun byRatio(min: Float, max: Float, ratio: Float): StepScale {
            if (min <= 0f || max <= 0f || ratio <= 1f || max < min) return StepScale(emptyList())
            val out = ArrayList<Float>()
            var cur = min
            while (cur <= max + DEDUPE_EPS) {
                out.add(cur)
                cur *= ratio
            }
            return StepScale(out)
        }
    }
}
