package io.legado.app.core.host.readingchartarium

/**
 * 典籍厅（chartarium）四态：Ready 翻检正常；Degraded 有钳制或堆压；
 * Empty 尚未设架列；Failed 内部异常预留路径，纯 JVM 输入路径不会发出。
 */
enum class ChartariumStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 事件回执标记：OK 正常通过；CLAMPED 架列或阅案位被钳制；
 * PILED 阅案位不足判定堆压；IDEMPOTENT 重复提交同一规格；FAILED 输入异常兜底预留。
 */
enum class ChartariumMark {

    OK,
    CLAMPED,
    PILED,
    IDEMPOTENT,
    FAILED,
}

/**
 * 典籍厅规格：架列数与阅案位。
 *
 * @param shelfRows 架列数，有效区间 [1, 80]
 * @param readingSlots 阅案位，有效区间 [0, 30]
 */
data class ChartariumSpec(
    val shelfRows: Int,
    val readingSlots: Int,
)

/**
 * 典籍厅只读状态：当前规格、翻检效率、是否堆压。
 *
 * @param spec 当前规格
 * @param efficiency 翻检效率，区间 [0, 1]，越大越顺
 * @param piled 阅案位少于架列数四分之一判定为堆压
 */
data class ChartariumState(
    val spec: ChartariumSpec,
    val efficiency: Float,
    val piled: Boolean,
)

/**
 * 典籍厅状态机输入事件封闭集合。
 *
 * 视觉层只把书厅操作翻译成这些事件；钳制与堆压规则全部收口在
 * [ReadingchartariumHost]，外部不得就地改快照。
 */
sealed interface ChartariumEvent {

    /** 设定架列数。 */
    data class SetRows(
        val n: Int,
    ) : ChartariumEvent

    /** 设定阅案位数。 */
    data class SetSlots(
        val k: Int,
    ) : ChartariumEvent

    /** 复位：回到未设架列的初始态；累计统计不清零。 */
    data object Reset : ChartariumEvent
}
