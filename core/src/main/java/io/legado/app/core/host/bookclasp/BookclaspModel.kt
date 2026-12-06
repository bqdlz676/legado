package io.legado.app.core.host.bookclasp

/**
 * 书扣纯数据模型（为什么这样做：把扣舌长度、扣舌张力与折算出的扣合角度 / 顺畅度收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 书扣规格（不可变，外部只读）。
 *
 * @property tongueMm 扣舌长度 mm，钳到 [4, 40]，越界计 clamped（判据①）。
 * @property tension 扣合张力，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class ClaspSpec(
    val tongueMm: Float,
    val tension: Float,
)

/**
 * 书扣状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property angleDeg 扣合角度 = 30 + tension × 120，钳到 [30, 150]（判据③）。
 * @property smooth 是否顺畅；张力 > 0.85 太紧卡滞，smooth=false 计 stiff（判据④）。
 */
data class ClaspState(
    val spec: ClaspSpec,
    val angleDeg: Float,
    val smooth: Boolean,
)

/** 事件封闭集合：函套侧发动作，钳制、卡滞与扣合校验规则收口在 [BookclaspHost]。 */
sealed interface BookclaspEvent {

    /** 设扣舌长度 mm；钳到 [4, 40]，越界计 clamped（判据①）。 */
    data class SetTongue(val v: Float) : BookclaspEvent

    /** 设扣合张力；钳到 [0, 1]，越界计 clamped（判据②）。 */
    data class SetTension(val v: Float) : BookclaspEvent

    /** 扣合校验；未设扣舌时被拒，计 rejected（判据⑤）。 */
    data object Clasp : BookclaspEvent

    /** 复位到未设扣舌态；累计统计不清零。 */
    data object Reset : BookclaspEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 太紧卡滞 / 被拒 / 非法输入。 */
enum class BookclaspMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 扣舌长度或张力越界被钳回区间。 */
    CLAMPED,

    /** 张力 > 0.85，扣舌卡滞不顺畅。 */
    STIFF,

    /** 未设扣舌 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / stiff）/ Empty（未设扣舌）/ Failed。 */
enum class BookclaspStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
