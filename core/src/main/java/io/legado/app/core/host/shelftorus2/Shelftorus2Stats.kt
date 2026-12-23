package io.legado.app.core.host.shelftorus2

/**
 * 圆环线脚第二版统计只读计数（计数型 monoid，为什么这样做：累计计数与状态判定分离，
 * Host 迁移不读统计；适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与四态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 非有限输入被挡回的动作；
 * 钳制数 = 系数或珠串数越界被钳回；成珠数 = 奇数珠串且 bulge > 0.6 的成功事件；
 * 幂等数 = 同 spec 同 stage 未改状态；成功数 = 被接受并改了状态的事件。
 *
 * 合并规则（[merge]）：逐字段整数相加，零元为 [Empty]；满足结合律
 * `(a.merge(b)).merge(c) == a.merge(b.merge(c))`，且与顺序无关，可并发归并后再汇总。
 */
data class Shelftorus2Stats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val beadedCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 自增类目：与六个计数字段一一对应，[bump] 按类目取字段 +1。 */
    enum class Kind {
        EVENT,
        REJECTED,
        CLAMPED,
        BEADED,
        IDEMPOTENT,
        SUCCESS,
    }

    /** 单点自增：返回新的不可变副本，本实例保持不变（计数型 monoid 的步进算子）。 */
    fun bump(kind: Kind): Shelftorus2Stats = when (kind) {
        Kind.EVENT -> copy(eventTotal = eventTotal + 1)
        Kind.REJECTED -> copy(rejectedCount = rejectedCount + 1)
        Kind.CLAMPED -> copy(clampedCount = clampedCount + 1)
        Kind.BEADED -> copy(beadedCount = beadedCount + 1)
        Kind.IDEMPOTENT -> copy(idempotentCount = idempotentCount + 1)
        Kind.SUCCESS -> copy(successCount = successCount + 1)
    }

    /** 合并另一组统计：逐字段相加；满足结合律，[Empty] 为零元。 */
    fun merge(other: Shelftorus2Stats): Shelftorus2Stats = Shelftorus2Stats(
        eventTotal = eventTotal + other.eventTotal,
        rejectedCount = rejectedCount + other.rejectedCount,
        clampedCount = clampedCount + other.clampedCount,
        beadedCount = beadedCount + other.beadedCount,
        idempotentCount = idempotentCount + other.idempotentCount,
        successCount = successCount + other.successCount,
    )

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "beadedCount" to beadedCount,
        "idempotentCount" to idempotentCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: Shelftorus2Stats = Shelftorus2Stats()
    }
}
