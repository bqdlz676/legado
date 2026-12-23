package io.legado.app.core.host.wavetrace

/** 翻页轨迹采样模型：纯 JVM 纯数据，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/** 轨迹上的一个采样点（画布坐标，纯 Double，不碰 Canvas）。 */
data class TracePoint(
    val x: Double,
    val y: Double,
)

/**
 * 轨迹快照：[x]/[y] 为当前采样位置；[curvature] 为当前帧相对弦线的法向偏移（弧度挠度，带符号）；
 * [configured] 表示起止轨迹已定义。
 */
data class TraceState(
    val x: Double,
    val y: Double,
    val curvature: Double,
    val configured: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [WavetraceHost]。 */
sealed interface TraceEvent {
    /** 定义起止点与弓高（bend 为中点法向挠度，带符号）；非有限值落 Failed。 */
    data class Define(
        val startX: Double,
        val startY: Double,
        val endX: Double,
        val endY: Double,
        val bend: Double,
    ) : TraceEvent

    /** 按时间比例 [ratio] ∈ [0,1] 取样；越界夹紧并记 Degraded。nowMs 仅作入参，不读系统钟。 */
    data class Sample(val ratio: Double, val nowMs: Long) : TraceEvent

    /** 复位：清空轨迹（累计统计不清零）。 */
    data object Reset : TraceEvent
}

/** 本包内收口标记：PLAIN 常规；ENDPOINT 落在起止端；MID 落在中段；CLAMPED 比例越界夹紧；INVALID 参数非法；OFF 轨迹未定义。 */
enum class TraceMark {
    PLAIN,
    ENDPOINT,
    MID,
    CLAMPED,
    INVALID,
    OFF,
}

/** 宿主显式四态：[Ready] 常规；[Degraded] 发生过比例越界夹紧；[Empty] 轨迹未定义；[Failed] 参数非法。 */
sealed interface TraceStage {

    data object Ready : TraceStage

    data object Degraded : TraceStage

    data object Empty : TraceStage

    data object Failed : TraceStage
}
