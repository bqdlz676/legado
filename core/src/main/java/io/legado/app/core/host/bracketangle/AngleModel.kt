package io.legado.app.core.host.bracketangle

/**
 * 书档托架 · 倾角模型（纯 JVM 纯数据，不持有 UI / 平台类型，不引用其他 host 包）。
 *
 * 主题口径：格板深与书高 → 倾角（整数度）、是否倾倒（>15 度）、需前挡。
 * 倾角由高深比按整数角度分档表折算；时间由事件入参 nowMs 带入，宿主不读系统时钟。
 */

/** 倾角问题分类：进深非法 / 书高为零 / 未识别。 */
enum class AngleIssue {
    DEPTH_ILLEGAL,
    HEIGHT_ZERO,
    UNKNOWN,
}

/**
 * 倾角快照（不可变，外部只读）。
 *
 * @property depth 格板进深（长度单位，整数）。
 * @property bookHeight 书高（长度单位，整数）。
 * @property angleDegrees 折算后的倾角（整数度）；非法输入时为 0。
 * @property tipping 是否倾倒：倾角 > 15 度。
 * @property needFrontStop 是否需要前缘前挡；倾倒时为 true。
 * @property issue 命中的问题分类。
 * @property textKey 文案键，供资源层取展示文案；无可用文案为空串。
 * @property suggestion 面向用户的处置建议。
 * @property detail 附加诊断明细；无明细为空串。
 */
data class AngleState(
    val depth: Int,
    val bookHeight: Int,
    val angleDegrees: Int,
    val tipping: Boolean,
    val needFrontStop: Boolean,
    val issue: AngleIssue,
    val textKey: String,
    val suggestion: String,
    val detail: String,
)

/** 事件封闭集合：测量侧推入进深与书高，收口规则全部落在 [AngleHost]。 */
sealed interface AngleEvent {

    /** 一次实测：格板深 depth、书高 bookHeight、事件时间戳 nowMs。 */
    data class Measure(
        val depth: Int,
        val bookHeight: Int,
        val nowMs: Long,
    ) : AngleEvent

    /** 通用解析通道：按问题分类与明细落态，便于其他来源接入。 */
    data class Resolve(
        val issue: AngleIssue,
        val detail: String,
        val nowMs: Long,
    ) : AngleEvent

    /** 复位：清空倾角结果。 */
    data object Reset : AngleEvent
}

/** 处置标记：[PLAIN] 平稳采纳；[TIPPING] 超倾角阈值；[INVALID] 非法输入；[DEGRADED] 附降级明细。 */
enum class AngleVerdict { PLAIN, TIPPING, INVALID, DEGRADED }

/**
 * 宿主四态封闭集合：
 * [Ready] 尚未判定；[Degraded] 已知问题附降级明细；
 * [Empty] 命中已知空态/非法输入；[Failed] 分类未识别。
 */
sealed interface AngleStage {
    data object Ready : AngleStage
    data object Degraded : AngleStage
    data object Empty : AngleStage
    data object Failed : AngleStage
}
