package io.legado.app.core.host.dotdepth

/**
 * 压深凹陷模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的状态、事件与处置标记，不引用其他 host 包）。
 *
 * 口径：凹陷体积比取压深占纸厚的整数百分数；压深超过纸厚 2/3 判压穿；
 * 建议深 = 纸厚 × 2/3。纸厚为 0 无法作除属空态，压深为 0 属空态，负参与非法拒收。
 */

/** 判定类别：正常 / 空压深或纸厚 / 压穿 / 非法。 */
enum class DepthKind {
    None,
    Empty,
    Pierced,
    Invalid,
}

/**
 * 压深只读快照。
 *
 * @property depth 入参原始压深。
 * @property diameter 入参原始点径。
 * @property paperThickness 入参原始纸厚。
 * @property ratio 凹陷体积比（压深占纸厚百分数，整数近似）。
 * @property pierced 是否压穿（压深 > 纸厚 2/3）。
 * @property suggestedDepth 建议压深（纸厚 × 2/3，整数截断）。
 * @property kind 命中类别。
 * @property copyKey 文案键；正常时为空串。
 * @property suggestion 处置建议；正常时为空串。
 * @property reason 拦截原因；正常通过为空串。
 */
data class DepthState(
    val depth: Int,
    val diameter: Int,
    val paperThickness: Int,
    val ratio: Int,
    val pierced: Boolean,
    val suggestedDepth: Int,
    val kind: DepthKind,
    val copyKey: String,
    val suggestion: String,
    val reason: String,
)

/** 处置标记：OK 就绪；EMPTY 压深或纸厚缺失；PIERCED 压穿；INVALID 参数非法。 */
enum class DepthMark {
    OK,
    EMPTY,
    PIERCED,
    INVALID,
}

/**
 * 判定状态机输入事件封闭集合。
 *
 * 视觉层只把「待检压深落定 / 复位」翻译成这些事件；文案键与建议口径全部收口在
 * [DotdepthHost]，外部不得就地拼文案。
 */
sealed interface DepthEvent {

    /** 检查一组压深；nowMs 为注入的当前时间戳，不读系统钟。 */
    data class Gauge(
        val depth: Int,
        val diameter: Int,
        val paperThickness: Int,
        val nowMs: Long,
    ) : DepthEvent

    /** 复位：回到无判定初始态；累计统计不清零。 */
    data object Reset : DepthEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class DepthStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
