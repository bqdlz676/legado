package io.legado.app.core.host.inkgallnut

/**
 * 五倍子墨纯数据模型（为什么这样做：把倍子量与铁盐比折算成墨色沉着度与是否泛红的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有砚台 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 五倍子墨规格（不可变，外部只读）。
 *
 * @property gallNutG 倍子量（克），钳到 [0, 60]（判据①）。
 * @property ironSaltRatio 铁盐比，钳到 [0, 1]（判据②）。
 */
data class GallnutSpec(
    val gallNutG: Float,
    val ironSaltRatio: Float,
)

/**
 * 五倍子墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前五倍子墨规格；未设倍子时倍子量恒 0、铁盐比恒 0（判据⑥ Empty 口径）。
 * @property blackness 墨色沉着度，按判据③折算并钳到 [0, 1]。
 * @property reddish 铁盐比 > 0.85 且倍子量 < 20 判为泛红（判据④）。
 */
data class GallnutState(
    val spec: GallnutSpec,
    val blackness: Float,
    val reddish: Boolean,
)

/** 事件封闭集合：五倍子墨发动作，倍子量 / 铁盐比规则收口在 [InkgallnutHost]。 */
sealed interface InkgallnutEvent {

    /** 设倍子量（克）；越界钳到 [0, 60]，连续同倍同铁幂等（判据①⑤）。 */
    data class SetGallnut(val g: Float) : InkgallnutEvent

    /** 设铁盐比；越界钳到 [0, 1]，连续同铁同倍幂等（判据②⑤）。 */
    data class SetIron(val r: Float) : InkgallnutEvent

    /** 复位到未设倍子态；累计统计不清零。 */
    data object Reset : InkgallnutEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 泛红 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkgallnutMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 倍子量或铁盐比越界被钳回区间。 */
    CLAMPED,

    /** 铁盐比 > 0.85 且倍子量 < 20，判为泛红。 */
    REDDISH,

    /** 连续同倍同铁，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / reddish）/ Empty（未设倍子）/ Failed。 */
enum class InkgallnutStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
