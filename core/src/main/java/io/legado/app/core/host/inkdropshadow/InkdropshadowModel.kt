package io.legado.app.core.host.inkdropshadow

/**
 * 墨滴投影契约：气泡被点击时在纸面散开的墨滴阴影，按落点与扩散半径算椭圆投影，
 * 纯 JVM 内核，不持有 UI / 平台类型；本包与其他 host 子目录互不 import。
 */

/**
 * 单个墨滴投影（不可变，外部只读）。
 *
 * @property cx 落点横向归一坐标，钳到 [0, 1]（判据①）。
 * @property cy 落点纵向归一坐标，钳到 [0, 1]（判据①）。
 * @property rx 椭圆扩散半径，钳到 [0, 0.5]（判据①）。
 */
data class DropShadow(
    val cx: Float,
    val cy: Float,
    val rx: Float,
)

/**
 * 墨滴投影状态快照（不可变，外部只读）。
 *
 * @property shadows 当前存活投影清单，按 [DropShadow.cx] 稳定排序（判据⑤）。
 * @property opacity 当前墨色浓度，归一到 [0, 1]。
 */
data class DropshadowState(
    val shadows: List<DropShadow>,
    val opacity: Float,
)

/** 事件封闭集合：落点滴墨、浓度衰减、复位；迁移规则收口在 [InkdropshadowHost]。 */
sealed interface DropshadowEvent {
    /** 落点滴下一滴墨，记录落点坐标与扩散半径（判据①②⑤）。 */
    data class Drop(val cx: Float, val cy: Float, val rx: Float) : DropshadowEvent

    /** 墨色按衰减量变淡；delta ≤0 被拒（判据③），归 0 时清空投影（判据④）。 */
    data class Fade(val delta: Float) : DropshadowEvent

    /** 复位到无投影、满浓度态。 */
    data object Reset : DropshadowEvent
}

/** 处置标记：常规接受 / 越界钳制 / 最早投影消散 / 拒入 / 浓度归清空场 / 非法输入。 */
enum class DropshadowMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 落点或半径越界被钳回（判据①）。 */
    CLAMPED,

    /** 投影超上限，最早的一滴被挤散（判据②）。 */
    DISPLACED,

    /** 衰减量非正，事件被挡回（判据③）。 */
    REJECTED,

    /** 浓度归 0，投影清单清空（判据④）。 */
    CLEARED,

    /** 输入含非有限浮点，状态机进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded(有 clamped/displaced) / Empty(无投影) / Failed。 */
enum class DropshadowStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
