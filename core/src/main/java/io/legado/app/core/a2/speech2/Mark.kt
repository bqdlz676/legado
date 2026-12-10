package io.legado.app.core.a2.speech2

/**
 * 朗读标记：一段文本后的停顿时长，与本段字形高亮区间。
 *
 * @param pauseAfter 段后停顿（秒）；负值按 0 收口，停顿不允许倒流
 * @param highlightStart 高亮区间起点（含，字符下标）；越界后被钳到合法范围
 * @param highlightEnd 高亮区间终点（不含，字符下标）；越界后被钳到合法范围
 * @param clamped 原始区间发生过越界、倒置或负停顿收口；留痕供上层判断锚点是否需要回源复核
 */
data class SpeechMark(
    val pauseAfter: Double,
    val highlightStart: Int,
    val highlightEnd: Int,
    val clamped: Boolean,
)

/**
 * 朗读标记归一器：把外部给的停顿与高亮区间收口到合法口径。
 *
 * 为什么越界只钳不拒：朗读高亮是展示层锚点，上游传错区间时直接丢弃整段标记会让
 * 朗读推进失去落点；钳到边界并标 clamped，展示层仍有可渲染区间，错锚点由标记留痕
 * 交回上层复核。
 */
object SpeechMarks {

    /**
     * 归一一条朗读标记。
     *
     * @param textLength 本段文本长度；负数按 0 处理，堵住脏长度把区间钳出反向边界
     * @param start 高亮起点（含）
     * @param end 高亮终点（不含）
     * @param pauseAfter 段后停顿（秒）；负值收口为 0
     */
    fun make(textLength: Int, start: Int, end: Int, pauseAfter: Double): SpeechMark {
        val length = if (textLength < 0) 0 else textLength

        var lo = start
        var hi = end
        var clamped = false

        // 起点终点倒置先交换：区间语义是 [lo, hi)，倒置不构成合法高亮，交换后再判越界。
        if (lo > hi) {
            val swapped = lo
            lo = hi
            hi = swapped
            clamped = true
        }
        if (lo < 0) {
            lo = 0
            clamped = true
        }
        if (hi > length) {
            hi = length
            clamped = true
        }
        // 起点本就落在长度之外时，终点下钳可能再次小于起点；此时把起点拉到终点，区间退化为空高亮。
        if (hi < lo) {
            lo = hi
            clamped = true
        }

        val pause = if (pauseAfter < 0.0) 0.0 else pauseAfter
        if (pauseAfter < 0.0) clamped = true

        return SpeechMark(
            pauseAfter = pause,
            highlightStart = lo,
            highlightEnd = hi,
            clamped = clamped,
        )
    }

    /** 批量归一；逐条独立收口，单条越界不影响其余标记。 */
    fun makeAll(
        textLength: Int,
        marks: List<RawMark>,
    ): List<SpeechMark> = marks.map { make(textLength, it.start, it.end, it.pauseAfter) }

    /**
     * 外部原始标记：未归一的停顿与区间，可能带越界、倒置或负停顿。
     *
     * @param start 高亮起点（含）
     * @param end 高亮终点（不含）
     * @param pauseAfter 段后停顿（秒）
     */
    data class RawMark(
        val start: Int,
        val end: Int,
        val pauseAfter: Double,
    )
}
