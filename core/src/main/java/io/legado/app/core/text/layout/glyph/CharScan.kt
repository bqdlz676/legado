package io.legado.app.core.text.layout.glyph

/**
 * 一个不可显码点在原文中的留痕条目。
 *
 * @property codePoint 不可显码点（Unicode 码点）。
 * @property text 码点对应的字符；代理对为两个 UTF-16 单元，原样保留不拆分。
 * @property count 该码点在原文中的出现次数。
 * @property firstOffset 首次出现的码点序偏移（0 起，代理对占一个码点位）；
 * 分页锚点若按 UTF-16 单元落位，由上层按同套码点遍历换算，本包不混用两套偏移口径。
 */
data class UnrenderableEntry(
    val codePoint: Int,
    val text: String,
    val count: Int,
    val firstOffset: Int,
)

/**
 * 逐段扫描结果：总量、去重、分档计数与不可显清单。
 *
 * @property totalCodePoints 码点总数（代理对计 1）。
 * @property distinctCodePoints 去重码点数。
 * @property displayableCount 系统可显的出现次数。
 * @property builtinCount 仅内置可显的出现次数。
 * @property unrenderableCount 无处可显的出现次数。
 * @property unrenderables 不可显码点清单，按首次出现先后排列；空文本或全可显时为空。
 */
data class CharScanResult(
    val totalCodePoints: Int,
    val distinctCodePoints: Int,
    val displayableCount: Int,
    val builtinCount: Int,
    val unrenderableCount: Int,
    val unrenderables: List<UnrenderableEntry>,
) {

    init {
        require(displayableCount + builtinCount + unrenderableCount == totalCodePoints) {
            "分档计数之和须等于总码点数"
        }
    }
}

/**
 * 文本覆盖率扫描器：单趟遍历出统计与不可显清单。
 *
 * 为什么按码点而不是 UTF-16 单元遍历：补充平面汉字（古籍生僻字多在此）是代理对，
 * 拆成两半各判一次会得到两个错误码点；成码点后判定与计数才一致。
 */
object CharScan {

    /**
     * @param text 待扫文本，可为空。
     * @param system 系统字体判定器。
     * @param builtin 内置字库判定器。
     */
    fun scan(text: String, system: GlyphJudge, builtin: GlyphJudge): CharScanResult {
        val counts = HashMap<Int, Int>()
        val firstOffset = HashMap<Int, Int>()
        val coverageByCodePoint = HashMap<Int, Coverage>()
        var displayable = 0
        var builtinCount = 0
        var unrenderable = 0
        var offset = 0
        var index = 0

        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            val coverage = coverageByCodePoint.getOrPut(codePoint) {
                GlyphCoverage.resolve(codePoint, system, builtin)
            }
            when (coverage) {
                Coverage.DISPLAYABLE -> displayable++
                Coverage.BUILTIN -> builtinCount++
                Coverage.UNRENDERABLE -> unrenderable++
            }
            counts.merge(codePoint, 1, Int::plus)
            if (!firstOffset.containsKey(codePoint)) firstOffset[codePoint] = offset
            index += Character.charCount(codePoint)
            offset++
        }

        val unrenderables = ArrayList<UnrenderableEntry>()
        counts.forEach { (codePoint, count) ->
            if (coverageByCodePoint.getValue(codePoint) == Coverage.UNRENDERABLE) {
                unrenderables += UnrenderableEntry(
                    codePoint = codePoint,
                    text = String(Character.toChars(codePoint)),
                    count = count,
                    firstOffset = firstOffset.getValue(codePoint),
                )
            }
        }
        // 按首次出现偏移排，保证清单顺序与原文一致；排序键稳定。
        unrenderables.sortBy { it.firstOffset }

        return CharScanResult(
            totalCodePoints = offset,
            distinctCodePoints = counts.size,
            displayableCount = displayable,
            builtinCount = builtinCount,
            unrenderableCount = unrenderable,
            unrenderables = unrenderables,
        )
    }
}
