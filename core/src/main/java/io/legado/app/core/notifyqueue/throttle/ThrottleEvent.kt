package io.legado.app.core.notifyqueue.throttle

/**
 * 待节流提醒事件：类型 + 标识 + 入队时间 + 摘要。纯 JVM 不可变。
 *
 * 为什么 type 与 key 分列：合并窗按 type 归并（同类提醒压成一束），束内回源仍按 key 逐条追溯，
 * 两个维度合一就无法既聚合又保留明细。
 *
 * @param type 提醒类型（如「更新」「目标达成」「推荐」）；空白串由节流件整版拒绝。
 * @param key 事件标识；空白串同上，供束内明细回源。
 * @param issuedMs 事件时间戳（毫秒，必须 > 0）；由调用方注入，本件不读系统时钟。
 * @param summary 人读摘要，可空白；不参与判定分支。
 */
data class ThrottleEvent(
    val type: String,
    val key: String,
    val issuedMs: Long,
    val summary: String = "",
) {
    init {
        // 时间戳非正则拒：0 / 负数无法参与窗内比较与跨日判定，属数据损坏而非空态。
        require(issuedMs > 0L) { "ThrottleEvent.issuedMs 必须为正: $issuedMs" }
    }
}
