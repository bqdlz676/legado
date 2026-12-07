package io.legado.app.core.host.cliptrunc

/**
 * 摘录截断模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立
 * 声明自己的输入、输出与事件，不引用其他 host 包）。
 */

/**
 * 一次截断的只读结果：成品文本、原长、保留长、是否补省略号、切停位置与边界类型。
 *
 * @property text 截断后的成品；发生截断时尾部补规范省略号「……」。
 * @property originalLength 截断前正文的字符总数。
 * @property retainedLength 实际保留的正文长度，不含省略号。
 * @property ellipsisAdded 是否因截断补了省略号。
 * @property cutAt 保留正文在原串中的独占右端下标。
 * @property boundary 切停边界：句末 / 逗号 / 硬切 / 无（未截断）。
 * @property nowMs 回执时刻入参；本包不读系统钟，只原样留痕。
 */
data class TruncOut(
    val text: String,
    val originalLength: Int,
    val retainedLength: Int,
    val ellipsisAdded: Boolean,
    val cutAt: Int,
    val boundary: String,
    val nowMs: Long,
)

/**
 * 截断状态机输入事件封闭集合。
 *
 * 视觉层只把正文与字数上限翻译成这些事件；截断口径与边界计数收口在
 * [CliptruncHost]，渲染层不得自行截字符串。
 */
sealed interface TruncEvent {

    /** 上报一段待截断正文与字数上限。 */
    data class Report(
        val body: String,
        val limit: Int,
        val nowMs: Long,
    ) : TruncEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : TruncEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class TruncStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
