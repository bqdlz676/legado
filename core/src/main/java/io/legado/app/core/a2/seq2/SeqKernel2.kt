package io.legado.app.core.a2.seq2

/**
 * 序列编号内核：补零宽度、断号与重号检测、跨年 / 分卷回落重启、前缀后缀拼装。
 *
 * 纯函数、不可变入参出参；不读系统时钟、不联网、不做 IO、不持线程、无可变全局。
 * 本层只做编号与序列对账；年份归属、卷册边界由上层标注后带入。
 */
object SeqKernel2 {

    /** 序号十进制位数（负号不计）；0 记 1 位。 */
    fun widthFor(maxIndex: Long): Int {
        val n = if (maxIndex < 0) 0 else maxIndex
        return n.toString().length
    }

    /** 补零：宽度 ≤0 时原样返回数字串；宽度超出位数时前补 '0'。 */
    fun pad(number: Long, width: Int): String {
        val text = number.toString()
        if (width <= 0) return text
        return text.padStart(width, '0')
    }

    /**
     * 拼装编号。序号为负标 [SeqMark2.INVALID]，标签回空串；规则宽度为负时夹回不补零，
     * 标 [SeqMark2.CLAMPED]；其余 PLAIN。
     */
    fun format(index: Long, rule: SeqRule2): SeqEntry2 {
        if (index < 0) return SeqEntry2(0, 0, "", SeqMark2.INVALID)
        val clampedWidth = if (rule.width < 0) 0 else rule.width
        val mark = if (rule.width < 0) SeqMark2.CLAMPED else SeqMark2.PLAIN
        val label = rule.prefix + pad(index, clampedWidth) + rule.suffix
        return SeqEntry2(0, index, label, mark)
    }

    /** 下一序号编号：prev + 1 后走同一规则。prev 为负时由 [format] 收口为 INVALID。 */
    fun nextLabel(prev: Long, rule: SeqRule2): SeqEntry2 = format(prev + 1, rule)

    /**
     * 序列对账：断号区间、重号分组、回落重启位置。
     *
     * - 序号为负：条目留痕标 [SeqMark2.INVALID]，不参与断号 / 重号 / 重启统计。
     * - 断号：升序去重后相邻有效号之差 >1，缺号段记闭区间。
     * - 重号：同一有效号出现 ≥2 次，记入表位置列表。
     * - 重启：相邻两条有效号出现后条 ≤ 前条，记一次回落（跨年 / 分卷重置口径）。
     * - 回执总态：含非法 INVALID；否则含重启 ASSUMED；其余 PLAIN。
     */
    fun analyze(numbers: List<Long>): SeqReport2 {
        val entries = numbers.mapIndexed { i, n ->
            if (n < 0) SeqEntry2(i, 0, "", SeqMark2.INVALID)
            else SeqEntry2(i, n, "", SeqMark2.PLAIN)
        }
        val valid = entries.filter { it.mark != SeqMark2.INVALID }

        val resets = ArrayList<Int>()
        for (i in 1 until numbers.size) {
            val prev = numbers[i - 1]
            val cur = numbers[i]
            if (prev >= 0 && cur >= 0 && cur < prev) resets.add(i)
        }
        val resetPositions = resets.toSet()

        // 重号分组剔除回落重启位置：重启后的同号不与段首旧号配成重号。
        val duplicates = valid
            .filterNot { it.ordinal in resetPositions }
            .groupBy { it.index }
            .filterValues { it.size > 1 }
            .mapValues { group -> group.value.map { it.ordinal } }

        val distinct = valid.map { it.index }.distinct().sorted()
        val gaps = ArrayList<LongRange>()
        for (k in 1 until distinct.size) {
            val before = distinct[k - 1]
            val after = distinct[k]
            if (after - before > 1) gaps.add(LongRange(before + 1, after - 1))
        }

        val mark = when {
            entries.any { it.mark == SeqMark2.INVALID } -> SeqMark2.INVALID
            resets.isNotEmpty() -> SeqMark2.ASSUMED
            else -> SeqMark2.PLAIN
        }
        return SeqReport2(entries, gaps, duplicates, resets, mark)
    }
}
