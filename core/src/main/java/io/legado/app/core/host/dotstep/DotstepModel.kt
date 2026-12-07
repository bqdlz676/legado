package io.legado.app.core.host.dotstep

/**
 * 点距净距模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的状态、事件与处置标记，不引用其他 host 包）。
 *
 * 口径：净距 = 点距 − 点径；净距小于 1 判粘连；建议点径 = 点距 − 保留净距。
 * 点距为 0 属空态，点径为 0 属降级待补，负参与非法拒收。
 */

/** 判定类别：正常 / 空点距 / 未定点径 / 粘连 / 非法。 */
enum class StepKind {
    None,
    Empty,
    NoDot,
    Touched,
    Invalid,
}

/**
 * 间距只读快照。
 *
 * @property pitch 入参原始点距。
 * @property diameter 入参原始点径。
 * @property netGap 点间净距（点距 − 点径）。
 * @property touching 是否粘连（净距 < 1）。
 * @property suggestedDiameter 建议点径（点距 − 保留净距，不为负）。
 * @property kind 命中类别。
 * @property copyKey 文案键；正常时为空串。
 * @property suggestion 处置建议；正常时为空串。
 * @property reason 拦截原因；正常通过为空串。
 */
data class StepState(
    val pitch: Int,
    val diameter: Int,
    val netGap: Int,
    val touching: Boolean,
    val suggestedDiameter: Int,
    val kind: StepKind,
    val copyKey: String,
    val suggestion: String,
    val reason: String,
)

/** 处置标记：OK 就绪；EMPTY 点距缺失；NO_DOT 点径为 0；TOUCHED 粘连；INVALID 参数非法。 */
enum class StepMark {
    OK,
    EMPTY,
    NO_DOT,
    TOUCHED,
    INVALID,
}

/**
 * 判定状态机输入事件封闭集合。
 *
 * 视觉层只把「待检间距落定 / 复位」翻译成这些事件；文案键与建议口径全部收口在
 * [DotstepHost]，外部不得就地拼文案。
 */
sealed interface StepEvent {

    /** 检查一组间距；nowMs 为注入的当前时间戳，不读系统钟。 */
    data class Gauge(
        val pitch: Int,
        val diameter: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：回到无判定初始态；累计统计不清零。 */
    data object Reset : StepEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class StepStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
