package io.legado.app.core.host.wavemeter

/** 帧预算核算模型：纯 JVM 纯数据，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/**
 * 核算快照：[frames] 已喂入的帧间隔条数；[dropped] 超预算的掉帧条数；
 * [maxIntervalMs] 历史最大帧间隔（毫秒，无数据为 0）；[overBudget] 是否出现过超预算；
 * [configured] 表示预算阈值已定义。
 */
data class MeterState(
    val frames: Int,
    val dropped: Int,
    val maxIntervalMs: Long,
    val overBudget: Boolean,
    val configured: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [WavemeterHost]。 */
sealed interface MeterEvent {
    /** 定义单帧预算阈值（毫秒）；必须 > 0，否则落 Failed。 */
    data class Define(val budgetMs: Long) : MeterEvent

    /** 喂入一帧间隔 [intervalMs]（毫秒）；负值落 Failed。nowMs 仅作入参，不读系统钟。 */
    data class Feed(val intervalMs: Long, val nowMs: Long) : MeterEvent

    /** 收口核算：无数据时保持 Empty。 */
    data class Close(val nowMs: Long) : MeterEvent

    /** 复位：清空累计帧记录（统计计数不清零）。 */
    data object Reset : MeterEvent
}

/** 本包内收口标记：PLAIN 常规；OVER 本帧超预算；DROPPED 计入掉帧；INVALID 参数非法；OFF 预算未定义；EMPTY 尚无数据。 */
enum class MeterMark {
    PLAIN,
    OVER,
    DROPPED,
    INVALID,
    OFF,
    EMPTY,
}

/** 宿主显式四态：[Ready] 常规；[Degraded] 出现过超预算；[Empty] 预算未定义或尚无数据；[Failed] 参数非法。 */
sealed interface MeterStage {

    data object Ready : MeterStage

    data object Degraded : MeterStage

    data object Empty : MeterStage

    data object Failed : MeterStage
}
