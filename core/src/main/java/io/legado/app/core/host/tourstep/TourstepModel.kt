package io.legado.app.core.host.tourstep

/**
 * 引导步骤规格：总步数。
 *
 * 为什么只收总数不步骤标题：推进状态机只关心序号与余量；文案键由
 * 呈现层按序号自取，内核不持有展示文案。
 *
 * @param totalSteps 引导总步数；合法区间 [1, 100]
 */
data class TourstepSpec(
    val totalSteps: Int,
)

/**
 * 步骤推进只读快照。
 *
 * @param total 总步数
 * @param current 当前步序号（0 起）
 * @param remaining 尚未走完的步数（含当前步）；走完记 0
 * @param finished 是否到达末步并给出完成标记
 * @param backed 是否发生过回退
 */
data class TourstepState(
    val total: Int,
    val current: Int,
    val remaining: Int,
    val finished: Boolean,
    val backed: Boolean,
)

/**
 * 步骤推进状态机输入事件封闭集合。
 *
 * 视觉层只把点击与跳过翻译成这些事件；序号、余量与完成标记口径
 * 全部收口在 [TourstepHost]，外部不得就地改快照。
 */
sealed interface TourstepEvent {

    /** 开始一次引导；总步数越界由 Host 钳制或驳回。 */
    data class Begin(
        val totalSteps: Int,
    ) : TourstepEvent

    /** 前进到下一步。 */
    data object Next : TourstepEvent

    /** 回退到上一步。 */
    data object Back : TourstepEvent

    /** 跳过整段引导。 */
    data object Skip : TourstepEvent

    /** 复位：回到尚未开始的初始态；累计统计不清零。 */
    data object Reset : TourstepEvent
}

/** 事件回执标记：OK 正常通过；INVALID 非法输入；REJECTED 被规则拦截；CLAMPED 字段被钳制。 */
enum class TourstepMark {

    OK,
    INVALID,
    REJECTED,
    CLAMPED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class TourstepStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
