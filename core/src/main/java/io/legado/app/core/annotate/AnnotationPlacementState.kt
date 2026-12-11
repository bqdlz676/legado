package io.legado.app.core.annotate

/**
 * 批注落点归属状态机：章 / 页 / 偏移三元锚点模型 + 章域 / 页域封闭判定 + 归属结论，纯规则内核
 * （零平台依赖，纯 JVM 可测；不读时钟、不持有视图、不 import `android.*` 与
 * `io.legado.app.ui.*`，纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 为什么归 core：批注落库前要先把「属于哪一章、落在哪一页、章内字符偏移多少」钉成三元锚点，
 * 并判定这条批注是同页 / 跨页、同章 / 跨章；页号与章域归属是给定分页拓扑后的纯数据口径，
 * 不依赖阅读页排版回调、不碰持久化读写。本件只持有不可变模型、作用域类型与结论结构，
 * 偏移落页与归属判定的纯函数实现见 [AnnotationPlacer]。
 *
 * 〔与同包既有件的分工〕
 * - [AnnotationAnchor]：拿旧片段 / 前后文指纹在新旧正文间做三级身份锚定，回答「批注钉回
 *   新正文哪个区间」；本件不做正文子串匹配，只记落点的章 / 页 / 偏移归属。
 * - [AnnotationMerger]：把同章首尾相接 / 重叠的区间折成合并段；本件不折并区间、不归集作者。
 * - [AnnotationValidity]：判修订后批注的有效性处境（原样有效 / 微改重锚 / 跨章移动 /
 *   整段删除失效 / 同文多解歧义）；本件不判失效，失效兜底出口仍归有效性链路。
 * - `ui/highlight` 的 CrossPageOffsetResolver / CrossPageHighlightMerger：高亮墨迹跨页
 *   片段的偏移换算与片段合并；本件只对批注记录做章 / 页归属判定，不碰墨迹片段续接，
 *   不另造五档标记 / 显隐夹层体系（夹层归 [HighlightLayerGrouping]）。
 *
 * 〔口径冻结〕
 * - 字符区间为 0 起始半开 `[start, end)`，与 [AnnotationAnchor] 同系；页序号为章内 0 起始。
 * - 分页窗口为半开区间 `[startOffset, endExclusive)`，窗口之间不重叠、不倒挂、按偏移升序；
 *   页号由上层排版分页完成后注入，本件不反推排版切点、不补缺失页。
 * - 跨章判定：起点章与终点章序号不同即 [ChapterScope.CrossChapter]；跨章段的页级归属拆分到
 *   两侧落点分别记账，本件不在跨章段上判页跨度。
 * - 全部非法输入（区间倒挂 / 负偏移、分页表为空、窗口倒挂重叠、偏移落不进任何窗口）一律落
 *   [PlacementOutcome.InsufficientData]，禁 `null` 兜底、禁猜默认页落点、禁静默降级。
 */
object AnnotationPlacementState {

    /**
     * 一章内一个分页窗口（不可变纯数据；判定只读，不就地改动）。
     *
     * @param pageIndex 章内页序号（0 起始）
     * @param startOffset 本页首页字符的章内偏移（含）
     * @param endExclusive 本页末页字符之后的偏移（不含）；须大于 [startOffset]
     */
    data class PageWindow(
        val pageIndex: Int,
        val startOffset: Int,
        val endExclusive: Int,
    )

    /**
     * 落点三元锚点（不可变纯数据）：章 / 页 / 偏移。
     *
     * 身份消歧仍归 [AnnotationAnchor] 锚定链路；本件只做归属记账，不在本件另造锚点体系。
     *
     * @param chapterIndex 所属章节序号（0 起始）
     * @param pageIndex 章内页序号（0 起始）；落页失败时不出现在 [PlacementOutcome.Placed] 中
     * @param offset 章内字符偏移（0 起始）
     */
    data class PlacementPoint(
        val chapterIndex: Int,
        val pageIndex: Int,
        val offset: Int,
    )

    /**
     * 章域归属：一条批注的起点与终点是否落在同一章。
     */
    sealed interface ChapterScope {

        /**
         * 同章批注：起终点属同一章。
         *
         * @param chapterIndex 所属章节序号（0 起始）
         */
        data class SameChapter(val chapterIndex: Int) : ChapterScope

        /**
         * 跨章批注：选区尾部延续到相邻 / 其他章节；[fromChapter] 为起点章，[toChapter] 为终点章，
         * 按章序升序记录。跨章移动后的身份复核归 [AnnotationValidity] 的 Moved 出口。
         *
         * @param fromChapter 起点章节序号（0 起始，较小者）
         * @param toChapter 终点章节序号（0 起始，较大者）
         */
        data class CrossChapter(val fromChapter: Int, val toChapter: Int) : ChapterScope
    }

    /**
     * 页域归属：一条批注在所属章内覆盖的页跨度。
     */
    sealed interface PageScope {

        /**
         * 同页批注：起终点落在同一分页窗口内。
         *
         * @param chapterIndex 所属章节序号
         * @param pageIndex 唯一落页的章内页序号（0 起始）
         */
        data class SamePage(
            val chapterIndex: Int,
            val pageIndex: Int,
        ) : PageScope

        /**
         * 跨页批注：选区从首页尾部延续到后续页；[startPage] 为起点页，[endPage] 为终点页，
         * 按页序升序。页内片段偏移换算归高亮续接链路，本件只记页跨度归属。
         *
         * @param chapterIndex 所属章节序号
         * @param startPage 起点页章内序号（0 起始）
         * @param endPage 终点页章内序号（0 起始，不小于 [startPage]）
         */
        data class CrossPage(
            val chapterIndex: Int,
            val startPage: Int,
            val endPage: Int,
        ) : PageScope
    }

    /**
     * 落点归属结论（不可变纯数据）：两端三元锚点 + 章域 / 页域归属 + 页位附注人话标签。
     *
     * @param start 起点落点（章 / 页 / 偏移）
     * @param end 终点落点（章 / 页 / 偏移；区间止端按覆盖的最后一个字符定位）
     * @param chapterScope 章域归属：同章 / 跨章
     * @param pageScope 页域归属：同页 / 跨页 / 跨章段
     * @param pageLabel 页位附注人话：单页「第 3 页批注」；跨页「第 3–5 页批注」；
     * 书名 / 章名前缀由导出层拼装，本件只给页位侧标签
     */
    data class Placement(
        val start: PlacementPoint,
        val end: PlacementPoint,
        val chapterScope: ChapterScope,
        val pageScope: PageScope,
        val pageLabel: String,
    )

    /**
     * 归属封闭结果：已落定 / 数据不足 两态互斥，禁 `null`。
     */
    sealed interface PlacementOutcome {

        /**
         * 锚点三元与章 / 页归属已落定。
         *
         * @param placement 落点归属结论
         */
        data class Placed(val placement: Placement) : PlacementOutcome

        /**
         * 数据不足：区间非法、分页表为空、窗口倒挂 / 重叠、偏移落不进任何窗口；待分页拓扑
         * 补齐后可重试，不解释为「已落到某页」。
         *
         * @param reason 不足原因中文短句，可直接展示给上层核对
         */
        data class InsufficientData(val reason: String) : PlacementOutcome
    }
}
