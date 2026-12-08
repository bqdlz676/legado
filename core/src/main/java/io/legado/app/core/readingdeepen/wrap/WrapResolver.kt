package io.legado.app.core.readingdeepen.wrap

/**
 * 行内断点裁决器：避头尾 → 词 / 数字单元保护 → 容量贪心 → 无合法断点硬切留痕（纯 JVM 纯函数）。
 *
 * 为什么贪心优先合法断点、硬切只做兜底：排版质量优先——能在合规边界断就不断在词内；
 * 只有整团单元宽过容量、避头尾又把候选边界全封死时，才按字硬切并留痕，绝不静默截尾。
 */
object WrapResolver {

    /** 数字尾随单位字符表：与数字相连的度量 / 货币单位，整团不切。 */
    private val UNIT_CHARS = setOf(
        '岁', '年', '月', '日', '时', '分', '秒', '米', '厘', '克', '斤',
        '元', '块', '度', '升', '里', '个', '倍', '%', '‰', '℃', '′', '″',
    )

    /** 裁决回执：排好的行 + 每行断点类别 + 逐条留痕 + 守恒画像；不可变。 */
    data class WrapPlan(
        val lines: List<String>,
        val cutKinds: List<BreakKind>,
        val traces: List<WrapTrace>,
        val totalChars: Int,
        val hardCutCount: Int,
        val invalid: Boolean,
        val recordedAtMs: Long,
    ) {
        /** 各行拼回的全文；用于核对不丢字、不补字。 */
        val joined: String get() = lines.joinToString("")

        /** 拼回全文是否与原文逐字一致；守恒断言走这里。 */
        fun preservesText(original: String): Boolean = joined == original
    }

    /**
     * 按容量裁行。
     *
     * 为什么收口在本入口：待排原文与容量只由上层注入，本入口不就地改写；断点裁决与
     * 硬切只随本入口推进，同输入重复裁行结论一致。
     *
     * @param text 待排原文；空白原样保留参与宽度计算。
     * @param capacity 每行可排格数；CJK / 全角记 2 格，ASCII 记 1 格。
     * @param nowMs 调用方带入的时间戳（毫秒）；本件不读系统钟。
     */
    fun wrap(text: String, capacity: Int, nowMs: Long): WrapPlan {
        if (capacity <= 0) {
            return WrapPlan(
                lines = emptyList(),
                cutKinds = emptyList(),
                traces = emptyList(),
                totalChars = text.length,
                hardCutCount = 0,
                invalid = true,
                recordedAtMs = nowMs,
            )
        }
        if (text.isEmpty()) {
            return WrapPlan(
                lines = emptyList(),
                cutKinds = emptyList(),
                traces = emptyList(),
                totalChars = 0,
                hardCutCount = 0,
                invalid = false,
                recordedAtMs = nowMs,
            )
        }

        val protectedRuns = detectProtectedRuns(text)
        val traces = mutableListOf<WrapTrace>()
        // 保护团在扫描前一次性登记留痕：词 / 数字团是静态单元，与落在哪一行无关。
        protectedRuns.forEach { run ->
            val snippet = text.substring(run.start, run.end + 1)
            traces += when (run.kind) {
                RunKind.WORD -> WrapTrace.WordProtected(snippet, run.start, run.end)
                RunKind.NUMBER_UNIT -> WrapTrace.NumberUnitProtected(snippet, run.start, run.end)
            }
        }

        val lines = mutableListOf<String>()
        val cutKinds = mutableListOf<BreakKind>()
        var hardCutCount = 0
        var i = 0
        val len = text.length

        while (i < len) {
            val lineStart = i
            var width = 0
            var lastLegal = -1
            var j = i
            val skippedKinsoku = mutableSetOf<Pair<Int, KinsokuSide>>()

            while (j < len) {
                val w = cellWidth(text[j])
                if (width + w > capacity) break
                width += w
                if (isLegalBreak(j, text, protectedRuns, skippedKinsoku, traces)) {
                    lastLegal = j
                }
                j++
            }

            if (lastLegal >= lineStart) {
                lines += text.substring(lineStart, lastLegal + 1)
                cutKinds += kindOf(lastLegal, text, protectedRuns)
                i = lastLegal + 1
            } else {
                // 兜底：本容量内没有任何合规边界。j 停在越界位；切到 j-1，首字即超宽则切 j。
                val cut = if (j > lineStart) j - 1 else j
                traces += WrapTrace.HardCut(cut, text[cut])
                hardCutCount++
                lines += text.substring(lineStart, cut + 1)
                cutKinds += BreakKind.HARD_CUT
                i = cut + 1
            }
        }

        return WrapPlan(
            lines = lines,
            cutKinds = cutKinds,
            traces = traces,
            totalChars = text.length,
            hardCutCount = hardCutCount,
            invalid = false,
            recordedAtMs = nowMs,
        )
    }

    /** 断点类别裁决：空格后归词间断点，数字团边界归数字单元，其余按 CJK 自然断点。 */
    private fun kindOf(index: Int, text: String, runs: List<ProtectedRun>): BreakKind {
        if (text[index] == ' ') return BreakKind.WORD_SPACE
        if (runs.any { it.kind == RunKind.NUMBER_UNIT && it.end == index }) return BreakKind.NUMBER_UNIT_PROTECTED
        return BreakKind.CJK_CHAR
    }

    /**
     * 判定断点（字 [index] 之后）是否合法；不合法时按避头尾 / 保护团口径留痕。
     * @param seen 同位置同侧去重，避免一行内重复记同一条避头尾拦截。
     */
    private fun isLegalBreak(
        index: Int,
        text: String,
        runs: List<ProtectedRun>,
        seen: MutableSet<Pair<Int, KinsokuSide>>,
        traces: MutableList<WrapTrace>,
    ): Boolean {
        // 断点后无字符（行尾）天然合法，不再查下一字。
        if (index + 1 >= text.length) return true

        val current = text[index]
        val next = text[index + 1]

        if (Kinsoku.isLineEndForbidden(current)) {
            val key = index to KinsokuSide.END
            if (seen.add(key)) {
                traces += WrapTrace.KinsokuSkipped(index, current, KinsokuSide.END, "行尾禁则：开括号不能留在行尾")
            }
            return false
        }
        if (Kinsoku.isLineStartForbidden(next)) {
            val key = (index + 1) to KinsokuSide.START
            if (seen.add(key)) {
                traces += WrapTrace.KinsokuSkipped(index + 1, next, KinsokuSide.START, "行首禁则：闭标点不能提到行首")
            }
            return false
        }
        // 保护团内部不许切：断点两侧同属一个团即非法。
        if (runs.any { it.start <= index && index + 1 <= it.end }) return false
        return true
    }

    /** 保护团类别：英文词 / 数字单位团。 */
    private enum class RunKind { WORD, NUMBER_UNIT }

    /** 静态保护团：闭区间 [start, end]，团内字边界一律不可断。 */
    private data class ProtectedRun(val start: Int, val end: Int, val kind: RunKind)

    /** 扫描原文登记保护团：连续 ASCII 字母成词；数字（含小数点）尾随单位成数字团。 */
    private fun detectProtectedRuns(text: String): List<ProtectedRun> {
        val runs = mutableListOf<ProtectedRun>()
        var i = 0
        val len = text.length
        while (i < len) {
            val ch = text[i]
            when {
                isAsciiLetter(ch) -> {
                    var j = i
                    while (j < len && isAsciiLetter(text[j])) j++
                    runs += ProtectedRun(i, j - 1, RunKind.WORD)
                    i = j
                }
                ch in '0'..'9' -> {
                    var j = i
                    while (j < len && text[j] in '0'..'9') j++
                    // 小数点只在两侧都是数字时才并入数字团，避免把句末句号误吞。
                    if (j < len && text[j] == '.' && j + 1 < len && text[j + 1] in '0'..'9') {
                        j++
                        while (j < len && text[j] in '0'..'9') j++
                    }
                    while (j < len && text[j] in UNIT_CHARS) j++
                    runs += ProtectedRun(i, j - 1, RunKind.NUMBER_UNIT)
                    i = j
                }
                else -> i++
            }
        }
        return runs
    }

    private fun isAsciiLetter(ch: Char): Boolean = ch in 'a'..'z' || ch in 'A'..'Z'

    /** 单字宽（格）：ASCII 记 1，其余记 2；本层不读字体度量。 */
    private fun cellWidth(ch: Char): Int = if (ch.code < 128) 1 else 2
}
