package io.legado.app.core.text.layout.paginate

/**
 * 单行排版输入：行高、段落首行、与下一行同页的绑定标记、章节归属，全部由断行/段落层注入。
 *
 * 为什么行高随行走：同页可混排正文行、标题行、夹注行，高度不一；分页不能假设等行高，
 * 故每行自带高度，分页器只按高度分账，不回查字体度量。
 *
 * @property text 行文本；分页不解析文本，仅留痕供上层回源。
 * @property height 行高（px）；由排版层量出，本件不做字号换算。
 * @property isParagraphStart 是否段落首行；供上层段首缩进/留白取用，分页不据此拆页。
 * @property keepWithNext 是否与下一行绑定同页（标题/小标题不与正文首行分离）。
 * @property chapterIndex 所属章节序号；缺省 null 表示跨章片段未标章。
 */
data class PagedLine(
    val text: String,
    val height: Int,
    val isParagraphStart: Boolean,
    val keepWithNext: Boolean,
    val chapterIndex: Int? = null,
)

/**
 * 版面内边距：分页只消费上下边距；左右留给行内对齐层，此处留存供上层取用，不另立重复结构。
 */
data class PageInsets(
    val top: Int = 0,
    val bottom: Int = 0,
    val left: Int = 0,
    val right: Int = 0,
)

/**
 * 分页输入：行列 + 版面尺寸参数，全部由调用方注入；本件不读资产、不联网、不量字体。
 *
 * 〔可用高度口径〕每页正文可用高 = [pageSize] − 上下边距 − 页眉预留 − 页脚预留；
 * 页眉页脚是常驻带（书名/页码），不随正文滚动，故先扣再分行。
 *
 * @property lines 待分页行列；空列直出零页，不造占位页。
 * @property pageSize 整页视口高（px），含边距与页眉页脚带。
 * @property insets 上下左右内边距；分页只取 top/bottom。
 * @property headerHeight 页眉常驻带高（px）。
 * @property footerHeight 页脚常驻带高（px）。
 * @property lineGap 相邻行之间的行距（px）；页内首行前不加行距。
 */
data class PagedInput(
    val lines: List<PagedLine>,
    val pageSize: Int,
    val insets: PageInsets = PageInsets(),
    val headerHeight: Int = 0,
    val footerHeight: Int = 0,
    val lineGap: Int = 0,
) {
    /** 每页正文可用高度；边距/页眉页脚超出整页高时可为负，此时每行按超页高独占一页。 */
    val usableHeight: Int
        get() = pageSize - insets.top - insets.bottom - headerHeight - footerHeight
}
