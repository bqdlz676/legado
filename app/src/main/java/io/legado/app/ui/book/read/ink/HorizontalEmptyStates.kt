package io.legado.app.ui.book.read.ink

/**
 * 落文 · 横排（D20 现代文学）三处真空态的文案与判定（长计划 N-003）。
 *
 * 为什么横排要单独一套空态：竖排的空态回答的是「书/章/页」是否就绪（见 [InkEmptyStates]），
 * 横排多了三类「列表型」空态——目录、书摘、正文段落——它们的兜底不是等章加载，而是
 * 「这本书本来就没有这个东西」，两种空态的处置完全不同（前者要等，后者要引导）。
 *
 * 口径：纯 Kotlin、不持状态、不用资源 id；文案在这里是真理，UI 只取用。
 */
object HorizontalEmptyStates {

    /** 横排空态三处：正文 / 目录 / 书摘。 */
    enum class Slot { BODY, TOC, DIGEST }

    data class HorizontalEmptyHint(
        val slot: Slot,
        val title: String,
        val detail: String,
    )

    const val TITLE_BODY = "本章暂无正文"
    const val DETAIL_BODY = "横排只显示现代文段落；古籍竖排请切回竖排模式"

    const val TITLE_TOC = "本书暂无目录"
    const val DETAIL_TOC = "章节还没解析出来；可以按进度继续读，或回到书架重新打开"

    const val TITLE_DIGEST = "还没有书摘"
    const val DETAIL_DIGEST = "选中一段正文即可存为书摘，之后会按章节排在这里"

    fun hintFor(slot: Slot): HorizontalEmptyHint = when (slot) {
        Slot.BODY -> HorizontalEmptyHint(Slot.BODY, TITLE_BODY, DETAIL_BODY)
        Slot.TOC -> HorizontalEmptyHint(Slot.TOC, TITLE_TOC, DETAIL_TOC)
        Slot.DIGEST -> HorizontalEmptyHint(Slot.DIGEST, TITLE_DIGEST, DETAIL_DIGEST)
    }

    /**
     * 目录空判定：章节列表为空，或全部章节名都不可用（全空白 / 全是占位符）才算空。
     * 为什么不是「size == 0」就够：实测有书返回 3 条空名章节，列表非空但用户看到三行空白，
     * 比真正的空目录更像坏了，所以按「可用名」计数。
     */
    fun isTocEmpty(chapterTitles: List<String?>): Boolean =
        chapterTitles.none { !it.isNullOrBlank() }

    /**
     * 书摘空判定：条目为空，或全部条目正文不可用（空串 / 纯空白）才算空。
     * 为什么不看条数：删改后可能留下空壳条目，按条数判会把「0 条有内容」显示成「有书摘」。
     */
    fun isDigestEmpty(digestBodies: List<String?>): Boolean =
        digestBodies.none { !it.isNullOrBlank() }
}
