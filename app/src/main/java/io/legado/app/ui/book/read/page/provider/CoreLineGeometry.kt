package io.legado.app.ui.book.read.page.provider

import android.os.Build
import android.text.TextPaint
import io.legado.app.core.text.layout.justify.CharKind
import io.legado.app.core.text.layout.justify.CharSlot
import io.legado.app.core.text.layout.justify.Indent
import io.legado.app.core.text.layout.justify.Justifier
import io.legado.app.core.text.layout.justify.JustifyInput
import io.legado.app.core.text.layout.justify.MixedSpacing
import io.legado.app.core.text.layout.linebreak.BreakRules

/**
 * 逐字（字形簇）实测落点：x / width 来自已持有 [TextPaint] 的真实测量，尾随间隙与
 * 两端对齐拉伸量由引擎公共入口 [Justifier] 按其候选位规则分配，适配层不另造字宽分档。
 *
 * 〔坐标口径〕x 从本行版心左沿起算，为相对值；绝对落点由调用方叠加行起始 x。
 *
 * @property char 字形簇文本；与旧路径 `words` 簇序 1:1（零宽字符并入前一槽）。
 * @property start 簇在原文本中的半开区间下界（含），回源下标；span / 图片 / 链接按此下标回查。
 * @property end 簇在原文本中的半开区间上界（不含）。
 * @property x 槽起点 x（px，本行左沿相对）。
 * @property width 槽字身实测宽（px，Paint 度量 advance，不含尾随间隙与拉伸）。
 * @property trailingGap 尾随间隙：混排间隙 + 两端对齐拉伸量（px）。
 * @property stretch 本槽尾随间隙中携带的两端对齐拉伸量（px）；非候选位 / 未拉伸为 0。
 * @property carriesStretch 尾随间隙是否携带拉伸量（候选位且本行已拉伸）。
 */
data class CoreCharGeom(
    val char: String,
    val start: Int,
    val end: Int,
    val x: Float,
    val width: Float,
    val trailingGap: Float,
    val stretch: Float,
    val carriesStretch: Boolean,
)

/**
 * 脚注锚点在引擎行序列中的行内定位结果。
 *
 * 〔为什么锚点要回注到槽〕引擎分页只给行区间；阅读页要在注号字形原位挂注标 / 跳注，
 * 必须知道锚点落在哪一行、哪一槽、槽起点 x。锚点原文下标与引擎行区间 1:1 回查，
 * 匹配不到行时不造落点（留痕交调用方）。
 *
 * @property anchorOrdinal 注号在原文中的下标（同原文本基准）。
 * @property mark 注号展示标记（原样回传，适配层不重编号）。
 * @property noteId 注条目回查键。
 * @property noteText 注文原文（只读回传，不裁切不改写）。
 * @property lineStart 锚点所在行原文区间下界（含）。
 * @property slotIndex 锚点槽在行内槽序列中的下标；未落到槽为 -1。
 * @property slotX 锚点槽起点 x（px，本行版心左沿相对）。
 */
data class CoreNoteAnchor(
    val anchorOrdinal: Int,
    val mark: String,
    val noteId: String,
    val noteText: String,
    val lineStart: Int,
    val slotIndex: Int,
    val slotX: Float,
)

/**
 * 图文绕排落版占位：引擎 floatbox 结果回注到阅读层的几何。
 *
 * 〔口径〕矩形坐标为 px、版心左沿 / 顶沿相对；适配层不二次裁决落点，图落在哪一行、
 * 占多大范围只认引擎 `PlacedFloat.rect`。未被引擎落版的占位不进本清单（顺延痕记在
 * [CoreEngineBridge.traces]）。
 *
 * @property source 图源串，回查 `ImageColumn` / 点击跳图用。
 * @property x 占位左沿 px。
 * @property y 占位顶沿 px。
 * @property w 占位宽 px。
 * @property h 占位高 px。
 * @property align 对齐声明原样回传（`LEFT` / `RIGHT` / `CENTER` / `FULL_BLEED`）。
 * @property deferred 占位晚于首个候选行落版；本页未落版同样置 true。
 */
data class CoreFloatBox(
    val source: String,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val align: String,
    val deferred: Boolean,
)

/**
 * 一行实测几何。
 *
 * @property lineStart 原文半开区间下界（含）。
 * @property lineEnd 原文半开区间上界（不含）。
 * @property slots 逐槽落点，顺序与原文一致。
 * @property stretched 本行是否被两端对齐拉伸过（段尾行 / 单字行恒 false）。
 * @property overflow 候选位单处拉伸超半字宽，引擎放弃拉伸、回退左对齐。
 * @property stretchAmount 本行实际追加拉伸总量（不含混排间隙）；未拉伸为 0。
 * @property naturalWidth 未加拉伸时的实测自然宽（Σ 字身宽 + 混排间隙）。
 * @property anchors 落在本行的脚注锚点行内定位结果；无注锚为空表。
 * @property wrapLeft 本行绕排避让段左沿 px（版心左沿相对）；无绕排受限为 0。
 * @property wrapRight 本行绕排避让段右沿 px；0 表示未受限（装配层按满宽处理）。
 * @property engineHeight 引擎行盒高（`PlacedLine.height` 原样回注，格）；app 行高仍以
 *   paint 真实度量为准，此字段只做引擎行盒对齐校验，不直接当像素行高用。
 */
data class CoreLineGeom(
    val lineStart: Int,
    val lineEnd: Int,
    val slots: List<CoreCharGeom>,
    val stretched: Boolean,
    val overflow: Boolean,
    val stretchAmount: Float,
    val naturalWidth: Float,
    val anchors: List<CoreNoteAnchor> = emptyList(),
    val wrapLeft: Float = 0f,
    val wrapRight: Float = 0f,
    val engineHeight: Double = 0.0,
)

/**
 * 一段回注几何：引擎断行边界 + 每行实测落点。
 *
 * @property starts 每行原文区间下界（含），与原文下标同基准。
 * @property ends 每行原文区间上界（不含）。
 * @property lines 每行实测几何，顺序与原文一致。
 */
data class CoreParagraphGeometry(
    val starts: IntArray,
    val ends: IntArray,
    val lines: List<CoreLineGeom>,
    val floats: List<CoreFloatBox> = emptyList(),
) {
    val lineCount: Int get() = starts.size
}

/**
 * 适配层测量器：用已持有 [TextPaint] 逐字实测宽，再交引擎 [Justifier.align] 做行内几何
 * 分配；字宽不使用引擎内部 GlyphMetrics 的全角 / 半角 / 压缩分档估算。
 *
 * 〔性能口径〕每段按引擎断行逐行测量一次，同段复用同一 paint；字宽不跨段缓存（字号 /
 * 字体回退链变化时旧缓存会带偏测量），测量宽度数组随段回收。
 */
internal object CoreLineMeasurer {

    /** 零宽不可拼接字符：与旧 `measureTextSplit` 的簇归并口径一致。 */
    private fun isZeroWidthChar(c: Char): Boolean =
        c.code == 8203 || c.code == 8204 || c.code == 8288

    /**
     * 测量一行并产出实测几何。
     *
     * @param paint 阅读页已持有正文 TextPaint；测量口径 `Paint.getTextWidths`（真实度量）。
     * @param lineText 行文本（原文区间直摘，内核不补不删）。
     * @param lineStart 行原文下界，回写进几何便于调用方对齐下标。
     * @param availableWidth 版心可用宽 px。
     * @param alignMode 行内对齐模式（LEFT / JUSTIFY / CENTER / RIGHT），直接委托引擎 Justifier。
     * @param paragraphStart 是否段首行（缩进 / 拉伸裁决口径）。
     * @param paragraphEnd 是否段尾行（段尾行不拉伸）。
     * @param indentChars 首行缩进字数；0 顶格。
     * @param hangingIndent 是否悬挂缩进：段首顶格、其余行右移缩进宽；段首标点悬挂分支传入。
     * @param wrapLeft 绕排避让段左沿 px；0 表示满宽起排。
     * @param wrapRight 绕排避让段右沿 px；0 表示满宽收尾。
     * @param charWidth 参考字宽（混排间隙与半字宽上限基准），取 `paint.textSize`。
     * @param reviewCharWidth 评论标记字符兜底宽（旧 `getTextWidthsCompat` 同口径）。
     */
    fun measure(
        paint: TextPaint,
        lineText: String,
        lineStart: Int,
        availableWidth: Float,
        alignMode: Justifier.AlignMode,
        paragraphStart: Boolean,
        paragraphEnd: Boolean,
        indentChars: Int,
        hangingIndent: Boolean,
        charWidth: Float,
        reviewCharWidth: Float,
        wrapLeft: Float = 0f,
        wrapRight: Float = 0f,
        engineHeight: Double = 0.0,
    ): CoreLineGeom? {
        val n = lineText.length
        if (n == 0) return null
        val widths = FloatArray(n)
        paint.getTextWidths(lineText, widths)
        applyLetterSpacingCompensation(paint, lineText, widths, reviewCharWidth)

        // 簇归并：零宽字符并入前一槽，与旧 measureTextSplit 分列一致。
        val clusterTexts = ArrayList<String>(n)
        val clusterWidths = ArrayList<Float>(n)
        val clusterStarts = ArrayList<Int>(n)
        val clusterEnds = ArrayList<Int>(n)
        var i = 0
        while (i < n) {
            val base = i++
            var clusterWidth = widths[base]
            while (i < n && widths[i] == 0f && !isZeroWidthChar(lineText[i])) {
                clusterWidth += widths[i]
                i++
            }
            clusterTexts.add(lineText.substring(base, i))
            clusterWidths.add(clusterWidth)
            clusterStarts.add(lineStart + base)
            clusterEnds.add(lineStart + i)
        }

        val slots = clusterTexts.map { CharSlot(it[0], classify(it[0])) }
        // 绕排受限段：可用宽只取避让段 [wrapLeft, wrapRight)；未受限时回落满版心宽。
        val segmentWidth = if (wrapRight > wrapLeft) {
            wrapRight - wrapLeft
        } else {
            availableWidth
        }.coerceAtLeast(1f)
        // Justifier 按槽序逐个取宽；游标按序喂入簇宽，避免结构相等的槽下标误配。
        var widthCursor = 0
        val input = JustifyInput(
            line = slots,
            isParagraphStart = paragraphStart,
            isParagraphEnd = paragraphEnd,
            availableWidth = segmentWidth,
            widthOf = { clusterWidths[widthCursor++] },
        )
        val result = Justifier.align(
            input = input,
            mode = alignMode,
            indent = Indent.Policy(indentChars.coerceAtLeast(0), hanging = hangingIndent),
            spacing = MixedSpacing.Policy.ENABLED,
            charWidth = charWidth.coerceAtLeast(1f),
        )

        val geomSlots = result.slots.mapIndexed { index, slot ->
            val next = slots.getOrNull(index + 1)
            val baseGap = if (next == null) {
                0f
            } else {
                MixedSpacing.gap(slot.slot, next.slot, charWidth.coerceAtLeast(1f), MixedSpacing.Policy.ENABLED)
            }
            val stretch = (slot.trailingGap - baseGap).coerceAtLeast(0f)
            val stretchSite = result.stretched && next != null && isStretchable(slot.slot, next.slot)
            CoreCharGeom(
                char = clusterTexts[index],
                start = clusterStarts[index],
                end = clusterEnds[index],
                x = slot.x + wrapLeft,
                width = slot.width,
                trailingGap = slot.trailingGap,
                stretch = if (stretchSite) stretch else 0f,
                carriesStretch = stretchSite,
            )
        }
        val naturalWidth = clusterWidths.sum()
        return CoreLineGeom(
            lineStart = lineStart,
            lineEnd = lineStart + n,
            slots = geomSlots,
            stretched = result.stretched,
            overflow = result.overflow,
            stretchAmount = result.stretchAmount,
            naturalWidth = naturalWidth,
            wrapLeft = wrapLeft,
            wrapRight = wrapRight,
            engineHeight = engineHeight,
        )
    }

    /** 字符归类：复刻 `LayoutComposer.classify` 口径，保证候选位与引擎一致。 */
    private fun classify(c: Char): CharKind = when {
        c.isWhitespace() -> CharKind.WHITESPACE
        BreakRules.isLineStartForbidden(c) || BreakRules.isLineEndForbidden(c) -> CharKind.HANZI_PUNCT
        isFullWidth(c) -> CharKind.HANZI
        c.isDigit() -> CharKind.DIGIT
        c.isLetter() -> CharKind.LATIN
        else -> CharKind.OTHER
    }

    private fun isFullWidth(c: Char): Boolean {
        val code = c.code
        return code in 0x4E00..0x9FFF || code in 0x3000..0x303F || code in 0xFF00..0xFFEF
    }

    /** 拉伸位判定：与 `Justifier.isStretchable` 同口径（私有，适配层按规则复刻）。 */
    private fun isStretchable(a: CharSlot, b: CharSlot): Boolean {
        val cjkA = a.kind == CharKind.HANZI || a.kind == CharKind.HANZI_PUNCT
        val cjkB = b.kind == CharKind.HANZI || b.kind == CharKind.HANZI_PUNCT
        return (cjkA && cjkB) || (a.kind == CharKind.HANZI_PUNCT && b.kind == CharKind.WHITESPACE)
    }

    /**
     * letterSpacing 首尾半距补偿，口径与 `utils/PaintExtensions.getTextWidthsCompat` 对齐；
     * 末字为评论标记时按 [reviewCharWidth] 兜底宽，避免标记字符 advance 拉偏行宽。
     */
    private fun applyLetterSpacingCompensation(
        paint: TextPaint,
        text: String,
        widths: FloatArray,
        reviewCharWidth: Float,
    ) {
        val lastReview = text.lastOrNull() == ChapterProvider.reviewChar
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val letterSpacing = paint.letterSpacing * paint.textSize
            val half = letterSpacing * 0.5f
            for (k in widths.indices) {
                if (widths[k] > 0) {
                    widths[k] += half
                    break
                }
            }
            if (lastReview) {
                widths[text.lastIndex] += letterSpacing
                return
            }
            for (k in widths.lastIndex downTo 0) {
                if (widths[k] > 0) {
                    widths[k] += half
                    break
                }
            }
        } else if (lastReview) {
            widths[text.lastIndex] = reviewCharWidth
        }
    }
}
