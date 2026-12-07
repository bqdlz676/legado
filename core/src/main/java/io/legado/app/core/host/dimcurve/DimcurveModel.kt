package io.legado.app.core.host.dimcurve

/**
 * 夜间护眼亮度曲线纯数据模型（纯 JVM，不碰 WindowManager）。
 *
 * 本包解决的问题：壳层下发 0–100 的线性滑块值，本包收口它到感知亮度曲线上的
 * 实际不透明度，并给出对比度保底值；曲线形状、保底偏置与越界钳制规则全部封在
 * [DimcurveHost]。不持有平台类型，独立声明事件、标记与状态枚举，不引用其他 host 包。
 */

/** 感知曲线形状：线性直通 / 二次压暗 / 三次深压。 */
enum class CurveShape {
    LINEAR,
    QUADRATIC,
    CUBIC,
}

/**
 * 曲线输出快照（不可变，外部只读）。
 *
 * @property slider 滑块原值，合法域 [0, 100]。
 * @property shape 当前感知曲线形状。
 * @property opacity 实际不透明度，合法域 [0, 1]。
 * @property contrastFloor 对比度保底值，合法域 [MIN_FLOOR, 1]。
 */
data class CurveState(
    val slider: Int,
    val shape: CurveShape,
    val opacity: Float,
    val contrastFloor: Float,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [DimcurveHost]。 */
sealed interface DimcurveEvent {
    /** 下发滑块值（0–100）。 */
    data class SetSlider(val value: Int) : DimcurveEvent

    /** 切换感知曲线形状。 */
    data class SetShape(val shape: CurveShape) : DimcurveEvent

    /** 下发对比度保底偏置，合法域 [0, 0.30]。 */
    data class SetFloorBias(val bias: Float) : DimcurveEvent

    /** 复位到未初始化态。 */
    data object Reset : DimcurveEvent
}

/** 本包内收口标记：常规 / 被拒 / 非法 / 越界钳制 / 保底锁定 / 切形。 */
enum class DimcurveMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入（非有限浮点等），状态不变并进 Failed。 */
    INVALID,

    /** 滑块或偏置越界被钳在合法域内。 */
    CLAMPED,

    /** 低滑区间保底被钉在最小保底值。 */
    FLOORHOLD,

    /** 切换了曲线形状。 */
    SHAPED,
}

/** 宿主四态：Ready / Degraded（钳制或保底锁定）/ Empty（未设滑块）/ Failed（携带 reason）。 */
enum class DimcurveStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
