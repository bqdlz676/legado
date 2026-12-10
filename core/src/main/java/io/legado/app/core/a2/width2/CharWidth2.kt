package io.legado.app.core.a2.width2

/**
 * 字宽计算内核：东亚宽 / 窄、emoji 与组合符、代理对计数、累计宽度与截断点。
 *
 * 为什么自带区间表：纯 JVM 内核不依赖 ICU / 平台字体测量；宽体口径按 Unicode
 * East Asian Width 的 W / F 常用区间落静态表，表外码点一律兜底窄宽并记 ASSUMED，
 * 不抛异常、不读配置。
 */
object CharWidth2 {

    /** 把 UTF-16 串拆成码点序列（代理对计 1 个码点）。 */
    fun codepoints(text: String): List<Int> {
        val out = ArrayList<Int>()
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            out.add(cp)
            i += Character.charCount(cp)
        }
        return out
    }

    /** 代理对个数：高代理 + 紧随低代理计 1。 */
    fun surrogatePairCount(text: String): Int {
        var count = 0
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (cp > 0xFFFF) count++
            i += Character.charCount(cp)
        }
        return count
    }

    /** 组合附加符（含零宽格式符）个数。 */
    fun combiningCount(text: String): Int =
        codepoints(text).count { isCombining(it) }

    /** 单码点宽度判定。 */
    fun widthOf(cp: Int): GlyphWidth2 = when {
        isControl(cp) -> GlyphWidth2(cp, WidthKind2.CONTROL, 0, WidthMark2.PLAIN)
        isCombining(cp) -> GlyphWidth2(cp, WidthKind2.COMBINING, 0, WidthMark2.PLAIN)
        isEmoji(cp) -> GlyphWidth2(cp, WidthKind2.EMOJI, 2, WidthMark2.PLAIN)
        isWide(cp) -> GlyphWidth2(cp, WidthKind2.WIDE, 2, WidthMark2.PLAIN)
        isPrivateUse(cp) -> GlyphWidth2(cp, WidthKind2.UNKNOWN, 1, WidthMark2.ASSUMED)
        else -> GlyphWidth2(cp, WidthKind2.NARROW, 1, WidthMark2.PLAIN)
    }

    /** 整串累计显示宽度。 */
    fun displayWidth(text: String): Int =
        codepoints(text).sumOf { widthOf(it).width }

    /** 无预算全量分析。 */
    fun analyze(text: String): WidthRun2 {
        if (text.isEmpty()) return invalidRun(text)
        val cps = codepoints(text)
        var total = 0
        var combining = 0
        var emoji = 0
        var assumed = false
        for (cp in cps) {
            val g = widthOf(cp)
            total += g.width
            if (g.kind == WidthKind2.COMBINING) combining++
            if (g.kind == WidthKind2.EMOJI) emoji++
            if (g.mark == WidthMark2.ASSUMED) assumed = true
        }
        val mark = if (assumed) WidthMark2.ASSUMED else WidthMark2.PLAIN
        return WidthRun2(
            text = text,
            prefix = text,
            totalWidth = total,
            prefixWidth = total,
            codepointCount = cps.size,
            surrogatePairCount = surrogatePairCount(text),
            combiningCount = combining,
            emojiCount = emoji,
            mark = mark,
        )
    }

    /**
     * 按宽度预算截断：在合法码点边界处切前缀；零宽组合符跟随前一可见码点。
     * 超预算记 CLAMPED；负预算 / 空串记 INVALID；表外码点兜底记 ASSUMED。
     */
    fun breakByWidth(text: String, maxWidth: Int): WidthRun2 {
        if (text.isEmpty() || maxWidth < 0) return invalidRun(text)
        val cps = codepoints(text)
        val prefixBuf = StringBuilder()
        var used = 0
        var combining = 0
        var emoji = 0
        var assumed = false
        var truncated = false
        for (cp in cps) {
            val g = widthOf(cp)
            val fits = used + g.width <= maxWidth
            if (!fits) {
                truncated = true
                if (g.width == 0) continue // 零宽符越过预算也不单独成段
                break
            }
            prefixBuf.append(String(Character.toChars(cp)))
            used += g.width
            if (g.kind == WidthKind2.COMBINING) combining++
            if (g.kind == WidthKind2.EMOJI) emoji++
            if (g.mark == WidthMark2.ASSUMED) assumed = true
        }
        val total = cps.sumOf { widthOf(it).width }
        val mark = when {
            truncated -> WidthMark2.CLAMPED
            assumed -> WidthMark2.ASSUMED
            else -> WidthMark2.PLAIN
        }
        return WidthRun2(
            text = text,
            prefix = prefixBuf.toString(),
            totalWidth = total,
            prefixWidth = used,
            codepointCount = cps.size,
            surrogatePairCount = surrogatePairCount(text),
            combiningCount = combining,
            emojiCount = emoji,
            mark = mark,
        )
    }

    private fun invalidRun(text: String): WidthRun2 = WidthRun2(
        text = text,
        prefix = "",
        totalWidth = 0,
        prefixWidth = 0,
        codepointCount = codepoints(text).size,
        surrogatePairCount = surrogatePairCount(text),
        combiningCount = 0,
        emojiCount = 0,
        mark = WidthMark2.INVALID,
    )

    private fun isControl(cp: Int): Boolean = cp in 0x0000..0x001F || cp in 0x007F..0x009F

    private fun isCombining(cp: Int): Boolean = when {
        cp in 0x0300..0x036F -> true
        cp in 0x1AB0..0x1AFF -> true
        cp in 0x1DC0..0x1DFF -> true
        cp in 0x20D0..0x20FF -> true
        cp in 0xFE20..0xFE2F -> true
        cp in 0xFE00..0xFE0F -> true // 变体选择符，零宽
        cp == 0x200B || cp == 0x200C || cp == 0x200D -> true
        else -> false
    }

    private fun isEmoji(cp: Int): Boolean = when {
        cp in 0x1F300..0x1F9FF -> true
        cp in 0x1FA00..0x1FAFF -> true
        cp in 0x2600..0x26FF -> true
        cp in 0x2700..0x27BF -> true
        cp in 0x1F1E6..0x1F1FF -> true // 区域指示符
        else -> false
    }

    private fun isWide(cp: Int): Boolean = when {
        cp in 0x1100..0x115F -> true // 谚文辅音字母
        cp in 0x2E80..0x2EF3 -> true // CJK 部首补充
        cp in 0x2F00..0x2FDF -> true // 康熙部首
        cp in 0x3000..0x303E -> true // CJK 符号标点
        cp in 0x3040..0x30FF -> true // 假名
        cp in 0x3100..0x312F -> true // 注音字母
        cp in 0x3130..0x318F -> true // 谚文兼容字母
        cp in 0x3190..0x319F -> true // 汉文训读符号
        cp in 0x31C0..0x31EF -> true // CJK 笔画
        cp in 0x3200..0x32FF -> true // 带圈 CJK
        cp in 0x3300..0x33FF -> true // CJK 兼容
        cp in 0x3400..0x4DBF -> true // CJK 扩展 A
        cp in 0x4E00..0x9FFF -> true // CJK 统一表意
        cp in 0xA000..0xA4CF -> true // 彝文音节
        cp in 0xAC00..0xD7AF -> true // 谚文音节
        cp in 0xF900..0xFAFF -> true // CJK 兼容表意
        cp in 0xFE30..0xFE4F -> true // CJK 兼容横竖排
        cp in 0xFF00..0xFF60 -> true // 全角 ASCII
        cp in 0xFFE0..0xFFE6 -> true // 全角符号
        cp in 0x20000..0x2A6DF -> true // CJK 扩展 B
        cp in 0x2A700..0x2B73F -> true // CJK 扩展 C
        cp in 0x2B740..0x2B81F -> true // CJK 扩展 D
        cp in 0x2B820..0x2CEAF -> true // CJK 扩展 E
        cp in 0x2F800..0x2FA1F -> true // 兼容表意补充
        else -> false
    }

    private fun isPrivateUse(cp: Int): Boolean =
        cp in 0xE000..0xF8FF || cp in 0xF0000..0xFFFFD || cp in 0x100000..0x10FFFD
}
