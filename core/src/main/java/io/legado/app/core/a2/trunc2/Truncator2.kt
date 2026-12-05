package io.legado.app.core.a2.trunc2

/**
 * 截断省略内核（纯计算）。
 *
 * 职责边界：只吃 `String` 与宽度预算，不读文件、不接 IO、不持线程；
 * 显示宽度测算 → 省略号占位预留 → 词 / 字边界落刀 → 不可截断处标注，全部纯函数。
 * 实际换行、断行排版归上层引擎，本件只给前缀与回执。
 *
 * 宽度口径自包含：CJK / 全角 / emoji 记双宽，组合附加符与控制符记零宽，表外码点兜底窄宽；
 * 与既有 `a2/width2`、`a2/align2` 互不 import。
 */
object Truncator2 {

    /** 默认省略号。 */
    const val DEFAULT_ELLIPSIS: String = "…"

    /** 按显示宽度截断主入口。 */
    fun truncate(
        text: String,
        maxWidth: Int,
        ellipsis: String = DEFAULT_ELLIPSIS,
        boundary: Boundary2 = Boundary2.CHAR,
        allowOverflow: Boolean = false,
    ): TruncResult2 {
        if (maxWidth < 0) return invalid(text)
        if (text.isEmpty()) return invalid(text)

        val total = displayWidth(text)
        if (total <= maxWidth) {
            return TruncResult2(text, text, "", total, total, Boundary2.NONE, TruncMark2.PLAIN, false)
        }

        val ellipsisWidth = displayWidth(ellipsis)
        val budget = maxWidth - ellipsisWidth
        if (budget < 0) {
            // 省略号本身宽过预算：允许越界则只挂省略号并记 CLAMPED，否则 INVALID。
            val mark = if (allowOverflow) TruncMark2.CLAMPED else TruncMark2.INVALID
            return TruncResult2(text, "", ellipsis, total, 0, Boundary2.NONE, mark, true)
        }

        val prefix = greedyPrefix(text, budget)
        var effectiveBoundary = boundary
        var mark = TruncMark2.PLAIN
        var nonTruncatable = false

        if (boundary == Boundary2.WORD) {
            val trimmed = prefix.trimEnd()
            val lastSpace = trimmed.lastIndexOf(' ')
            val nextChar = text.getOrNull(prefix.length)
            val nextIsBoundary = nextChar == null || nextChar.isWhitespace()
            if (lastSpace >= 0 && nextIsBoundary) {
                // 前缀末词整体装入预算、后继恰为空白，词边界自然成立，整段保留。
                return applyWordCut(text, trimmed, ellipsis, total, maxWidth, false)
            }
            if (lastSpace >= 0) {
                // 预算在词内耗尽，回退到上一个空格前的整词，回执统一在 applyWordCut 组装。
                val backed = trimmed.substring(0, lastSpace).trimEnd()
                return applyWordCut(text, backed, ellipsis, total, maxWidth, backed.isEmpty())
            }
            // 词内无空格断点，回退字边界，记推定 + 不可截断。
            effectiveBoundary = Boundary2.CHAR
            mark = TruncMark2.ASSUMED
            nonTruncatable = true
        }

        if (prefix.isEmpty()) nonTruncatable = true
        val keptWidth = displayWidth(prefix)
        if (keptWidth + ellipsisWidth > maxWidth) mark = TruncMark2.CLAMPED
        return TruncResult2(text, prefix, ellipsis, total, keptWidth, effectiveBoundary, mark, nonTruncatable)
    }

    /** 词边界落刀回执组装（抽出便于回写前缀后统一对账）。 */
    private fun applyWordCut(
        text: String,
        prefix: String,
        ellipsis: String,
        total: Int,
        maxWidth: Int,
        nonTruncatable: Boolean,
    ): TruncResult2 {
        val keptWidth = displayWidth(prefix)
        val ellipsisWidth = displayWidth(ellipsis)
        val mark = if (keptWidth + ellipsisWidth > maxWidth) TruncMark2.CLAMPED else TruncMark2.PLAIN
        return TruncResult2(text, prefix, ellipsis, total, keptWidth, Boundary2.WORD, mark, nonTruncatable)
    }

    /** 预算内贪心取前缀：零宽组合符跟随前一可见码点，不单独成段。 */
    private fun greedyPrefix(text: String, budget: Int): String {
        val sb = StringBuilder()
        var used = 0
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val w = widthOf(cp)
            if (used + w > budget) break
            sb.append(String(Character.toChars(cp)))
            used += w
            i += Character.charCount(cp)
        }
        return sb.toString()
    }

    /** 整串显示宽度。 */
    fun displayWidth(text: String): Int {
        var total = 0
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            total += widthOf(cp)
            i += Character.charCount(cp)
        }
        return total
    }

    /** 单码点宽度判定。 */
    private fun widthOf(cp: Int): Int = when {
        isControl(cp) -> 0
        isCombining(cp) -> 0
        isEmoji(cp) -> 2
        isWide(cp) -> 2
        else -> 1
    }

    private fun invalid(text: String): TruncResult2 = TruncResult2(
        text = text,
        kept = "",
        ellipsis = "",
        totalWidth = displayWidth(text),
        keptWidth = 0,
        boundary = Boundary2.NONE,
        mark = TruncMark2.INVALID,
        nonTruncatable = true,
    )

    private fun isControl(cp: Int): Boolean = cp in 0x0000..0x001F || cp in 0x007F..0x009F

    private fun isCombining(cp: Int): Boolean = when {
        cp in 0x0300..0x036F -> true
        cp in 0x1AB0..0x1AFF -> true
        cp in 0x1DC0..0x1DFF -> true
        cp in 0x20D0..0x20FF -> true
        cp in 0xFE20..0xFE2F -> true
        cp in 0xFE00..0xFE0F -> true
        cp == 0x200B || cp == 0x200C || cp == 0x200D -> true
        else -> false
    }

    private fun isEmoji(cp: Int): Boolean = when {
        cp in 0x1F300..0x1F9FF -> true
        cp in 0x1FA00..0x1FAFF -> true
        cp in 0x2600..0x26FF -> true
        cp in 0x2700..0x27BF -> true
        cp in 0x1F1E6..0x1F1FF -> true
        else -> false
    }

    private fun isWide(cp: Int): Boolean = when {
        cp in 0x1100..0x115F -> true
        cp in 0x2E80..0x2EF3 -> true
        cp in 0x2F00..0x2FDF -> true
        cp in 0x3000..0x303E -> true
        cp in 0x3040..0x30FF -> true
        cp in 0x3100..0x312F -> true
        cp in 0x3130..0x318F -> true
        cp in 0x3190..0x319F -> true
        cp in 0x31C0..0x31EF -> true
        cp in 0x3200..0x32FF -> true
        cp in 0x3300..0x33FF -> true
        cp in 0x3400..0x4DBF -> true
        cp in 0x4E00..0x9FFF -> true
        cp in 0xA000..0xA4CF -> true
        cp in 0xAC00..0xD7AF -> true
        cp in 0xF900..0xFAFF -> true
        cp in 0xFE30..0xFE4F -> true
        cp in 0xFF00..0xFF60 -> true
        cp in 0xFFE0..0xFFE6 -> true
        cp in 0x20000..0x2A6DF -> true
        cp in 0x2A700..0x2B73F -> true
        cp in 0x2B740..0x2B81F -> true
        cp in 0x2B820..0x2CEAF -> true
        cp in 0x2F800..0x2FA1F -> true
        else -> false
    }
}
