package io.legado.app.core.host.griddepth

/**
 * 压深纸厚纯数据模型（为什么这样做：把压深与纸厚收口成不可变快照，
 * 凸起高、压穿判定与建议压深全部由整数推导；适用条件：纯 JVM 调度层，
 * 不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 压印规格（不可变，外部只读）。
 *
 * @property depth 压深（整数单位），< 0 视为非法。
 * @property paper 纸厚（整数单位），≤ 0 触发除零守卫，落 Failed。
 */
data class DepthSpec(
    val depth: Int,
    val paper: Int
)

/**
 * 压印判定快照（不可变，外部只读）。
 *
 * @property raised 凸起高 = min(压深, 剩余纸厚)，剩余为负时取 0。
 * @property remaining 剩余纸厚 = paper - depth。
 * @property threshold 压穿阈值 = paper × 3 / 5（整除向下取整）。
 * @property pierced 压深 > 纸厚 3/5 计压穿告警。
 * @property suggestedDepth 建议压深 = 纸厚 3/5，下限 1。
 */
data class DepthSnapshot(
    val raised: Int,
    val remaining: Int,
    val threshold: Int,
    val pierced: Boolean,
    val suggestedDepth: Int
)

/** 事件封闭集合：压深纸厚两侧发动作，压穿判定规则收口在 [GriddepthHost]。 */
sealed interface GriddepthEvent {

    /** 设压深；负值落 Failed（判据③）。 */
    data class SetDepth(val depth: Int) : GriddepthEvent

    /** 设纸厚；≤ 0 落 Failed，除法前先判零（判据⑤）。 */
    data class SetPaper(val paper: Int) : GriddepthEvent

    /** 复位到未设规格态；累计统计不清零。 */
    data object Reset : GriddepthEvent
}

/** 本包内收口标记：常规接受 / 压穿告警 / 非法输入被挡回。 */
enum class GriddepthMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 压深过阈值，进入 Degraded 压穿告警。 */
    PIERCED,

    /** 非法输入或 Failed 下被挡回的动作。 */
    REJECTED
}

/** 宿主四态：Ready / Degraded（压穿告警）/ Empty（未设规格）/ Failed。 */
enum class GriddepthStage {
    Ready,
    Degraded,
    Empty,
    Failed
}
