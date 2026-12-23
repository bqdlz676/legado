package io.legado.app.core.importsdeepen.progress

/**
 * 批量进度留痕枚举：批次空 / 三路入账 / 失败分组 / 单调保持各记一笔。
 *
 * 为什么枚举化：进度事件是封闭集合，接线层据此打埋点或刷 UI；裸字符串拼错到运行时才暴露。
 */
enum class ProgressNote {
    /** 批次总数为 0，按「无内容」处理，不出进度条数据源。 */
    BATCH_EMPTY,

    /** 一条成功入账。 */
    RECORDED_SUCCESS,

    /** 一条跳过入账（有意不收，不计失败）。 */
    RECORDED_SKIP,

    /** 一条失败入账，并按原因归组。 */
    RECORDED_FAILURE,

    /** 同原因失败累加进同一分组键。 */
    FAILURE_GROUPED,

    /** 进度分位未超过上次快照，按单调原则沿用上次分位，不回退。 */
    MONOTONIC_HELD,
}
