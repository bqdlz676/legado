package io.legado.app.core.host.brightcurve

/**
 * 夜间护眼亮度曲线纯数据模型（纯 JVM 整数计算，不做渲染、不碰系统设置）。
 *
 * 本包收口：壳层下发 0–100 环境亮度与曲线参数，本包按整数分段线性换算屏幕亮度，
 * 暗端抬升保底防全黑，越界钳位。不持有平台类型，事件、标记、状态独立声明，不引用其他 host 包。
 */

/**
 * 曲线参数（整数口径，全部非负）。
 *
 * @property floorBoost 暗端保底亮度，合法域 [0, 15]；环境亮度为 0 时屏幕亮度钉在此值。
 * @property knee 暗段拐点，合法域 [5, 60]；拐点以下走暗段抬升，以上走亮段直通。
 */
data class CurveParams(
    val floorBoost: Int,
    val knee: Int,
)

/**
 * 曲线输出快照（不可变，外部只读）。
 *
 * @property ambient 环境亮度原值，合法域 [0, 100]。
 * @property floorBoost 当前暗端保底亮度。
 * @property knee 当前暗段拐点。
 * @property screen 换算后的屏幕亮度，合法域 [0, 100]。
 * @property boosted 是否处于暗端抬升区（屏幕亮度被抬到环境亮度之上）。
 */
data class CurveState(
    val ambient: Int,
    val floorBoost: Int,
    val knee: Int,
    val screen: Int,
    val boosted: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [BrightcurveHost]。 */
sealed interface BrightcurveEvent {

    /** 下发环境亮度（0–100）。 */
    data class SetAmbient(val ambient: Int) : BrightcurveEvent

    /** 下发曲线参数：暗端保底与拐点。 */
    data class SetParams(val floorBoost: Int, val knee: Int) : BrightcurveEvent

    /** 复位到未初始化态。 */
    data object Reset : BrightcurveEvent
}

/** 本包内收口标记：常规 / 被拒 / 非法 / 越界钳制 / 暗端抬升生效。 */
enum class BrightcurveMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入（参数越界或保底不小于拐点），状态不变并进 Failed。 */
    INVALID,

    /** 环境亮度越界被钳在合法域内。 */
    CLAMPED,

    /** 暗段抬升生效，屏幕亮度高于环境亮度。 */
    BOOSTED,
}

/** 宿主四态：Ready / Degraded（钳制）/ Empty（未设环境亮度）/ Failed（携带 reason）。 */
sealed interface BrightcurveStage {

    data object Ready : BrightcurveStage

    data object Degraded : BrightcurveStage

    data object Empty : BrightcurveStage

    data object Failed : BrightcurveStage
}
