package io.legado.app.core.host.claritysortweight

/**
 * 双权重排序包的只读累计计数。
 * 两套方案分桶观测，K 值钳制与同票兜底单独计数，便于核对排序口径。
 */
class ClaritysortweightStats {

    /** 进入 Host 的总排序次数；含空列表与非法 K 路径。 */
    var eventTotal: Int = 0
        private set

    /** 成功产出 TopK 的次数。 */
    var validCount: Int = 0
        private set

    /** 被结果级错误码拒入的次数。 */
    var rejectedCount: Int = 0
        private set

    /** 参与排序的有效条目累计条数。 */
    var rankedTotal: Int = 0
        private set

    /** 被条目级原因拒入的累计条数。 */
    var rejectedItemTotal: Int = 0
        private set

    /** 走均衡方案的次数。 */
    var balancedCount: Int = 0
        private set

    /** 走通透优先方案的次数。 */
    var clarityFirstCount: Int = 0
        private set

    /** 综合分相同、按 id 升序兜底的条目对次数。 */
    var tieBreakCount: Int = 0
        private set

    /** 请求 K 大于有效条目数、被钳到全部有效条目的次数。 */
    var kClampCount: Int = 0
        private set

    /** 空列表被拒入的次数。 */
    var emptyInputCount: Int = 0
        private set

    /** 逐条主导贡献段被取出的次数；观测分解接口是否被接线侧消费。 */
    var segmentCallCount: Int = 0
        private set

    fun recordEvent() {
        eventTotal += 1
    }

    fun recordValid(scheme: WeightScheme, ranked: Int, rejected: Int, clamped: Boolean) {
        validCount += 1
        rankedTotal += ranked
        rejectedItemTotal += rejected
        if (scheme == WeightScheme.BALANCED) balancedCount += 1 else clarityFirstCount += 1
        if (clamped) kClampCount += 1
    }

    fun recordRejected(empty: Boolean, rejectedItems: Int = 0) {
        rejectedCount += 1
        if (empty) emptyInputCount += 1
        rejectedItemTotal += rejectedItems
    }

    /** 登记一次同票兜底；排序器在并列处调用。 */
    fun recordTieBreak() {
        tieBreakCount += 1
    }

    /** 登记一次主导贡献段取出；分解接口每次调用计一笔。 */
    fun recordSegmentCall() {
        segmentCallCount += 1
    }

    /** 快照成只读 Map；键名固定，接线侧按键取数。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "validCount" to validCount,
        "rejectedCount" to rejectedCount,
        "rankedTotal" to rankedTotal,
        "rejectedItemTotal" to rejectedItemTotal,
        "balancedCount" to balancedCount,
        "clarityFirstCount" to clarityFirstCount,
        "tieBreakCount" to tieBreakCount,
        "kClampCount" to kClampCount,
        "emptyInputCount" to emptyInputCount,
        "segmentCallCount" to segmentCallCount
    )

    companion object {
        /** 空统计件；供测试与未接线路径使用，全部归零。 */
        val Empty: ClaritysortweightStats
            get() = ClaritysortweightStats()
    }
}
