package io.legado.app.ui.replace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ReplacePreviewReducer] 与 [ReplacePreviewState] 纯状态机单测。
 *
 * 覆盖：单命中 / 多命中 / 零命中 / 空规则 / 正则非法 / 超量截断 / 迟到结果丢弃 /
 * 换行与全半角文本；每个 sealed 分支与每条拒绝原因码至少一条断言。本件不跑编译，
 * 红绿只认云端 CI；断言均为可失败断言，禁 `assertTrue(true)` 式空转。
 */
class ReplacePreviewReducerTest {

    private fun rule(
        pattern: String,
        isRegex: Boolean = false,
        key: String = "rule-1",
        replacement: String = "",
    ) = PreviewRule(
        ruleKey = key,
        pattern = pattern,
        replacement = replacement,
        isRegex = isRegex,
    )

    @Test
    fun `literal single hit reports segment text and indices`() {
        val state = ReplacePreviewReducer.evaluate(rule("测试"), "这是测试文本")

        val matched = state as ReplacePreviewState.Matched
        assertEquals(1, matched.hitCount)
        assertEquals(1, matched.segments.size)
        val segment = matched.segments.first()
        assertEquals(2, segment.start)
        assertEquals(4, segment.end)
        assertEquals("测试", segment.matchedText)
        assertFalse(matched.truncated)
    }

    @Test
    fun `literal multiple hits keep order and non-overlap`() {
        val state = ReplacePreviewReducer.evaluate(rule("ab"), "abab ab")

        val matched = state as ReplacePreviewState.Matched
        assertEquals(3, matched.hitCount)
        assertEquals(listOf(0, 2, 5), matched.segments.map { it.start })
        assertTrue(matched.segments.all { it.matchedText == "ab" })
    }

    @Test
    fun `zero match enters no match state`() {
        val state = ReplacePreviewReducer.evaluate(rule("不存在的词"), "这段正文里什么都没有")

        assertTrue(state is ReplacePreviewState.NoMatch)
    }

    @Test
    fun `blank pattern rejected as empty rule`() {
        val state = ReplacePreviewReducer.evaluate(rule("   "), "任意正文")

        val rejected = state as ReplacePreviewState.Rejected
        assertEquals(PreviewRejectReason.EMPTY_RULE, rejected.reason)
    }

    @Test
    fun `invalid regex rejected with invalid regex reason`() {
        val state = ReplacePreviewReducer.evaluate(rule("([", isRegex = true), "任意正文")

        val rejected = state as ReplacePreviewState.Rejected
        assertEquals(PreviewRejectReason.INVALID_REGEX, rejected.reason)
    }

    @Test
    fun `pathological regex pattern also rejected as invalid regex`() {
        val state = ReplacePreviewReducer.evaluate(rule("*", isRegex = true), "任意正文")

        val rejected = state as ReplacePreviewState.Rejected
        assertEquals(PreviewRejectReason.INVALID_REGEX, rejected.reason)
    }

    @Test
    fun `overflow hits enter truncated state with real total count`() {
        val text = "a".repeat(ReplacePreviewLimits.MAX_PREVIEW_HITS + 5)

        val state = ReplacePreviewReducer.evaluate(rule("a"), text)

        val overflow = state as ReplacePreviewState.OverflowTruncated
        assertEquals(ReplacePreviewLimits.MAX_PREVIEW_HITS + 5, overflow.hitCount)
        assertEquals(ReplacePreviewLimits.MAX_PREVIEW_HITS, overflow.segments.size)
    }

    @Test
    fun `late result after rule change is dropped`() {
        val ruleA = rule("甲", key = "rule-a")
        val ruleB = rule("乙", key = "rule-b")
        var state: ReplacePreviewState = ReplacePreviewReducer.reduce(
            ReplacePreviewState.Idle,
            ReplacePreviewEvent.RuleChanged(ruleA, requestId = 1),
        )
        state = ReplacePreviewReducer.reduce(state, ReplacePreviewEvent.PreviewStarted(1))
        state = ReplacePreviewReducer.reduce(
            state,
            ReplacePreviewEvent.RuleChanged(ruleB, requestId = 2),
        )

        state = ReplacePreviewReducer.reduce(
            state,
            ReplacePreviewEvent.PreviewSucceeded(
                requestId = 1,
                segments = emptyList(),
                totalHits = 0,
                truncated = false,
            ),
        )

        val awaiting = state as ReplacePreviewState.AwaitingPreview
        assertEquals("rule-b", awaiting.rule.ruleKey)
    }

    @Test
    fun `result for matching request id is accepted`() {
        val previewing = ReplacePreviewState.Previewing(rule("x"), requestId = 7)
        val segment = PreviewSegment(0, 1, "x")

        val state = ReplacePreviewReducer.reduce(
            previewing,
            ReplacePreviewEvent.PreviewSucceeded(
                requestId = 7,
                segments = listOf(segment),
                totalHits = 1,
                truncated = false,
            ),
        )

        val matched = state as ReplacePreviewState.Matched
        assertEquals(1, matched.hitCount)
        assertEquals(segment, matched.segments.first())
    }

    @Test
    fun `newline inside hit segment is preserved`() {
        val state = ReplacePreviewReducer.evaluate(rule("行\n第二"), "第一行\n第二行")

        val matched = state as ReplacePreviewState.Matched
        assertEquals(1, matched.hitCount)
        assertEquals("行\n第二", matched.segments.first().matchedText)
    }

    @Test
    fun `halfwidth literal matches only halfwidth occurrence in mixed text`() {
        val mixed = "AB ＡＢ"

        val half = ReplacePreviewReducer.evaluate(rule("AB"), mixed)
        val full = ReplacePreviewReducer.evaluate(rule("ＡＢ"), mixed)

        assertEquals(1, (half as ReplacePreviewState.Matched).hitCount)
        assertEquals(1, (full as ReplacePreviewState.Matched).hitCount)
    }

    @Test
    fun `regex single hit reports captured number`() {
        val state = ReplacePreviewReducer.evaluate(rule("\\d+", isRegex = true), "第12章")

        val matched = state as ReplacePreviewState.Matched
        assertEquals(1, matched.hitCount)
        assertEquals("12", matched.segments.first().matchedText)
    }

    @Test
    fun `regex multiple hits are counted in order`() {
        val state = ReplacePreviewReducer.evaluate(rule("\\d+", isRegex = true), "1 22 333")

        val matched = state as ReplacePreviewState.Matched
        assertEquals(3, matched.hitCount)
        assertEquals(listOf("1", "22", "333"), matched.segments.map { it.matchedText })
    }

    @Test
    fun `text over length limit rejected as too long`() {
        val text = "x".repeat(ReplacePreviewLimits.MAX_PREVIEW_TEXT_LENGTH + 1)

        val state = ReplacePreviewReducer.evaluate(rule("x"), text)

        val rejected = state as ReplacePreviewState.Rejected
        assertEquals(PreviewRejectReason.TEXT_TOO_LONG, rejected.reason)
    }

    @Test
    fun `reset returns to idle`() {
        val busy = ReplacePreviewState.Previewing(rule("x"), requestId = 1)

        val state = ReplacePreviewReducer.reduce(busy, ReplacePreviewEvent.Reset)

        assertTrue(state is ReplacePreviewState.Idle)
    }

    @Test
    fun `preview started from awaiting enters previewing`() {
        val awaiting = ReplacePreviewState.AwaitingPreview(rule("x"))

        val state = ReplacePreviewReducer.reduce(
            awaiting,
            ReplacePreviewEvent.PreviewStarted(requestId = 3),
        )

        val previewing = state as ReplacePreviewState.Previewing
        assertEquals(3, previewing.requestId)
    }

    @Test
    fun `stale rejected callback is dropped`() {
        val previewing = ReplacePreviewState.Previewing(rule("x"), requestId = 1)

        val state = ReplacePreviewReducer.reduce(
            previewing,
            ReplacePreviewEvent.PreviewRejected(
                requestId = 2,
                reason = PreviewRejectReason.INVALID_REGEX,
            ),
        )

        assertTrue(state is ReplacePreviewState.Previewing)
    }

    @Test
    fun `stale failed callback is dropped`() {
        val previewing = ReplacePreviewState.Previewing(rule("x"), requestId = 1)

        val state = ReplacePreviewReducer.reduce(
            previewing,
            ReplacePreviewEvent.PreviewFailed(requestId = 2, message = "中断"),
        )

        assertTrue(state is ReplacePreviewState.Previewing)
    }

    @Test
    fun `matching rejected callback lands in rejected state`() {
        val previewing = ReplacePreviewState.Previewing(rule("x"), requestId = 5)

        val state = ReplacePreviewReducer.reduce(
            previewing,
            ReplacePreviewEvent.PreviewRejected(
                requestId = 5,
                reason = PreviewRejectReason.TEXT_TOO_LONG,
            ),
        )

        val rejected = state as ReplacePreviewState.Rejected
        assertEquals(PreviewRejectReason.TEXT_TOO_LONG, rejected.reason)
    }

    @Test
    fun `matching failed callback lands in failed state`() {
        val previewing = ReplacePreviewState.Previewing(rule("x"), requestId = 5)

        val state = ReplacePreviewReducer.reduce(
            previewing,
            ReplacePreviewEvent.PreviewFailed(requestId = 5, message = "扫描中断"),
        )

        val failed = state as ReplacePreviewState.Failed
        assertEquals("扫描中断", failed.message)
    }

    @Test
    fun `empty text with valid rule enters no match`() {
        val state = ReplacePreviewReducer.evaluate(rule("x"), "")

        assertTrue(state is ReplacePreviewState.NoMatch)
    }

    @Test
    fun `matched state preserves rule identity`() {
        val named = rule("x", key = "rule-7")

        val state = ReplacePreviewReducer.evaluate(named, "x")

        val matched = state as ReplacePreviewState.Matched
        assertEquals("rule-7", matched.rule.ruleKey)
        assertNull((ReplacePreviewState.Idle).rule)
    }

    @Test
    fun `adjacent literal hits are recorded separately`() {
        val state = ReplacePreviewReducer.evaluate(rule("aa"), "aaaa")

        val matched = state as ReplacePreviewState.Matched
        assertEquals(2, matched.hitCount)
        assertEquals(listOf(0, 2), matched.segments.map { it.start })
    }

    @Test
    fun `preview requested without rule lands in failed state`() {
        val state = ReplacePreviewReducer.reduce(
            ReplacePreviewState.Idle,
            ReplacePreviewEvent.PreviewRequested("正文", requestId = 1),
        )

        val failed = state as ReplacePreviewState.Failed
        assertNull(failed.rule)
        assertTrue(failed.message.isNotBlank())
    }
}
