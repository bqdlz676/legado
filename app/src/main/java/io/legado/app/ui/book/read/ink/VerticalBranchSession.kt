package io.legado.app.ui.book.read.ink

import androidx.compose.ui.geometry.Rect
import io.legado.app.core.text.layout.compose.RenderPlan
import io.legado.app.ui.book.read.vertical.CharHit as VerticalCharHit
import io.legado.app.ui.book.read.vertical.VerticalPage
import kotlin.math.abs

/**
 * 竖排支线会话（X16 接线）：承接 core 版面计划适配出的整章支线页序列，自持当前页序号、
 * 支线内 prev/next 与逐字命中；章内翻页不再借既有 app 引擎分页，命中与气泡锚点不再查旧引擎字位表。
 *
 * 〔职责边界〕
 * - 只持有支线适配结果（[VerticalPage] 清单）与段落区间索引；章正文 / 进度真值仍归 [ReadBook]，
 *   本会话不回写 ReadBook 章页序号，不碰 View、不向外抛异常。
 * - 命中两阶段：列厚内方框精确命中 → 列内纵向最近字半字距容差回退（口径对齐旧引擎 `hitTest`）；
 *   锚点矩形直接取支线页真实字位几何（x/y/宽高），不回查旧引擎字位快照。
 * - 段落解析：按正文 `\n` 切段累计偏移，命中偏移反查所在段与段内下标，喂气泡解析器；
 *   段边界脱靶兜底空串 / 0 下标，不造落点。
 *
 * 〔兜底〕空页清单 / 越界序号全部夹取；命中脱靶返回 null；适配层异常由创建方 runCatching 兜住，
 * 控制器据此回退既有横排路径并保留既有回退提示文案。
 */
internal class VerticalBranchSession private constructor(
    private val pages: List<VerticalPage>,
    private val paragraphs: List<ParaRange>,
    private val body: String,
    private val title: String?,
    resumeIndex: Int,
) {
    private var currentIndex: Int = resumeIndex.coerceIn(0, pages.lastIndex.coerceAtLeast(0))

    /** 支线页总数；空清单表示支线不可用（会话已为 null，不走到本件）。 */
    val pageCount: Int get() = pages.size

    /** 当前支线页；空清单返回 null。 */
    val current: VerticalPage? get() = pages.getOrNull(currentIndex)

    /** 是否可上翻：非首页即可（支线首页上翻续接翻章通道）。 */
    val canPrev: Boolean get() = currentIndex > 0

    /** 是否可下翻：非末页即可（支线末页下翻续接翻章通道）。 */
    val canNext: Boolean get() = pages.isNotEmpty() && currentIndex < pages.lastIndex

    /** 跳到指定支线页（越界夹取）；返回目标页。 */
    fun goTo(index: Int): VerticalPage? {
        if (pages.isEmpty()) return null
        currentIndex = index.coerceIn(0, pages.lastIndex)
        return current
    }

    /**
     * 支线页字位区间：页内首末字流内偏移（闭区间）；空页 / 无列返回 null。
     * 供存档页序回选按字位锚点复核落页口径。
     */
    fun pageOffsetRange(index: Int): IntRange? {
        val page = pages.getOrNull(index) ?: return null
        val offsets = page.columns.flatMap { it.cells.map { cell -> cell.offset } }
        val first = offsets.minOrNull() ?: return null
        val last = offsets.maxOrNull() ?: return null
        return first..last
    }

    /**
     * 按引擎页序存档回选支线页：页序优先（存档 `enginePageIndex` 夹取到支线页序内），
     * 次选字位锚点落在页内区间的页；落空返回 null，交控制器回落字符偏移，不造假页序。
     * 与横排口径一致：读得到存档页序 / 行区间就直落该页，读不到才回落字符偏移。
     */
    fun resumePageIndex(mark: EnginePageIndexStore.EnginePageMark): Int? {
        if (pages.isEmpty()) return null
        val orderCandidate = mark.enginePageIndex.takeIf { it >= 0 }
            ?.coerceIn(0, pages.lastIndex)
        if (orderCandidate != null) {
            val range = pageOffsetRange(orderCandidate)
            if (range == null || mark.chapterPos in range) return orderCandidate
        }
        return pages.indices.firstOrNull { idx ->
            val range = pageOffsetRange(idx)
            range != null && mark.chapterPos in range
        }
    }

    /**
     * 支线内翻一页；已到首 / 末页返回 null，交控制器续接既有翻章通道。
     * @return 翻页后的支线页；边界返回 null。
     */
    fun advance(direction: EdgeDirection): VerticalPage? {
        val next = when (direction) {
            EdgeDirection.Next -> if (canNext) currentIndex + 1 else return null
            EdgeDirection.Prev -> if (canPrev) currentIndex - 1 else return null
        }
        currentIndex = next
        return current
    }

    /** 支线命中结果：支线字位外接矩形 + 段落解析后的引擎命中值。 */
    internal data class BranchHit(
        /** 命中字外接矩形（壳坐标 px），气泡箭头对准其水平中心。 */
        val anchor: Rect,
        /** 段落原文 / 段内下标 / 流内偏移 / 命中字符。 */
        val hit: VerticalCharHit,
    )

    /**
     * 逐字命中（支线页真实列几何）。
     *
     * 阶段一：列厚内方框精确命中（首末字边界按闭区间）；
     * 阶段二：列厚内纵向最近字回退，容差半字高（列内字身 pitch = 字身高）；脱靶返回 null。
     */
    fun hitTest(x: Float, y: Float): BranchHit? {
        val page = current ?: return null
        val column = page.columns.firstOrNull { col ->
            val thickness = col.cells.firstOrNull()?.width ?: 0f
            x >= col.left && x <= col.left + thickness
        } ?: return null

        val exact = column.cells.firstOrNull { cell ->
            x >= cell.x && x <= cell.x + cell.width &&
                y >= cell.y && y <= cell.y + cell.height
        }
        val cell = exact ?: run {
            val pitch = column.cells.firstOrNull()?.height ?: 0f
            if (pitch <= 0f) return null
            val tolerance = pitch * 0.5f
            column.cells.minByOrNull { abs(it.y + it.height / 2f - y) }
                ?.takeIf { abs(it.y + it.height / 2f - y) <= tolerance }
                ?: return null
        }

        val (paragraphText, pos) = resolveParagraph(cell.offset)
        val anchor = Rect(
            left = cell.x,
            top = cell.y,
            right = cell.x + cell.width,
            bottom = cell.y + cell.height,
        )
        return BranchHit(
            anchor = anchor,
            hit = VerticalCharHit(
                char = cell.char,
                offset = cell.offset,
                paragraphText = paragraphText,
                pos = pos,
            ),
        )
    }

    /** 流内偏移 → 所在段原文与段内下标；段表为空 / 越界兜底空串 0 下标。 */
    private fun resolveParagraph(offset: Int): Pair<String, Int> {
        val para = paragraphs.lastOrNull { offset >= it.start } ?: return "" to 0
        val pos = (offset - para.start).coerceIn(0, para.text.length)
        return para.text to pos
    }

    private data class ParaRange(val start: Int, val text: String)

    companion object {
        /**
         * 从 core 版面计划 + 正文构建支线会话。
         * 适配异常 / 全部页无列时返回 null，交控制器回退既有路径。
         *
         * 页序号续接：[previous] 与本次正文同一串时保留其上一序号（同章尺寸 / 样式变化重排不丢页）；
         * 正文不同（换章）回首页。
         *
         * @param plan core 合成版面计划。
         * @param body 章节正文纯文本流（与合成请求同一串）。
         * @param fontSizePx 正文字号 px（列厚 / 列距几何基准）。
         * @param widthPx 版心宽 px。
         * @param heightPx 版心高 px（预留：逐页取高）。
         * @param title 章节标题（竖排内标题 keepWithNext 绑定用；空白 / 缺省不做孤行约束）。
         * @param previous 上一支线会话（同章重排续接页序号）；null 表示首排。
         */
        fun create(
            plan: RenderPlan,
            body: String,
            fontSizePx: Float,
            widthPx: Int,
            heightPx: Int,
            title: String? = null,
            previous: VerticalBranchSession? = null,
        ): VerticalBranchSession? {
            val rawPages = runCatching {
                VerticalRenderBranch.toVerticalPages(
                    plan = plan,
                    widthPx = widthPx,
                    heightPx = heightPx,
                    body = body,
                    fontSizePx = fontSizePx,
                )
            }.getOrNull().orEmpty().filter { it.columns.isNotEmpty() }
            if (rawPages.isEmpty()) return null
            // 竖排内标题 keepWithNext 等价约束：标题列不孤悬页尾，与后续正文列同页。
            val pages = bindTitleWithNext(rawPages, title)
            val resumeIndex = if (previous != null && previous.body == body) previous.currentIndex else 0
            return VerticalBranchSession(pages, buildParagraphs(body), body, title, resumeIndex)
        }

        /**
         * 标题列孤行守卫（竖排等价横排 `keepWithNext=isTitle`）：
         * 若标题列落在某页末列、且次页仍有正文列，把整列标题移到次页列首，标题与首列正文同页；
         * 列整列移动，不在列内截字 / 拆列。标题文本空白时不做约束（当前支线正文计划不含章节标题，
         * 守卫在计划内出现标题段时生效，口径与横排标题同页绑定一致）。
         */
        private fun bindTitleWithNext(
            pages: List<VerticalPage>,
            title: String?,
        ): List<VerticalPage> {
            val titleText = title?.trim().orEmpty()
            if (titleText.isEmpty() || pages.size <= 1) return pages
            val columns = pages.map { it.columns.toMutableList() }.toMutableList()
            var i = 0
            while (i < columns.size - 1) {
                val current = columns[i]
                val last = current.lastOrNull()
                if (last != null && last.cells.joinToString("") { it.char.toString() } == titleText &&
                    columns[i + 1].isNotEmpty()
                ) {
                    current.removeAt(current.lastIndex)
                    columns[i + 1].add(0, last)
                }
                i++
            }
            return columns.mapIndexed { idx, cols ->
                pages[idx].copy(columns = cols, pageIndex = idx)
            }.filter { it.columns.isNotEmpty() }
        }

        /** 按 `\n` 切段累计段首偏移；与 core 合成请求的原文下标同一基准。 */
        private fun buildParagraphs(body: String): List<ParaRange> {
            if (body.isEmpty()) return emptyList()
            var start = 0
            return body.split('\n').map { seg ->
                ParaRange(start, seg).also { start += seg.length + 1 }
            }
        }
    }
}
