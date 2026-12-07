package io.legado.app.core.host.shelfsigma

/**
 * 半月形榻（sigma）纯数据模型（为什么这样做：把榻长、弧形凸度与折算出的倚卧贴合度 / 是否塌腰
 * 收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 半月形榻规格（不可变，外部只读）。
 *
 * @property couchLengthMm 榻长 mm，钳到 [600, 2400]，越界计 clamped（判据①）。
 * @property arcBulge 弧形凸度，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class SigmaSpec(
    val couchLengthMm: Float,
    val arcBulge: Float,
)

/**
 * 半月形榻状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property fit 倚卧贴合度 = 榻长/2400×0.4 + 凸度×0.6，取 min(1) 后钳到 [0,1]（判据③）。
 * @property sagged 是否塌腰；凸度 < 0.2f 时 sagged=true，计 sagged（判据④）。
 */
data class SigmaState(
    val spec: SigmaSpec,
    val fit: Float,
    val sagged: Boolean,
)

/** 事件封闭集合：榻侧发动作，钳制、塌腰与幂等校验规则收口在 [ShelfsigmaHost]。 */
sealed interface ShelfsigmaEvent {

    /** 设榻长 mm；钳到 [600, 2400]，越界计 clamped（判据①）。 */
    data class SetLength(val v: Float) : ShelfsigmaEvent

    /** 设弧形凸度；钳到 [0, 1]，越界计 clamped（判据②）。 */
    data class SetBulge(val v: Float) : ShelfsigmaEvent

    /** 复位到未设榻长态；累计统计不清零。 */
    data object Reset : ShelfsigmaEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 塌腰 / 同值幂等 / 被拒 / 非法输入。 */
enum class ShelfsigmaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 榻长或凸度越界被钳回区间。 */
    CLAMPED,

    /** 凸度 < 0.2f，榻面塌腰。 */
    SAGGED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设榻长 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sagged）/ Empty（未设榻长）/ Failed。 */
enum class ShelfsigmaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
