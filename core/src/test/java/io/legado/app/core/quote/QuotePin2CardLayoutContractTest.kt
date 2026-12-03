package io.legado.app.core.quote

import io.legado.app.core.quote.CardLayoutRejectReason.BODY_LINES_NEGATIVE
import io.legado.app.core.quote.CardLayoutRejectReason.CANVAS_HEIGHT_NON_POSITIVE
import io.legado.app.core.quote.CardLayoutRejectReason.CANVAS_WIDTH_NON_POSITIVE as PLANNER_CANVAS_WIDTH_NON_POSITIVE
import io.legado.app.core.quote.CardLayoutRejectReason.LINE_HEIGHT_NON_POSITIVE
import io.legado.app.core.quote.CardLayoutRejectReason.PADDING_EXCEEDS_HALF
import io.legado.app.core.quote.CardLayoutRejectReason.SOURCE_LINES_NEGATIVE
import io.legado.app.core.quote.InvalidReason.BACKGROUND_ILLEGAL
import io.legado.app.core.quote.InvalidReason.CANVAS_WIDTH_NON_POSITIVE
import io.legado.app.core.quote.InvalidReason.DIRECTION_ILLEGAL
import io.legado.app.core.quote.InvalidReason.MAX_PAGE_HEIGHT_NON_POSITIVE
import io.legado.app.core.quote.QuoteCardLayoutResult.Composed
import io.legado.app.core.quote.QuoteCardLayoutResult.EmptyExcerpt
import io.legado.app.core.quote.QuoteCardLayoutResult.InvalidInput
import io.legado.app.core.quote.QuoteCardLayoutResult.OverCanvas
import io.legado.app.core.quote.QuoteCardLayoutResult.Paged
import io.legado.app.core.quote.QuoteCardLayoutState.Cropped
import io.legado.app.core.quote.QuoteCardLayoutState.LaidOut
import io.legado.app.core.quote.QuoteCardLayoutState.Rejected
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QuoteCardLayout] / [QuoteCardLayoutPlanner] 回归 pin2 契约测试（决策表钉既有行为；纯 JVM，
 * 只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把两器既有公开入口的分支行为逐条钉死；类名前缀
 * QuotePin2 与 WB200 的 QuoteExcerptPin / QuoteDedupPin / QuoteWindowPin 系列区分。每条断言
 * 注释标注被 pin 的源码文件与行号；阈值沿用源码当前取值，源码常量无注释处注明「沿用既有实现，
 * 不新增口径」。
 *
 * 〔既有覆盖（普通单测，本件不重复功能描述）〕横竖折行差异、四背景透传、盒高组成、折行整除 /
 * 余一、竖排容量、宽档画布、出处截断长短档、规划器落版 / 裁切 / 二维码与出处预留等。
 *
 * 〔本件补钉〕校验顺序前置闸、固定块超页高无快照、分页起止行、规划器六条拒绝原因码、每行字数
 * 不足一字按一字兜底、正文可用高为负容量记 0、同输入确定性。
 */
class QuotePin2CardLayoutContractTest {

    /** 夹具：重复同一汉字；逐字折行模型下一字占一个字号宽。 */
    private fun repeat(ch: Char, count: Int): String = ch.toString().repeat(count)

    /** 夹具快捷构造版式输入；摘录 / 出处 / 方向 / 背景 / 画布宽 / 页高上限可覆写。 */
    private fun layoutInput(
        excerpt: String = repeat('文', 30),
        attribution: String = "佚名",
        directionCode: String = "horizontal",
        backgroundCode: String = "paperWhite",
        canvasWidth: Int = QuoteCardLayout.CANVAS_WIDTH_NARROW,
        maxPageHeight: Int = QuoteCardLayout.DEFAULT_MAX_PAGE_HEIGHT,
    ): QuoteCardInput = QuoteCardInput(
        excerpt = excerpt,
        attribution = attribution,
        directionCode = directionCode,
        backgroundCode = backgroundCode,
        canvasWidth = canvasWidth,
        maxPageHeight = maxPageHeight,
    )

    // ---- QuoteCardLayout：正常路径 ----

    /** 单段横排摘录落 Composed：字号 / 行高 / 每行字数 / 正文行数 / 盒高逐字段钉既有口径。 */
    @Test
    fun pin_layoutComposed_normalPathFields() {
        // QuoteCardLayout.kt:113-114 正文字号 18、出处字号 10；:115-116 行高 29 / 出处行高 16
        // QuoteCardLayout.kt:136 横排 charsPerLine = 可用宽 984 / 字号 18 = 54
        // QuoteCardLayout.kt:146 bodyLines = ceilDiv(30, 54) = 1；:154-160 盒高 = 239
        val card = (QuoteCardLayout.layout(layoutInput()) as Composed).card
        assertEquals(18, card.fontSize)
        assertEquals(10, card.sourceFontSize)
        assertEquals(29, card.lineHeight)
        assertEquals(16, card.sourceLineHeight)
        assertEquals(54, card.charsPerLine)
        assertEquals(1, card.bodyLines)
        assertEquals(239, card.boxHeight)
    }

    // ---- QuoteCardLayout：冻结常量（沿用既有实现，不新增口径） ----

    /** 阈值 / 边距 / 宽档常量钉当前取值，防漂移；取值先例见生产件常量区 KDoc。 */
    @Test
    fun pin_layoutFrozenConstants() {
        // QuoteCardLayout.kt:40 MAX_BODY_LINES = 120；:43 MAX_SOURCE_CHARS = 40
        assertEquals(120, QuoteCardLayout.MAX_BODY_LINES)
        assertEquals(40, QuoteCardLayout.MAX_SOURCE_CHARS)
        // QuoteCardLayout.kt:46 DEFAULT_MAX_PAGE_HEIGHT = 4096；:31 GOLD_DOT_DP = 8
        assertEquals(4096, QuoteCardLayout.DEFAULT_MAX_PAGE_HEIGHT)
        assertEquals(8, QuoteCardLayout.GOLD_DOT_DP)
        // QuoteCardLayout.kt:58 HORIZONTAL_MARGIN = 48；:61 VERTICAL_MARGIN = 64
        assertEquals(48, QuoteCardLayout.HORIZONTAL_MARGIN)
        assertEquals(64, QuoteCardLayout.VERTICAL_MARGIN)
        // QuoteCardLayout.kt:64 窄档 1080；:67 宽档 1440
        assertEquals(1080, QuoteCardLayout.CANVAS_WIDTH_NARROW)
        assertEquals(1440, QuoteCardLayout.CANVAS_WIDTH_WIDE)
    }

    // ---- QuoteCardLayout：拒绝分支与校验顺序 ----

    /** 方向码非法：落 InvalidInput(DIRECTION_ILLEGAL)，不回退默认横排。 */
    @Test
    fun pin_reject_directionIllegal() {
        // QuoteCardLayout.kt:76-80 QuoteDirection.fromCode 返 null → InvalidInput(DIRECTION_ILLEGAL)
        val invalid = QuoteCardLayout.layout(layoutInput(directionCode = "xxl")) as InvalidInput
        assertEquals(DIRECTION_ILLEGAL, invalid.reason)
        assertTrue(invalid.detail.isNotBlank())
    }

    /** 背景码非法：落 InvalidInput(BACKGROUND_ILLEGAL)；且方向闸先于背景闸，双非法时方向优先。 */
    @Test
    fun pin_reject_backgroundIllegalAndOrder() {
        // QuoteCardLayout.kt:81-85 QuoteBackground.fromCode 返 null → InvalidInput(BACKGROUND_ILLEGAL)
        val invalid = QuoteCardLayout.layout(layoutInput(backgroundCode = "neon")) as InvalidInput
        assertEquals(BACKGROUND_ILLEGAL, invalid.reason)
        // QuoteCardLayout.kt:76 方向闸在 :81 背景闸之前；首个失败即返回，双非法仍落方向拒绝
        val bothBad = QuoteCardLayout.layout(
            layoutInput(directionCode = "xxl", backgroundCode = "neon"),
        ) as InvalidInput
        assertEquals(DIRECTION_ILLEGAL, bothBad.reason)
    }

    /** 画布宽非正 / 页高上限非正：各落对应原因码，不按默认值兜底。 */
    @Test
    fun pin_reject_canvasWidthAndPageHeightNonPositive() {
        // QuoteCardLayout.kt:87-92 canvasWidth <= 0 → CANVAS_WIDTH_NON_POSITIVE
        val widthBad = QuoteCardLayout.layout(layoutInput(canvasWidth = 0)) as InvalidInput
        assertEquals(CANVAS_WIDTH_NON_POSITIVE, widthBad.reason)
        // QuoteCardLayout.kt:93-98 maxPageHeight <= 0 → MAX_PAGE_HEIGHT_NON_POSITIVE
        val heightBad = QuoteCardLayout.layout(layoutInput(maxPageHeight = 0)) as InvalidInput
        assertEquals(MAX_PAGE_HEIGHT_NON_POSITIVE, heightBad.reason)
    }

    /** 空串 / 全空白摘录：落 EmptyExcerpt，不造零行盒高成功片段。 */
    @Test
    fun pin_reject_emptyExcerpt() {
        // QuoteCardLayout.kt:100-103 excerpt.trim().isEmpty() → EmptyExcerpt
        val blank = QuoteCardLayout.layout(layoutInput(excerpt = " 　\n\t ")) as EmptyExcerpt
        assertTrue(blank.detail.isNotBlank())
        val empty = QuoteCardLayout.layout(layoutInput(excerpt = ""))
        assertTrue(empty is EmptyExcerpt)
    }

    // ---- QuoteCardLayout：出处截断边界 ----

    /** 出处恰 40 字放行不标截断；41 字截到 40 并标截断（等值不触发，超一字即截断）。 */
    @Test
    fun pin_sourceAttribution_truncationBoundary() {
        // QuoteCardLayout.kt:234 trimmed.length <= MAX_SOURCE_CHARS → 不截断；:235 超上限截到 40
        val equal = (QuoteCardLayout.layout(layoutInput(attribution = repeat('人', 40))) as Composed).card
        assertEquals(40, equal.attribution.length)
        assertFalse(equal.metaTruncated)
        val over = (QuoteCardLayout.layout(layoutInput(attribution = repeat('书', 41))) as Composed).card
        assertEquals(40, over.attribution.length)
        assertTrue(over.metaTruncated)
    }

    // ---- QuoteCardLayout：上限触顶分页 ----

    /** 正文超 120 行软上限落 Paged：首页 1-120、次页 121-121，起止行 1 起始含端点。 */
    @Test
    fun pin_paged_overMaxBodyLines_pages() {
        // QuoteCardLayout.kt:185 bodyLines > MAX_BODY_LINES 进分页；:186 buildPages 按 linesPerPage 切
        // QuoteCardLayout.kt:149 linesPerPage = minOf(120, heightCapacity)
        val paged = QuoteCardLayout.layout(layoutInput(excerpt = repeat('文', 6534))) as Paged
        assertEquals(121, paged.card.bodyLines)
        assertEquals(2, paged.pages.size)
        val first = paged.pages[0]
        assertEquals(1, first.pageIndex)
        assertEquals(1, first.startLine)
        assertEquals(120, first.endLine)
        assertEquals(120, first.bodyLines)
        val second = paged.pages[1]
        assertEquals(2, second.pageIndex)
        assertEquals(121, second.startLine)
        assertEquals(121, second.endLine)
        assertEquals(1, second.bodyLines)
    }

    // ---- QuoteCardLayout：超画布固定块 ----

    /** 非正文固定块 210 已超页高上限 200：落 OverCanvas 且基准快照为 null，不压出正文快照。 */
    @Test
    fun pin_overCanvas_fixedBlockTallerThanPage() {
        // QuoteCardLayout.kt:124 heightCapacity <= 0 → OverCanvas(card = null)；:129 actualHeight = fixedHeight 210
        val over = QuoteCardLayout.layout(layoutInput(maxPageHeight = 200)) as OverCanvas
        assertNull(over.card)
        assertEquals(200, over.maxPageHeight)
        assertEquals(210, over.actualHeight)
        assertTrue(over.detail.isNotBlank())
    }

    // ---- QuoteCardLayout：确定性 ----

    /** 同输入两次版式结论逐字段一致：纯函数，不含可变状态 / 随机序。 */
    @Test
    fun pin_layoutIdempotent_sameResult() {
        // QuoteCardLayout.kt:75 layout 为纯函数；决策数据不可变（:305 QuoteCardMeasure 快照只读）
        val input = layoutInput(excerpt = repeat('文', 80))
        assertEquals(QuoteCardLayout.layout(input), QuoteCardLayout.layout(input))
    }

    // ---- QuoteCardLayoutPlanner：正常路径 ----

    /** 基线夹具全容落 LaidOut：正文可用高 1808、每行 33 字（版心高 1824 扣出处 16）。 */
    @Test
    fun pin_plannerLaidOut_normalPath() {
        // QuoteCardLayoutPlanner.kt:79-82 版心宽 984 / 版心高 1824，预留出处 16，可用高 1808
        // QuoteCardLayoutPlanner.kt:83 charsPerLine = 984 / 29 = 33；:86-87 全容落 LaidOut
        val state = QuoteCardLayoutPlanner.plan(plannerRequest(bodyLines = 2))
        val laidOut = state as LaidOut
        assertEquals(1808, laidOut.bodyAvailableHeight)
        assertEquals(33, laidOut.charsPerLine)
    }

    /** 正文超容量落 Cropped：回报原始 100 行与保留 62 行；出处 / 二维码不在裁切除列。 */
    @Test
    fun pin_plannerCropped_retainedLines() {
        // QuoteCardLayoutPlanner.kt:88-94 超容量落 Cropped(retainedBodyLines = bodyCapacity)
        // QuoteCardLayoutPlanner.kt:111-114 bodyCapacity = 1808 / 29 = 62（向下取整）
        val cropped = QuoteCardLayoutPlanner.plan(plannerRequest(bodyLines = 100)) as Cropped
        assertEquals(100, cropped.originalBodyLines)
        assertEquals(62, cropped.retainedBodyLines)
        assertEquals(33, cropped.charsPerLine)
    }

    /** 预留高超过版心高：正文可用高为负时容量记 0，正文整段裁掉，出处仍保留。 */
    @Test
    fun pin_plannerCropped_availableHeightNegativeCapacityZero() {
        // QuoteCardLayoutPlanner.kt:111-114 bodyAvailableHeight <= 0 → bodyCapacity = 0
        val cropped = QuoteCardLayoutPlanner.plan(plannerRequest(bodyLines = 5, sourceLines = 200)) as Cropped
        assertEquals(5, cropped.originalBodyLines)
        assertEquals(0, cropped.retainedBodyLines)
    }

    // ---- QuoteCardLayoutPlanner：拒绝分支（六条原因码逐条钉） ----

    /** 画布 / 内边距 / 行数 / 行高畸形输入各落对应封闭原因码，不静默降级出半成品。 */
    @Test
    fun pin_plannerRejected_sixReasonCodes() {
        // QuoteCardLayoutPlanner.kt:39-44 画布宽 <= 0 → CANVAS_WIDTH_NON_POSITIVE
        val widthBad = QuoteCardLayoutPlanner.plan(plannerRequest(width = 0)) as Rejected
        assertEquals(PLANNER_CANVAS_WIDTH_NON_POSITIVE, widthBad.reason)
        // QuoteCardLayoutPlanner.kt:45-50 画布高 <= 0 → CANVAS_HEIGHT_NON_POSITIVE
        val heightBad = QuoteCardLayoutPlanner.plan(plannerRequest(height = -1)) as Rejected
        assertEquals(CANVAS_HEIGHT_NON_POSITIVE, heightBad.reason)
        // QuoteCardLayoutPlanner.kt:51-59 内边距负 / 双边和 >= 任一维半 → PADDING_EXCEEDS_HALF
        val half = QuoteCardLayoutPlanner.plan(
            plannerRequest(width = 100, height = 100, padding = 50),
        ) as Rejected
        assertEquals(PADDING_EXCEEDS_HALF, half.reason)
        val negativePadding = QuoteCardLayoutPlanner.plan(plannerRequest(padding = -1)) as Rejected
        assertEquals(PADDING_EXCEEDS_HALF, negativePadding.reason)
        // QuoteCardLayoutPlanner.kt:60-65 正文行数负 → BODY_LINES_NEGATIVE
        val bodyBad = QuoteCardLayoutPlanner.plan(plannerRequest(bodyLines = -1)) as Rejected
        assertEquals(BODY_LINES_NEGATIVE, bodyBad.reason)
        // QuoteCardLayoutPlanner.kt:66-71 出处行数负 → SOURCE_LINES_NEGATIVE
        val sourceBad = QuoteCardLayoutPlanner.plan(plannerRequest(sourceLines = -1)) as Rejected
        assertEquals(SOURCE_LINES_NEGATIVE, sourceBad.reason)
        // QuoteCardLayoutPlanner.kt:72-77 行高 <= 0 → LINE_HEIGHT_NON_POSITIVE
        val lineBad = QuoteCardLayoutPlanner.plan(plannerRequest(lineHeight = 0)) as Rejected
        assertEquals(LINE_HEIGHT_NON_POSITIVE, lineBad.reason)
    }

    /** 极窄版心宽不足一个行高：每行字数按一字兜底，不出 0 字行。 */
    @Test
    fun pin_plannerCharsPerLine_floorOne() {
        // QuoteCardLayoutPlanner.kt:105-108 raw < 1 → 返回 1（一字身宽按一个行高计）
        val laidOut = QuoteCardLayoutPlanner.plan(
            plannerRequest(width = 20, padding = 0, bodyLines = 1),
        ) as LaidOut
        assertEquals(1, laidOut.charsPerLine)
    }

    // ---- QuoteCardLayoutPlanner：确定性 ----

    /** 同请求两次规划逐字段一致；等价请求结果不依赖构造序。 */
    @Test
    fun pin_plannerIdempotent_sameResult() {
        // QuoteCardLayoutPlanner.kt:35 plan 为纯函数；:113-114 请求事件不可变
        val first = plannerRequest(bodyLines = 100, sourceLines = 1, hasQr = false)
        val second = plannerRequest(hasQr = false, sourceLines = 1, bodyLines = 100)
        assertEquals(QuoteCardLayoutPlanner.plan(first), QuoteCardLayoutPlanner.plan(second))
    }

    /** 夹具快捷构造规划请求；基线宽 1080 × 高 1920、单边内边距 48、出处 1 行、无二维码、行高 29。 */
    private fun plannerRequest(
        width: Int = 1080,
        height: Int = 1920,
        padding: Int = 48,
        bodyLines: Int = 2,
        sourceLines: Int = 1,
        hasQr: Boolean = false,
        lineHeight: Int = QuoteCardLayoutThresholds.DEFAULT_LINE_HEIGHT,
    ): QuoteCardLayoutRequest = QuoteCardLayoutRequest(
        canvas = QuoteCardCanvas(width = width, height = height, padding = padding),
        content = QuoteCardContent(bodyLines = bodyLines, sourceLines = sourceLines, hasQr = hasQr),
        lineHeight = lineHeight,
    )
}
