package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BubbleFootnoteParser] / [BubbleFootnoteState] 回归 pin2 契约测试（决策表钉既有行为；纯 JVM，
 * 只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把脚注识别与配对既有公开入口的分支行为逐条钉死：
 * 每条断言注释标注被 pin 的源码文件与行号；三项预算阈值沿用 [FootnoteBudget] 当前取值，
 * 常量无规格口径处写「沿用既有实现，不新增口径」。
 *
 * 〔覆盖〕正常路径（单引用单定义配对）、边界值（文本长度 / 注号 / 引用条数等值放行）、
 * 拒绝分支（空文本 / 超长 / 注号越限 / 定义重复）、首部标记空正文回落正文扫描、零注号不入标记、
 * 截断边界不缩水、同输入幂等。与既有 [BubbleFootnoteParserTest] 的分工：既有件覆盖三形式识别、
 * 孤立计数、混用与大样本有序，本件补各闸等值边界、空定义回落、零注号拒收、截断等值等未钉死分支。
 */
class BubblePin2FootnoteContractTest {

    /** 取已配对态；非 Paired 直接判红。 */
    private fun paired(state: BubbleFootnoteState): BubbleFootnoteState.Paired {
        assertTrue("应落 Paired，实得 $state", state is BubbleFootnoteState.Paired)
        return state as BubbleFootnoteState.Paired
    }

    /** 取拒绝态；非 Rejected 直接判红。 */
    private fun rejected(state: BubbleFootnoteState): BubbleFootnoteState.Rejected {
        assertTrue("应落 Rejected，实得 $state", state is BubbleFootnoteState.Rejected)
        return state as BubbleFootnoteState.Rejected
    }

    // ---- 拒绝分支：输入非法 ----

    /** 空串：[BubbleFootnoteParser.kt:54-60] 落 EMPTY_TEXT，回传长度 0，不造默认结论。 */
    @Test
    fun pin_emptyText_rejectedEchoesLengthZero() {
        // BubbleFootnoteParser.kt:54 text.isEmpty() || text.isBlank() → Rejected(EMPTY_TEXT)
        val r = rejected(BubbleFootnoteParser.parse(""))
        assertEquals(FootnoteRejectReason.EMPTY_TEXT, r.reason)
        assertEquals(0, r.length)
        assertTrue(r.message.isNotBlank())
    }

    /** 文本长度恰为上限等值：[BubbleFootnoteParser.kt:63] 判定为 length > MAX（等值不触发），放行扫描。 */
    @Test
    fun pin_textAtMaxLength_boundaryNotRejected() {
        // BubbleFootnoteState.kt:21 MAX_TEXT_LENGTH = 4096（兜底：对齐 QuantitySpanState.MAX_TEXT_LENGTH）
        // BubbleFootnoteParser.kt:63 超长闸为 text.length > MAX_TEXT_LENGTH，等值放行
        val text = "字".repeat(FootnoteBudget.MAX_TEXT_LENGTH)
        val state = BubbleFootnoteParser.parse(text)
        assertTrue("等值上限不应落超长拒绝", state !is BubbleFootnoteState.Rejected)
        assertTrue(state is BubbleFootnoteState.NoFootnote)
    }

    /** 文本超上限一字：[BubbleFootnoteParser.kt:63-69] 落 TEXT_TOO_LONG，回传实际码元数。 */
    @Test
    fun pin_textOneOverMax_rejectedTooLongEchoesLength() {
        // BubbleFootnoteParser.kt:63 length > MAX_TEXT_LENGTH → Rejected(TEXT_TOO_LONG)
        // BubbleFootnoteParser.kt:67 length 带回实际码元数
        val text = "字".repeat(FootnoteBudget.MAX_TEXT_LENGTH + 1)
        val r = rejected(BubbleFootnoteParser.parse(text))
        assertEquals(FootnoteRejectReason.TEXT_TOO_LONG, r.reason)
        assertEquals(FootnoteBudget.MAX_TEXT_LENGTH + 1, r.length)
    }

    /** 注号恰为上限等值：[BubbleFootnoteParser.kt:84] 判定为 number > MAX（等值不触发），正常配对。 */
    @Test
    fun pin_noteNumberAtMax_boundaryPaired() {
        // BubbleFootnoteState.kt:29 MAX_NOTE_NUMBER = 999（兜底：对齐 QuoteFootnoteState.MAX_FOOTNOTE_NUMBER）
        // BubbleFootnoteParser.kt:84 注号闸为 it > MAX_NOTE_NUMBER，等值放行
        val text = "见[999]。\n[999] 注文九百九十九。"
        val pairing = paired(BubbleFootnoteParser.parse(text)).pairings.single()
        assertEquals(999, pairing.noteNumber)
    }

    /** 定义重复（两个注号各出现两次）：[BubbleFootnoteParser.kt:94-107] 整文拒绝，重复注号升序去重列出。 */
    @Test
    fun pin_duplicateDefinitions_listsAscendingDedup() {
        // BubbleFootnoteParser.kt:94-99 groupingBy 计数 > 1 的键，sorted() 升序收口
        // BubbleFootnoteParser.kt:101-106 Rejected(DUPLICATE_DEFINITION, duplicateNumbers)
        val text = "[1] 注甲。\n[1] 注乙。\n[2] 注丙。\n[2] 注丁。"
        val r = rejected(BubbleFootnoteParser.parse(text))
        assertEquals(FootnoteRejectReason.DUPLICATE_DEFINITION, r.reason)
        assertEquals(listOf(1, 2), r.duplicateNumbers)
    }

    // ---- 扫描规则：既有件未钉死的分支 ----

    /** 首部标记后正文为空：[BubbleFootnoteParser.kt:158-173] 不算定义，回落整行正文扫描为引用点。 */
    @Test
    fun pin_leadingMarkerEmptyBody_fallsBackToInlineCitation() {
        // BubbleFootnoteParser.kt:158-160 首部标记命中但 body 为空 → 不登记定义
        // BubbleFootnoteParser.kt:172-192 回落正文扫描，同一标记作为引用点入 citations
        val state = paired(BubbleFootnoteParser.parse("[1]"))
        assertEquals(0, state.pairings.size)
        assertEquals(1, state.orphanCount)
        assertEquals(1, state.totalCitations)
        assertEquals(1, state.orphans.single().noteNumber)
    }

    /** 方括号注号为 0：[BubbleFootnoteParser.kt:221-222] value < 1 不成标记，落无脚注。 */
    @Test
    fun pin_zeroNumberBracket_notMarkerNoFootnote() {
        // BubbleFootnoteParser.kt:222 if (value < 1) return null；注号须 ≥ 1
        val state = BubbleFootnoteParser.parse("见[0]。")
        assertTrue(state is BubbleFootnoteState.NoFootnote)
    }

    /** 上标仅由 0 组成：[BubbleFootnoteParser.kt:248] value < 1 不成标记，落无脚注。 */
    @Test
    fun pin_zeroSuperscript_notMarkerNoFootnote() {
        // BubbleFootnoteParser.kt:248 if (!sawDigit || value < 1) return null
        val state = BubbleFootnoteParser.parse("春秋⁰年。")
        assertTrue(state is BubbleFootnoteState.NoFootnote)
    }

    // ---- 截断边界 ----

    /** 引用条数恰为上限等值：[BubbleFootnoteParser.kt:120] 判定为 total > MAX（等值不截断），回报集不缩水。 */
    @Test
    fun pin_citationsAtMax_boundaryNoTruncation() {
        // BubbleFootnoteState.kt:38 MAX_CITATIONS = 32（兜底：对齐 QuantitySpanState.MAX_HITS）
        // BubbleFootnoteParser.kt:120 totalCitations > MAX_CITATIONS 才 take；等值全量回报
        val body = "[1] ".repeat(FootnoteBudget.MAX_CITATIONS)
        val text = body + "\n[1] 注文一则。"
        val state = paired(BubbleFootnoteParser.parse(text))
        assertEquals(FootnoteBudget.MAX_CITATIONS, state.totalCitations)
        assertEquals(FootnoteBudget.MAX_CITATIONS, state.pairings.single().citations.size)
    }

    // ---- 幂等 ----

    /** 同输入两次解析：密封结论逐字段相等，不依赖集合 hash 序与调用次序。 */
    @Test
    fun pin_idempotent_parseResultsEqual() {
        // BubbleFootnoteParser.kt:21-22 纯函数；同输入两次调用结论逐字段一致（幂等）
        val text = "盟约[1]，地名[2]，纪年①。\n[1] 践土。\n[2] 郑地。\n① 会盟。"
        assertEquals(BubbleFootnoteParser.parse(text), BubbleFootnoteParser.parse(text))
    }

    // ---- 冻结常量 ----

    /** 三项预算阈值沿用既有实现，不新增口径；钉当前取值防漂移。 */
    @Test
    fun pin_frozenBudgetConstants() {
        // BubbleFootnoteState.kt:21 MAX_TEXT_LENGTH = 4096（兜底：对齐 QuantitySpanState.kt:21）
        assertEquals(4096, FootnoteBudget.MAX_TEXT_LENGTH)
        // BubbleFootnoteState.kt:29 MAX_NOTE_NUMBER = 999（兜底：对齐 QuoteFootnoteState.kt:26）
        assertEquals(999, FootnoteBudget.MAX_NOTE_NUMBER)
        // BubbleFootnoteState.kt:38 MAX_CITATIONS = 32（兜底：对齐 QuantitySpanState.kt:28）
        assertEquals(32, FootnoteBudget.MAX_CITATIONS)
    }
}
