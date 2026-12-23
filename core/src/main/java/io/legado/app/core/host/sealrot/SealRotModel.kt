package io.legado.app.core.host.sealrot

/** 落章倾斜角包：纯 JVM 纯整数定点几何，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/**
 * 旋转输入。
 *
 * @property angle 倾斜角（度，整数）；合法区间 [-15, 15]，越界落 Failed。
 * @property width 印面宽（整数单位）；小于等于 0 落 Failed，大于上限夹紧。
 * @property height 印面高（整数单位）；小于等于 0 落 Failed，大于上限夹紧。
 */
data class RotInput(
    val angle: Int,
    val width: Int,
    val height: Int,
)

/**
 * 旋转后四角坐标（相对印面中心，整数单位）。
 *
 * @property x 横向坐标；右为正。
 * @property y 纵向坐标；下为正。
 */
data class Corner(
    val x: Int,
    val y: Int,
)

/**
 * 旋转装配结果（全部整数，禁 null）。
 *
 * @property angle 归一化后的倾斜角。
 * @property bboxWidth 旋转后外接框宽（整数单位）。
 * @property bboxHeight 旋转后外接框高（整数单位）。
 * @property corners 四角坐标，顺序：右下、左下、左上、右上。
 * @property cropNeeded 外接框超出原印面，是否需要裁切。
 */
data class RotResult(
    val angle: Int,
    val bboxWidth: Int,
    val bboxHeight: Int,
    val corners: List<Corner>,
    val cropNeeded: Boolean,
)

/** 事件封闭集合：调角、定框、复位；时间由事件携带，Host 不取系统时钟。 */
sealed interface RotEvent {

    /** 给定倾斜角做一次旋转装配；nowMs 为调用方传入的时间锚。 */
    data class Rotate(val angle: Int, val nowMs: Long) : RotEvent

    /** 下发印面宽高规格。 */
    data class Rect(val width: Int, val height: Int, val nowMs: Long) : RotEvent

    /** 复位：清空装配结果（累计统计不清零）。 */
    data object Reset : RotEvent
}

/** 处置标记：PLAIN 常规；CLAMPED 宽高越界夹紧；INVALID 入参非法；CROPPED 外接框超出需裁切；REJECTED Failed 态挡回。 */
enum class RotMark {
    PLAIN,
    CLAMPED,
    INVALID,
    CROPPED,
    REJECTED,
}

/** 宿主显式四态：Ready 常规旋转；Degraded 发生过夹紧；Empty 尚未装配；Failed 入参非法。 */
sealed interface RotStage {

    data object Ready : RotStage

    data object Degraded : RotStage

    data object Empty : RotStage

    data object Failed : RotStage
}
