package io.legado.app.ui.book.read.ink

/**
 * 朗读字位 → 页内偏移的口径件（纯 JVM）。
 *
 * 断点回源（`origin/bc-1210`）：
 *  - 引擎 `TextPage.upPageAloudSpan(aloudSpanStart)`（`page/entities/TextPage.kt:223-245`）
 *    以**章内容坐标**行走：每行的步长是 `line.text.length + (if (line.isParagraphEnd) 1 else 0)`，
 *    即段尾行的换行符**计入**偏移；`startsHere = aloudSpanStart in [lineStart, lineStart + lineLength)`，
 *    命中行从该列开始点亮直到段尾。
 *  - 因此页内起点必须是「章内起点 − 该页在章内的起点」，两者同一坐标系；任何「±1 校正」
 *    （例如按可见字数而非含换行的内容长度累加）都会在**跨段页**上把高亮整体挪一个字。
 *
 * 本件只做这一个减法并把「不可信输入」显式化：起点落在页之前返回 `null`（调用侧不点亮），
 * 不把负数硬夹成 0（那会把「高亮还没到本页」显示成「从本页第一个字开始读」）。
 */
object InkAloudPageOffsetCore {

    /**
     * 把章内朗读起点换算成页内偏移。
     *
     * @param chapterStart 朗读起点章内偏移（`AloudSnapshot.chapterStart`，内容坐标，含段尾换行）。
     * @param pageChapterPosition 本页在章内的起点偏移（`TextPage.chapterPosition`，同一坐标系）。
     * @return 页内偏移（0 基，可直接喂 `upPageAloudSpan`）；起点早于本页起点时返回 `null`。
     */
    fun pageLocalStart(chapterStart: Int, pageChapterPosition: Int): Int? {
        if (chapterStart < 0 || pageChapterPosition < 0) return null
        val local = chapterStart - pageChapterPosition
        return if (local < 0) null else local
    }
}
