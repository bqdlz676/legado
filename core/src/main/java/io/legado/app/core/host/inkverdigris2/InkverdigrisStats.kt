package io.legado.app.core.host.inkverdigris2

/**
 * 铜绿墨计数统计（monoid）：用途为累计事件次数、落改次数与幂等次数；适用条件：纯 JVM，可序列化比对。
 * 结合律：merge(a, merge(b, c)) == merge(merge(a, b), c)，逐字段相加，合并顺序无关。
 */
data class InkverdigrisStats(
    val eventTotal: Int = 0,
    val successCount: Int = 0,
    val idempotentCount: Int = 0,
) {

    /** 事件总数 +1（每条事件都计一次）。 */
    fun bumpEvent(): InkverdigrisStats = copy(eventTotal = eventTotal + 1)

    /** 常规落改 +1。 */
    fun bumpSuccess(): InkverdigrisStats = copy(successCount = successCount + 1)

    /** 同参幂等 +1。 */
    fun bumpIdempotent(): InkverdigrisStats = copy(idempotentCount = idempotentCount + 1)

    /** 只读快照。 */
    fun snapshot(): InkverdigrisStats = this

    /** monoid 合并：逐字段相加；满足结合律，空统计为单位元。 */
    fun merge(other: InkverdigrisStats): InkverdigrisStats =
        InkverdigrisStats(
            eventTotal = eventTotal + other.eventTotal,
            successCount = successCount + other.successCount,
            idempotentCount = idempotentCount + other.idempotentCount,
        )
}
