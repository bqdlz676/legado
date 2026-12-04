package io.legado.app.core.reading.position

/**
 * 正文拓扑边界：每章段数 [chapters] + 段长查询注入器 [paragraphLengthOf]；位置钳制与
 * 推进 / 回退的合法性判定只读本类，不持有正文文本、不读平台状态。
 *
 * 〔为何段长走注入器而不是内置文本〕core 纯净层不碰加载与排版：段长来自排版引擎分段结果，
 * 由接线层把 `(chapter, paragraph) -> 段字符数` 注进来；本类只做边界算术，换字号 / 换设备
 * 只换注入结果，规则不变。
 *
 * @param chapters [chapters[c]] = 第 c 章段数；空列表表示尚无正文拓扑（退化边界）。
 * @param paragraphLengthOf 段长查询；越界章 / 段由本类兜底返回 0，注入器自身不必重复判脏。
 */
class PositionBounds(
    private val chapters: List<Int>,
    private val paragraphLengthOf: (chapterIndex: Int, paragraphIndex: Int) -> Int,
) {

    /** 钳制结果：[position] 为落到最近合法位置的新锚；[clamped] = true 表示原值曾越界。 */
    data class Clamped(
        val position: ReadPosition,
        val clamped: Boolean,
    )

    /** 章节总数；0 = 拓扑为空（尚无正文）。 */
    val chapterCount: Int get() = chapters.size

    /** 第 [chapterIndex] 章段数；越界章返回 0。 */
    fun paragraphCount(chapterIndex: Int): Int =
        chapters.getOrNull(chapterIndex)?.coerceAtLeast(0) ?: 0

    /** 段字符数；越界章 / 段或注入器给负值时兜底 0，推进算术按空段处理。 */
    fun lengthOf(chapterIndex: Int, paragraphIndex: Int): Int {
        if (chapterIndex < 0 || chapterIndex >= chapters.size) return 0
        if (paragraphIndex < 0 || paragraphIndex >= paragraphCount(chapterIndex)) return 0
        return paragraphLengthOf(chapterIndex, paragraphIndex).coerceAtLeast(0)
    }

    /** 书首合法位置：首章首段偏移 0；空拓扑退化到 (0, 0, 0)。 */
    fun firstPosition(bookId: String): ReadPosition =
        ReadPosition(bookId, chapterIndex = 0, paragraphIndex = 0, charOffset = 0)

    /** 书末合法位置：末章末段段末边界；空拓扑退化到 (0, 0, 0)。 */
    fun lastPosition(bookId: String): ReadPosition {
        if (chapters.isEmpty()) return ReadPosition(bookId, 0, 0, 0)
        val lastChapter = chapters.lastIndex
        val lastParagraph = (paragraphCount(lastChapter) - 1).coerceAtLeast(0)
        return ReadPosition(
            bookId = bookId,
            chapterIndex = lastChapter,
            paragraphIndex = lastParagraph,
            charOffset = lengthOf(lastChapter, lastParagraph),
        )
    }

    /**
     * 越界钳制：章 → 段 → 偏移逐级贴到最近合法位置；任一级贴过都标 [Clamped.clamped] = true。
     * 书号原样保留（边界不认身份键，跨书归属由上层判）。
     */
    fun clamp(pos: ReadPosition): Clamped {
        if (chapters.isEmpty()) {
            return Clamped(
                position = ReadPosition(pos.bookId, 0, 0, 0),
                clamped = true,
            )
        }

        var clamped = false

        var chapter = pos.chapterIndex
        if (chapter < 0) {
            chapter = 0
            clamped = true
        } else if (chapter > chapters.lastIndex) {
            chapter = chapters.lastIndex
            clamped = true
        }

        val paragraphTotal = paragraphCount(chapter)
        var paragraph = pos.paragraphIndex
        if (paragraph < 0) {
            paragraph = 0
            clamped = true
        } else if (paragraph >= paragraphTotal) {
            paragraph = (paragraphTotal - 1).coerceAtLeast(0)
            clamped = true
        }

        val length = lengthOf(chapter, paragraph)
        var offset = pos.charOffset
        if (offset < 0) {
            offset = 0
            clamped = true
        } else if (offset > length) {
            offset = length
            clamped = true
        }

        return Clamped(
            position = ReadPosition(pos.bookId, chapter, paragraph, offset),
            clamped = clamped,
        )
    }
}
