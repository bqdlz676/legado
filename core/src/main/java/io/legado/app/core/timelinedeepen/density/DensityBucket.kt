package io.legado.app.core.timelinedeepen.density

/**
 * 密度带单桶（不可变纯数据；半开区间 [rangeStartMs, rangeEndMs)，末桶闭到 rangeEnd）。
 *
 * 为什么桶内同时留事件 id 与时长：事件数回答「这一带挤不挤」，总时长回答「这一带压多重」，
 * 两者口径不同，不能互相推导；id 清单供上层回查高亮，只留计数会丢掉定位能力。
 *
 * 〔归集口径〕
 * - [eventIds] 为与本桶有正重叠（或单点落在本桶）的事件回查键，按入参出现顺序保留；
 *   空桶也是合法桶（[eventIds] 为空、[totalDurationMs] 为 0），不得省略——空桶本身
 *   就是密度曲线的谷值信息，删掉会让视觉侧误判为无区间。
 * - [totalDurationMs] 为本桶内被裁剪后各事件重叠时长之和；跨桶事件的时长按重叠段
 *   拆分，全桶合计守恒等于入参总时长（见 [DensityBand] 回执）。
 */
data class DensityBucket(
    /** 桶序号，从 0 起按时间升序；空桶也占号，保证桶号与网格对齐。 */
    val bucketIndex: Int,
    /** 本桶区间起点毫秒（含）。 */
    val rangeStartMs: Long,
    /** 本桶区间终点毫秒（不含，末桶闭到总终点）。 */
    val rangeEndMs: Long,
    /** 命中本桶的事件回查键；空桶为空列表。 */
    val eventIds: List<String>,
    /** 本桶内重叠时长合计（毫秒）；空桶为 0。 */
    val totalDurationMs: Long,
) {

    /** 桶内事件数；由 id 清单派生，避免计数与清单两处维护不一致。 */
    val eventCount: Int
        get() = eventIds.size

    /** 是否空桶；供视觉侧画谷值带，也供单测区分「保留的空桶」与「漏归集」。 */
    val isEmpty: Boolean
        get() = eventIds.isEmpty()
}
