package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ParagraphSegmenter] 正文 → 段落清单通用切段裁决单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖面口径：五种体裁 + 竖排各 ≥1；CRLF / LF 一致 ≥1；全角空白与制表符缩进 ≥1；
 * 超长无标点硬切 ≥1；空章空清单 ≥1；偏移回源逐字对齐 ≥2。每条用例标注「改坏哪条
 * 生产规则会让它红」。本文件不跑编译、不接渲染层、不读平台 API。
 */
class ParagraphSegmenterTest {

    private fun kindsOf(segments: List<ParagraphSegmenter.ParagraphSegment>) =
        segments.map { it.kind }

    // ─────────────────────────── 一、体裁覆盖面（六种） ───────────────────────────

    /** 古籍：编号标题、正文、注疏、图版占位各归其类；改坏分类优先级会让本用例红。 */
    @Test
    fun classics_mixedBodyHeadingAnnotationPlate_classifiedByPriority() {
        val text = buildString {
            append("第一章 周公践祚\n")
            append("　　成王即位，周公相成王。\n")
            append("注：杜预注曰，相成王犹辅政也。\n")
            append("【图：周公辅政图】\n")
        }

        val segments = ParagraphSegmenter.segment(text, ParagraphSegmenter.BookGenre.CLASSICS)

        assertEquals(
            listOf(
                ParagraphSegmenter.SegmentKind.HEADING,
                ParagraphSegmenter.SegmentKind.BODY,
                ParagraphSegmenter.SegmentKind.ANNOTATION,
                ParagraphSegmenter.SegmentKind.PLATE_PLACEHOLDER,
            ),
            kindsOf(segments),
        )
        val plate = segments.first { it.kind == ParagraphSegmenter.SegmentKind.PLATE_PLACEHOLDER }
        assertEquals("【图：周公辅政图】", plate.marker)
        assertFalse("图版占位整块保留，不可跨页切开", plate.breakableAcrossPages)
    }

    /** 诗词：正文行一律诗行；诗行不可跨页断开。改坏体裁路由会让本用例红。 */
    @Test
    fun poetry_genre_contentLines_arePoemLines() {
        val text = "关关雎鸠，在河之洲。\n窈窕淑女，君子好逑。\n"

        val segments = ParagraphSegmenter.segment(text, ParagraphSegmenter.BookGenre.POETRY)

        assertEquals(
            listOf(
                ParagraphSegmenter.SegmentKind.POEM_LINE,
                ParagraphSegmenter.SegmentKind.POEM_LINE,
            ),
            kindsOf(segments),
        )
        assertTrue("诗行整联保留，不可跨页断开", segments.all { !it.breakableAcrossPages })
    }

    /** 白话：开引号起首为引文；缩进更深的续行并入引文。改坏引文续行归并会让本用例红。 */
    @Test
    fun vernacular_genre_quoteAndContinuation_markedQuote() {
        val text = "　　「大哥且息怒，小弟有话说。\n　　　　我等这就去回禀员外。」\n"

        val segments = ParagraphSegmenter.segment(text, ParagraphSegmenter.BookGenre.VERNACULAR)

        assertEquals(
            listOf(
                ParagraphSegmenter.SegmentKind.QUOTE,
                ParagraphSegmenter.SegmentKind.QUOTE,
            ),
            kindsOf(segments),
        )
        assertTrue("引文段可随页流断开", segments.all { it.breakableAcrossPages })
    }

    /** 译文：普通叙述行进正文段。改坏兜底归类会让本用例红。 */
    @Test
    fun translation_genre_plainLine_isBody() {
        val text = "　　他沿着漫长的河岸走了很久，直到天色完全暗下来。\n"

        val segments = ParagraphSegmenter.segment(text, ParagraphSegmenter.BookGenre.TRANSLATION)

        assertEquals(listOf(ParagraphSegmenter.SegmentKind.BODY), kindsOf(segments))
        assertTrue("正文段可跨页断开", segments.first().breakableAcrossPages)
    }

    /** 体裁可缺：缺省按中性规则归正文。改坏缺省枚举默认值会让本用例红。 */
    @Test
    fun unspecified_genre_plainLine_defaultsToBody() {
        val text = "　　季氏将伐颛臾。\n"

        val segments = ParagraphSegmenter.segment(text)

        assertEquals(listOf(ParagraphSegmenter.SegmentKind.BODY), kindsOf(segments))
    }

    /** 竖排与横排切段结果一致：方向只影响后续行 / 页件，不改切段。改坏方向中立口径会让本用例红。 */
    @Test
    fun verticalOrientation_segmentationMatchesHorizontal() {
        val text = "第二章 考异\n　　此字一本作某，今从宋刻本。\n「按：」\n"

        val horizontal = ParagraphSegmenter.segment(
            text,
            ParagraphSegmenter.BookGenre.TRANSLATION,
            ParagraphSegmenter.TextOrientation.HORIZONTAL,
        )
        val vertical = ParagraphSegmenter.segment(
            text,
            ParagraphSegmenter.BookGenre.TRANSLATION,
            ParagraphSegmenter.TextOrientation.VERTICAL,
        )

        assertEquals(kindsOf(horizontal), kindsOf(vertical))
        assertEquals(horizontal.map { it.text }, vertical.map { it.text })
        assertEquals(horizontal.map { it.indentLevel }, vertical.map { it.indentLevel })
    }

    // ─────────────────────────── 二、行尾归一与空白口径 ───────────────────────────

    /** CRLF 与 LF 产出的类型 / 文本 / 缩进 / 跨页口径一致。改坏行尾归一会让本用例红。 */
    @Test
    fun crlfAndLf_produceIdenticalClassification() {
        val lf = "　　武王访于箕山。\n　　【图：箕山图】\n注：一作许由冢。\n"
        val crlf = lf.replace("\n", "\r\n")

        val lfSegments = ParagraphSegmenter.segment(lf)
        val crlfSegments = ParagraphSegmenter.segment(crlf)

        assertEquals(kindsOf(lfSegments), kindsOf(crlfSegments))
        assertEquals(lfSegments.map { it.text }, crlfSegments.map { it.text })
        assertEquals(lfSegments.map { it.indentLevel }, crlfSegments.map { it.indentLevel })
        assertEquals(
            lfSegments.map { it.breakableAcrossPages },
            crlfSegments.map { it.breakableAcrossPages },
        )
    }

    /** 全角空格 / 制表符 / 两个半角空格折算缩进单位；段首空白原样留痕。改坏缩进折算会让本用例红。 */
    @Test
    fun fullWidthSpaceAndTab_countAsIndentUnits() {
        val text = buildString {
            append("　　第一行全角两格。\n")
            append("\t第二行制表符一格。\n")
            append("  第三行两个半角空格一格。\n")
        }

        val segments = ParagraphSegmenter.segment(text)

        assertEquals(3, segments.size)
        assertEquals(2, segments[0].indentLevel)
        assertEquals(1, segments[1].indentLevel)
        assertEquals(1, segments[2].indentLevel)
        assertTrue("段首存在原始空白须保留语义", segments[0].preserveLeadingWhitespace)
        assertEquals("　　", segments[0].leadingWhitespace)
    }

    // ─────────────────────────── 三、超长兜底与空章 ───────────────────────────

    /** 超长且无标点的段按阈值硬切成连续块，拼接不丢字；逐块标硬切。改坏硬切边界会让本用例红。 */
    @Test
    fun overlongNoPunctuation_hardWrappedWithoutLosingChars() {
        val overlong = "字".repeat(ParagraphSegmenter.MAX_HARD_SPLIT_CHARS * 2 + 200)
        val text = "$overlong\n"

        val segments = ParagraphSegmenter.segment(text)

        assertEquals(3, segments.size)
        assertTrue(segments.all { it.hardWrapped })
        assertEquals(overlong, segments.joinToString(separator = "") { it.text })
        // 块间偏移连续：首块 [0,500)、次块 [500,1000)、末块 [1000,1200)。
        assertEquals(0, segments[0].offset)
        assertEquals(ParagraphSegmenter.MAX_HARD_SPLIT_CHARS, segments[0].endOffset)
        assertEquals(ParagraphSegmenter.MAX_HARD_SPLIT_CHARS, segments[1].offset)
        assertEquals(ParagraphSegmenter.MAX_HARD_SPLIT_CHARS * 2, segments[1].endOffset)
        assertEquals(ParagraphSegmenter.MAX_HARD_SPLIT_CHARS * 2, segments[2].offset)
        assertEquals(overlong.length, segments[2].endOffset)
    }

    /** 空章 / 纯空白章返回空清单，不抛异常、不出占位段。改坏空态闸会让本用例红。 */
    @Test
    fun blankChapter_returnsEmptyList() {
        assertTrue(ParagraphSegmenter.segment("").isEmpty())
        assertTrue(ParagraphSegmenter.segment("   \n\t　\n  ").isEmpty())
    }

    // ─────────────────────────── 四、偏移回源逐字对齐（两条） ───────────────────────────

    /** 回源用例一：LF 正文每段区间子串逐字等于段文本。改坏偏移跟踪会让本用例红。 */
    @Test
    fun offsetsAlignWithSource_bodyAndBlank_caseOne() {
        val text = "　　天命之谓性，率性之谓道。\n\n修道之谓教。\n"

        val segments = ParagraphSegmenter.segment(text)

        segments.forEach { segment ->
            assertEquals(
                text.substring(segment.offset, segment.endOffset),
                segment.text,
            )
        }
        val body = segments.first { it.kind == ParagraphSegmenter.SegmentKind.BODY }
        assertEquals("天命之谓性，率性之谓道。", body.text)
    }

    /** 回源用例二：含图版占位与引文的混合正文，区间子串同样逐字闭合。改坏图版 / 引文偏移会让本用例红。 */
    @Test
    fun offsetsAlignWithSource_plateAndQuote_caseTwo() {
        val text = "【图：卷首伏羲八卦图】\n　　「仰以观于天文，俯以察于地理。」\n"

        val segments = ParagraphSegmenter.segment(text)

        segments.forEach { segment ->
            assertEquals(
                text.substring(segment.offset, segment.endOffset),
                segment.text,
            )
        }
        val plate = segments.first { it.kind == ParagraphSegmenter.SegmentKind.PLATE_PLACEHOLDER }
        assertEquals("", plate.leadingWhitespace)
        assertEquals("【图：卷首伏羲八卦图】", plate.text)
    }
}
