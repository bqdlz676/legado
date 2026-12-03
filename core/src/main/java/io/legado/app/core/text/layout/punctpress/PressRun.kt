package io.legado.app.core.text.layout.punctpress

/**
 * 一行逐字挤压结果中的一个占位格（不可变）。
 *
 * @param chars 本格吞入的字符；连击合并时含被叠进同一格的同级标点，单字格只含一字。
 * @param cls 首字分类；连击格内同级，故只记一类。
 * @param widthPx 本格实际占位宽（px）。
 * @param merged 是否连击叠格（同级高挤压标点被压进同一格）；单字格为 false。
 * @param overflow 连击超出连击上限的部分：不继续叠格，逐字单列并标溢出。
 * @param clamped 本格宽来自被钳制的占位比，留痕回 [PressTable]。
 */
data class RunEntry(
    val chars: List<Char>,
    val cls: PunctClass,
    val widthPx: Double,
    val merged: Boolean,
    val overflow: Boolean,
    val clamped: Boolean,
)

/**
 * 逐字挤压结果（不可变）。
 *
 * @param entries 占位格序列，顺序与原行一致；字符数以 [charCount] 为准。
 * @param charCount 原行字符总数（含被叠格吞入的标点）。
 * @param originalWidthPx 挤压前总宽：每字一个全角格。
 * @param squeezedWidthPx 挤压后总宽：各格宽之和。
 */
data class PressRunResult(
    val entries: List<RunEntry>,
    val charCount: Int,
    val originalWidthPx: Double,
    val squeezedWidthPx: Double,
)

/**
 * 一行字符逐字出占位宽；同级高挤压标点连击叠格，超上限部分标溢出。
 *
 * 〔连击口径〕只有 [PunctClass.HALF_PRESS] / [PunctClass.FULL_PRESS] 参与叠格：
 * 括号左右不对称、全角与普通字不叠。连击上限可注入，≤0 回落缺省 [DEFAULT_COMBO_LIMIT]；
 * 超限部分不再合并，逐字单列标 [RunEntry.overflow]，避免把一长串叹号压成一个点看不清。
 *
 * 〔纯函数〕不改入参；空行返空结果不崩；同一输入两次结果逐字段一致。
 */
class PressRun(
    private val table: PressTable = PressTable(),
    private val comboLimit: Int = DEFAULT_COMBO_LIMIT,
) {

    /**
     * 挤压一行字符。
     *
     * @param lineChars 原行字符序列；空表返空结果。
     * @param fullWidthPx 全角字宽（px），原始总宽与各类宽都按它折算。
     */
    fun press(lineChars: List<Char>, fullWidthPx: Double): PressRunResult {
        val limit = if (comboLimit > 0) comboLimit else DEFAULT_COMBO_LIMIT
        val entries = mutableListOf<RunEntry>()
        var i = 0
        val n = lineChars.size

        while (i < n) {
            val cls = PunctClass.classify(lineChars[i])
            if (cls in PRESS_ELIGIBLE) {
                var j = i + 1
                while (j < n && PunctClass.classify(lineChars[j]) == cls) j++
                val run = lineChars.subList(i, j)
                emitCombo(run, cls, limit, fullWidthPx, entries)
                i = j
            } else {
                val w = table.widthOf(cls, fullWidthPx)
                entries += RunEntry(
                    chars = listOf(lineChars[i]),
                    cls = cls,
                    widthPx = w.widthPx,
                    merged = false,
                    overflow = false,
                    clamped = w.clamped,
                )
                i += 1
            }
        }

        val charCount = entries.sumOf { it.chars.size }
        val originalWidthPx = charCount * fullWidthPx
        val squeezedWidthPx = entries.sumOf { it.widthPx }
        return PressRunResult(entries, charCount, originalWidthPx, squeezedWidthPx)
    }

    /** 连击段：未超上限压成一格；超上限头部叠格、尾部逐字标溢出。 */
    private fun emitCombo(
        run: List<Char>,
        cls: PunctClass,
        limit: Int,
        fullWidthPx: Double,
        sink: MutableList<RunEntry>,
    ) {
        if (run.size <= limit) {
            val w = table.widthOf(cls, fullWidthPx)
            sink += RunEntry(
                chars = run,
                cls = cls,
                widthPx = w.widthPx,
                merged = run.size > 1,
                overflow = false,
                clamped = w.clamped,
            )
            return
        }

        val head = run.take(limit)
        val headW = table.widthOf(cls, fullWidthPx)
        sink += RunEntry(
            chars = head,
            cls = cls,
            widthPx = headW.widthPx,
            merged = true,
            overflow = false,
            clamped = headW.clamped,
        )
        for (k in limit until run.size) {
            val tailW = table.widthOf(cls, fullWidthPx)
            sink += RunEntry(
                chars = listOf(run[k]),
                cls = cls,
                widthPx = tailW.widthPx,
                merged = false,
                overflow = true,
                clamped = tailW.clamped,
            )
        }
    }

    companion object {

        /** 连击叠格缺省上限：同级叹号问号最多叠三格，再多单列。 */
        const val DEFAULT_COMBO_LIMIT: Int = 3

        /** 参与连击叠格的高挤压类；括号与全角不叠。 */
        private val PRESS_ELIGIBLE = setOf(PunctClass.HALF_PRESS, PunctClass.FULL_PRESS)
    }
}
