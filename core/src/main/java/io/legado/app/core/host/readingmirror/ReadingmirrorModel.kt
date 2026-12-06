package io.legado.app.core.host.readingmirror

/**
 * 阅读镜双镜视图纯数据模型（为什么这样做：把页距、字号钳制与左右镜位可见性收口成不可变
 * 快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 阅读镜规格（不可变，外部只读）。
 *
 * @property pageGap 左右两镜对照的页距，钳到 [1, 5]（判据①）；未设页距时为 0。
 * @property fontSizeSp 字号 sp，钳到 [12, 32]（判据②）；未设字号时为 0。
 */
data class MirrorSpec(
    val pageGap: Int,
    val fontSizeSp: Float,
)

/**
 * 阅读镜状态快照（不可变，外部只读）。
 *
 * @property spec 当前钳制后的规格。
 * @property leftVisible 左镜是否可见；字号 ≥ 20 时隐藏（判据③）。
 * @property rightVisible 右镜是否可见；未设页距时两镜皆不可见（判据⑤）。
 */
data class MirrorState(
    val spec: MirrorSpec,
    val leftVisible: Boolean,
    val rightVisible: Boolean,
)

/** 事件封闭集合：阅读侧发动作，钳制与可见性规则收口在 [ReadingmirrorHost]。 */
sealed interface ReadingmirrorEvent {

    /** 设页距；0 或负值被拒（判据④），其余钳到 [1, 5]（判据①）。 */
    data class SetGap(val n: Int) : ReadingmirrorEvent

    /** 设字号 sp；钳到 [12, 32]，≥ 20 时左镜隐藏（判据②③）。 */
    data class SetFontSize(val v: Float) : ReadingmirrorEvent

    /** 复位到未设页距态；累计统计不清零。 */
    data object Reset : ReadingmirrorEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 左镜隐藏 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingmirrorMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 页距 / 字号越界被钳回。 */
    CLAMPED,

    /** 字号 ≥ 20，左镜让位隐藏。 */
    HIDDEN,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / hidden）/ Empty（未设页距）/ Failed。 */
enum class ReadingmirrorStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
