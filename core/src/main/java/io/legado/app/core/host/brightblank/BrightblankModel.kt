package io.legado.app.core.host.brightblank

/**
 * 亮度空态识别纯数据模型（纯 JVM，不做渲染、不碰系统时钟）。
 *
 * 本包收口：环境光未知 / 曲线参数非法 / 时刻缺失三种空态，识别类别后给文案键与建议默认值；
 * 多源同时缺失视为信号矛盾，降级标记但仍按优先级首项给建议。不引用其他 host 包。
 */

/** 空态类别：环境光未知 / 参数非法 / 时刻缺失 / 非空态。 */
enum class BlankKind {

    AmbientUnknown,

    ParamsInvalid,

    ScheduleMissing,

    None,
}

/**
 * 探测输入。
 *
 * @param ambientKnown 环境光读数是否已知。
 * @param paramsValid 曲线参数是否合法。
 * @param scheduleKnown 日出日落日程是否已知。
 * @param nowMs 调用方给定的时间基准，宿主不自取时钟。
 */
data class BlankProbe(
    val ambientKnown: Boolean,
    val paramsValid: Boolean,
    val scheduleKnown: Boolean,
    val nowMs: Long,
)

/**
 * 空态只读快照。
 *
 * @property kind 识别出的空态类别；None 表示非空态。
 * @property copyKey 文案键；非空态为空串。
 * @property suggestedAmbient 建议填入的默认环境亮度；非空态为 0。
 * @property suggestedFloorBoost 建议填入的暗端保底；非空态为 0。
 * @property suggestedKnee 建议填入的拐点；非空态为 0。
 * @property suggestedSunrise 建议填入的日出分钟数；非空态为 0。
 * @property suggestedSunset 建议填入的日落分钟数；非空态为 0。
 * @property blank 是否落入三种空态之一。
 */
data class BlankState(
    val kind: BlankKind,
    val copyKey: String,
    val suggestedAmbient: Int,
    val suggestedFloorBoost: Int,
    val suggestedKnee: Int,
    val suggestedSunrise: Int,
    val suggestedSunset: Int,
    val blank: Boolean,
)

/** 事件封闭集合。 */
sealed interface BrightblankEvent {

    /** 提交一次空态探测。 */
    data class Probe(val probe: BlankProbe) : BrightblankEvent

    /** 复位：回到基线空态；累计统计不清零。 */
    data object Reset : BrightblankEvent
}

/** 判定标记：Ok 干净；Degraded 多源同时缺失；Invalid 时间基准非法；EmptySource 命中空态。 */
enum class BrightblankMark {

    Ok,

    Degraded,

    Invalid,

    EmptySource,
}

/** 宿主四态：Ready 非空态就绪；Degraded 信号矛盾；Empty 命中空态；Failed 全非法。 */
sealed interface BrightblankStage {

    data object Ready : BrightblankStage

    data object Degraded : BrightblankStage

    data object Empty : BrightblankStage

    data object Failed : BrightblankStage
}

/** 文案键常量：视觉层按键取本地化文案，测试按键断言。 */
object BlankCopyKeys {

    /** 环境光读数未知。 */
    const val AmbientUnknown: String = "bright.blank.ambient_unknown"

    /** 曲线参数非法。 */
    const val ParamsInvalid: String = "bright.blank.params_invalid"

    /** 日出日落时刻缺失。 */
    const val ScheduleMissing: String = "bright.blank.schedule_missing"
}
