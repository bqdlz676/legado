package io.legado.app.core.text.layout.punctpress

/**
 * 行末悬挂判定单字结果（不可变）。
 *
 * @param index 原行下标（0 起）。@param char 原字符。@param cls 分类。
 * @param hung 可悬挂：收尾标点贴右沿出界（或行内已贴边悬挂）。
 * @param pushback 不可悬挂回退：悬挂量不足以让行放下，上一字须退回下行。
 */
data class HangEntry(
    val index: Int,
    val char: Char,
    val cls: PunctClass,
    val hung: Boolean,
    val pushback: Boolean,
)

/**
 * 行末悬挂结果（不可变）。
 *
 * @param entries 逐字判定；[hungCount] / [pushbackCount] 与条目标记一致。
 * @param hungCount 已悬挂字数。@param pushbackCount 回退字数。
 * @param hungPx 实际让出的悬挂宽（px）；无悬挂为 0。
 */
data class HangResult(
    val entries: List<HangEntry>,
    val hungCount: Int,
    val pushbackCount: Int,
    val hungPx: Double,
)

/**
 * 行末闭括号 / 悬挂类是否可出界。
 *
 * 〔口径〕只判收尾可悬挂类（[PunctClass.CLOSE_BRACKET]、[PunctClass.HANG]）；
 * 开括号、句读逗号句号不在悬挂资格内。悬挂量上限可注入，≤0 回落缺省
 * [DEFAULT_MAX_HANG_PX]：出界太多会撞版心边界，须给硬顶。
 *
 * 〔三分支〕
 * 1. 行内放得下：收尾后缀可贴右沿悬挂，整段标 [HangEntry.hung]。
 * 2. 溢出但挂掉后缀后放得下：从末字向前挂，挂满上限为止。
 * 3. 悬挂量仍不足：后缀不挂，上一字标 [HangEntry.pushback]，交换行层把它挪下行。
 *
 * 〔边界〕字符宽表与字数不齐时按短的一侧算；空行返空结果不崩。
 */
class HangOut(
    private val maxHangPx: Double = DEFAULT_MAX_HANG_PX,
) {

    /**
     * 判定一行逐字悬挂。
     *
     * @param lineChars 原行字符序列。@param widths 逐字宽（px），与字符对齐。
     * @param lineWidthPx 版心行宽（px）。
     */
    fun hang(
        lineChars: List<Char>,
        widths: List<Double>,
        lineWidthPx: Double,
    ): HangResult {
        val n = minOf(lineChars.size, widths.size)
        val effectiveMaxHang = if (maxHangPx > 0.0) maxHangPx else DEFAULT_MAX_HANG_PX
        val entries = lineChars.subList(0, n).mapIndexed { i, ch ->
            HangEntry(i, ch, PunctClass.classify(ch), hung = false, pushback = false)
        }.toMutableList()
        if (n == 0) return HangResult(entries, 0, 0, 0.0)

        val occupied = widths.subList(0, n).sum()

        // 从末字向前摘出连续可悬挂后缀；摘不动即后缀起点落在首字前。
        var k = n - 1
        while (k >= 0 && isEligible(entries[k].cls)) k--
        val suffixStart = k + 1

        if (suffixStart == n) {
            // 无收尾可悬挂标点；行仍溢出时末字回退，交换行层处置。
            if (occupied > lineWidthPx) entries[n - 1] = entries[n - 1].copy(pushback = true)
            return build(entries, widths)
        }

        val suffixWidth = widths.subList(suffixStart, n).sum()
        val allowedHang = minOf(suffixWidth, effectiveMaxHang)

        when {
            occupied <= lineWidthPx -> {
                for (i in suffixStart until n) {
                    entries[i] = entries[i].copy(hung = true)
                }
            }
            occupied - allowedHang <= lineWidthPx -> {
                var budget = allowedHang
                var i = n - 1
                while (i >= suffixStart && budget > 0.0) {
                    entries[i] = entries[i].copy(hung = true)
                    budget -= widths[i]
                    i -= 1
                }
            }
            else -> {
                // 挂掉后缀仍放不下：后缀保留在行内，上一字回退下行。
                val prev = suffixStart - 1
                if (prev >= 0) entries[prev] = entries[prev].copy(pushback = true)
            }
        }
        return build(entries, widths)
    }

    /** 悬挂资格：闭括号与悬挂类；开括号不参与行末出界。 */
    private fun isEligible(cls: PunctClass): Boolean =
        cls == PunctClass.CLOSE_BRACKET || cls == PunctClass.HANG

    /** 汇总计数与让出宽；快照只读，计数不就地改。 */
    private fun build(entries: List<HangEntry>, widths: List<Double>): HangResult {
        val hung = entries.filter { it.hung }
        val pushback = entries.filter { it.pushback }
        val hungPx = hung.sumOf { widths[it.index] }
        return HangResult(
            entries = entries,
            hungCount = hung.size,
            pushbackCount = pushback.size,
            hungPx = hungPx,
        )
    }

    companion object {

        /** 缺省单次悬挂硬顶（px）：坐标单位上游未定义，取 24，与仓内邻近容差口径一致。 */
        const val DEFAULT_MAX_HANG_PX: Double = 24.0
    }
}
