package io.legado.app.core.caption

import io.legado.app.core.caption.FigureCaptionResolver.CaptionBlock
import io.legado.app.core.caption.FigureCaptionResolver.CaptionReport
import io.legado.app.core.caption.FigureCaptionResolver.Confidence
import io.legado.app.core.caption.FigureCaptionResolver.OrphanReason
import io.legado.app.core.caption.FigureCaptionResolver.Placement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FigureCaptionResolver] 图注识别 / 归属 / 位置裁决纯函数单测（纯 JVM，只用 org.junit）。
 * 口径回源生产件 KDoc：短句上限 60、句号长句 ≥20 判正文、小字档 ≤ 正文 × 0.75、邻窗 ±2
 * 块同章归属、一注一图、一图多注合并留痕、无图进孤立清单、跨章不归属、同距歧义不替选；
 * 边界态：空输入 / 基准字号非法 / 空注 / 超长注 / 十万块级规模 / 重复序号；同输入确定性。
 */
class FigureCaptionResolverTest {

    /** 正文字号基准：对齐切片-09:7 正文 18sp。 */
    private val bodyFontSize: Double = 18.0

    /** 构造块：默认正文字号、非居中、同章（空章标识继承入口章）。 */
    private fun block(
        seq: Int,
        text: String,
        hasImage: Boolean = false,
        indent: Double? = null,
        fontSize: Double? = 18.0,
        centered: Boolean = false,
        chapter: String = "",
    ): CaptionBlock = CaptionBlock(
        sequenceNo = seq, text = text, hasImage = hasImage,
        imageWidthCells = null, imageHeightCells = null, indent = indent,
        fontSizeLevel = fontSize, centered = centered, chapterId = chapter,
    )

    /** 取 Resolved 态；非 Resolved 直接断言红。 */
    private fun resolvedOf(report: CaptionReport): CaptionReport.Resolved {
        assertTrue("应落 Resolved 态，实际：$report", report is CaptionReport.Resolved)
        return report as CaptionReport.Resolved
    }

    /** 无图无注：纯正文不判图注，两清单均空。改坏：正文被误收成图注即红。 */
    @Test
    fun noImageNoCaption_bodyOnly_resolvedEmpty() {
        val report = FigureCaptionResolver.resolve(
            blocks = listOf(
                block(1, "却说那林冲离了草料场，踏着积雪投东而来。"),
                block(2, "数九寒天，北风卷着大雪，把整条山路盖得严严实实。"),
            ),
            bodyFontSize = bodyFontSize,
        )
        val resolved = resolvedOf(report)
        assertTrue(resolved.figures.isEmpty())
        assertTrue(resolved.orphanCaptions.isEmpty())
    }

    /** 有注无图：前缀短句全章无图，落 NO_IMAGE_IN_WINDOW 孤立，不丢弃。 */
    @Test
    fun captionWithoutImage_orphanNoImage() {
        val report = FigureCaptionResolver.resolve(
            blocks = listOf(block(1, "图1 雪夜山神庙")), bodyFontSize = bodyFontSize,
        )
        val orphan = resolvedOf(report).orphanCaptions.first()
        assertEquals(OrphanReason.NO_IMAGE_IN_WINDOW, orphan.reason)
        assertEquals("图1 雪夜山神庙", orphan.text)
        assertTrue(orphan.candidateBlockIndices.isEmpty())
    }

    /** 一图多注：两注挂同一图按块序合并，第二条 merged=true。改坏：拆两图 / 标记不翻即红。 */
    @Test
    fun oneFigureTwoCaptions_mergedSecond() {
        val report = FigureCaptionResolver.resolve(
            blocks = listOf(
                block(1, "", hasImage = true),
                block(2, "图一 山神庙"),
                block(3, "插图：雪夜掩门"),
            ),
            bodyFontSize = bodyFontSize,
        )
        val figure = resolvedOf(report).figures.first()
        assertEquals("fig-1", figure.figureId)
        assertEquals(2, figure.captions.size)
        assertFalse(figure.captions[0].merged)
        assertTrue(figure.captions[1].merged)
        assertEquals("图一 山神庙", figure.captions[0].text)
        assertEquals("插图：雪夜掩门", figure.captions[1].text)
    }

    /** 多图夹一注歧义：左右同距不替选，落 AMBIGUOUS 并带回候选序数。 */
    @Test
    fun twoImagesOneCaptionTie_ambiguous() {
        val report = FigureCaptionResolver.resolve(
            blocks = listOf(
                block(1, "", hasImage = true),
                block(2, "图 风雪夜归人"),
                block(3, "", hasImage = true),
            ),
            bodyFontSize = bodyFontSize,
        )
        val orphan = resolvedOf(report).orphanCaptions.first()
        assertEquals(OrphanReason.AMBIGUOUS_MULTI_IMAGE, orphan.reason)
        assertEquals(listOf(0, 2), orphan.candidateBlockIndices)
    }

    /** 超长注（300 字级）：超短句上限判正文，前缀不救回，不进图注也不进孤立。 */
    @Test
    fun captionOver300Chars_rejectedBody() {
        val longText = "图" + "雪夜山神庙前的景色被作者反复铺陈".repeat(15)
        assertTrue("夹具长度应 > 60，实际 ${longText.length}", longText.length > 60)
        val report = FigureCaptionResolver.resolve(
            blocks = listOf(block(1, longText, fontSize = 10.0)), bodyFontSize = bodyFontSize,
        )
        val resolved = resolvedOf(report)
        assertTrue(resolved.figures.isEmpty())
        assertTrue(resolved.orphanCaptions.isEmpty())
    }

    /** 空串注：落 BLANK_OR_EMPTY 留痕，不抛异常、不静默丢弃。 */
    @Test
    fun blankCaption_orphanBlank() {
        val report = FigureCaptionResolver.resolve(
            blocks = listOf(block(1, "")), bodyFontSize = bodyFontSize,
        )
        val orphan = resolvedOf(report).orphanCaptions.first()
        assertEquals(OrphanReason.BLANK_OR_EMPTY, orphan.reason)
        assertEquals(0, orphan.blockIndex)
    }

    /** 「注：」长句是脚注 / 正文：句末标点长句判正文，不收为图注。 */
    @Test
    fun noteColonLongSentence_bodyNotCaption() {
        val note = "注：作者在此处插入这段景物描写，是为了烘托林冲夜奔时的孤寂心境与苍茫氛围。"
        assertTrue("夹具应 ≥20 字，实际 ${note.length}", note.length >= 20)
        val report = FigureCaptionResolver.resolve(
            blocks = listOf(block(1, note)), bodyFontSize = bodyFontSize,
        )
        val resolved = resolvedOf(report)
        assertTrue(resolved.figures.isEmpty())
        assertTrue(resolved.orphanCaptions.isEmpty())
    }

    /** 「注：」邻近图短句仍判图注：弱前缀 + 邻近图挂唯一图。 */
    @Test
    fun noteColonNearImage_shortCaptionAttached() {
        val report = FigureCaptionResolver.resolve(
            blocks = listOf(
                block(1, "", hasImage = true),
                block(2, "注：雪夜题图"),
            ),
            bodyFontSize = bodyFontSize,
        )
        assertEquals("注：雪夜题图", resolvedOf(report).figures.first().captions.first().text)
    }

    /** 十万块级规模：五万正文 + 图 + 注 + 四万九千余正文，O(N) 收口且归属正确（不测耗时）。 */
    @Test
    fun hundredThousandBlocks_scaleResolution() {
        val blocks = buildList {
            repeat(50_000) { add(block(it + 1, "正文段落，叙述情节发展。")) }
            add(block(50_001, "", hasImage = true))
            add(block(50_002, "图 题图"))
            repeat(49_999) { add(block(50_003 + it, "后续正文段落。")) }
        }
        assertEquals(100_001, blocks.size)
        val resolved = resolvedOf(FigureCaptionResolver.resolve(blocks = blocks, bodyFontSize = bodyFontSize))
        assertEquals(1, resolved.figures.size)
        assertEquals(1, resolved.figures.first().captions.size)
        assertTrue(resolved.orphanCaptions.isEmpty())
    }

    /** 重复序号：不阻止解析，定位以列表序数为准，重复序号留痕可查。 */
    @Test
    fun duplicateSequenceNos_stableLocator() {
        val report = FigureCaptionResolver.resolve(
            blocks = listOf(
                block(7, "", hasImage = true),
                block(7, "图 重复序号题图"),
            ),
            bodyFontSize = bodyFontSize,
        )
        val resolved = resolvedOf(report)
        val figure = resolved.figures.first()
        assertEquals(0, figure.imageBlockIndex)
        assertEquals(1, figure.captions.first().blockIndex)
        assertTrue(resolved.traces.any { it.action == "duplicate-seq" })
    }

    /** 图下：注在图后 → BELOW。 */
    @Test
    fun captionAfterImage_below() {
        val report = FigureCaptionResolver.resolve(
            blocks = listOf(
                block(1, "", hasImage = true),
                block(2, "图 山神庙"),
            ),
            bodyFontSize = bodyFontSize,
        )
        assertEquals(Placement.BELOW, resolvedOf(report).figures.first().captions.first().placement)
    }

    /** 图上：注在图前 → ABOVE。 */
    @Test
    fun captionBeforeImage_above() {
        val report = FigureCaptionResolver.resolve(
            blocks = listOf(
                block(1, "图 风雪夜归人"),
                block(2, "", hasImage = true),
            ),
            bodyFontSize = bodyFontSize,
        )
        assertEquals(Placement.ABOVE, resolvedOf(report).figures.first().captions.first().placement)
    }

    /** 侧注：显式非零缩进判 SIDE；左右栏方向归上层版面层。 */
    @Test
    fun indentedCaption_sideNote() {
        val report = FigureCaptionResolver.resolve(
            blocks = listOf(
                block(1, "", hasImage = true),
                block(2, "图 侧旁题注", indent = 3.0),
            ),
            bodyFontSize = bodyFontSize,
        )
        assertEquals(Placement.SIDE, resolvedOf(report).figures.first().captions.first().placement)
    }

    /** 无前缀但小字 + 居中 + 邻近图：三信号齐备判图注，信号清单可回源。 */
    @Test
    fun smallFontCenteredNearImage_noPrefix_recognized() {
        val report = FigureCaptionResolver.resolve(
            blocks = listOf(
                block(1, "", hasImage = true),
                block(2, "风雪夜归人", fontSize = 10.0, centered = true),
            ),
            bodyFontSize = bodyFontSize,
        )
        val caption = resolvedOf(report).figures.first().captions.first()
        assertEquals(listOf("small-font", "centered", "near-image"), caption.signals)
        assertFalse(caption.signals.contains("prefix"))
    }

    /** 跨章不归属：别章图不挂本章注，落 CROSS_CHAPTER 孤立。 */
    @Test
    fun crossChapter_notAttached() {
        val report = FigureCaptionResolver.resolve(
            blocks = listOf(
                block(1, "", hasImage = true, chapter = "ch2"),
                block(2, "图 题图", chapter = "ch1"),
            ),
            bodyFontSize = bodyFontSize, chapterId = "ch1",
        )
        val resolved = resolvedOf(report)
        assertTrue(resolved.figures.isEmpty())
        assertEquals(OrphanReason.CROSS_CHAPTER, resolved.orphanCaptions.first().reason)
    }

    /** 多图距离不等：取最近图，不进歧义，远处候选不抢挂。 */
    @Test
    fun twoImagesUnevenDistance_nearestAttached() {
        val report = FigureCaptionResolver.resolve(
            blocks = listOf(
                block(1, "", hasImage = true),
                block(2, "图 题图"),
                block(3, "正文隔段"),
                block(4, "", hasImage = true),
            ),
            bodyFontSize = bodyFontSize,
        )
        val resolved = resolvedOf(report)
        assertEquals(1, resolved.figures.size)
        assertEquals(0, resolved.figures.first().imageBlockIndex)
        assertTrue(resolved.orphanCaptions.isEmpty())
    }

    /** 确定性：同入参两次解析，图归属 / 孤立 / 留痕逐字段一致。 */
    @Test
    fun deterministic_sameInputTwice_equal() {
        val blocks = listOf(
            block(1, "", hasImage = true),
            block(2, "图一 山神庙", fontSize = 10.0, centered = true),
            block(3, "插图：雪夜掩门"),
            block(4, "注：跨章题图", chapter = "ch2"),
        )
        val first = FigureCaptionResolver.resolve(blocks, bodyFontSize, "ch1")
        val second = FigureCaptionResolver.resolve(blocks, bodyFontSize, "ch1")
        assertEquals(first.toString(), second.toString())
    }

    /** 空输入：块序列为空落 EmptyInput，不进入逐项识别。 */
    @Test
    fun emptyInput_emptyState() {
        val report = FigureCaptionResolver.resolve(blocks = emptyList(), bodyFontSize = bodyFontSize)
        assertTrue(report is CaptionReport.EmptyInput)
    }

    /** 基准字号非法：≤0 落 InvalidBaseline，整版拒绝，不拿 0 兜底继续解析。 */
    @Test
    fun invalidBaseline_rejected() {
        assertTrue(FigureCaptionResolver.resolve(
            blocks = listOf(block(1, "图 题图")), bodyFontSize = 0.0,
        ) is CaptionReport.InvalidBaseline)
        assertTrue(FigureCaptionResolver.resolve(
            blocks = listOf(block(1, "图 题图")), bodyFontSize = -3.0,
        ) is CaptionReport.InvalidBaseline)
    }

    @Test
    fun nanBaseline_rejected() {
        assertTrue(FigureCaptionResolver.resolve(
            blocks = listOf(block(1, "图 题图")), bodyFontSize = Double.NaN,
        ) is CaptionReport.InvalidBaseline)
    }

    /** 高置信度：前缀 + 小字 + 居中 + 邻近图四信号齐备 → HIGH。 */
    @Test
    fun highConfidence_fourSignals_high() {
        val report = FigureCaptionResolver.resolve(
            blocks = listOf(
                block(1, "", hasImage = true),
                block(2, "图 题图", fontSize = 10.0, centered = true),
            ),
            bodyFontSize = bodyFontSize,
        )
        val caption = resolvedOf(report).figures.first().captions.first()
        assertEquals(Confidence.HIGH, caption.confidence)
        assertEquals(4, caption.signals.size)
    }
}
