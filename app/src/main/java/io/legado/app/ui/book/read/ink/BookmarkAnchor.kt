package io.legado.app.ui.book.read.ink

/**
 * 书签锚点（长计划 N-042）——纯逻辑，只有「算」没有「存」。
 *
 * 为什么书签要按字符偏移而不是页序：页序随字号变，归档的书签会在换字号后指到别的段落；
 * `Bookmark.chapterPos` 存的正是章内字符偏移，本就与排版无关，本件只是把这件事实说清楚。
 *
 * 三条口径与反例：
 *  1. **同一点重复点两下只算一条**：连点两次会落两条时间不同、位置相同的书签，列表里看着像 bug。
 *     容差取 1 字：手指在同一行的抖动不会跨过一整个字。
 *  2. **摘录取当前页首 24 字**：列表里只显示一行；取整章会撑爆卡片，取 0 字等于没有引文。
 *  3. **偏移越界夹到 0**：章首上翻 / 缓存未就绪会给出负值，负 offset 写进数据库会让「跳到书签」定位失败。
 */
object BookmarkAnchor {

    /** 摘录字数上限：卡片一行能放下的量。 */
    const val EXCERPT_CHARS = 24

    /** 判重容差（字符）：同一行内的抖动视为同一处。 */
    const val SAME_SPOT_TOLERANCE = 1

    /** 一条待写入的书签。 */
    data class Anchor(
        val chapterIndex: Int,
        val chapterPos: Int,
        val chapterName: String,
        val excerpt: String,
    )

    /**
     * @param chapterIndex 章节序号
     * @param chapterPos 章内字符偏移（ReadBook.durChapterPos 同一口径）
     * @param chapterName 章名；空则留空由列表兜底
     * @param pageText 当前页文字（作摘录来源）
     */
    fun build(
        chapterIndex: Int,
        chapterPos: Int,
        chapterName: String?,
        pageText: String?,
    ): Anchor = Anchor(
        chapterIndex = chapterIndex.coerceAtLeast(0),
        chapterPos = chapterPos.coerceAtLeast(0),
        chapterName = chapterName?.trim().orEmpty(),
        excerpt = excerptOf(pageText),
    )

    /** 摘录：去空白后取前 [EXCERPT_CHARS] 字；不足则原样，空则空串（不编造省略号）。 */
    fun excerptOf(pageText: String?): String {
        val body = pageText?.filterNot { it.isWhitespace() }.orEmpty()
        return if (body.length <= EXCERPT_CHARS) body else body.take(EXCERPT_CHARS) + "…"
    }

    /** 是否已存在同一处书签（章节相同且偏移在容差内）。 */
    fun isDuplicate(candidate: Anchor, existing: List<Anchor>): Boolean =
        existing.any { old ->
            old.chapterIndex == candidate.chapterIndex &&
                kotlin.math.abs(old.chapterPos - candidate.chapterPos) <= SAME_SPOT_TOLERANCE
        }

    /** 书签在章内的千分位描述，给列表右侧那行小字用（0 字符也算 0.0%，不显示 NaN）。 */
    fun permille(chapterPos: Int, chapterChars: Int): String {
        if (chapterChars <= 0) return "0.0%"
        val safePos = chapterPos.coerceIn(0, chapterChars)
        val permille = safePos * 1000 / chapterChars
        return "${permille / 10}.${permille % 10}%"
    }
}
