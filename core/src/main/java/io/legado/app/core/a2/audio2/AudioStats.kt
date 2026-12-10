package io.legado.app.core.a2.audio2

/**
 * 朗读内核统计快照（纯 JVM，只读不可变）。
 * 为什么统计与分段 / 时间轴分件：单次回执是即时结论，统计是跨多次朗读规划的累计回显
 * （多少段、多少二次硬切、多少空输入 / 非法语速 / 抬地板、累计时长几毫秒）；累计放
 * [Recorder]，出账时拷成 [Snapshot]，外部拿不到可变状态。
 */
object AudioStats {

    /**
     * 只读统计快照（不可变纯数据）。
     * @param segmentCount 计入的分段总数。
     * @param resplitCount 二次硬切段数。
     * @param emptyInputCount 空白输入次数。
     * @param invalidCount 语速非法（≤0）次数。
     * @param clampedCount 时长短于可听地板被抬升的段数。
     * @param totalMs 计入的累计朗读时长（ms）。
     */
    data class Snapshot(
        val segmentCount: Int,
        val resplitCount: Int,
        val emptyInputCount: Int,
        val invalidCount: Int,
        val clampedCount: Int,
        val totalMs: Long,
    )

    /** 全零口径：空批次出账用，禁在无记录时猜累计时长。 */
    val Empty: Snapshot = Snapshot(0, 0, 0, 0, 0, 0L)

    /**
     * 累计记录器：逐条吃分段回执 / 时间轴，出账时拷成 [Snapshot]。
     * 为什么不用可变全局单例：会话级累计应可随一本书 / 一次朗读独立起止，多份记录互不串账。
     */
    class Recorder {

        private var segmentHits = 0
        private var resplitHits = 0
        private var emptyInputHits = 0
        private var invalidHits = 0
        private var clampedHits = 0
        private var totalMs = 0L

        /** 计入一条分段回执；同一条重复记录会重复计数，去重归调用方。 */
        fun record(segmentation: Segment.Segmentation) {
            segmentHits += segmentation.segments.size
            resplitHits += segmentation.segments.count { it.resplit }
            if (segmentation.emptyInput) emptyInputHits++
        }

        /** 计入一条时间轴；非法语速与抬地板分别归集，不与分段计数混桶。 */
        fun record(timeline: Timeline.Timeline) {
            if (timeline.invalid) invalidHits++
            clampedHits += timeline.segments.count { it.clamped }
            totalMs += timeline.totalMs
        }

        /** 出只读快照；无记录时各桶归零，不猜均值。 */
        fun snapshot(): Snapshot = Snapshot(
            segmentCount = segmentHits,
            resplitCount = resplitHits,
            emptyInputCount = emptyInputHits,
            invalidCount = invalidHits,
            clampedCount = clampedHits,
            totalMs = totalMs,
        )
    }
}
