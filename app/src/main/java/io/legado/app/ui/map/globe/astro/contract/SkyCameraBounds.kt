package io.legado.app.ui.map.globe.astro.contract

/**
 * 附录 L · 星空相机边界 / 八态 / 性能阈值（纯 JVM，平台无关）。
 *
 * 〔相机边界〕相机距离放宽到 [MIN_DISTANCE] ～ [MAX_DISTANCE]（6.0→10.0 口径），
 * 越界夹紧，不允许穿透天球或缩成一点。
 *
 * 〔八态〕星 / 宿 / 卡片交互的八个视觉态：普通、选中、悬停、禁用、高亮、按压、遮罩、降级；
 * 渲染层按态取配色与动效，不散落 if 分支。
 *
 * 〔bench 阈值〕投影 700 星 <4ms、单帧 <16ms、双视图切换 <24ms、点选 <5ms；
 * 阈值单源登记，性能测试与宿主自检只引用本表。
 */
object SkyCameraBounds {

    /** 相机最近距离（下界 6.0）。 */
    const val MIN_DISTANCE: Double = 6.0

    /** 相机最远距离（上界 10.0）。 */
    const val MAX_DISTANCE: Double = 10.0

    /** 距离夹紧到 [MIN_DISTANCE, MAX_DISTANCE]；非法负值按下界收口。 */
    fun clamp(distance: Double): Double = distance.coerceIn(MIN_DISTANCE, MAX_DISTANCE)
}

/** 星 / 宿 / 卡片交互八态。 */
enum class SkyState {
    /** 普通。 */
    NORMAL,

    /** 选中。 */
    SELECTED,

    /** 悬停。 */
    HOVER,

    /** 禁用。 */
    DISABLED,

    /** 高亮。 */
    HIGHLIGHTED,

    /** 按压。 */
    PRESSED,

    /** 遮罩（被其他浮层盖住）。 */
    MASKED,

    /** 降级（低算力 / 兜底档）。 */
    DEGRADED,
}

/** 性能 bench 阈值单源表（毫秒 / 数量）。 */
object SkyBench {

    /** 单次投影星数上限（700）。 */
    const val PROJECTION_STARS: Int = 700

    /** 投影 700 星耗时上限（ms）。 */
    const val PROJECTION_MS: Long = 4L

    /** 单帧渲染耗时上限（ms，60fps 帧预算）。 */
    const val FRAME_MS: Long = 16L

    /** 双视图切换耗时上限（ms）。 */
    const val DUAL_VIEW_SWITCH_MS: Long = 24L

    /** 点选命中耗时上限（ms）。 */
    const val PICK_MS: Long = 5L
}
