package io.legado.app.core.a2.indent2

/**
 * 缩进分析内核：缩进单位推断、层级跳变修补、行宽分布统计、空格 / 制表混用标注。
 *
 * 纯函数、不可变入参出参；不读文件、不联网、不持线程、无可变全局。
 * 本层只做文本行首空白与层级的静态分析，不做正文排版、不渲染版面。
 */
object IndentKernel2 {

    /** 短行上界（不含）：宽度 < 20 记短行。 */
    const val SHORT_LIMIT: Int = 20

    /** 长行下界（含）：宽度 >= 60 记长行。 */
    const val LONG_LIMIT: Int = 60

    /** 常见空格单位上界：推断 gcd 超出此值夹回标准档 [STANDARD_UNIT]。 */
    private const val MAX_SPACE_UNIT: Int = 8

    /** 钳制回退的标准空格单位。 */
    private const val STANDARD_UNIT: Int = 4

    /** 直方档宽：0–19 / 20–39 / 40–59 / 60+。 */
    private const val BUCKET_WIDTH: Int = 20

    /**
     * 抽取行首连续空格与制表符；遇到首个非空白字符即停。
     */
    internal fun leadingOf(line: String): Indent2Glyph2 {
        var spaces = 0
        var tabs = 0
        for (ch in line) {
            when (ch) {
                ' ' -> spaces++
                '\t' -> tabs++
                else -> break
            }
        }
        return Indent2Glyph2(spaces, tabs)
    }

    private fun gcd(a: Int, b: Int): Int {
        var x = Math.abs(a)
        var y = Math.abs(b)
        while (y != 0) {
            val t = x % y
            x = y
            y = t
        }
        return x
    }

    /**
     * 推断缩进单位。
     *
     * - 行表为空：单位 0、基准未知，[Indent2Probe2.INVALID]。
     * - 全部无缩进：单位无法推定，[Indent2Probe2.ASSUMED]。
     * - 纯制表符：单位 1、基准 `\t`。
     * - 空格制表混用：gcd 取值但基准未知，[Indent2Probe2.ASSUMED]。
     * - 纯空格：单位取缩进深度与相邻增量的 gcd；gcd 超过 8 夹回 4，标 [Indent2Probe2.CLAMPED]。
     */
    fun inferUnit(lines: List<String>): Indent2Unit2 {
        if (lines.isEmpty()) return Indent2Unit2(0, '?', Indent2Probe2.INVALID)
        val glyphs = lines.map { leadingOf(it) }
        val depths = glyphs.map { it.glyphCount }.filter { it > 0 }
        if (depths.isEmpty()) return Indent2Unit2(0, '?', Indent2Probe2.ASSUMED)

        val hasTabs = glyphs.any { it.tabs > 0 }
        val hasSpaces = glyphs.any { it.spaces > 0 }
        if (hasTabs && !hasSpaces) return Indent2Unit2(1, '\t', Indent2Probe2.PLAIN)
        if (hasTabs && hasSpaces) {
            val g = depths.reduce { acc, v -> gcd(acc, v) }
            return Indent2Unit2(if (g == 0) 1 else g, '?', Indent2Probe2.ASSUMED)
        }

        var g = depths.first()
        depths.zipWithNext { a, b -> b - a }.filter { it > 0 }.forEach { g = gcd(g, it) }
        if (g <= 0) return Indent2Unit2(STANDARD_UNIT, ' ', Indent2Probe2.ASSUMED)
        if (g > MAX_SPACE_UNIT) return Indent2Unit2(STANDARD_UNIT, ' ', Indent2Probe2.CLAMPED)
        return Indent2Unit2(g, ' ', Indent2Probe2.PLAIN)
    }

    /**
     * 修补逐行层级。
     *
     * 原始层级 = 行首字形数 / 单位；当前层级比上一修补层级高出 2 层及以上时，
     * 收回为上一层级 +1，标 [Indent2Probe2.CLAMPED]。宽度不能被单位整除标
     * [Indent2Probe2.ASSUMED]。单位非正时全部层级回 0，标 [Indent2Probe2.INVALID]。
     */
    fun repairLevels(lines: List<String>, unit: Int): List<Indent2Line2> {
        if (unit <= 0) {
            return lines.mapIndexed { i, raw ->
                Indent2Line2(i, leadingOf(raw), raw, 0, Indent2Probe2.INVALID)
            }
        }
        var prevLevel = 0
        return lines.mapIndexed { i, raw ->
            val leading = leadingOf(raw)
            val rawLevel = leading.glyphCount / unit
            val residual = leading.glyphCount % unit
            val mark = when {
                rawLevel > prevLevel + 1 -> Indent2Probe2.CLAMPED
                residual != 0 -> Indent2Probe2.ASSUMED
                else -> Indent2Probe2.PLAIN
            }
            val level = if (rawLevel > prevLevel + 1) prevLevel + 1 else rawLevel
            prevLevel = level
            Indent2Line2(i, leading, raw, level, mark)
        }
    }

    /**
     * 行宽分布：短 / 中 / 长三档计数 + 四档直方；空行表返回全零分布。
     */
    fun widthDistribution(lines: List<String>): Indent2WidthDist2 {
        if (lines.isEmpty()) {
            return Indent2WidthDist2(0, 0, 0.0, 0, 0, 0, List(4) { 0 })
        }
        val widths = lines.map { it.length }
        val buckets = MutableList(4) { 0 }
        var short = 0
        var medium = 0
        var long = 0
        widths.forEach { w ->
            val bucket = when {
                w < SHORT_LIMIT -> 0
                w < SHORT_LIMIT + BUCKET_WIDTH -> 1
                w < LONG_LIMIT -> 2
                else -> 3
            }
            buckets[bucket]++
            when {
                w < SHORT_LIMIT -> short++
                w < LONG_LIMIT -> medium++
                else -> long++
            }
        }
        val total = widths.sum()
        return Indent2WidthDist2(
            lineCount = widths.size,
            maxWidth = widths.maxOrNull() ?: 0,
            avgWidth = total.toDouble() / widths.size,
            shortCount = short,
            mediumCount = medium,
            longCount = long,
            buckets = buckets,
        )
    }

    /**
     * 整份分析：单位推断 → 层级修补 → 行宽分布 → 混用 / 修补计数 → 整份三态收口。
     *
     * 整份标记优先级：INVALID > CLAMPED > ASSUMED > PLAIN。
     */
    fun analyze(lines: List<String>): Indent2Report2 {
        if (lines.isEmpty()) {
            return Indent2Report2(
                lines = emptyList(),
                unit = Indent2Unit2(0, '?', Indent2Probe2.INVALID),
                width = Indent2WidthDist2(0, 0, 0.0, 0, 0, 0, List(4) { 0 }),
                mixedCount = 0,
                repairedCount = 0,
                mark = Indent2Probe2.INVALID,
            )
        }
        val unit = inferUnit(lines)
        val leveled = repairLevels(lines, unit.unit)
        val width = widthDistribution(lines)
        val mixedCount = leveled.count { it.mixed }
        val repairedCount = leveled.count { it.mark == Indent2Probe2.CLAMPED }

        val mark = when {
            leveled.any { it.mark == Indent2Probe2.INVALID } || unit.mark == Indent2Probe2.INVALID ->
                Indent2Probe2.INVALID
            leveled.any { it.mark == Indent2Probe2.CLAMPED } || unit.mark == Indent2Probe2.CLAMPED ->
                Indent2Probe2.CLAMPED
            leveled.any { it.mark == Indent2Probe2.ASSUMED } || unit.mark == Indent2Probe2.ASSUMED ->
                Indent2Probe2.ASSUMED
            else -> Indent2Probe2.PLAIN
        }
        return Indent2Report2(leveled, unit, width, mixedCount, repairedCount, mark)
    }
}
