package io.legado.app.core.host.shelfmutulus

/**
 * 托块（mutulus）纯数据模型（为什么这样做：把块长、栓数与折算出的承接度 / 是否松动收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 托块规格（不可变，外部只读）。
 *
 * @property blockMm 块长（毫米），钳到 [30, 240]，越界计 clamped（判据①）。
 * @property pegs 栓数，钳到 [1, 4]，越界计 clamped（判据②）。
 */
data class MutulusSpec(
    val blockMm: Int,
    val pegs: Int,
)

/**
 * 托块状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property hold 承接度 = 块长/240×0.5 + 栓数/4×0.5，取 min(1) 后钳到 [0,1]（判据③）。
 * @property loose 是否松动；栓数 < 2 时 loose=true，计 loose（判据④）。
 */
data class MutulusState(
    val spec: MutulusSpec,
    val hold: Float,
    val loose: Boolean,
)

/** 事件封闭集合：托块侧发动作，钳制、松动与幂等校验规则收口在 [ShelfmutulusHost]。 */
sealed interface MutulusEvent {

    /** 设块长（毫米）；钳到 [30, 240]，越界计 clamped（判据①）。 */
    data class SetBlock(val mm: Int) : MutulusEvent

    /** 设栓数；钳到 [1, 4]，越界计 clamped（判据②）。 */
    data class SetPegs(val n: Int) : MutulusEvent

    /** 复位到未设块长态；累计统计不清零。 */
    data object Reset : MutulusEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 松动 / 同值幂等 / 被拒 / 非法输入。 */
enum class MutulusMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 块长或栓数越界被钳回区间。 */
    CLAMPED,

    /** 栓数 < 2，托块栓位不足判松动。 */
    LOOSE,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设块长 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（Int-only 预留收口，当前不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / loose）/ Empty（未设块长）/ Failed。 */
enum class MutulusStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
