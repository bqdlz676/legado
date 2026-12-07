package io.legado.app.core.host.rubyseg

/** 单个注音单元；正文与注音偏移均为半开区间 [start, end)，单位为字符。 */
data class RubySegment(
    val index: Int,
    val textStart: Int,
    val textEnd: Int,
    val rubyStart: Int,
    val rubyEnd: Int,
    val rubyChars: Int,
)

/** 一轮切分结论快照；segments 内 rubyChars 总和必须等于 totalRuby。 */
data class RubySegState(
    val segments: List<RubySegment>,
    val totalText: Int,
    val totalRuby: Int,
    val nowMs: Long,
)

/** 事件封闭集合：按正文与注音文本切分单元 / 复位，输入收口在 Host。 */
sealed interface RubysegEvent {
    /** 传入正文与注音原文，nowMs 由调用方提供，Host 不读系统钟。 */
    data class Seg(val text: String, val ruby: String, val nowMs: Long) : RubysegEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : RubysegEvent
}

/** 处置标记：ALIGNED 一一对应；SPREAD 注音多于正文；SPLIT 注音少于正文；REJECTED/Failed 脏数据。 */
enum class RubySegMark { ALIGNED, SPREAD, SPLIT, REJECTED, FAILED }

/** 宿主显式四态：Ready / Degraded（注音与正文字数失衡）/ Empty（双空）/ Failed（孤儿注音）。 */
enum class RubysegStage { Ready, Degraded, Empty, Failed }
