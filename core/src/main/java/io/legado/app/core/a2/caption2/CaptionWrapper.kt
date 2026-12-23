package io.legado.app.core.a2.caption2

/**
 * 折行后的一行注文：文本、槽位序号与是否溢出标记。
 *
 * 为什么折行结果按行列出而不是返回拼接串：排版层要按槽位缩进、统计溢出行数；
 * 拼成一串字符串会把这些信息丢掉，上层还得重新拆。
 *
 * @param text 本行文本（已按字数切片，不改写字符）
 * @param slot 行槽位序号，从 0 起
 * @param overflow 本行是否属于超长溢出部分；首行之外的续行置 true
 */
data class WrappedLine(
    val text: String,
    val slot: Int,
    val overflow: Boolean,
)

/**
 * 折行与缺号兜底件（辅助支路）：超长注文按字数切片，序列缺号补齐；门面收口行宽口径。
 *
 * 为什么折行独立成件：核心件只负责切编号与连号，折行要按行宽反复切片、统计溢出，
 * 缺号要在序号集合上补洞；三条支路挂在核心件上会让编号规则被行宽细节稀释。
 */
object CaptionWrapper {

    /** 单行字数下限：行宽小于 1 视为未给口径，走兜底单行。 */
    private const val MIN_LINE_CHARS: Int = 1

    /**
     * 把一条注文按行宽切成行；行宽非法时回退单行并标溢出，不抛异常。
     *
     * 切片按字符计数，不按词断句；注文以中文为主，逐字切不会把词切碎到不可读。
     */
    fun wrap(note: String, maxChars: Int): List<WrappedLine> {
        if (maxChars < MIN_LINE_CHARS) {
            return listOf(placeholder(note, slot = 0))
        }
        val trimmed = note.trim()
        if (trimmed.isEmpty()) {
            return listOf(WrappedLine(text = "", slot = 0, overflow = false))
        }

        val lines = mutableListOf<WrappedLine>()
        var remaining = trimmed
        var slot = 0
        while (remaining.isNotEmpty()) {
            val take = if (maxChars < remaining.length) maxChars else remaining.length
            val slice = remaining.substring(0, take)
            remaining = remaining.substring(take)
            lines += WrappedLine(
                text = slice,
                slot = slot,
                overflow = slot > 0,
            )
            slot++
        }
        return lines
    }

    /**
     * 缺号兜底：在 [startNo, endNo] 区间内找出未在 declared 中出现的序号，升序返回。
     *
     * 起点大于终点时返回空表；重复申报的号只算一次，不重复补洞。
     */
    fun fillGaps(declared: List<Int>, startNo: Int, endNo: Int): List<Int> {
        if (startNo > endNo) return emptyList()
        val present = declared.toSet()
        return (startNo..endNo).filter { it !in present }
    }

    /**
     * 按期望条数补齐连续序列：返回 1 到 expectedCount 的完整编号表。
     *
     * 期望条数非正时返回空表；上层拿到空表走空版排版，不猜条数。declared 越界号
     * 不进补齐表，避免把脏编号混进连续序列。
     */
    fun completeSequence(declared: List<Int>, expectedCount: Int): List<Int> {
        if (expectedCount <= 0) return emptyList()
        val present = declared.filter { it in 1..expectedCount }.toSet()
        val full = (1..expectedCount).toMutableList()
        present.forEach { if (it !in full) full.add(it) }
        return full.distinct().sorted()
    }

    /** 兜底单行：行宽口径缺失时的占位行，overflow 恒 true 提示上层复核。 */
    fun placeholder(note: String, slot: Int): WrappedLine =
        WrappedLine(text = note.trim(), slot = slot, overflow = true)
}
