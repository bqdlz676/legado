package io.legado.app.core.data.health

import io.legado.app.core.data.DataDomain

/**
 * 内核体检入口：持有探针与摘要器，对外提供手动触发体检与最近一次报告。
 *
 * 为什么需要入口件：探针是无状态动作，入口收口「最近报告」的进程内持有；
 * 设置页「重新体检」从外部调 [refresh]，状态栏 / 日志读 [lastReport] 或 [oneLineSummary]。
 * 入口不读盘、不联网、不持有平台类型；装配由引导件 / 接线层注入探针。
 */
class HealthEntry(
    private val probe: DataHealthProbe,
    private val digest: HealthDigest = HealthDigest,
) {

    /** 最近一次体检报告；volatile 收口跨线程可见性，内部不做加锁（探测幂等可重入）。 */
    @Volatile
    private var last: DataHealthReport? = null

    /**
     * 触发一轮全域探测并落存报告。
     *
     * 可从设置页 / 接线层外部反复调用；每轮独立成文，不沿用上一轮问题清单。
     * @return 本轮报告，供调用方即刻读摘要。
     */
    fun refresh(): DataHealthReport {
        val report = probe.probe(DataDomain.entries.toList())
        last = report
        return report
    }

    /** 最近一次体检报告；未体检过返回 null，消费方按空态降级展示，不造假数据。 */
    fun lastReport(): DataHealthReport? = last

    /** 最近报告的一句话摘要；未体检过返回 null，文案口径见 [HealthDigest.oneLineSummary]。 */
    fun oneLineSummary(): String? = last?.let { digest.oneLineSummary(it) }

    companion object {
        /** 装配默认入口：探针由接线层注入解析器与资产源；测试另造假 probe 驱动。 */
        fun create(probe: DataHealthProbe): HealthEntry = HealthEntry(probe)
    }
}
