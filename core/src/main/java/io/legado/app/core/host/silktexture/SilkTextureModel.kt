package io.legado.app.core.host.silktexture

/**
 * 绢帛纹理纯数据模型（东方美学·绢帛军图；数值保守，省电不糊屏）。
 *
 * 本包把颗粒尺度 / 织纹角度 / 不透明度的归一化、DPI 分档与无缝平铺块数收口在纯 JVM
 * 状态快照；不持有 UI / 平台类型，独立声明事件、标记与状态枚举，不引用其他 host 包。
 */

/**
 * 绢帛规格（不可变，外部只读）。
 *
 * @property grainScale 颗粒尺度，钳到 [0.5, 4.0]（判据①）。
 * @property weaveAngleDeg 织纹角度，归一到 (-180, 180]（判据②）。
 * @property opacity 纹理不透明度，钳到 [0.02, 0.35]（判据①）。
 * @property seed 随机种子；种子变更不改 tileCount，纹理可复现（判据⑤）。
 */
data class SilkSpec(
    val grainScale: Float,
    val weaveAngleDeg: Float,
    val opacity: Float,
    val seed: Int,
)

/**
 * 绢帛状态快照（不可变，外部只读）。
 *
 * @property spec 归一化之后的规格。
 * @property dpiBucket DPI 分档：1（<240）/ 2（240–480）/ 3（>480）。
 * @property tileCount 平铺块数，与 dpiBucket 一一对应，保证纹理平铺无缝（判据④）。
 */
data class SilkState(
    val spec: SilkSpec,
    val dpiBucket: Int,
    val tileCount: Int,
)

/** 事件封闭集合：纹理侧发动作，归一与分档规则收口在 [SilkTextureHost]。 */
sealed interface SilkTextureEvent {
    /** 设规格；颗粒 / 不透明度越界钳制，角度越界取模归一（判据①②）。 */
    data class SetSpec(val spec: SilkSpec) : SilkTextureEvent

    /** 设 DPI；非法 dpi（≤0）按 2 档计 invalid（判据③）。 */
    data class SetDpi(val dpi: Int) : SilkTextureEvent

    /** 复位到未设规格态。 */
    data object Reset : SilkTextureEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 角度归一 / 非法 DPI / 空态拒入。 */
enum class SilkMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 颗粒或不透明度越界被钳回。 */
    CLAMPED,

    /** 织纹角度越界被取模归一。 */
    NORMALIZED,

    /** DPI 非法（≤0），按 2 档兜底。 */
    INVALID,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 clamped / normalized / invalid）/ Empty（未设规格）/ Failed。 */
enum class SilkStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
