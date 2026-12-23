package io.legado.app.core.host.reliefblank

/**
 * 凹版压印·空态模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的状态、事件与处置标记，不引用其他 host 包）。
 *
 * 口径：线宽为 0、压深非法、点径为 0 三种空态分别给出文案键与建议；
 * 负参与压深负值按非法拒收，不用 null 兜底。
 */

/** 空态类别：无空态 / 线宽为 0 / 压深非法 / 点径为 0 / 参数非法。 */
enum class BlankKind {
    None,
    LineZero,
    DepthInvalid,
    DotZero,
    Invalid,
}

/**
 * 空态只读快照。
 *
 * @property lineWidth 入参原始线宽。
 * @property pressDepth 入参原始压深。
 * @property dotDiameter 入参原始点径。
 * @property kind 命中的空态类别。
 * @property copyKey 文案键；无空态时为空串。
 * @property suggestion 处置建议；无空态时为空串。
 * @property reason 拦截原因；正常通过为空串。
 */
data class BlankState(
    val lineWidth: Int,
    val pressDepth: Int,
    val dotDiameter: Int,
    val kind: BlankKind,
    val copyKey: String,
    val suggestion: String,
    val reason: String,
)

/** 处置标记：OK 无空态；LINE_ZERO 线宽为 0；DEPTH_INVALID 压深非法；DOT_ZERO 点径为 0；INVALID 负值非法。 */
enum class BlankMark {
    OK,
    LINE_ZERO,
    DEPTH_INVALID,
    DOT_ZERO,
    INVALID,
}

/**
 * 空态判定状态机输入事件封闭集合。
 *
 * 视觉层只把「待检要素落定 / 复位」翻译成这些事件；文案键与建议口径全部收口在
 * [ReliefblankHost]，外部不得就地拼文案。
 */
sealed interface BlankEvent {

    /** 检查一组压印要素；nowMs 为注入的当前时间戳，不读系统钟。 */
    data class Inspect(
        val lineWidth: Int,
        val pressDepth: Int,
        val dotDiameter: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：回到无判定初始态；累计统计不清零。 */
    data object Reset : BlankEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class BlankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
