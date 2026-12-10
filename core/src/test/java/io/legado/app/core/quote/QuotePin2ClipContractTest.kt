package io.legado.app.core.quote

import io.legado.app.core.quote.ClipRejectReason.EMPTY_CLIP
import io.legado.app.core.quote.ClipRejectReason.EMPTY_SOURCE
import io.legado.app.core.quote.ClipRejectReason.INVERTED_BOUNDS
import io.legado.app.core.quote.ClipRejectReason.OUT_OF_RANGE
import io.legado.app.core.quote.ClipRejectReason.SPAN_TOO_LONG
import io.legado.app.core.quote.QuoteClipResult.AlreadyAtBoundary
import io.legado.app.core.quote.QuoteClipResult.Completed
import io.legado.app.core.quote.QuoteClipResult.Rejected
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QuoteClipCompleter] 片段边界补全回归 pin2 契约测试（决策表钉既有行为；纯 JVM，
 * 只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把片段补全公开入口的分支行为逐条钉死；类名前缀
 * QuotePin2 与 WB200 的 QuoteExcerptPin / QuoteDedupPin / QuoteWindowPin 系列区分。每条断言
 * 注释标注被 pin 的源码文件与行号；跨度上限沿用源码当前取值，源码常量无注释处注明「沿用既有
 * 实现，不新增口径」。
 *
 * 〔既有覆盖（普通单测，本件不重复功能描述）〕词中起止双侧扩词、标点落刀、贴首 / 贴尾不加省略、
 * 中文无空白按句读补全、连续标点不入片段、单字扩成整词等。
 *
 * 〔本件补钉〕校验顺序前置闸（空原文 → 倒置 → 空片段 → 越界）、跨度等值边界、扩不动 blocked
 * 留痕、按侧省略号标记、二次调用落无需补全、请求事件入口与直调一致、同输入确定性。
 */
class QuotePin2ClipContractTest {

    /** 夹具快捷补全；跨度上限默认 [QuoteClipCompleter.DEFAULT_MAX_SPAN_CHARS]。 */
    private fun complete(
        text: String,
        start: Int,
        end: Int,
        maxSpan: Int = QuoteClipCompleter.DEFAULT_MAX_SPAN_CHARS,
    ): QuoteClipResult = QuoteClipCompleter.complete(text, start, end, maxSpan)

    // ---- 正常路径：词中向两侧补全 ----

    /** 起点落在词中：向左扫到最近空白之后扩出整词，分隔符不纳入片段，左侧留痕 extended。 */
    @Test
    fun pin_completed_extendsToWordBoundary() {
        // QuoteClipCompleter.kt:90-91 先左扩后右扩；:136-149 extendLeft 扫到边界之后落刀
        val result = complete("the quick brown fox", start = 5, end = 9) as Completed
        assertEquals(4, result.model.start)
        assertEquals(9, result.model.end)
        assertTrue(result.model.leftExtended)
        assertFalse(result.model.leftBlocked)
        assertEquals("quick", "the quick brown fox".substring(result.model.start, result.model.end))
    }

    /** 两端本来就落在词边界：落 AlreadyAtBoundary，起止与原片段一致，两侧无扩 / 卡留痕。 */
    @Test
    fun pin_alreadyAtBoundary_noExtension() {
        // QuoteClipCompleter.kt:115-116 leftAtBoundary && rightAtBoundary → AlreadyAtBoundary
        // QuoteClipState.kt:48 / :51 atBoundary = !extended && !blocked
        val result = complete("alpha beta gamma", start = 6, end = 10) as AlreadyAtBoundary
        assertEquals(6, result.model.start)
        assertEquals(10, result.model.end)
        assertFalse(result.model.leftExtended)
        assertFalse(result.model.rightExtended)
        assertFalse(result.model.leftBlocked)
        assertFalse(result.model.rightBlocked)
        assertTrue(result.model.leftAtBoundary)
        assertTrue(result.model.rightAtBoundary)
    }

    // ---- 拒绝分支：校验顺序与原因码 ----

    /** 空原文先于几何闸拦下；倒置 / 负偏移、空片段、越界各落对应封闭原因码，不静默裁剪。 */
    @Test
    fun pin_reject_reasonCodesInOrder() {
        // QuoteClipCompleter.kt:71-73 text.isEmpty() → EMPTY_SOURCE（顺序先于 :74 几何闸）
        val emptySource = complete("", start = 0, end = 1) as Rejected
        assertEquals(EMPTY_SOURCE, emptySource.reasonCode)
        val emptySourceInverted = complete("", start = 8, end = 2) as Rejected
        assertEquals(EMPTY_SOURCE, emptySourceInverted.reasonCode)
        // QuoteClipCompleter.kt:74-79 start<0 || end<0 || end<start → INVERTED_BOUNDS
        val inverted = complete("逆序命中正文", start = 8, end = 2) as Rejected
        assertEquals(INVERTED_BOUNDS, inverted.reasonCode)
        val negative = complete("负偏移正文", start = -1, end = 5) as Rejected
        assertEquals(INVERTED_BOUNDS, negative.reasonCode)
        // QuoteClipCompleter.kt:80-82 start == end → EMPTY_CLIP
        val emptyClip = complete("任意正文片段", start = 3, end = 3) as Rejected
        assertEquals(EMPTY_CLIP, emptyClip.reasonCode)
        // QuoteClipCompleter.kt:83-88 start/end 超出正文长度 → OUT_OF_RANGE
        val outOfRange = complete("十个字正文", start = 300, end = 301) as Rejected
        assertEquals(OUT_OF_RANGE, outOfRange.reasonCode)
    }

    // ---- 上限触顶：跨度守卫等值边界 ----

    /** 补全跨度恰为上限放行；超 1 码元落 SPAN_TOO_LONG，回带请求跨度与上限，不做前缀裁剪。 */
    @Test
    fun pin_reject_spanTooLong_boundary() {
        // QuoteClipCompleter.kt:42 DEFAULT_MAX_SPAN_CHARS = 120（沿用既有摘录长度先例，不新增口径）
        assertEquals(120, QuoteClipCompleter.DEFAULT_MAX_SPAN_CHARS)
        val text = "字".repeat(150)
        // QuoteClipCompleter.kt:93-94 span > maxSpanChars 才拒绝；等值 120 放行
        val equal = complete(text, start = 0, end = 120)
        assertTrue(equal is Completed)
        // QuoteClipCompleter.kt:95-100 Rejected(SPAN_TOO_LONG, requestedSpan, limit)
        val over = complete(text, start = 0, end = 121) as Rejected
        assertEquals(SPAN_TOO_LONG, over.reasonCode)
        assertEquals(121, over.requestedSpan)
        assertEquals(120, over.limit)
    }

    // ---- 扩不动：保持原样并显式回报 blocked ----

    /** 无空白 / 标点的连续串两侧扫不到边界：保持原起止，两侧 blocked 为 true、extended 为 false。 */
    @Test
    fun pin_blocked_keepsOriginalBounds() {
        // QuoteClipCompleter.kt:148 左侧扫不到边界 → LeftOutcome(start, extended=false, blocked=true)
        // QuoteClipCompleter.kt:167 右侧扫不到边界 → RightOutcome(end, extended=false, blocked=true)
        val result = complete("abcdefgh", start = 3, end = 5) as Completed
        assertEquals(3, result.model.start)
        assertEquals(5, result.model.end)
        assertTrue(result.model.leftBlocked)
        assertTrue(result.model.rightBlocked)
        assertFalse(result.model.leftExtended)
        assertFalse(result.model.rightExtended)
    }

    // ---- 省略号：按侧触全文边界才不加 ----

    /** 片段两侧仍有原文：前置 / 后置省略号均标；起点贴 0 时左侧不加前置省略。 */
    @Test
    fun pin_ellipsis_flagsBySide() {
        // QuoteClipCompleter.kt:108 leadingEllipsis = left.start > 0；:109 trailingEllipsis = right.end < length
        val middle = complete("aaaa middle bbbb", start = 5, end = 11) as AlreadyAtBoundary
        assertTrue(middle.model.leadingEllipsis)
        assertTrue(middle.model.trailingEllipsis)
        val head = complete("君子曰颍考叔纯孝", start = 0, end = 2) as Completed
        assertEquals(0, head.model.start)
        assertFalse(head.model.leadingEllipsis)
    }

    // ---- 幂等：二次调用落无需补全 ----

    /** 对已补全模型再次补全：边界已齐，落 AlreadyAtBoundary，不再二次扩词。 */
    @Test
    fun pin_idempotent_secondCallAtBoundary() {
        // QuoteClipCompleter.kt:115-119 边界齐 → AlreadyAtBoundary；补全后区间恒包住原区间
        val first = complete("alpha beta gamma", start = 7, end = 9) as Completed
        val second = complete(
            "alpha beta gamma",
            start = first.model.start,
            end = first.model.end,
        ) as AlreadyAtBoundary
        assertEquals(first.model.start, second.model.start)
        assertEquals(first.model.end, second.model.end)
        assertFalse(second.model.leftExtended)
        assertFalse(second.model.rightExtended)
    }

    /** 同输入两次补全逐字段一致；纯函数，不依赖哈希序或集合遍历序。 */
    @Test
    fun pin_idempotent_sameInputFields() {
        // QuoteClipCompleter.kt:29 校验顺序固定、同输入两次走同一分支、结果确定
        val text = "确定性第一句，确定性第二句；确定性第三句。" + "甲".repeat(120)
        val first = complete(text, start = 30, end = 32) as Completed
        val second = complete(text, start = 30, end = 32) as Completed
        assertEquals(first.model.start, second.model.start)
        assertEquals(first.model.end, second.model.end)
        assertEquals(first.model.leadingEllipsis, second.model.leadingEllipsis)
        assertEquals(first.model.trailingEllipsis, second.model.trailingEllipsis)
        assertEquals(first.model.leftBlocked, second.model.leftBlocked)
        assertEquals(first.model.rightBlocked, second.model.rightBlocked)
    }

    // ---- 请求事件入口 ----

    /** ClipRequest 事件入口与直调入口同口径，起止与省略标志逐字段一致。 */
    @Test
    fun pin_requestEvent_matchesDirectCall() {
        // QuoteClipCompleter.kt:123-124 complete(ClipRequest) 拆给主入口，复用同一校验与补全口径
        val text = "alpha beta gamma"
        val direct = complete(text, start = 7, end = 9) as Completed
        val viaRequest = QuoteClipCompleter.complete(ClipRequest(text, start = 7, end = 9)) as Completed
        assertEquals(direct.model.start, viaRequest.model.start)
        assertEquals(direct.model.end, viaRequest.model.end)
        assertEquals(direct.model.leadingEllipsis, viaRequest.model.leadingEllipsis)
        assertEquals(direct.model.trailingEllipsis, viaRequest.model.trailingEllipsis)
    }
}
