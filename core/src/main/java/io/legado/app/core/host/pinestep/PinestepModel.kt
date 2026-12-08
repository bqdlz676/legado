package io.legado.app.core.host.pinestep

/**
 * 松族年轮阶段模型：按年轮宽度序列把历年生长切成 N 个阶段，给阶段边界与落段判定。
 *
 * 为什么按累计宽度均分而不是按环数均分：年轮宽窄本身就是生长量，旱年窄轮、丰年宽轮，
 * 按累计生长量切段才能让每个阶段承载相近的生长量；等宽边界的归属方向在本层写死，不随调用方变。
 * 纯 JVM 纯数据，不碰平台类型、不做 IO。
 */

/**
 * 阶段归因：READY 切分正常；EMPTY_SEQUENCE 年轮序列为空；TOTAL_ZERO 累计宽度为零；
 * INVALID 入参非法（负值/NaN 宽度、阶段数越界、查询环越界）。
 */
enum class StepReason {
    READY,
    EMPTY_SEQUENCE,
    TOTAL_ZERO,
    INVALID,
}

/**
 * 阶段切分结论（全部字段不可变，禁 null 兜底）。
 *
 * @property reason 归因。
 * @property messageKey 文案键；adviceKey 建议键。
 * @property resolved 是否可正常落阶段描述。
 * @property stageCount 目标阶段数（入参原值）。
 * @property ringCount 年轮条数（入参原值）。
 * @property totalWidth 累计年轮总宽。
 * @property boundaries 各阶段累计宽度切点，首项 0、末项 totalWidth，长度 stageCount+1。
 * @property ringCuts 切点对应的环下标，与 [boundaries] 一一对应；阶段 k 覆盖环 [ringCuts[k], ringCuts[k+1])。
 * @property ringsPerStage 各阶段所含环数。
 * @property assignedStage 查询环落定的阶段下标（0 起）；无有效查询为 -1。
 * @property queryRingIndex 查询环下标；越界或未查询为 -1。
 * @property queryCumWidth 查询环起始处的累计宽度。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val stageCount: Int,
    val ringCount: Int,
    val totalWidth: Double,
    val boundaries: List<Double>,
    val ringCuts: List<Int>,
    val ringsPerStage: List<Int>,
    val assignedStage: Int,
    val queryRingIndex: Int,
    val queryCumWidth: Double,
)

/** 事件封闭集合：壳层发动作，阶段规则收口在 [PinestepHost]。 */
sealed interface StepEvent {

    /** 按宽度序列切阶段并判定查询环归属；非法入参落 Failed，空/零宽落 Empty。 */
    data class Inspect(
        val widths: List<Double>,
        val stageCount: Int,
        val queryRingIndex: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空阶段结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 正常；EMPTY_SEQUENCE 序列为空；TOTAL_ZERO 总宽为零；INVALID 非法。 */
enum class StepMark {
    READY,
    EMPTY_SEQUENCE,
    TOTAL_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 零宽可出空阶段；Empty 空序列；Failed 非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
