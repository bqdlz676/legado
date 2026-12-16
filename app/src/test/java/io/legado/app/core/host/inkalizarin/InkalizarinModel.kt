package io.legado.app.core.host.inkalizarin

/**
 * 茜素红（alizarin）四态：Ready 染深正常；Degraded 有钳制或泛紫；
 * Empty 尚未设茜根；Failed 内部异常预留路径，纯 JVM 输入路径不会发出。
 */
enum class AlizarinStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 事件回执标记：OK 正常通过；CLAMPED 茜根浓度或明矾量被钳制；
 * PURPLING 明矾过量判定泛紫；IDEMPOTENT 重复提交同一规格；FAILED 输入非有限值兜底。
 */
enum class AlizarinMark {

    OK,
    CLAMPED,
    PURPLING,
    IDEMPOTENT,
    FAILED,
}

/**
 * 茜素红规格：茜根强度与明矾媒染比例。
 *
 * @param rootStrength 茜根浓度，有效区间 [0, 1]
 * @param alumRatio 明矾媒染量，有效区间 [0, 1]
 */
data class AlizarinSpec(
    val rootStrength: Float,
    val alumRatio: Float,
)

/**
 * 茜素红只读状态：当前规格、牢度、是否泛紫。
 *
 * @param spec 当前规格
 * @param fastness 深红牢度，区间 [0, 1]，越大越牢
 * @param purpling 明矾过量（大于 0.75）判定为泛紫
 */
data class AlizarinState(
    val spec: AlizarinSpec,
    val fastness: Float,
    val purpling: Boolean,
)

/**
 * 茜素红状态机输入事件封闭集合。
 *
 * 视觉层只把染坊操作翻译成这些事件；钳制与泛紫规则全部收口在
 * [InkalizarinHost]，外部不得就地改快照。
 */
sealed interface AlizarinEvent {

    /** 设定茜根浓度。 */
    data class SetRoot(
        val v: Float,
    ) : AlizarinEvent

    /** 设定明矾媒染比例。 */
    data class SetAlum(
        val v: Float,
    ) : AlizarinEvent

    /** 复位：回到未设茜根的初始态；累计统计不清零。 */
    data object Reset : AlizarinEvent
}
