package io.legado.app.core.text.layout.scroll

/**
 * 纸带坐标 ↔ 行 / 章节映射：offset 查行、行查 offset、章首 offset、章内阅读比例。
 *
 * 〔互逆口径〕[lineToOffset] 取行顶 y；[offsetToLine] 取包含该 y 的行（半开 [top, bottom)）。
 * 对任意合法行 o：offsetToLine(lineToOffset(o)) == o；越界 / 空纸带返 null。
 *
 * 〔章内比例口径〕[chapterProgress] 取映射当前光标行在指定章内的归一位置：
 * 章首行 0.0、章末行 1.0；光标在章前钳 0.0、章后钳 1.0；单行章记 1.0；章不存在 0.0。
 * 光标行由构造注入；不注入时按纸带首行计，空纸带光标为 null。
 */
class ScrollMapping private constructor(
    private val lines: List<ScrollLine>,
    private val cursorOrdinal: Int?,
) {
    /** offset → 包含该 y 的全局行序号；空纸带 / 越界返 null。 */
    fun offsetToLine(offset: Int): Int? {
        if (lines.isEmpty()) return null
        var lo = 0
        var hi = lines.size - 1
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            val line = lines[mid]
            when {
                offset < line.top -> hi = mid - 1
                offset >= line.bottom -> lo = mid + 1
                else -> return line.ordinal
            }
        }
        return null
    }

    /** 行序号 → 行顶 y；序号越界 / 空纸带返 null。 */
    fun lineToOffset(ordinal: Int): Int? {
        if (ordinal < 0 || ordinal >= lines.size) return null
        return lines[ordinal].top
    }

    /** 章序号 → 章首行顶 y；章不存在返 null。 */
    fun offsetOfChapter(chapterIndex: Int): Int? {
        val range = chapterRange(chapterIndex) ?: return null
        return lines[range.first].top
    }

    /**
     * 光标在 chapterIndex 章内的比例 0.0..1.0；章不存在 0.0，单行章 1.0。
     * 光标缺省落首行；越出章界按最近端点钳，不回抛。
     */
    fun chapterProgress(chapterIndex: Int): Double {
        val range = chapterRange(chapterIndex) ?: return 0.0
        val start = range.first
        val end = range.last
        if (start == end) return 1.0
        val cursor = when {
            cursorOrdinal == null -> start
            cursorOrdinal < start -> start
            cursorOrdinal > end -> end
            else -> cursorOrdinal
        }
        return (cursor - start).toDouble() / (end - start)
    }

    /** 章首末行序号区间；连续同章归一段，章号重复出现取首段。 */
    private fun chapterRange(chapterIndex: Int): IntRange? {
        val start = lines.indexOfFirst { it.chapterIndex == chapterIndex }
        if (start < 0) return null
        var end = start
        while (end + 1 < lines.size && lines[end + 1].chapterIndex == chapterIndex) {
            end += 1
        }
        return start..end
    }

    companion object {
        /** 由纸带派生映射；cursorOrdinal 为当前阅读行（供章内比例），可空。 */
        fun of(lines: List<ScrollLine>, cursorOrdinal: Int? = null): ScrollMapping =
            ScrollMapping(lines, cursorOrdinal)
    }
}
