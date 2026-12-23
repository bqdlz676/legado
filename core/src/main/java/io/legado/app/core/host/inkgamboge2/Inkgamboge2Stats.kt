package io.legado.app.core.host.inkgamboge2

/**
 * 藤黄墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Dry/Mixed/Bright 判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 非有限输入被挡回的动作；
 * 钳制数 = 树脂比或水比越界被钳回；发亮数 = 溶开后亮度越过上亮闸门的成功事件；
 * 幂等数 = 连续同参未改状态；成功数 = 被接受并改了状态的事件。
 */
data class Inkgamboge2Stats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val brightCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
) {

    /**
     * 计数自增：各参数为本次追加量，默认 0；返回累加后的新快照（不可变）。
     * 为什么这样做：Host 只做增量 bump，不就地改字段，便于只读回读。
     */
    fun bump(
        eventTotal: Int = 0,
        rejected: Int = 0,
        clamped: Int = 0,
        bright: Int = 0,
        idempotent: Int = 0,
        success: Int = 0,
    ): Inkgamboge2Stats = copy(
        eventTotal = this.eventTotal + eventTotal,
        rejectedCount = this.rejectedCount + rejected,
        clampedCount = this.clampedCount + clamped,
        brightCount = this.brightCount + bright,
        idempotentCount = this.idempotentCount + idempotent,
        successCount = this.successCount + success,
    )

    /** 只读快照：返回本快照副本（data class），字段名稳定，供后续接线观测打点。 */
    fun snapshot(): Inkgamboge2Stats = copy()

    /**
     * 计数合并（monoid）：逐字段相加。
     * 合并规则：满足结合律 merge(merge(a, b), c) == merge(a, merge(b, c))，
     * 亦满足交换律 merge(a, b) == merge(b, a)；单位元为 [Empty]，merge(Empty, a) == a。
     * 适用条件：跨 Host 分片 / 跨会话聚合打点计数；只合计数，不合状态。
     */
    fun merge(other: Inkgamboge2Stats): Inkgamboge2Stats = Inkgamboge2Stats(
        eventTotal = eventTotal + other.eventTotal,
        rejectedCount = rejectedCount + other.rejectedCount,
        clampedCount = clampedCount + other.clampedCount,
        brightCount = brightCount + other.brightCount,
        idempotentCount = idempotentCount + other.idempotentCount,
        successCount = successCount + other.successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: Inkgamboge2Stats = Inkgamboge2Stats()
    }
}
