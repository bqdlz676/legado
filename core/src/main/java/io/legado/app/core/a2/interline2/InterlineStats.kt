package io.legado.app.core.a2.interline2

/**
 * 行距内核统计快照（纯 JVM，只读不可变）。
 * 为什么统计与判定分件：系数校验 / 联动回执是即时结论，统计是跨多次调用的累计回显；
 * 累计放 [Recorder]，出账时拷成 [Snapshot]，外部拿不到可变状态。
 */
object InterlineStats {

    /**
     * 只读统计快照（不可变纯数据）。
     * @param computeCount 计入的行距计算总次数（系数 + 联动）。
     * @param clampedCount 系数越界钳制次数。
     * @param tooTallCount 行高超页次数。
     * @param invalidCount 非法（非有限 / 非正）次数。
     * @param avgLineHeight 有效联动记录的平均行高；无有效记录时为 0，不除零。
     */
    data class Snapshot(
        val computeCount: Int,
        val clampedCount: Int,
        val tooTallCount: Int,
        val invalidCount: Int,
        val avgLineHeight: Double,
    )

    /** 全零口径：空批次出账用，禁在无记录时猜均值。 */
    val Empty: Snapshot = Snapshot(0, 0, 0, 0, 0.0)

    /**
     * 累计记录器：系数支路与联动支路分录入账，出账时拷成 [Snapshot]。
     * 为什么分两个 record 入口：标记来自不同回执，两路数据在不同时机到达；
     * 合在一个入口会强迫上层先凑齐再上报。
     */
    class Recorder {

        private var computeHits = 0
        private var clampedHits = 0
        private var tooTallHits = 0
        private var invalidHits = 0
        private var lineHeightSum = 0.0
        private var validFitHits = 0

        /** 计入一条系数回执；invalid 不进均值口径。 */
        fun record(hit: Ratio.RatioHit) {
            computeHits++
            if (hit.invalid) {
                invalidHits++
                return
            }
            if (hit.clamped) clampedHits++
        }

        /** 计入一条联动回执；有效行高累加进均值分子。 */
        fun record(result: Fit.FitResult) {
            computeHits++
            if (result.invalid) {
                invalidHits++
                return
            }
            if (result.tooTall) tooTallHits++
            lineHeightSum += result.lineHeight
            validFitHits++
        }

        /** 出只读快照；均值按有效联动次数摊，零记录返 0。 */
        fun snapshot(): Snapshot {
            val avg = if (validFitHits == 0) 0.0 else lineHeightSum / validFitHits
            return Snapshot(
                computeCount = computeHits,
                clampedCount = clampedHits,
                tooTallCount = tooTallHits,
                invalidCount = invalidHits,
                avgLineHeight = avg,
            )
        }
    }
}
