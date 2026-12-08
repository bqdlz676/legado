package io.legado.app.core.host.sealstamp

/** 落章进度与印面尺寸包：纯 JVM 纯整数几何与色彩参数，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/**
 * 落章输入。
 *
 * @property progress 落章进度 0–1000；越界落 Failed。
 * @property side 印面边长（整数单位）；合法区间 [16, 96]，越界夹紧并记 Degraded；小于 0 落 Failed。
 * @property inkWet 初始墨量 0–1000；越界夹紧并记 Degraded。
 */
data class StampInput(
    val progress: Int,
    val side: Int,
    val inkWet: Int,
)

/**
 * 压印结果（全部整数，禁 null）。
 *
 * @property areaRatio 当前压印面积比例 0–1000。
 * @property inkDensity 墨色浓度 0–1000。
 * @property pressedArea 已压印面积（单位平方，整数）。
 * @property completed 是否完成落章：进度达到 1000 为 true。
 */
data class StampResult(
    val areaRatio: Int,
    val inkDensity: Int,
    val pressedArea: Int,
    val completed: Boolean,
)

/** 事件封闭集合：进度推进、规格下发、复位；时间由事件携带，Host 不取系统时钟。 */
sealed interface StampEvent {

    /** 推进落章进度；nowMs 为调用方传入的时间锚，Host 不读钟、不做 IO。 */
    data class Stamp(val progress: Int, val nowMs: Long) : StampEvent

    /** 下发印面规格：边长与初始墨量。 */
    data class Spec(val side: Int, val inkWet: Int, val nowMs: Long) : StampEvent

    /** 复位：清空当前压印结果（累计统计不清零）。 */
    data object Reset : StampEvent
}

/** 处置标记：PLAIN 常规；CLAMPED 越界夹紧；INVALID 入参非法；COMPLETED 落章完成；SATURATED 浓度封顶；REJECTED Failed 态挡回。 */
enum class StampMark {
    PLAIN,
    CLAMPED,
    INVALID,
    COMPLETED,
    SATURATED,
    REJECTED,
}

/** 宿主显式四态：Ready 常规压印；Degraded 发生过夹紧或封顶；Empty 尚未落章；Failed 入参非法。 */
sealed interface StampStage {

    data object Ready : StampStage

    data object Degraded : StampStage

    data object Empty : StampStage

    data object Failed : StampStage
}
