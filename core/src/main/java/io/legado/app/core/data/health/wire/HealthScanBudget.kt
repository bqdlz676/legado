package io.legado.app.core.data.health.wire

/**
 * 扫描耗时预算：只做「是否到点」的纯判定，不取系统时钟。
 *
 * 为什么独立成缝：超时护栏口径要在探针与单测之间复用，时钟差值由调用方传入——生产接
 * 单调时钟差值，测试可直接喂固定毫秒数；本件不持有时钟实例，两轮判定可复现。到点后
 * 调用方收口已扫部分并标 partial，预算件本身不抛异常、不改状态。
 */
class HealthScanBudget(
    /** 本轮扫描耗时上限（毫秒）；≤ 0 表示不设耗时护栏（交由取消令牌与件数上限兜底）。 */
    val maxMillis: Long = DEFAULT_MAX_MILLIS,
) {

    /**
     * 是否已超预算。[elapsedMs] 为调用方传入的本轮已耗毫秒数；与上限做闭区间比较，
     * 到点即停，不留浮点余量。非法入参（负值）按未超处理，不在本件抛穿透。
     */
    fun exceeded(elapsedMs: Long): Boolean {
        if (maxMillis <= 0L) return false
        if (elapsedMs <= 0L) return false
        return elapsedMs >= maxMillis
    }

    companion object {
        /** 默认耗时上限：3 秒；逐件只取在场与字节数，正常毫秒级返回，预算只兜底慢源。 */
        const val DEFAULT_MAX_MILLIS: Long = 3_000L
    }
}
