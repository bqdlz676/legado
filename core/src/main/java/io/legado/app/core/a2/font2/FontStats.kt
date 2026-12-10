package io.legado.app.core.a2.font2

/**
 * 字体内核统计快照（纯 JVM，只读不可变）。
 * 为什么统计与判定分件：单次度量 / 回退回执是即时结论，统计是跨多次调用的累计回显
 * （多少次度量、多少次回退、多少回落估算 / 穷尽豆腐 / 非法字号）；累计放 [Recorder]，
 * 出账时拷成 [Snapshot]，外部拿不到可变状态，避免回显层改脏计数。
 */
object FontStats {

    /**
     * 只读统计快照（不可变纯数据）。
     * @param metricsCount 计入的度量次数。
     * @param fallbackCount 计入的回退解析次数。
     * @param assumedCount 度量中按比例回落（估算口径）的次数。
     * @param exhaustedCount 回退穷尽（出豆腐标记）次数。
     * @param invalidCount 字号非法（≤0）次数。
     */
    data class Snapshot(
        val metricsCount: Int,
        val fallbackCount: Int,
        val assumedCount: Int,
        val exhaustedCount: Int,
        val invalidCount: Int,
    )

    /** 全零口径：空批次出账用，禁在无记录时猜一个回落比例。 */
    val Empty: Snapshot = Snapshot(0, 0, 0, 0, 0)

    /**
     * 累计记录器：逐条吃度量 / 回退回执，出账时拷成 [Snapshot]。
     * 为什么不用可变全局单例：会话级累计应可随一本书 / 一次排版独立起止，多份记录互不串账。
     */
    class Recorder {

        private var metricsHits = 0
        private var fallbackHits = 0
        private var assumedHits = 0
        private var exhaustedHits = 0
        private var invalidHits = 0

        /** 计入一条度量回执；同一条重复记录会重复计数，去重归调用方。 */
        fun record(metrics: Metrics.FontMetrics) {
            metricsHits++
            if (metrics.assumed) assumedHits++
            if (metrics.invalid) invalidHits++
        }

        /** 计入一条回退回执；穷尽标记单独归集，不与度量计数混桶。 */
        fun record(resolution: Fallback.Resolution) {
            fallbackHits++
            if (resolution.exhausted) exhaustedHits++
        }

        /** 出只读快照；无记录时各桶归零，不除零、不猜均值。 */
        fun snapshot(): Snapshot = Snapshot(
            metricsCount = metricsHits,
            fallbackCount = fallbackHits,
            assumedCount = assumedHits,
            exhaustedCount = exhaustedHits,
            invalidCount = invalidHits,
        )
    }
}
