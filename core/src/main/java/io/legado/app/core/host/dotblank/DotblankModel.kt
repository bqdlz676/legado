package io.legado.app.core.host.dotblank

/**
 * 三态空态归类模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的状态、事件与处置标记，不引用其他 host 包）。
 *
 * 口径：按优先级先判点距为 0，再判点径非法（为 0），最后判压深为 0；
 * 三类空态各出一条文案键与建议。负参与非法拒收，不用 null 兜底。
 */

/** 判定类别：正常 / 点距为 0 / 点径非法 / 压深为 0 / 非法。 */
enum class BlankKind {
    None,
    NoPitch,
    BadDiameter,
    NoDepth,
    Invalid,
}

/**
 * 空态归类只读快照。
 *
 * @property pitch 入参原始点距。
 * @property diameter 入参原始点径。
 * @property depth 入参原始压深。
 * @property kind 命中类别。
 * @property copyKey 文案键；正常时为空串。
 * @property suggestion 处置建议；正常时为空串。
 * @property reason 拦截原因；正常通过为空串。
 */
data class BlankState(
    val pitch: Int,
    val diameter: Int,
    val depth: Int,
    val kind: BlankKind,
    val copyKey: String,
    val suggestion: String,
    val reason: String,
)

/** 处置标记：OK 就绪；NO_PITCH 点距为 0；BAD_DIAMETER 点径非法；NO_DEPTH 压深为 0；INVALID 参数非法。 */
enum class BlankMark {
    OK,
    NO_PITCH,
    BAD_DIAMETER,
    NO_DEPTH,
    INVALID,
}

/**
 * 判定状态机输入事件封闭集合。
 *
 * 视觉层只把「待检空态落定 / 复位」翻译成这些事件；文案键与建议口径全部收口在
 * [DotblankHost]，外部不得就地拼文案。
 */
sealed interface BlankEvent {

    /** 归类一组空态信号；nowMs 为注入的当前时间戳，不读系统钟。 */
    data class Classify(
        val pitch: Int,
        val diameter: Int,
        val depth: Int,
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
