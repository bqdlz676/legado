package io.legado.app.core.host.shelftriglyph4

/**
 * 三竖槽饰（triglyph）纯数据模型（为什么这样做：把槽数、槽宽与折算出的节奏感 / 是否拥挤收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 三竖槽饰规格（不可变，外部只读）。
 *
 * @property grooves 槽数，钳到 [2, 6]，越界计 clamped（判据①）。
 * @property glyphMm 槽宽（毫米），钳到 [30, 140]，越界计 clamped（判据②）。
 */
data class Triglyph4Spec(
    val grooves: Int,
    val glyphMm: Int,
)

/**
 * 三竖槽饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property rhythm 节奏感 = 槽数/6×0.4 + 槽宽/140×0.6，取 min(1) 后钳到 [0,1]（判据③）。
 * @property crowded 是否拥挤；槽数 > 5 时 crowded=true，计 crowded（判据④）。
 */
data class Triglyph4State(
    val spec: Triglyph4Spec,
    val rhythm: Float,
    val crowded: Boolean,
)

/** 事件封闭集合：槽饰侧发动作，钳制、拥挤与幂等校验规则收口在 [Shelftriglyph4Host]。 */
sealed interface Shelftriglyph4Event {

    /** 设槽数；钳到 [2, 6]，越界计 clamped（判据①）。 */
    data class SetGrooves(val n: Int) : Shelftriglyph4Event

    /** 设槽宽（毫米）；钳到 [30, 140]，越界计 clamped（判据②）。 */
    data class SetGlyph(val mm: Int) : Shelftriglyph4Event

    /** 复位到未设槽数态；累计统计不清零。 */
    data object Reset : Shelftriglyph4Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 拥挤 / 同值幂等 / 被拒 / 非法输入。 */
enum class Shelftriglyph4Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 槽数或槽宽越界被钳回区间。 */
    CLAMPED,

    /** 槽数 > 5，竖槽排布拥挤。 */
    CROWDED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设槽数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参为 Int，分支契约对齐保留，运行期不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / crowded）/ Empty（未设槽数）/ Failed。 */
enum class Shelftriglyph4Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
