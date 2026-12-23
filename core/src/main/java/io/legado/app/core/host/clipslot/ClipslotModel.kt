package io.legado.app.core.host.clipslot

/**
 * 跨段选区拆分模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立
 * 声明自己的输入、输出与事件，不引用其他 host 包）。
 */

/**
 * 单段命中的一段摘录：段序号、段内起止偏移与段内字数。
 *
 * @property segmentIndex 命中段在原始分段序列中的下标。
 * @property segOffsetStart 命中部分在本段内的起始偏移（含）。
 * @property segOffsetEnd 命中部分在本段内的结束偏移（不含）。
 * @property length 本段命中的字数。
 */
data class SlotPiece(
    val segmentIndex: Int,
    val segOffsetStart: Int,
    val segOffsetEnd: Int,
    val length: Int,
)

/**
 * 跨段选区拆分的只读结果：每段一条摘录、命中段数、总字数与夹紧后的全局偏移。
 *
 * @property pieces 与选区相交的每段各一条摘录；未相交的段不出现在列表中。
 * @property segmentCount 命中段数，等于 [pieces] 的条数。
 * @property totalChars 夹紧后选区的总字数。
 * @property clampedStart 夹紧后的全局起始偏移（含）。
 * @property clampedEnd 夹紧后的全局结束偏移（不含）。
 * @property nowMs 回执时刻入参；本包不读系统钟，只原样留痕。
 */
data class SlotOut(
    val pieces: List<SlotPiece>,
    val segmentCount: Int,
    val totalChars: Int,
    val clampedStart: Int,
    val clampedEnd: Int,
    val nowMs: Long,
)

/**
 * 选区拆分状态机输入事件封闭集合。
 *
 * 视觉层只把选区起止与分段长度翻译成这些事件；夹紧口径与段内偏移收口在
 * [ClipslotHost]，渲染层不得自行裁偏移。
 */
sealed interface SlotEvent {

    /** 上报选区起止偏移与各段长度。 */
    data class Report(
        val start: Int,
        val end: Int,
        val lengths: List<Int>,
        val nowMs: Long,
    ) : SlotEvent

    /** 复位：回到空闲初始态；累计统计不清零。 */
    data object Reset : SlotEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class SlotStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
