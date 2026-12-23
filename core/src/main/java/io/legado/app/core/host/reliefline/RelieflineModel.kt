package io.legado.app.core.host.reliefline

/**
 * 凹版压印·刻线模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的状态、事件与处置标记，不引用其他 host 包）。
 *
 * 口径：线宽与压深折算凹槽截面（宽×深整数积）；压深超过纸厚三分之二判压穿；
 * 建议深取纸厚三分之二。负参与纸厚非正按非法拒收，不用 null 兜底。
 */

/** 判定类别：正常 / 无线宽 / 未施压 / 压穿 / 非法。 */
enum class LineKind {
    None,
    NoLine,
    NoPress,
    Pierce,
    Invalid,
}

/**
 * 刻线只读快照。
 *
 * @property lineWidth 入参原始线宽。
 * @property pressDepth 入参原始压深。
 * @property paperThickness 入参原始纸厚。
 * @property grooveArea 凹槽截面整数积（宽×深）。
 * @property pierce 是否压穿（深 > 纸厚 2/3）。
 * @property suggestedDepth 建议压深（纸厚 2/3，整数截尾）。
 * @property kind 命中类别。
 * @property copyKey 文案键；正常时为空串。
 * @property suggestion 处置建议；正常时为空串。
 * @property reason 拦截原因；正常通过为空串。
 */
data class LineState(
    val lineWidth: Int,
    val pressDepth: Int,
    val paperThickness: Int,
    val grooveArea: Long,
    val pierce: Boolean,
    val suggestedDepth: Int,
    val kind: LineKind,
    val copyKey: String,
    val suggestion: String,
    val reason: String,
)

/** 处置标记：OK 就绪；NO_LINE 线宽为 0；NO_PRESS 压深为 0；PIERCE 压穿；INVALID 参数非法。 */
enum class LineMark {
    OK,
    NO_LINE,
    NO_PRESS,
    PIERCE,
    INVALID,
}

/**
 * 判定状态机输入事件封闭集合。
 *
 * 视觉层只把「待检刻线落定 / 复位」翻译成这些事件；文案键与建议口径全部收口在
 * [RelieflineHost]，外部不得就地拼文案。
 */
sealed interface LineEvent {

    /** 检查一条刻线；nowMs 为注入的当前时间戳，不读系统钟。 */
    data class Gauge(
        val lineWidth: Int,
        val pressDepth: Int,
        val paperThickness: Int,
        val nowMs: Long,
    ) : LineEvent

    /** 复位：回到无判定初始态；累计统计不清零。 */
    data object Reset : LineEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class LineStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
