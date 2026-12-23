package io.legado.app.core.host.bracketslide

/**
 * 书档托架 · 滑轨模型（纯 JVM 纯数据，不持有 UI / 平台类型，不引用其他 host 包）。
 *
 * 主题口径：滑动位置与阻尼 0–1000 → 位移量、是否卡顿（位移 <1）、剩余行程。
 * 全整数运算；时间由事件入参 nowMs 带入，宿主不读系统时钟。
 */

/** 滑轨问题分类：位置非法 / 阻尼非法 / 未识别。 */
enum class SlideIssue {
    POSITION_ILLEGAL,
    DAMPING_ILLEGAL,
    UNKNOWN,
}

/**
 * 滑轨快照（不可变，外部只读）。
 *
 * @property position 滑动位置（行程单位，0–1000）。
 * @property damping 阻尼（千分比，0–1000）。
 * @property displacement 位移量 = 位置 × (1000 - 阻尼) / 1000；非法输入时为 0。
 * @property stuck 是否卡顿：位移量 < 1。
 * @property remaining 剩余行程 = 总行程 - 位置；非法输入时为 0。
 * @property issue 命中的问题分类。
 * @property textKey 文案键，供资源层取展示文案；无可用文案为空串。
 * @property suggestion 面向用户的处置建议。
 * @property detail 附加诊断明细；无明细为空串。
 */
data class SlideState(
    val position: Int,
    val damping: Int,
    val displacement: Int,
    val stuck: Boolean,
    val remaining: Int,
    val issue: SlideIssue,
    val textKey: String,
    val suggestion: String,
    val detail: String,
)

/** 事件封闭集合：滑轨侧推入位置与阻尼，收口规则全部落在 [SlideHost]。 */
sealed interface SlideEvent {

    /** 一次滑动：位置 position、阻尼 damping、事件时间戳 nowMs。 */
    data class Slide(
        val position: Int,
        val damping: Int,
        val nowMs: Long,
    ) : SlideEvent

    /** 通用解析通道：按问题分类与明细落态，便于其他来源接入。 */
    data class Resolve(
        val issue: SlideIssue,
        val detail: String,
        val nowMs: Long,
    ) : SlideEvent

    /** 复位：清空滑轨结果。 */
    data object Reset : SlideEvent
}

/** 处置标记：[PLAIN] 顺畅采纳；[STUCK] 位移不足一格；[INVALID] 非法输入；[DEGRADED] 附降级明细。 */
enum class SlideVerdict { PLAIN, STUCK, INVALID, DEGRADED }

/**
 * 宿主四态封闭集合：
 * [Ready] 尚未判定；[Degraded] 已知问题附降级明细；
 * [Empty] 命中已知空态/非法输入；[Failed] 分类未识别。
 */
sealed interface SlideStage {
    data object Ready : SlideStage
    data object Degraded : SlideStage
    data object Empty : SlideStage
    data object Failed : SlideStage
}
