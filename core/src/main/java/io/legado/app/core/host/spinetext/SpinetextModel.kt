package io.legado.app.core.host.spinetext

/**
 * 竖排刻字排版裁决只读快照。
 *
 * @param capacity 书脊高度按字距可容纳的字数
 * @param glyphCount 送检书名实际字数
 * @param ellipsisSlot 超出时省略号占用的字位下标；未超出为 -1
 * @param positions 逐字纵向偏移（整数像素，自上而下）
 * @param copyKey 呈现层取用的文案键
 * @param suggestion 对应建议；就绪态为空串，不用 null 兜底
 * @param stage 裁决后的宿主显式四态
 */
data class SpinetextOutcome(
    val capacity: Int,
    val glyphCount: Int,
    val ellipsisSlot: Int,
    val positions: List<Int>,
    val copyKey: String,
    val suggestion: String,
    val stage: SpinetextStage,
)

/**
 * 竖排排版只读快照。
 *
 * @param title 送检书名原文
 * @param spineHeight 送检书脊高度整数像素
 * @param pitch 逐字纵向字距整数像素
 * @param outcome 容量、字位、文案键与状态
 * @param reason 判定说明；就绪为空串
 */
data class SpinetextState(
    val title: String,
    val spineHeight: Int,
    val pitch: Int,
    val outcome: SpinetextOutcome,
    val reason: String,
)

/**
 * 排版事件封闭集合。
 *
 * 呈现层只把「送检一次 / 复位」翻译成这些事件；字位口径全部收口在
 * [SpinetextHost]，外部不得就地改快照。
 */
sealed interface SpinetextEvent {

    /** 按书名、书脊高度、字距裁决一次；nowMs 为注入时间戳，Host 不读系统钟。 */
    data class Assess(
        val title: String,
        val spineHeight: Int,
        val pitch: Int,
        val nowMs: Long,
    ) : SpinetextEvent

    /** 复位：清空排版结果；累计统计不清零。 */
    data object Reset : SpinetextEvent
}

/** 事件回执标记：OK 正常通过；INVALID 非法输入；REJECTED 被规则拦截；CLAMPED 字段被钳制。 */
enum class SpinetextMark {

    OK,
    INVALID,
    REJECTED,
    CLAMPED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class SpinetextStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
