package io.legado.app.core.compute

import kotlin.math.ceil
import kotlin.math.floor
import io.legado.app.core.compute.CaptionSlot
import io.legado.app.core.compute.PlatePlacement

/**
 * 段 → 行 / 页 / 可视页 装配裁决（LinePageAssembler，纯 JVM 内核，零平台依赖）。

 * 〔定位〕排版总调度 [LayoutPipelineDirector] 五段流水里「段 → 行 → 页 → 可视页」三段的
 * 装配件：上承 [ParagraphSegmenter] 的有序段清单与既有度量件给出的行高 / 字宽 / 列间距，
 * 把段装成页清单——每页含行清单（每行回指段 id 与段内起止偏移）、页内图版块落位引用、
 * 页码与首末偏移，并出「页号 + 行号 ↔ 原文偏移」双向映射。本件只做装配与页级产物：
 * **不重算字形度量规则**（字宽 / 行高由度量件经 [AssemblerMetrics] 传入）、不做折行禁则
 * 裁决、不做列平衡、不挂载可视窗口、不做渲染；不持有 `Paint` / `View`、不读时钟 / 网络 /
 * 文件 / 随机、不绑界面框架与图形栈，不 import `android.*` 与 `io.legado.app.ui.*`
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔规格锚定〕
 * - 切片-09:7 / :12「字号 18sp、行距 = 字号 × 1.8、列间距 = 字号 × 2.5」：行高、字宽、
 *   列间距由度量件按此口径折算成 px 后传入 [AssemblerMetrics]，本件只消费数值，不做
 *   sp→px / 密度换算。
 * - 切片-09:29 / 切片-08:11「首次分页后把每列每字的 x/y 缓存到 sparse array，重排速度 ×3」：
 *   本件产出的行偏移与段回指即字位缓存的装配骨架；缓存键与命中归 [LayoutCacheContract]，
 *   本件不持缓存状态。
 * - 切片-08:9「翻页全程 16ms/帧」、:12「预载前后各一章排版缓存」、:62「只保留前后各 3 章」：
 *   页清单顺序稳定可复算，供预取 / 缓存件按页序消费；本件不计时、不做缓存淘汰。
 * - 落文-原文-04:187「分页阶段，逐字扫描正文」：行产物逐字落在段区间上，偏移可回源核对。
 * - 落文-原文-04:212「分页完成后，把每段的字符偏移映射到页号 + 行号」：本件双向映射
 *   [AssemblyMapping] 即该条规格的内核落点。
 *
 * 〔确定性口径〕纯函数 + 不可变数据：同一输入两次装配逐位相等；无时钟、无随机、无 IO、
 * 不就地改动入参。段清单顺序即段 id（下标），页序与行序由输入顺序唯一确定，同一输入
 * 页划分唯一。
 *
 * 〔装配规则〕
 * - 流带模型：横排一条流带 = 一行（自上而下），竖排一条流带 = 一纵列（右起左行）；
 *   装配算法在流带层统一，方向只决定容量折算口径与留痕语义。
 * - 段跨页：可跨页段（正文 / 引文）连续折到后续页；下一页首行 `continues = true`，
 *   回指同一段 id 与段内续接偏移；超长段连续跨页、行号（流带序）在页内从 0 起续排。
 * - 不可跨页段（标题 / 诗行 / 图版 / 注释 / 空行）整块保留：当前页剩余流带放不下则整块
 *   顺延下一页；单段超过整页容量时照排并在产物上留痕 `overflowed`，不句中断词、不丢字。
 * - 图版块：按 [PlateBlockSlot.occupiedStrips] 独占流带，落位引用（图号 / 仲裁矩形 /
 *   图注槽）随页挂载；摆位档位与跨页断开裁决归 [PlateTextFlowArbiter]，本件只收录结论。
 * - 空页不产出：一页既无行也无图版引用时不进入页清单；纯空白段不占流带、不进映射。
 * - 孤行规则：可跨页段跨页拆分时，次页不得只剩 1 条流带；余下恰 1 条且本页已有
 *   [MIN_ORPHAN_STRIPS] 条及以上时，回退本页末条到次页，使次页至少两条（口径同
 *   [HorizontalPaginationBudget.MIN_ORPHAN_LINES]）。
 *
 * 〔分工划界〕行内折行 / 避头尾归 [LineBreakPolicy]；竖排标点悬挂挤压归
 * [VerticalPunctuationPolicy]；行距节奏归 [TypographicRhythm]；页容量预算归
 * [PaginationBudget] / [VerticalPaginationBudget] / [HorizontalPaginationBudget]；
 * 图版混排档位归 [PlateTextFlowArbiter]；图版块高度量归在飞的 PlateBlockMeter；可视窗口
 * 挂载 / 回收归 [VisibleWindowMount]；本件只把以上结论装配成密封页产物与偏移映射。
 */
object LinePageAssembler {

    // ─────────────────────────── 一、常量（口径集中此处，分支不散落魔法数） ───────────────────────────

    /**
     * 孤行最少保留流带数：跨页拆分时次页（新页）不得只剩此值以下的流带；再压不下由上层
     * 重排。兜底口径对齐 [HorizontalPaginationBudget.MIN_ORPHAN_LINES]（2）。
     */
    const val MIN_ORPHAN_STRIPS: Int = 2

    /** 浮点比较容差（px）：容量 / 余量累计误差约 1e-6，留此容差避免「恰好塞下」被误判溢出。 */
    const val SQUEEZE_EPSILON: Float = 1e-6f

    // ─────────────────────────── 二、输入密封类型（不可变纯数据） ───────────────────────────

    /**
     * 度量结果快照（不可变；由既有度量件给出，本件不自己算字宽）。
     *
     * @param lineHeightPx 单行行高（px，已含行距系数，调用方不再叠加行距）；非正数属几何非法。
     * @param charWidthPx 单字身宽（px，CJK 等宽口径）；非正数属几何非法。
     * @param columnGapPx 竖排列间距（px，横排不用）；负值属几何非法。
     */
    data class AssemblerMetrics(
        val lineHeightPx: Float,
        val charWidthPx: Float,
        val columnGapPx: Float,
    )

    /**
     * 可视区尺寸（不可变；已是扣过页边距 / 页眉页脚后的版心可用宽高）。
     *
     * @param contentWidthPx 版心宽（px）；非正数属几何非法。
     * @param contentHeightPx 版心高（px）；非正数属几何非法。
     */
    data class ViewportBox(
        val contentWidthPx: Float,
        val contentHeightPx: Float,
    )

    /**
     * 图版块占位槽（不可变；接线层由 PlateBlockMeter 块高度量 + [PlateTextFlowArbiter]
     * 仲裁结论装配）。
     *
     * @param segmentIndex 归属段下标（段清单序，0 起）；越界槽列入 [AssemblyResult.Paged.unmatchedPlates] 留痕。
     * @param occupiedStrips 图版独占流带数（横排行 / 竖排列）；≤0 属非法槽，同上留痕。
     * @param plateNo 图版编号（跨页两段共用同号）；由仲裁件 / 接线层回填。
     * @param placement 仲裁落位矩形与档位快照；`null` 表示本槽未带回落位结论。
     * @param caption 图注落位槽；`null` 表示本块无图注层。
     */
    data class PlateBlockSlot(
        val segmentIndex: Int,
        val occupiedStrips: Int,
        val plateNo: Int,
        val placement: PlateTextFlowArbiter.PlatePlacement?,
        val caption: PlateTextFlowArbiter.CaptionSlot?,
    )

    // ─────────────────────────── 三、产物密封类型（不可变纯数据） ───────────────────────────

    /**
     * 装配后的单条流带（横排行 / 竖排列）。
     *
     * @param segmentId 归属段下标（段清单序，0 起）。
     * @param segmentOffsetStart 段内起始下标（段文本口径，0 起，含段首空白折算前的文本序）。
     * @param segmentOffsetEnd 段内结束下标（不含）；与 [segmentOffsetStart] 同口径。
     * @param globalStartOffset 规范正文全局偏移（半开区间起点，含段首空白折算）；与段清单偏移可回源。
     * @param globalEndOffset 规范正文全局偏移（不含）。
     * @param stripIndex 页内流带序号（横排行号 / 竖排列号），0 起。
     * @param continues 是否续上段而来：段跨页续排时，新页首行与同段后续流带为 `true`。
     * @param overflowed 非跨页段超过整页容量时的留痕：本条属超页段照排部分；正常续排为 `false`。
     */
    data class AssembledLine(
        val segmentId: Int,
        val segmentOffsetStart: Int,
        val segmentOffsetEnd: Int,
        val globalStartOffset: Int,
        val globalEndOffset: Int,
        val stripIndex: Int,
        val continues: Boolean,
        val overflowed: Boolean,
    )

    /**
     * 页内图版块落位引用（不可变；渲染层逐块消费，拿不到内核可变状态）。
     *
     * @param segmentIndex 归属段下标。
     * @param plateNo 图版编号；跨页两段共用同一编号。
     * @param occupiedStrips 本图版独占流带数。
     * @param placement 仲裁落位快照；`null` 表示未带回落位结论。
     * @param caption 图注落位槽；`null` 表示无图注层。
     */
    data class AssembledPlateRef(
        val segmentIndex: Int,
        val plateNo: Int,
        val occupiedStrips: Int,
        val placement: PlateTextFlowArbiter.PlatePlacement?,
        val caption: PlateTextFlowArbiter.CaptionSlot?,
    )

    /**
     * 装配后的单页产物（不可变）。
     *
     * @param pageNumber 页码（从 [startPageNumber] 起递增，只随已产出页编号）。
     * @param lines 本页流带清单；图版独占页可为空清单。
     * @param plates 本页图版块落位引用，按正文出现顺序排列。
     * @param startOffset 本页首条流带全局偏移；纯图版页退化为归属段首偏移。
     * @param endOffset 本页末条流带全局偏移（不含）；纯图版页退化为归属段尾偏移。
     * @param orphanLine 孤行留痕：本页仅一条流带且属跨页续段（规则内已回退，兜底标记位）。
     */
    data class AssembledPage(
        val pageNumber: Int,
        val lines: List<AssembledLine>,
        val plates: List<AssembledPlateRef>,
        val startOffset: Int,
        val endOffset: Int,
        val orphanLine: Boolean,
    )

    /**
     * 页号 + 行号定位坐标（不可变；双向映射的键值对一端）。
     *
     * @param pageNumber 页码。
     * @param lineIndex 页内行（流带）序号，0 起。
     * @param segmentId 归属段下标。
     */
    data class PageLineLocator(
        val pageNumber: Int,
        val lineIndex: Int,
        val segmentId: Int,
    )

    /**
     * 「页号 + 行号 ↔ 原文偏移」双向映射（不可变）。
     *
     * @param offsetToLocator 流带起点偏移 → 定位坐标；起点以外的区间命中走 [locate]。
     * @param locatorToOffset 定位坐标 → 流带起点偏移。
     */
    data class AssemblyMapping(
        val offsetToLocator: Map<Int, PageLineLocator>,
        val locatorToOffset: Map<PageLineLocator, Int>,
        private val ordered: List<LocatedLine>,
    ) {

        /** 有序留档流带（按全局起点偏移升序）；仅供区间命中查找，不对外暴露可变状态。 */
        data class LocatedLine(
            val locator: PageLineLocator,
            val start: Int,
            val end: Int,
        )

        /**
         * 偏移 → 定位坐标（区间命中）：返回包含 [offset] 的流带坐标；偏移不落在任何流带
         * 区间内返回 `null`（纯图版页 / 空白段区间不命中文字流带）。
         */
        fun locate(offset: Int): PageLineLocator? {
            var lo = 0
            var hi = ordered.size - 1
            var hit: LocatedLine? = null
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                if (ordered[mid].start <= offset) {
                    hit = ordered[mid]
                    lo = mid + 1
                } else {
                    hi = mid - 1
                }
            }
            return hit?.takeIf { offset < it.end }?.locator
        }
    }

    /**
     * 装配结果封闭集合：已出页清单 / 数据不足两态互斥，禁 `null`、禁裸抛运行时异常。
     */
    sealed interface AssemblyResult {

        /**
         * 装配完成：页清单 + 双向映射 + 未安置图版槽留痕。
         *
         * @param pages 已产出页清单（空输入为空清单，不造占位页）。
         * @param mapping 双向偏移映射；无文字流带时两端映射为空。
         * @param unmatchedPlates 未安置图版槽（段下标越界 / 占流带数非正）；显式留痕，不静默丢弃。
         */
        data class Paged(
            val pages: List<AssembledPage>,
            val mapping: AssemblyMapping,
            val unmatchedPlates: List<PlateBlockSlot>,
        ) : AssemblyResult

        /** 数据不足 / 几何非法：空正文之外的几何 / 度量非法维度；上层须先补数据再排，不得猜默认位置兜底。 */
        data class InsufficientData(val reason: String) : AssemblyResult
    }

    // ─────────────────────────── 四、主入口 ───────────────────────────

    /**
     * 把段清单装配成页产物。
     *
     * 校验顺序：几何合法性闸 → 容量折算闸 → 段序装配（空白跳过 / 图版占位 / 不可跨页整块 /
     * 可跨页折行 + 孤行回退）→ 页清单与双向映射收口。本函数纯：不读时钟、不抛运行时异常、
     * 不就地改动入参；同一输入两次装配逐位相等。
     *
     * @param segments [ParagraphSegmenter] 产物段清单，顺序即段 id。
     * @param metrics 度量结果快照（行高 / 字宽 / 列间距）。
     * @param viewport 版心可用宽高。
     * @param orientation 竖排 / 横排。
     * @param plates 图版块占位槽；空清单表示本章无图版。
     * @param startPageNumber 页码起点（0 起；已产出页从该号递增编号）。
     * @return [AssemblyResult.Paged] 或 [AssemblyResult.InsufficientData]。
     */
    fun assemble(
        segments: List<ParagraphSegmenter.ParagraphSegment>,
        metrics: AssemblerMetrics,
        viewport: ViewportBox,
        orientation: ParagraphSegmenter.TextOrientation,
        plates: List<PlateBlockSlot> = emptyList(),
        startPageNumber: Int = 0,
    ): AssemblyResult {
        val capacity = capacityOf(metrics, viewport, orientation)
            ?: return AssemblyResult.InsufficientData(
                geometryFault(metrics, viewport),
            )
        if (capacity.charsPerStrip <= 0 || capacity.stripsPerPage <= 0) {
            return AssemblyResult.InsufficientData(
                "容量折算为 0：每流带 $capacity.charsPerStrip 字、每页 $capacity.stripsPerPage 流带；" +
                    "须上层回传有效字号 / 版心尺寸，一页放不下一字一带",
            )
        }

        val unmatched = plates.filter {
            it.segmentIndex < 0 || it.segmentIndex >= segments.size || it.occupiedStrips <= 0
        }
        val slotsByIndex = plates.filter { it !in unmatched }.associateBy { it.segmentIndex }

        val engine = AssemblyEngine(capacity, startPageNumber)
        segments.forEachIndexed { segmentId, segment ->
            engine.acceptSegment(segmentId, segment, slotsByIndex[segmentId])
        }
        val pages = engine.finish()

        val locatorToOffset = mutableMapOf<PageLineLocator, Int>()
        val offsetToLocator = mutableMapOf<Int, PageLineLocator>()
        val ordered = mutableListOf<AssemblyMapping.LocatedLine>()
        pages.forEach { page ->
            page.lines.forEachIndexed { lineIndex, line ->
                val locator = PageLineLocator(page.pageNumber, lineIndex, line.segmentId)
                locatorToOffset[locator] = line.globalStartOffset
                offsetToLocator[line.globalStartOffset] = locator
                ordered += AssemblyMapping.LocatedLine(locator, line.globalStartOffset, line.globalEndOffset)
            }
        }
        ordered.sortBy { it.start }
        val mapping = AssemblyMapping(
            offsetToLocator = offsetToLocator.toMap(),
            locatorToOffset = locatorToOffset.toMap(),
            ordered = ordered.toList(),
        )
        return AssemblyResult.Paged(pages, mapping, unmatched.toList())
    }

    // ─────────────────────────── 五、容量折算与几何闸 ───────────────────────────

    /** 流带容量（不可变）：每条流带可容字数 × 每页流带数。 */
    private data class Capacity(val charsPerStrip: Int, val stripsPerPage: Int)

    /** 几何 / 度量合法性闸；合法返回容量，非法返回 null。 */
    private fun capacityOf(
        metrics: AssemblerMetrics,
        viewport: ViewportBox,
        orientation: ParagraphSegmenter.TextOrientation,
    ): Capacity? {
        if (viewport.contentWidthPx <= 0f || viewport.contentHeightPx <= 0f) return null
        if (metrics.lineHeightPx <= 0f || metrics.charWidthPx <= 0f) return null
        if (metrics.columnGapPx < 0f) return null
        return when (orientation) {
            ParagraphSegmenter.TextOrientation.HORIZONTAL -> Capacity(
                charsPerStrip = floor(viewport.contentWidthPx / metrics.charWidthPx).toInt(),
                stripsPerPage = floor(viewport.contentHeightPx / metrics.lineHeightPx).toInt(),
            )
            ParagraphSegmenter.TextOrientation.VERTICAL -> Capacity(
                charsPerStrip = floor(viewport.contentHeightPx / metrics.lineHeightPx).toInt(),
                stripsPerPage = floor(
                    viewport.contentWidthPx / (metrics.charWidthPx + metrics.columnGapPx),
                ).toInt(),
            )
        }
    }

    /** 非法几何原因短句（含数值与处置方向，可直接展示核对）。 */
    private fun geometryFault(metrics: AssemblerMetrics, viewport: ViewportBox): String = when {
        viewport.contentWidthPx <= 0f -> "版心宽 ${viewport.contentWidthPx}px（≤ 0），横向无可用版心"
        viewport.contentHeightPx <= 0f -> "版心高 ${viewport.contentHeightPx}px（≤ 0），纵向无可用版心"
        metrics.lineHeightPx <= 0f -> "行高 ${metrics.lineHeightPx}px（≤ 0），流带占格无定义"
        metrics.charWidthPx <= 0f -> "字宽 ${metrics.charWidthPx}px（≤ 0），字数容量无定义"
        metrics.columnGapPx < 0f -> "列间距 ${metrics.columnGapPx}px（负），竖排列宽无定义"
        else -> "几何 / 度量维度非法，须上层回传有效快照"
    }

    // ─────────────────────────── 六、装配引擎（私有可变状态，收口即丢弃） ───────────────────────────

    /** 单页装配缓冲区；私有可变，[finish] 时转成不可变 [AssembledPage]。 */
    private class PageBuffer(
        val pageNumber: Int,
        val lines: MutableList<AssembledLine> = mutableListOf(),
        val plates: MutableList<AssembledPlateRef> = mutableListOf(),
        var usedStrips: Int = 0,
        var startOffset: Int = Int.MAX_VALUE,
        var endOffset: Int = 0,
    ) {
        fun isEmpty(): Boolean = lines.isEmpty() && plates.isEmpty()

        fun recordText(offsetStart: Int, offsetEnd: Int) {
            if (offsetStart < startOffset) startOffset = offsetStart
            if (offsetEnd > endOffset) endOffset = offsetEnd
        }

        fun toPage(): AssembledPage {
            val orphan = lines.size == 1 && lines.first().continues
            return AssembledPage(
                pageNumber = pageNumber,
                lines = lines.toList(),
                plates = plates.toList(),
                startOffset = if (startOffset == Int.MAX_VALUE) endOffset else startOffset,
                endOffset = endOffset,
                orphanLine = orphan,
            )
        }
    }

    /** 段序装配引擎：逐段接单，跨页续排与孤行回退在流带层统一处理。 */
    private class AssemblyEngine(
        private val capacity: Capacity,
        startPageNumber: Int,
    ) {
        private val pages = mutableListOf<AssembledPage>()
        private var page = PageBuffer(startPageNumber)

        /** 接一段：空白跳过；图版槽独占流带；不可跨页整块；可跨页连续折行。 */
        fun acceptSegment(
            segmentId: Int,
            segment: ParagraphSegmenter.ParagraphSegment,
            slot: PlateBlockSlot?,
        ) {
            if (segment.kind == ParagraphSegmenter.SegmentKind.BLANK) return

            val leading = segment.leadingWhitespace.length
            val text = segment.text

            if (slot != null) {
                acceptPlate(segmentId, segment, slot)
                return
            }
            if (!segment.breakableAcrossPages) {
                acceptWhole(segmentId, segment, leading, text)
            } else {
                acceptBreakable(segmentId, segment, leading, text)
            }
        }

        /** 图版块：整块独占流带；当前页有内容且剩余不足则先换页。 */
        private fun acceptPlate(
            segmentId: Int,
            segment: ParagraphSegmenter.ParagraphSegment,
            slot: PlateBlockSlot,
        ) {
            if (page.usedStrips > 0 && page.usedStrips + slot.occupiedStrips > capacity.stripsPerPage) {
                flush()
            }
            page.plates += AssembledPlateRef(
                segmentIndex = segmentId,
                plateNo = slot.plateNo,
                occupiedStrips = slot.occupiedStrips,
                placement = slot.placement,
                caption = slot.caption,
            )
            page.usedStrips += slot.occupiedStrips
            if (segment.offset < page.startOffset) page.startOffset = segment.offset
            if (segment.endOffset > page.endOffset) page.endOffset = segment.endOffset
        }

        /** 不可跨页段：整块保留同页；超整页容量照排并留痕 `overflowed`，不句中断词。 */
        private fun acceptWhole(
            segmentId: Int,
            segment: ParagraphSegmenter.ParagraphSegment,
            leading: Int,
            text: String,
        ) {
            if (text.isEmpty()) {
                page.recordText(segment.offset, segment.endOffset)
                return
            }
            val stripsNeeded = ceil(text.length / capacity.charsPerStrip.toFloat()).toInt()
            if (page.usedStrips > 0 && page.usedStrips + stripsNeeded > capacity.stripsPerPage) {
                flush()
            }
            val overflowed = stripsNeeded > capacity.stripsPerPage
            var cursor = 0
            var stripIndex = page.usedStrips
            while (cursor < text.length) {
                val take = minOf(capacity.charsPerStrip, text.length - cursor)
                val globalStart = segment.offset + leading + cursor
                val globalEnd = segment.offset + leading + cursor + take
                page.lines += AssembledLine(
                    segmentId = segmentId,
                    segmentOffsetStart = cursor,
                    segmentOffsetEnd = cursor + take,
                    globalStartOffset = globalStart,
                    globalEndOffset = globalEnd,
                    stripIndex = stripIndex,
                    continues = false,
                    overflowed = overflowed,
                )
                page.recordText(globalStart, globalEnd)
                stripIndex += 1
                cursor += take
            }
            page.usedStrips += stripsNeeded
        }

        /** 可跨页段：连续折行跨页；次页首行回指同段；孤行回退见 [flushWithOrphanBackoff]。 */
        private fun acceptBreakable(
            segmentId: Int,
            segment: ParagraphSegmenter.ParagraphSegment,
            leading: Int,
            text: String,
        ) {
            var cursor = 0
            var firstStrip = true
            while (cursor < text.length) {
                if (page.usedStrips >= capacity.stripsPerPage) {
                    cursor = flushWithOrphanBackoff(segmentId, text, cursor)
                }
                val take = minOf(capacity.charsPerStrip, text.length - cursor)
                val globalStart = segment.offset + leading + cursor
                val globalEnd = segment.offset + leading + cursor + take
                page.lines += AssembledLine(
                    segmentId = segmentId,
                    segmentOffsetStart = cursor,
                    segmentOffsetEnd = cursor + take,
                    globalStartOffset = globalStart,
                    globalEndOffset = globalEnd,
                    stripIndex = page.usedStrips,
                    continues = !firstStrip,
                    overflowed = false,
                )
                page.recordText(globalStart, globalEnd)
                page.usedStrips += 1
                cursor += take
                firstStrip = false
            }
        }

        /**
         * 孤行回退：当前页已满、本段余下恰 1 条流带，且本页已有 [MIN_ORPHAN_STRIPS] 条及以上
         * 时，把本页末条同段流带回退到次页，使次页至少两条；其余情况直接换页。返回回退后的
         * 段内游标（回退条目的字数已从游标扣回，供主循环续排）。
         */
        private fun flushWithOrphanBackoff(
            segmentId: Int,
            text: String,
            cursor: Int,
        ): Int {
            val remainderStrips = ceil((text.length - cursor) / capacity.charsPerStrip.toFloat()).toInt()
            val lastLine = page.lines.lastOrNull()
            val canBackoff = remainderStrips == 1 &&
                page.lines.size >= MIN_ORPHAN_STRIPS &&
                lastLine != null &&
                lastLine.segmentId == segmentId
            if (!canBackoff) {
                flush()
                return cursor
            }
            page.lines.removeAt(page.lines.size - 1)
            page.usedStrips -= 1
            val restored = lastLine.copy(stripIndex = 0, continues = true)
            flush()
            // 回退流带重新挂到新页首条，保持段内偏移连续；游标退到该流带段尾，主循环只排余下部分。
            page.lines += restored
            page.recordText(restored.globalStartOffset, restored.globalEndOffset)
            page.usedStrips += 1
            return restored.segmentOffsetEnd
        }

        /** 收口：末页非空才入清单；空页不产出。 */
        fun finish(): List<AssembledPage> {
            if (!page.isEmpty()) pages += page.toPage()
            return pages.toList()
        }

        /** 换页：当前缓冲区非空即落清单，新开下一页。 */
        private fun flush() {
            if (!page.isEmpty()) pages += page.toPage()
            page = PageBuffer(pageNumber = page.pageNumber + 1)
        }
    }
}
