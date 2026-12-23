package io.legado.app.ui.book.read.page.provider

import android.text.Spanned
import android.text.TextPaint
import io.legado.app.core.text.layout.compose.ComposeLayer
import io.legado.app.core.text.layout.compose.ComposeRequest
import io.legado.app.core.text.layout.compose.LayoutComposer
import io.legado.app.core.text.layout.compose.Orientation
import io.legado.app.core.text.layout.compose.PageSpec
import io.legado.app.core.text.layout.compose.PlacedLine
import io.legado.app.core.text.layout.compose.TextStyle
import io.legado.app.core.text.layout.floatbox.FloatRect
import io.legado.app.core.text.layout.floatbox.FlowPath
import io.legado.app.core.text.layout.footnote.NoteRef
import io.legado.app.core.text.layout.justify.Justifier

/**
 * 阅读页 ↔ `core.text.layout` 引擎适配层（横排主线）。
 *
 * 〔职责边界〕
 * - 本桥把一段横排正文送进引擎 [LayoutComposer] 拿回断行边界（半开区间 `[start, end)`），
 *   再用已持有 [TextPaint] 逐字实测宽，交引擎公共入口 [Justifier] 分配行内 x / 尾随间隙
 *   与对齐 / 两端对齐拉伸量，随 [CoreParagraphGeometry] 回注旧行循环；引擎不接管字形绘制。
 * - 引擎内部任一层掉线、抛异常、或产出版面不能覆盖原文时，本桥返回 null 并把原因记进
 *   [traces]；调用方随后回退旧布局（ZhLayout / StaticLayout），降级不允许静默发生，每条
 *   记录都能回源到调用点与掉线层。
 * - 竖排（[Orientation.VERTICAL]）在本接线上是可选支线，当前正文主线只接横排；中文定制
 *   断行 [ZhLayout]、高亮行高度量等旧特性不在引擎覆盖范围内，前置裁决不通过即记痕跳过。
 */

/**
 * 一次引擎跳过 / 降级留痕。
 *
 * @property callSite 发起排版的旧路径方法名，如 `setTypeText` / `setTypeHtml`。
 * @property layer 引擎点名的掉线层；前置条件不满足、入口异常或版面校验失败时为 null。
 * @property reason 可读原因（异常消息 / 类名 / 校验失败摘要），不向用户暴露内部栈。
 * @property fallback 回退到的旧路径标识：`ZhLayout` / `StaticLayout` / `StaticLayout.Builder`。
 */
data class CoreEngineTrace(
    val callSite: String,
    val layer: ComposeLayer?,
    val reason: String,
    val fallback: String,
)

object CoreEngineBridge {

    /** 留痕环形上限：只保留最近若干条，避免长章节撑爆内存。 */
    private const val MAX_TRACES = 64

    private val traces = mutableListOf<CoreEngineTrace>()

    /** 最近一次接线以来的跳过 / 降级留痕（拷贝出的只读快照）。 */
    fun traces(): List<CoreEngineTrace> = synchronized(this) { traces.toList() }

    @Synchronized
    private fun record(callSite: String, layer: ComposeLayer?, reason: String, fallback: String) {
        if (traces.size >= MAX_TRACES) traces.removeAt(0)
        traces.add(CoreEngineTrace(callSite, layer, reason, fallback))
    }

    /**
     * 前置条件不满足：不发起引擎合成，记一条跳过留痕并返回 null。
     *
     * 为什么前置跳过也要留痕：旧路径保留为兜底，但「为什么没走新引擎」必须可回源，
     * 不能让阅读层看起来像新引擎在跑、实际全程旧路径而无记录。
     */
    fun skip(callSite: String, reason: String, fallback: String): CoreParagraphGeometry? {
        record(callSite, null, reason, fallback)
        return null
    }

    /**
     * 分页层掉线留痕入口：引擎分页适配器在 Paginator 不可用 / 结果非法时点名。
     * 与断行 / 对齐等层共用同一环形留痕链，保证「分页没走新引擎」同样可回源，不静默回落。
     */
    fun recordPaginate(callSite: String, reason: String, fallback: String) {
        record(callSite, ComposeLayer.PAGINATE, reason, fallback)
    }

    /**
     * 尝试用 core 引擎排一段横排纯文本正文，回传断行边界 + 每行实测几何。
     *
     * 口径：入参一律 px；引擎格宽以字号 px 为 1 格，故版心宽 / 字号同尺度换算。
     * 引擎掉线（[ComposeResult.degradedAt] 非空）、抛异常、版面覆盖校验不通过，或某行
     * 两端对齐余量超出候选位拉伸容量（[CoreLineGeom.overflow]）时，记痕并返回 null，由
     * 调用方回退旧布局。
     *
     * @param text 段落原文（含段首缩进全角空格；不含跨段 \n 之外的结构标签）。
     * @param paint 阅读页已持有正文 TextPaint；逐字实测宽取自它，不使用引擎字宽分档估算。
     * @param textSizePx 正文字号 px，作为引擎字身宽与拉伸基准。
     * @param availableWidthPx 版心可用宽 px。
     * @param pageHeightPx 版心高 px，供引擎分页层参考；本接线按段落取行序列，不接管旧分页。
     * @param indentChars 首行缩进字数；缩进几何仍由旧路径度量，本桥只透传给对齐层。
     * @param alignMode 行内对齐模式；正文两端对齐传 JUSTIFY，标题居中 / 靠右传 CENTER / RIGHT。
     * @param hangingIndent 是否悬挂缩进（段首标点悬挂分支传入）；交引擎缩进策略解析。
     * @param chapterIndex 章节序号，回传引擎分页层留痕。
     * @param reviewCharWidth 评论标记字符兜底宽，透传测量器与旧 `getTextWidthsCompat` 对齐。
     * @param notes 脚注锚清单；空表即本段无注锚。锚点行内定位结果随几何回注。
     */
    fun tryComposeHorizontal(
        callSite: String,
        text: String,
        paint: TextPaint,
        textSizePx: Float,
        availableWidthPx: Int,
        pageHeightPx: Int,
        indentChars: Int,
        alignMode: Justifier.AlignMode,
        hangingIndent: Boolean,
        chapterIndex: Int?,
        reviewCharWidth: Float,
        notes: List<NoteRef> = emptyList(),
        floats: List<FloatRect> = emptyList(),
        lineGapPx: Float = 0f,
        alignByParagraph: List<Justifier.AlignMode> = emptyList(),
    ): CoreParagraphGeometry? = compose(
        callSite = callSite,
        text = text,
        paint = paint,
        textSizePx = textSizePx,
        availableWidthPx = availableWidthPx,
        pageHeightPx = pageHeightPx,
        indentChars = indentChars,
        alignMode = alignMode,
        hangingIndent = hangingIndent,
        chapterIndex = chapterIndex,
        reviewCharWidth = reviewCharWidth,
        notes = notes,
        floats = floats,
        lineGapPx = lineGapPx,
        alignByParagraph = alignByParagraph,
    )

    /**
     * 尝试用 core 引擎排一段 HTML 富文本段落。
     *
     * 与纯文本入口的差别：原文取 [Spanned] 直摘字符串；逐字 span（加粗 / 斜体 / 颜色 /
     * 字号 / 链接）与内嵌图片的映射不下沉到引擎，仍由调用方按槽回注的原文下标（`start` /
     * `end`）回查原 [Spanned] 保住；本桥只负责断行边界、对齐模式与实测行内几何。
     *
     * @param spanned HTML 解析后的富文本（含 span 与图片替换槽）。
     * @param alignMode 行内对齐模式；HTML 正文默认 LEFT，两端对齐传 JUSTIFY。
     * @param notes 脚注锚清单；空表即本段无注锚。
     */
    fun tryComposeHtml(
        spanned: Spanned,
        paint: TextPaint,
        textSizePx: Float,
        availableWidthPx: Int,
        pageHeightPx: Int,
        alignMode: Justifier.AlignMode,
        chapterIndex: Int?,
        reviewCharWidth: Float,
        notes: List<NoteRef> = emptyList(),
        floats: List<FloatRect> = emptyList(),
        lineGapPx: Float = 0f,
        alignByParagraph: List<Justifier.AlignMode> = emptyList(),
    ): CoreParagraphGeometry? = compose(
        callSite = "setTypeHtml",
        text = spanned.toString(),
        paint = paint,
        textSizePx = textSizePx,
        availableWidthPx = availableWidthPx,
        pageHeightPx = pageHeightPx,
        indentChars = 0,
        alignMode = alignMode,
        hangingIndent = false,
        chapterIndex = chapterIndex,
        reviewCharWidth = reviewCharWidth,
        notes = notes,
        floats = floats,
        lineGapPx = lineGapPx,
        alignByParagraph = alignByParagraph,
    )

    /**
     * 合成主流程：组装请求 → 引擎合成 → 降级 / 覆盖校验 → 逐行实测几何 → 注锚行内定位。
     * 任一环掉线记痕返回 null；调用方回退旧布局，不在本桥内静默降级。
     */
    private fun compose(
        callSite: String,
        text: String,
        paint: TextPaint,
        textSizePx: Float,
        availableWidthPx: Int,
        pageHeightPx: Int,
        indentChars: Int,
        alignMode: Justifier.AlignMode,
        hangingIndent: Boolean,
        chapterIndex: Int?,
        reviewCharWidth: Float,
        notes: List<NoteRef>,
        floats: List<FloatRect> = emptyList(),
        lineGapPx: Float = 0f,
        alignByParagraph: List<Justifier.AlignMode> = emptyList(),
    ): CoreParagraphGeometry? {
        if (text.isEmpty()) {
            record(callSite, null, "empty text", "StaticLayout")
            return null
        }
        val fontSize = textSizePx.coerceAtLeast(1f).toDouble()
        val request = ComposeRequest(
            text = text,
            chapterIndex = chapterIndex,
            style = TextStyle(
                fontSize = fontSize,
                letterSpacing = 0.0,
                // 行距 extra 由阅读配置折算成格：引擎分页 / 行盒按行距预留，app 绘制仍按像素行高。
                lineGap = (lineGapPx / fontSize).coerceAtLeast(0.0),
                indentChars = indentChars.coerceAtLeast(0),
                align = alignMode,
                orientation = Orientation.HORIZONTAL,
            ),
            page = PageSpec(
                width = availableWidthPx.coerceAtLeast(1).toDouble(),
                height = pageHeightPx.coerceAtLeast(1).toDouble(),
            ),
            floats = floats,
            notes = notes,
        )

        val result = try {
            LayoutComposer.compose(request)
        } catch (t: Throwable) {
            // 入口兜底：合成流水线内部已分层降级，这里再兜一次未预期异常，保证不外抛炸阅读页。
            record(callSite, null, t.message ?: t.javaClass.simpleName, "StaticLayout")
            return null
        }

        if (result.degradedAt != null) {
            record(
                callSite = callSite,
                layer = result.degradedAt,
                reason = result.degradeReason ?: "engine degraded",
                fallback = "StaticLayout",
            )
            return null
        }

        val lines = result.plan.pages.flatMap { it.lines }
        if (!isValidBreaks(lines, text)) {
            record(
                callSite = callSite,
                layer = null,
                reason = "plan coverage invalid: pages=${result.plan.pages.size}, lines=${lines.size}",
                fallback = "StaticLayout",
            )
            return null
        }

        val starts = IntArray(lines.size) { lines[it].start }
        val ends = IntArray(lines.size) { lines[it].end }
        // 首尾空白被断行内核跳过单元化时，把边界贴回原文首尾，保证下游 substring 不丢字。
        val leadingWhitespace = text.takeWhile { it == ' ' || it == '\t' || it == '\n' }.length
        val trailingWhitespace = text.substring(leadingWhitespace)
            .takeLastWhile { it == ' ' || it == '\t' || it == '\n' }.length
        if (starts.first() > leadingWhitespace) starts[0] = 0
        if (ends.last() < text.length - trailingWhitespace) ends[ends.lastIndex] = text.length

        // 引擎图文落版结果：已落版矩形交 core 公共入口 [FlowPath] 逐行切避让段；未落版顺延
        // 占位不压字，只在留痕里点名。行宽 / 缩进由引擎落版矩形推导，适配层不另造绕排算法。
        val placedFloats = result.plan.pages.flatMap { it.floats }
        val placedRects = placedFloats.mapNotNull { it.rect }
        if (floats.isNotEmpty() && placedRects.isEmpty()) {
            record(callSite, ComposeLayer.FLOAT, "floats deferred: no box placed on page", "StaticLayout")
        }
        val flowPath = FlowPath(availableWidthPx.toFloat())

        // 逐行实测几何：字宽来自 paint 真实度量，拉伸候选位与余量分配交引擎 Justifier。
        val geomLines = ArrayList<CoreLineGeom>(lines.size)
        var paragraphIndex = 0
        for ((index, line) in lines.withIndex()) {
            val lineText = text.substring(line.start, line.end)
            // 段内对齐：HTML 段内 CENTER / RIGHT 由调用方按段给模式；逐行回查所属段。
            if (index > 0 && text.getOrNull(lines[index - 1].end - 1) == '\n') paragraphIndex++
            val lineAlign = alignByParagraph.getOrNull(paragraphIndex) ?: alignMode
            // 避让段：取最宽可用段作为本行排版区间；无受限矩形时左右沿归零，按满宽处理。
            val segment = flowPath.segmentsOf(line.y.toFloat(), placedRects).maxByOrNull { it.width }
            val wrapLeft = segment?.xStart ?: 0f
            val wrapRight = segment?.xEnd ?: 0f
            val geom = CoreLineMeasurer.measure(
                paint = paint,
                lineText = lineText,
                lineStart = line.start,
                availableWidth = availableWidthPx.toFloat(),
                alignMode = lineAlign,
                paragraphStart = index == 0,
                paragraphEnd = index == lines.lastIndex,
                indentChars = indentChars,
                hangingIndent = hangingIndent,
                charWidth = paint.textSize,
                reviewCharWidth = reviewCharWidth,
                wrapLeft = wrapLeft,
                wrapRight = wrapRight,
                engineHeight = line.height,
            )
            if (geom == null) {
                record(
                    callSite = callSite,
                    layer = null,
                    reason = "line measure empty: start=${line.start}, end=${line.end}",
                    fallback = "StaticLayout",
                )
                return null
            }
            if (geom.overflow) {
                // 候选位单处拉伸超半字宽：引擎已放弃拉伸回退左对齐；整段回退旧路径，不拿估算余量冒充精排。
                record(
                    callSite = callSite,
                    layer = ComposeLayer.JUSTIFY,
                    reason = "justify overflow: slack exceeds stretch capacity, line=$index, natural=${geom.naturalWidth}",
                    fallback = "StaticLayout",
                )
                return null
            }
            // 绕排段内排不下：引擎断行按满宽折的，避让段收窄后本行自然宽超段宽；不硬挤，
            // 整段回退旧 StaticLayout，避免字压图边或列错位（不拿估算余量冒充精排）。
            if (wrapRight > wrapLeft && geom.naturalWidth > wrapRight - wrapLeft + 0.5f) {
                record(
                    callSite = callSite,
                    layer = ComposeLayer.FLOAT,
                    reason = "wrap overflow: line=$index, natural=${geom.naturalWidth}, segment=${wrapRight - wrapLeft}",
                    fallback = "StaticLayout",
                )
                return null
            }
            geomLines.add(geom)
        }

        // 注锚行内定位：按原文下标回查到行与槽；匹配不到不造落点，锚点表只收定位成功项。
        val anchors = resolveNoteAnchors(notes, geomLines)
        val withAnchors = geomLines.map { geom ->
            geom.copy(anchors = anchors.filter { it.lineStart == geom.lineStart })
        }
        val floatBoxes = placedFloats.mapNotNull { placed ->
            val rect = placed.rect ?: return@mapNotNull null
            CoreFloatBox(
                source = "",
                x = rect.x,
                y = rect.y,
                w = rect.w,
                h = rect.h,
                align = rect.align.name,
                deferred = placed.deferred,
            )
        }
        return CoreParagraphGeometry(starts, ends, withAnchors, floats = floatBoxes)
    }

    /**
     * 脚注锚点行内定位：锚点原文下标落在某行半开区间内，再按槽区间回查到行内槽下标与 x。
     * 锚点跨不出任何行（下标越界 / 落在空白贴边区）时不进结果，由调用方在旧路径兜底。
     */
    private fun resolveNoteAnchors(
        notes: List<NoteRef>,
        geomLines: List<CoreLineGeom>,
    ): List<CoreNoteAnchor> {
        if (notes.isEmpty() || geomLines.isEmpty()) return emptyList()
        val result = ArrayList<CoreNoteAnchor>(notes.size)
        for (ref in notes) {
            val line = geomLines.firstOrNull { ref.anchorOrdinal in it.lineStart until it.lineEnd }
                ?: continue
            var slotIndex = -1
            line.slots.forEachIndexed { index, slot ->
                if (slotIndex == -1 && ref.anchorOrdinal in slot.start until slot.end) slotIndex = index
            }
            val slotX = slotIndex.takeIf { it >= 0 }?.let { line.slots[it].x } ?: 0f
            result.add(
                CoreNoteAnchor(
                    anchorOrdinal = ref.anchorOrdinal,
                    mark = ref.mark,
                    noteId = ref.noteId,
                    noteText = ref.noteText,
                    lineStart = line.lineStart,
                    slotIndex = slotIndex,
                    slotX = slotX,
                ),
            )
        }
        return result
    }

    /**
     * 版面覆盖校验：行序列非空、区间在原文界内、单调不回退、行文本与区间一致；
     * 允许首尾空白未被单元覆盖（由调用方贴边），行与行之间不允许压盖或掉字。
     */
    private fun isValidBreaks(lines: List<PlacedLine>, text: String): Boolean {
        if (lines.isEmpty()) return false
        var prevEnd = 0
        for (line in lines) {
            if (line.start < 0 || line.end <= line.start || line.end > text.length) return false
            if (line.start < prevEnd) return false
            if (text.substring(line.start, line.end) != line.text) return false
            prevEnd = line.end
        }
        return true
    }
}
