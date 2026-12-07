package io.legado.app.core.host.inkslate2

/**
 * 石板灰（slate，类型名带 2 避让既有 inkslate）纯数据模型（为什么这样做：把石粉份、
 * 胶比与折算出的覆盖不透明度 / 是否起皮收口成不可变快照；适用条件：纯 JVM 内核，
 * 不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 石板灰规格（不可变，外部只读）。
 *
 * @property stoneParts 石粉份数，钳到 [0, 18]，越界计 clamped（判据①）。
 * @property glueRatio 胶比，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Inkslate2Spec(
    val stoneParts: Int,
    val glueRatio: Float,
)

/**
 * 石板灰状态快照（不可变，外部只读）。
 *
 * @property spec 当前石粉份与胶比；未设石份时为 Empty（判据⑥）。
 * @property opacity 覆盖不透明度 = min(1, 石份/18×0.75 + 胶比×0.25)，钳到 [0,1]（判据③）。
 * @property flaking 是否起皮；胶比 < 0.15 时为 true（判据④）。
 */
data class Inkslate2State(
    val spec: Inkslate2Spec,
    val opacity: Float,
    val flaking: Boolean,
)

/** 事件封闭集合：设石份 / 设胶比 / 复位；钳制、起皮与幂等校验规则收口在 [Inkslate2Host]。 */
sealed interface Inkslate2Event {

    /** 设石粉份数；越界钳到 [0, 18]，计 clamped（判据①）。 */
    data class SetStone(val n: Int) : Inkslate2Event

    /** 设胶比；越界钳到 [0, 1]，计 clamped；NaN / ±Inf 落 Failed（判据②）。 */
    data class SetGlue(val v: Float) : Inkslate2Event

    /** 复位到未设石份态；累计统计不清零。 */
    data object Reset : Inkslate2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 起皮触发 / 同值幂等 / 被拒 / 非法输入。 */
enum class Inkslate2Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 石份或胶比越界被钳回区间。 */
    CLAMPED,

    /** 胶比 < 0.15，灰浆起皮。 */
    FLAKING,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / flaking）/ Empty（未设石份）/ Failed。 */
enum class Inkslate2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
