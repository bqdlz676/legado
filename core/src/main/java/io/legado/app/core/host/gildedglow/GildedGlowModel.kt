package io.legado.app.core.host.gildedglow

/**
 * 暖金辉光纯数据模型（东方美学·暖金辉光；数值保守，省电不糊屏）。
 *
 * 本包把辉光规格钳制、触发与线性衰减、模式忽略、同时刻防抖、单调不回升收口在纯 JVM
 * 状态快照；不持有 UI / 平台类型，独立声明事件、标记与状态枚举，不引用其他 host 包。
 * 时间戳由事件携带（[Trigger.atMs] / [Decay.nowMs]），Host 不取系统时钟。
 */

/** 辉光作用模式：外缘 / 内缘 / 关闭（判据③）。 */
enum class GlowMode {
    /** 外缘辉光。 */
    OUTER,

    /** 内缘辉光。 */
    INNER,

    /** 关闭：触发不生效，计 ignored。 */
    NONE,
}

/**
 * 辉光规格（不可变，外部只读）。
 *
 * @property intensity 辉光强度，钳到 [0, 1]（判据①）。
 * @property radiusDp 辉光半径 dp，钳到 [0, 48]（判据①）。
 * @property hueShift 色相偏移角度，钳到 [-30, 30]（判据①）。
 */
data class GlowSpec(
    val intensity: Float,
    val radiusDp: Float,
    val hueShift: Float,
)

/**
 * 辉光状态快照（不可变，外部只读）。
 *
 * @property spec 钳制之后的规格。
 * @property mode 当前模式名（OUTER / INNER / NONE），与 [GlowMode.name] 逐字一致。
 * @property activeMs 距触发经过的毫秒数；刚触发为 0，衰减完毕归 0。
 */
data class GlowState(
    val spec: GlowSpec,
    val mode: String,
    val activeMs: Long,
)

/** 事件封闭集合：辉光侧发动作，衰减与防抖规则收口在 [GildedGlowHost]。 */
sealed interface GildedGlowEvent {
    /** 设规格；三个分量越界钳制并计 clamped（判据①）。 */
    data class SetSpec(val spec: GlowSpec) : GildedGlowEvent

    /** 触发辉光；记录 atMs 并置 activeMs=0（判据②）。 */
    data class Trigger(val atMs: Long) : GildedGlowEvent

    /** 按经过时间线性衰减；衰减完清 atMs 计 faded（判据②）。 */
    data class Decay(val nowMs: Long) : GildedGlowEvent

    /** 设模式；未知名拒入，保持原模式（判据③）。 */
    data class SetMode(val mode: String) : GildedGlowEvent

    /** 复位到未触发态。 */
    data object Reset : GildedGlowEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 模式忽略 / 同时刻防抖 / 衰减完毕 / 拒入 / 非法模式。 */
enum class GlowMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 规格分量越界被钳回。 */
    CLAMPED,

    /** NONE 模式下触发不生效。 */
    IGNORED,

    /** 同时刻或更早的重复触发被防抖，保留更晚时间戳。 */
    DEBOUNCED,

    /** 衰减到 0，atMs 已清。 */
    FADED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 模式名解析失败，保持原模式。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / ignored）/ Empty（未触发）/ Failed（携带 reason）。 */
enum class GlowStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
