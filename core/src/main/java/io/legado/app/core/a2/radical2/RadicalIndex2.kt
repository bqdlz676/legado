package io.legado.app.core.a2.radical2

/**
 * 部首笔画索引内核：部首码登记、笔画数查取、按码排序、笔画区间查询。
 *
 * 为什么内置表只收一小撮字：全量部首归部与笔画属数据资产，由上层数据包挂接；core 层
 * 零外部依赖，表外汉字走 ASSUMED 兜底回执，不静默当成无部首字挤进排序结果。
 *
 * 稳定性口径：部首码 → 笔画数 → 字符码点三级打平后保留原始相对次序；Kotlin 集合
 * 排序为稳定排序，同输入两次调用结果可复现。
 */
object RadicalIndex2 {

    /** 常用字 → 部首 / 笔画精简索引表。 */
    private val CHAR_TABLE: Map<Char, RadicalEntry> = mapOf(
        '人' to RadicalEntry('人', "人", 1, 2),
        '入' to RadicalEntry('入', "人", 1, 2),
        '口' to RadicalEntry('口', "口", 2, 3),
        '土' to RadicalEntry('土', "土", 3, 3),
        '山' to RadicalEntry('山', "山", 4, 3),
        '日' to RadicalEntry('日', "日", 5, 4),
        '木' to RadicalEntry('木', "木", 6, 4),
        '水' to RadicalEntry('水', "水", 7, 4),
        '火' to RadicalEntry('火', "火", 8, 4),
        '田' to RadicalEntry('田', "田", 9, 5),
        '白' to RadicalEntry('白', "白", 10, 5),
        '目' to RadicalEntry('目', "目", 11, 5),
        '石' to RadicalEntry('石', "石", 12, 5),
        '禾' to RadicalEntry('禾', "禾", 13, 5),
        '林' to RadicalEntry('林', "木", 6, 8),
        '国' to RadicalEntry('国', "口", 2, 8),
        '鱼' to RadicalEntry('鱼', "鱼", 15, 8),
        '海' to RadicalEntry('海', "水", 7, 10),
        '汉' to RadicalEntry('汉', "水", 7, 5),
        '金' to RadicalEntry('金', "金", 14, 8),
    )

    /** 全表条目快照（已按三级键排序）。 */
    fun allEntries(): List<RadicalEntry> = sort(CHAR_TABLE.values.toList()).entries

    /** 查单字部首与笔画；表外汉字 ASSUMED，非汉字 INVALID。 */
    fun lookup(char: Char): RadicalOutcome {
        if (!isCjk(char)) {
            return RadicalOutcome(null, RadicalMark2.INVALID, "non-cjk")
        }
        val entry = CHAR_TABLE[char] ?: return RadicalOutcome(null, RadicalMark2.ASSUMED, "unmapped")
        return RadicalOutcome(entry, RadicalMark2.PLAIN, null)
    }

    /**
     * 按部首码排序：码升序 → 笔画升序 → 码点升序；排序稳定。
     *
     * @param entries 待排序条目
     * @return 排序后条目序列
     */
    fun sort(entries: List<RadicalEntry>): SortOutcome {
        val ordered = entries.sortedWith(comparator)
        return SortOutcome(ordered, entries.size)
    }

    /**
     * 笔画区间查询：落 [minStrokes, maxStrokes] 闭区间。
     *
     * 下界为负钳到 0 并标 clamped；上下界倒置判 invalid，结果为空。
     */
    fun range(minStrokes: Int, maxStrokes: Int): RadicalRangeResult {
        if (minStrokes > maxStrokes) {
            return RadicalRangeResult(emptyList(), outOfRange = 0, clamped = false, invalid = true)
        }
        val clamped = minStrokes < 0
        val lo = if (clamped) 0 else minStrokes
        val hi = maxStrokes.coerceAtLeast(0)
        val all = CHAR_TABLE.values.toList()
        val matched = all.filter { it.strokes in lo..hi }
        return RadicalRangeResult(
            entries = sort(matched).entries,
            outOfRange = all.size - matched.size,
            clamped = clamped,
            invalid = false,
        )
    }

    /** 按部首码取同部条目，按三级键排序。 */
    fun byCode(code: Int): List<RadicalEntry> =
        sort(CHAR_TABLE.values.filter { it.code == code }).entries

    /** 排序回执：排序后序列与入条目数。 */
    data class SortOutcome(val entries: List<RadicalEntry>, val inputCount: Int)

    private val comparator: Comparator<RadicalEntry> = Comparator { a, b ->
        val byCode = a.code.compareTo(b.code)
        if (byCode != 0) return@Comparator byCode
        val byStrokes = a.strokes.compareTo(b.strokes)
        if (byStrokes != 0) return@Comparator byStrokes
        a.char.code.compareTo(b.char.code)
    }

    private fun isCjk(ch: Char): Boolean = ch in '\u4e00'..'\u9fff'
}
