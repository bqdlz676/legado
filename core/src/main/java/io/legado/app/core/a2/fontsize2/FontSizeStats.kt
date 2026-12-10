package io.legado.app.core.a2.fontsize2

/**
 * 字号内核统计快照（纯 JVM，只读不可变）。
 * 为什么统计与判定分件：单次阶梯 / 缩放回执是即时结论，统计是跨多次调用的累计回显；
 * 累计放 [Recorder]，出账时拷成 [Snapshot]，外部拿不到可变状态，避免回显层改脏计数。
 */
object FontSizeStats {

    /**
     * 只读统计快照（不可变纯数据）。
     * @param applyCount 计入的字号处理总次数（阶梯 + 缩放）。
     * @param clampedCount 阶梯越界就近钳档次数。
     * @param cappedCount 缩放超上下限截断次数。
     * @param invalidCount 非法（非有限 / 非正）次数。
     * @param distribution 各档使用分布：档字号 -> 命中次数；invalid 不计入分布。
     */
    data class Snapshot(
        val applyCount: Int,
        val clampedCount: Int,
        val cappedCount: Int,
        val invalidCount: Int,
        val distribution: Map<Float, Int>,
    )

    /** 全零口径：空批次出账用，禁在无记录时猜一档分布。 */
    val Empty: Snapshot = Snapshot(0, 0, 0, 0, emptyMap())

    /**
     * 累计记录器：逐条吃阶梯 / 缩放回执，出账时拷成 [Snapshot]。
     * 为什么不用可变全局单例：会话级累计应可随一本书 / 一次排版独立起止，多份记录互不串账。
     */
    class Recorder {

        private var applyHits = 0
        private var clampedHits = 0
        private var cappedHits = 0
        private var invalidHits = 0
        private val distribution = LinkedHashMap<Float, Int>()

        /** 计入一条阶梯回执；命中档进分布桶，invalid 不进分布。 */
        fun record(hit: Ladder.LadderHit) {
            applyHits++
            if (hit.invalid) {
                invalidHits++
                return
            }
            if (hit.clamped) clampedHits++
            distribution[hit.step] = (distribution[hit.step] ?: 0) + 1
        }

        /** 计入一条缩放回执；缩放不产生档位分布，只归集 capped / invalid。 */
        fun record(scaled: Scale.Scaled) {
            applyHits++
            if (scaled.invalid) {
                invalidHits++
                return
            }
            if (scaled.capped) cappedHits++
        }

        /** 出只读快照；分布拷成不可变 Map，外部改不回累加器。 */
        fun snapshot(): Snapshot = Snapshot(
            applyCount = applyHits,
            clampedCount = clampedHits,
            cappedCount = cappedHits,
            invalidCount = invalidHits,
            distribution = distribution.toMap(),
        )
    }
}
