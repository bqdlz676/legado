package io.legado.app.core.host.readingpluteum

/**
 * 书架隔板纯数据模型（为什么这样做：把隔板进深、板厚与折算出的承托度 / 是否过薄收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 隔板规格（不可变，外部只读）。
 *
 * @property depthMm 隔板进深（毫米），钳到 [150, 600]，越界计 clamped（判据①）。
 * @property boardMm 板厚（毫米），钳到 [8, 40]，越界计 clamped（判据②）。
 */
data class PluteumSpec(
    val depthMm: Int,
    val boardMm: Int,
)

/**
 * 隔板状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property support 承托度 = min(1, (600−进深)/450×0.4 + 板厚/40×0.6)，再钳到 [0,1]（判据③）。
 * @property thin 是否过薄；板厚 < 14 时 thin=true，计 thin（判据④，14 不判）。
 */
data class PluteumState(
    val spec: PluteumSpec,
    val support: Float,
    val thin: Boolean,
)

/** 事件封闭集合：隔板侧发动作，钳制、过薄与幂等校验规则收口在 [ReadingpluteumHost]。 */
sealed interface ReadingpluteumEvent {

    /** 设隔板进深（毫米）；钳到 [150, 600]，越界计 clamped（判据①）。 */
    data class SetDepth(val mm: Int) : ReadingpluteumEvent

    /** 设板厚（毫米）；钳到 [8, 40]，越界计 clamped（判据②）。 */
    data class SetBoard(val mm: Int) : ReadingpluteumEvent

    /** 复位到未设进深态；累计统计不清零。 */
    data object Reset : ReadingpluteumEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 过薄 / 同值幂等 / 被拒 / 非法输入。 */
enum class ReadingpluteumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 进深或板厚越界被钳回区间。 */
    CLAMPED,

    /** 板厚 < 14，隔板过薄。 */
    THIN,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设进深 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参均为 Int，该分支不可达，仅契约对齐保留）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / thin）/ Empty（未设进深）/ Failed。 */
enum class ReadingpluteumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
