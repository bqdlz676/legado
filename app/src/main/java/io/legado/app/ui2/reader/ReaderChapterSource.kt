package io.legado.app.ui2.reader

import io.legado.app.model.ReadBook

/**
 * 新皮 ↔ 老阅读模型的窄桥：只取章节正文纯文本与阅读字符偏移，
 * 不承接老皮排版 / 分页 / 翻页任何类。
 *
 * 数据源沿用老链路已有状态：
 *  - 章节正文：[ReadBook.curTextChapter] 已排版章节的 `getContent()`；
 *  - 阅读偏移：[ReadBook.durChapterPos]（章节内字符偏移，非页序号）。
 * 章节尚未加载完成时返回空串 / 0，由分页器空页兜底，不崩。
 */
internal object ReaderChapterSource {

    /** 当前章节正文纯文本（不含章节标题）；无加载章节时为空串。 */
    fun chapterText(): String = ReadBook.curTextChapter?.getContent().orEmpty()

    /** 当前阅读位置（章节内字符偏移，0 基）；负值夹到 0。 */
    fun chapterOffset(): Int = ReadBook.durChapterPos.coerceAtLeast(0)
}
