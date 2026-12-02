package io.legado.app.core.quote

import io.legado.app.core.quote.CardLayoutRejectReason.BODY_LINES_NEGATIVE
import io.legado.app.core.quote.CardLayoutRejectReason.CANVAS_HEIGHT_NON_POSITIVE
import io.legado.app.core.quote.CardLayoutRejectReason.CANVAS_WIDTH_NON_POSITIVE
import io.legado.app.core.quote.CardLayoutRejectReason.LINE_HEIGHT_NON_POSITIVE
import io.legado.app.core.quote.CardLayoutRejectReason.PADDING_EXCEEDS_HALF
import io.legado.app.core.quote.CardLayoutRejectReason.SOURCE_LINES_NEGATIVE
import io.legado.app.core.quote.QuoteCardLayoutState.Cropped
import io.legado.app.core.quote.QuoteCardLayoutState.LaidOut
import io.legado.app.core.quote.QuoteCardLayoutState.Rejected
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QuoteCardLayoutPlanner] 引文卡片布局 / 裁切规划单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：单行不裁、多行全容、多行裁切与保留行数回报、出处行 / 二维码占位恒保留、
 * 内边距正好一半拒绝、画布宽 / 高非正拒绝、正文 / 出处行数负值拒绝、行高非正拒绝、同输入幂等、
 * 极窄画布每行一字、正方形画布、超高画布不裁、行高变化影响保留行数、结果确定不依赖遍历序、
 * 无出处无二维码落版。每条用例标注「改坏哪条生产规则会让它红」。
 *
 * 基线夹具：宽 1080 × 高 1920，单边内边距 48，正文 2 行、出处 1 行、无二维码，行高 29；
 * 版心宽 984 → 每行 33 字；版心高 1824，扣出处 16 → 正文可用高 1808 → 容量 62 行。
 */
class QuoteCardLayoutPlannerTest {

    /** 夹具快捷构造请求；画布 / 行数 / 二维码 / 行高均可覆写，其余走基线值。 */
    private fun makeRequest(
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

    @Test
    fun `单行正文全容落已布局`() {
        // 红点：单行正文被误判裁切，或每行字数 / 正文可用高折算错误，状态或字段断言会红。
        val state = QuoteCardLayoutPlanner.plan(makeRequest(bodyLines = 1))
        val laidOut = state as LaidOut
        assertEquals(1808, laidOut.bodyAvailableHeight)
        assertEquals(33, laidOut.charsPerLine)
    }

    @Test
    fun `多行在容量内全容不裁`() {
        // 红点：容量边界算松（62 行本应全容却落裁切）或算紧（应裁未裁），状态断言会红。
        val state = QuoteCardLayoutPlanner.plan(makeRequest(bodyLines = 62))
        assertTrue(state is LaidOut)
    }

    @Test
    fun `多行超出容量落已裁切`() {
        // 红点：超容量正文被静默全留（落 LaidOut），或出处 / 二维码被一并裁掉，状态断言会红。
        val state = QuoteCardLayoutPlanner.plan(makeRequest(bodyLines = 100))
        assertTrue(state is Cropped)
    }

    @Test
    fun `裁切回报原始行数与保留行数`() {
        // 红点：保留行数按字数而非行高折算，或原始行数留痕丢失，字段断言会红。
        val cropped = QuoteCardLayoutPlanner.plan(makeRequest(bodyLines = 100)) as Cropped
        assertEquals(100, cropped.originalBodyLines)
        assertEquals(62, cropped.retainedBodyLines)
        // 保留 62 行 × 29 = 1798 ≤ 可用高 1808；第 63 行 × 29 = 1827 > 1808，容量不得多给一行。
        assertTrue(62 * 29 <= 1808)
        assertTrue(63 * 29 > 1808)
    }

    @Test
    fun `出处行恒保留不被裁切`() {
        // 红点：出处行被计入可裁行（容量按 16 一行扣错），或出处行数在裁切结果里丢失，容量断言会红。
        val cropped = QuoteCardLayoutPlanner.plan(makeRequest(bodyLines = 100, sourceLines = 2)) as Cropped
        // 两行出处预留 32，正文可用高 1792，容量 61 行；比单行出处少一行。
        assertEquals(61, cropped.retainedBodyLines)
        val oneSource = QuoteCardLayoutPlanner.plan(makeRequest(bodyLines = 100, sourceLines = 1)) as Cropped
        assertEquals(62, oneSource.retainedBodyLines)
    }

    @Test
    fun `二维码占位恒保留`() {
        // 红点：二维码占位高未预留（容量与无二维码相同），或二维码被当成可裁块，容量断言会红。
        val cropped = QuoteCardLayoutPlanner.plan(makeRequest(bodyLines = 100, hasQr = true)) as Cropped
        // 预留 16 出处 + 64 二维码 = 80，正文可用高 1744，容量 60 行。
        assertEquals(60, cropped.retainedBodyLines)
        val noQr = QuoteCardLayoutPlanner.plan(makeRequest(bodyLines = 100, hasQr = false)) as Cropped
        assertEquals(62, noQr.retainedBodyLines)
    }

    @Test
    fun `内边距正好一半拒绝`() {
        // 红点：边界写成「超过一半」（== 一半放行），正好 50 的用例会落版而非拒绝，原因断言会红。
        val state = QuoteCardLayoutPlanner.plan(makeRequest(width = 100, height = 100, padding = 50))
        val rejected = state as Rejected
        assertEquals(PADDING_EXCEEDS_HALF, rejected.reason)
    }

    @Test
    fun `画布宽非正拒绝`() {
        // 红点：宽 0 / 负值被当合法画布折算版心宽，拒绝分支不触发，原因断言会红。
        val rejected = QuoteCardLayoutPlanner.plan(makeRequest(width = 0)) as Rejected
        assertEquals(CANVAS_WIDTH_NON_POSITIVE, rejected.reason)
    }

    @Test
    fun `画布高非正拒绝`() {
        // 红点：高负值被当合法画布折算版心高，拒绝分支不触发，原因断言会红。
        val rejected = QuoteCardLayoutPlanner.plan(makeRequest(height = -1)) as Rejected
        assertEquals(CANVAS_HEIGHT_NON_POSITIVE, rejected.reason)
    }

    @Test
    fun `正文行数负值拒绝`() {
        // 红点：负行数被静默当 0 行落版，拒绝分支不触发，原因断言会红。
        val rejected = QuoteCardLayoutPlanner.plan(makeRequest(bodyLines = -1)) as Rejected
        assertEquals(BODY_LINES_NEGATIVE, rejected.reason)
    }

    @Test
    fun `出处行数负值拒绝`() {
        // 红点：出处负行数被静默当 0 行预留，拒绝分支不触发，原因断言会红。
        val rejected = QuoteCardLayoutPlanner.plan(makeRequest(sourceLines = -1)) as Rejected
        assertEquals(SOURCE_LINES_NEGATIVE, rejected.reason)
    }

    @Test
    fun `行高非正拒绝`() {
        // 红点：行高 0 进入除零折算，拒绝分支不触发，原因断言会红。
        val rejected = QuoteCardLayoutPlanner.plan(makeRequest(lineHeight = 0)) as Rejected
        assertEquals(LINE_HEIGHT_NON_POSITIVE, rejected.reason)
    }

    @Test
    fun `同输入两次规划幂等`() {
        // 红点：规划器混入可变状态 / 随机序，两次结果字段不一致，相等断言会红。
        val request = makeRequest(bodyLines = 100)
        val first = QuoteCardLayoutPlanner.plan(request)
        val second = QuoteCardLayoutPlanner.plan(request)
        assertEquals(first, second)
    }

    @Test
    fun `极窄画布每行一字`() {
        // 红点：可用宽不足一个行高时折算成 0 字行（或按字号另算），每行字数断言会红。
        val laidOut = QuoteCardLayoutPlanner.plan(makeRequest(width = 20, padding = 0, bodyLines = 1)) as LaidOut
        assertEquals(1, laidOut.charsPerLine)
    }

    @Test
    fun `正方形画布落版`() {
        // 红点：正方形画布宽高混用（高按宽档折算），可用高 / 容量断言会红。
        val laidOut = QuoteCardLayoutPlanner.plan(makeRequest(width = 1080, height = 1080, bodyLines = 2)) as LaidOut
        assertEquals(968, laidOut.bodyAvailableHeight)
        assertEquals(33, laidOut.charsPerLine)
    }

    @Test
    fun `超高画布正文不裁`() {
        // 红点：超高画布被误判超容量裁切，状态断言会红。
        val state = QuoteCardLayoutPlanner.plan(makeRequest(height = 4096, bodyLines = 10))
        assertTrue(state is LaidOut)
        assertEquals(3984, (state as LaidOut).bodyAvailableHeight)
    }

    @Test
    fun `行高变大保留行数减少`() {
        // 红点：保留行数不随行高变化（按字数或固定容量折算），两次保留行数相等断言会红。
        const val bodyLines = 100
        val tallLine = QuoteCardLayoutPlanner.plan(makeRequest(bodyLines = bodyLines, lineHeight = 40)) as Cropped
        val baseLine = QuoteCardLayoutPlanner.plan(makeRequest(bodyLines = bodyLines, lineHeight = 29)) as Cropped
        assertEquals(45, tallLine.retainedBodyLines)
        assertEquals(62, baseLine.retainedBodyLines)
        assertTrue(tallLine.retainedBodyLines < baseLine.retainedBodyLines)
    }

    @Test
    fun `等价请求结果确定不依赖构造序`() {
        // 红点：结果依赖集合遍历序 / hash 序，两个等价请求落不同字段，相等断言会红。
        val first = makeRequest(bodyLines = 100, sourceLines = 1, hasQr = false)
        val second = makeRequest(hasQr = false, sourceLines = 1, bodyLines = 100)
        assertEquals(QuoteCardLayoutPlanner.plan(first), QuoteCardLayoutPlanner.plan(second))
    }

    @Test
    fun `内边距小于一半正常落版`() {
        // 红点：内边距合法区间被误拒，状态断言会红。
        val state = QuoteCardLayoutPlanner.plan(makeRequest(padding = 48))
        assertTrue(state is LaidOut)
    }

    @Test
    fun `无出处无二维码预留高为零`() {
        // 红点：预留高按默认出处 / 二维码多扣，正文可用高断言会红。
        val laidOut = QuoteCardLayoutPlanner.plan(makeRequest(sourceLines = 0, hasQr = false, bodyLines = 2)) as LaidOut
        assertEquals(1824, laidOut.bodyAvailableHeight)
    }
}
