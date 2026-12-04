package io.legado.app.core.a2.margin2

/**
 * 边距内核统计快照（纯 JVM，只读不可变）。
 * 为什么统计与判定分件：边距 / 安全区回执是即时结论，统计是跨多次调用的累计回显；
 * 累计放 [Recorder]，出账时拷成 [Snapshot]，外部拿不到可变状态。
 */
object MarginStats {

    /**
     * 只读统计快照（不可变纯数据）。
     * @param computeCount 计入的边距 / 安全区计算总次数。
     * @param overfullCount 四边总和超版心次数。
     * @param scaledCount 超版心后按比例压缩次数。
     * @param invalidCount 非法（负边距 / 非正尺寸 / 扣减后无落点）次数。
     * @param avgUsableWidth 有效安全区记录的平均可用宽；无记录为 0，不除零。
     * @param avgUsableHeight 有效安全区记录的平均可用高。
     */
    data class Snapshot(
        val computeCount: Int,
        val overfullCount: Int,
        val scaledCount: Int,
        val invalidCount: Int,
        val avgUsableWidth: Double,
        val avgUsableHeight: Double,
    )

    /** 全零口径：空批次出账用，禁在无记录时猜均值。 */
    val Empty: Snapshot = Snapshot(0, 0, 0, 0, 0.0, 0.0)

    /**
     * 累计记录器：边距支路与安全区支路分录入账，出账时拷成 [Snapshot]。
     * 为什么分两个 record 入口：超版心标记来自边距回执，可用宽高来自安全区回执，
     * 两路数据在不同时机到达，合入口会强迫上层先凑齐再上报。
     */
    class Recorder {

        private var computeHits = 0
        private var overfullHits = 0
        private var scaledHits = 0
        private var invalidHits = 0
        private var usableWidthSum = 0.0
        private var usableHeightSum = 0.0
        private var validSafeHits = 0

        /** 计入一条边距回执；overfull / scaled 成对归集。 */
        fun record(edges: Edge.Edges) {
            computeHits++
            if (edges.invalid) {
                invalidHits++
                return
            }
            if (edges.overfull) overfullHits++
            if (edges.scaled) scaledHits++
        }

        /** 计入一条安全区回执；有效可用尺寸累加进均值分子。 */
        fun record(area: Safe.SafeArea) {
            computeHits++
            if (area.invalid) {
                invalidHits++
                return
            }
            usableWidthSum += area.usableWidth
            usableHeightSum += area.usableHeight
            validSafeHits++
        }

        /** 出只读快照；均值按有效安全区次数摊，零记录返 0。 */
        fun snapshot(): Snapshot {
            val avgW = if (validSafeHits == 0) 0.0 else usableWidthSum / validSafeHits
            val avgH = if (validSafeHits == 0) 0.0 else usableHeightSum / validSafeHits
            return Snapshot(
                computeCount = computeHits,
                overfullCount = overfullHits,
                scaledCount = scaledHits,
                invalidCount = invalidHits,
                avgUsableWidth = avgW,
                avgUsableHeight = avgH,
            )
        }
    }
}
