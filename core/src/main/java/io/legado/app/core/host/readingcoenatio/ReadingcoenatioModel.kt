package io.legado.app.core.host.readingcoenatio

/**
 * 共读厅（coenatio）四态：Ready 共读顺畅；Degraded 有钳制或抢读；
 * Empty 尚未设席数；Failed 内部异常预留路径，纯 JVM 输入路径不会发出。
 */
enum class CoenatioStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 事件回执标记：OK 正常通过；CLAMPED 席数或节拍被钳制；
 * JOSTLING 节拍过短判定抢读；IDEMPOTENT 重复提交同一配置；FAILED 输入非有限值兜底。
 */
enum class CoenatioMark {

    OK,
    CLAMPED,
    JOSTLING,
    IDEMPOTENT,
    FAILED,
}

/**
 * 共读厅配置：共读席数与轮读节拍。
 *
 * @param readers 共读席数，有效区间 [2, 24]
 * @param beatInterval 轮读节拍（秒），有效区间 [1, 30]
 */
data class CoenatioSpec(
    val readers: Int,
    val beatInterval: Int,
)

/**
 * 共读厅只读状态：当前配置、顺畅度、是否抢读。
 *
 * @param spec 当前配置
 * @param smoothness 共读顺畅度，区间 [0, 1]，越大越顺畅
 * @param jostling 节拍小于 3 判定抢读
 */
data class CoenatioState(
    val spec: CoenatioSpec,
    val smoothness: Float,
    val jostling: Boolean,
)

/**
 * 共读厅状态机输入事件封闭集合。
 *
 * 视觉层只把共读操作翻译成这些事件；钳制与抢读规则全部收口在
 * [ReadingcoenatioHost]，外部不得就地改快照。
 */
sealed interface CoenatioEvent {

    /** 设定共读席数。 */
    data class SetReaders(
        val n: Int,
    ) : CoenatioEvent

    /** 设定轮读节拍（秒）。 */
    data class SetBeat(
        val k: Int,
    ) : CoenatioEvent

    /** 复位：回到未设席数的初始态；累计统计不清零。 */
    data object Reset : CoenatioEvent
}
