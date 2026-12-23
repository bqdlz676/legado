package io.legado.app.ui.book.read.ink

/**
 * 选区纯数据模型（纯 JVM，无 View / Context / Composition 引用）。
 *
 * 对应旧面 `TextPos(relativePagePos, lineIndex, columnIndex)`（旧：
 * `app/src/main/java/io/legado/app/ui/book/read/page/entities/TextPos.kt:10-65`）：
 * ink 竖排引擎字位表直接给出章正文流偏移，旧三级坐标（相对页 / 行 / 列）由
 * View 层命中检测折算为本模型的 [InkSelectionAnchor]，core 只认偏移与页序号。
 *
 * 不变式：
 *  - 全部为不可变纯数据；不持有 `MutableState` / `@Composable` 回调 / 框架类型；
 *  - [InkSelectionDraft.start] 与 [InkSelectionDraft.end] 归一为
 *    `start.offset <= end.offset`；跨页可成立，跨章不成立（跨章拒绝在控制器层）；
 *  - 偏移口径为章正文偏移（不含标题长度），布局偏移换算见 [InkSelectionCore]。
 */

/** 选区锚点：章正文流内偏移（0 起）+ 所在页序号。 */
data class InkSelectionAnchor(
    val offset: Int,
    val pageIndex: Int,
)

/**
 * 可选中的字位槽：View 层把引擎页字位表转换成纯数据灌入，core 不持有 View。
 *
 * @param offset 章正文流内偏移。
 * @param pageIndex 字位所在页序号。
 * @param paragraphStart 所属段首字偏移（含）。
 * @param paragraphEnd 所属段尾偏移（不含）。
 * @param char 字位字符（词 / 段吸附与文本提取兜底用）。
 * @param isTitle 字位是否属于章节标题行（旧标题行拒绝口径：`ContentTextView.kt:1709`）。
 */
data class InkGlyphSlot(
    val offset: Int,
    val pageIndex: Int,
    val paragraphStart: Int,
    val paragraphEnd: Int,
    val char: Char,
    val isTitle: Boolean = false,
)

/** 选区粒度：字 / 词 / 段三级。 */
enum class InkSelectionLevel {

    /** 单字：落点单列字位兜底。 */
    GLYPH,

    /** 词：BreakIterator 词边界吸附（旧 `ReadView.kt:225`）。 */
    WORD,

    /** 段：整段首尾（旧 `ReadView.kt:720-737`）。 */
    PARAGRAPH,
}

/**
 * 选区草稿。
 *
 * @param start 起点锚点（归一后不晚于终点）。
 * @param end 终点锚点。
 * @param level 本次吸附粒度。
 * @param selectedText 选中文本（章正文子串，段末换行口径同旧 `getSelectedText`）。
 * @param flipped 拖动中起终点是否发生过交叉（对应旧反向光标
 *    `reverseStartCursor / reverseEndCursor`，旧 `ContentTextView.kt:706-711,729-735`）。
 */
data class InkSelectionDraft(
    val start: InkSelectionAnchor,
    val end: InkSelectionAnchor,
    val level: InkSelectionLevel,
    val selectedText: String,
    val flipped: Boolean = false,
) {

    /** 选区内字数（终点偏移 - 起点偏移）。 */
    val length: Int get() = end.offset - start.offset

    /** 起终点是否落在不同页（跨页选区）。 */
    val isCrossPage: Boolean get() = start.pageIndex != end.pageIndex

    /** 摘录是否含可高亮文本（非纯 `\r` / `\n`；旧 `ContentTextView.kt:1976`）。 */
    val hasHighlightableText: Boolean
        get() = selectedText.any { it != '\r' && it != '\n' }
}
