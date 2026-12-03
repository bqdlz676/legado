package io.legado.app.ui.replace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ReplacePreviewResolver] 与 [ReplacePreviewHitState] 纯状态机单测。
 *
 * 覆盖：字面 / 正则正常命中、`$n` 与 `${n}` 反向引用展开、空正文、空规则集、空白模式、零命中、
 * 命中超上限、引用越界、非法正则、优先级越界、规则条数超限、优先级高者胜、同优先级序号小者胜、
 * 冲突区间留痕、相邻不相交、字面规则美元符原样保留、幂等、输入次序不影响裁决；
 * 每个 sealed 分支与每条拒绝原因码至少一条断言。本件不跑编译，红绿只认云端 CI；
 * 断言均为可失败断言，禁 `assertTrue(true)` 式空转。
 */
class ReplacePreviewResolverTest {

    private fun rule(
        seq: Int,
        pattern: String,
        replacement: String = "",
        priority: Int = 50,
        isRegex: Boolean = false,
    ) = ReplacePreviewHitRule(
        seq = seq,
        pattern = pattern,
        replacement = replacement,
        priority = priority,
        isRegex = isRegex,
    )

    @Test
    fun `literal match keeps segment and verbatim replacement`() {
        val state = ReplacePreviewResolver.resolve(
            text = "甲在文中",
            rules = listOf(rule(1, "甲", replacement = "乙")),
        )

        val previewed = state as ReplacePreviewHitState.Previewed
        assertEquals(1, previewed.hits.size)
        assertEquals(1, previewed.totalHits)
        assertEquals("乙在文中", previewed.replacedText)
        assertTrue(previewed.conflicts.isEmpty())
        assertEquals("甲", previewed.hits.first().matchedText)
        assertEquals("乙", previewed.hits.first().replacedText)
    }

    @Test
    fun `regex backreference expands first capture group`() {
        val state = ReplacePreviewResolver.resolve(
            text = "甲乙",
            rules = listOf(rule(1, "(甲)(乙)", replacement = "$1-$2", isRegex = true)),
        )

        val previewed = state as ReplacePreviewHitState.Previewed
        assertEquals("甲-乙", previewed.replacedText)
        assertEquals(1, previewed.hits.size)
    }

    @Test
    fun `brace form backreference expands capture group`() {
        val state = ReplacePreviewResolver.resolve(
            text = "甲乙",
            rules = listOf(rule(1, "(甲)(乙)", replacement = "[${'$'}{1}]", isRegex = true)),
        )

        val previewed = state as ReplacePreviewHitState.Previewed
        assertEquals("[甲]", previewed.replacedText)
    }

    @Test
    fun `empty text rejected as empty text`() {
        val state = ReplacePreviewResolver.resolve(
            text = "",
            rules = listOf(rule(1, "甲")),
        )

        val rejected = state as ReplacePreviewHitState.Rejected
        assertEquals(ReplacePreviewRejectReason.EMPTY_TEXT, rejected.reason)
        assertTrue(rejected.offendingSeq == null)
    }

    @Test
    fun `empty rule set rejected`() {
        val state = ReplacePreviewResolver.resolve(
            text = "任意正文",
            rules = emptyList(),
        )

        val rejected = state as ReplacePreviewHitState.Rejected
        assertEquals(ReplacePreviewRejectReason.EMPTY_RULE_SET, rejected.reason)
        assertTrue(rejected.offendingSeq == null)
    }

    @Test
    fun `blank pattern rejected with offending seq`() {
        val state = ReplacePreviewResolver.resolve(
            text = "任意正文",
            rules = listOf(rule(1, "甲"), rule(2, "   ")),
        )

        val rejected = state as ReplacePreviewHitState.Rejected
        assertEquals(ReplacePreviewRejectReason.BLANK_PATTERN, rejected.reason)
        assertEquals(2, rejected.offendingSeq)
    }

    @Test
    fun `valid rules with zero match rejected as no match`() {
        val state = ReplacePreviewResolver.resolve(
            text = "这段正文里什么都没有",
            rules = listOf(rule(1, "不存在的词")),
        )

        val rejected = state as ReplacePreviewHitState.Rejected
        assertEquals(ReplacePreviewRejectReason.NO_MATCH, rejected.reason)
    }

    @Test
    fun `hit count over scan limit rejected carrying real total`() {
        val state = ReplacePreviewResolver.resolve(
            text = "aaa",
            rules = listOf(rule(1, "a")),
            hitLimit = 2,
        )

        val rejected = state as ReplacePreviewHitState.Rejected
        assertEquals(ReplacePreviewRejectReason.HIT_LIMIT_EXCEEDED, rejected.reason)
        assertTrue(rejected.detail.contains("3"))
        assertTrue(rejected.detail.contains("2"))
    }

    @Test
    fun `unresolvable backref rejected when group number exceeds capture count`() {
        val state = ReplacePreviewResolver.resolve(
            text = "abc",
            rules = listOf(rule(1, "abc", replacement = "${'$'}2", isRegex = true)),
        )

        val rejected = state as ReplacePreviewHitState.Rejected
        assertEquals(ReplacePreviewRejectReason.UNRESOLVABLE_BACKREF, rejected.reason)
        assertEquals(1, rejected.offendingSeq)
    }

    @Test
    fun `invalid regex rejected without literal fallback`() {
        val state = ReplacePreviewResolver.resolve(
            text = "任意正文",
            rules = listOf(rule(1, "([", isRegex = true)),
        )

        val rejected = state as ReplacePreviewHitState.Rejected
        assertEquals(ReplacePreviewRejectReason.INVALID_REGEX, rejected.reason)
        assertEquals(1, rejected.offendingSeq)
    }

    @Test
    fun `priority above range rejected as illegal priority`() {
        val state = ReplacePreviewResolver.resolve(
            text = "甲",
            rules = listOf(rule(1, "甲", priority = 101)),
        )

        val rejected = state as ReplacePreviewHitState.Rejected
        assertEquals(ReplacePreviewRejectReason.ILLEGAL_PRIORITY, rejected.reason)
        assertEquals(1, rejected.offendingSeq)
    }

    @Test
    fun `priority below range rejected as illegal priority`() {
        val state = ReplacePreviewResolver.resolve(
            text = "甲",
            rules = listOf(rule(1, "甲", priority = -1)),
        )

        val rejected = state as ReplacePreviewHitState.Rejected
        assertEquals(ReplacePreviewRejectReason.ILLEGAL_PRIORITY, rejected.reason)
    }

    @Test
    fun `rule count over limit rejected as rule count exceeded`() {
        val rules = (1..ReplacePreviewHitLimits.MAX_RULE_COUNT + 1)
            .map { rule(it, "x$it") }

        val state = ReplacePreviewResolver.resolve(text = "x", rules = rules)

        val rejected = state as ReplacePreviewHitState.Rejected
        assertEquals(ReplacePreviewRejectReason.RULE_COUNT_EXCEEDED, rejected.reason)
        assertTrue(rejected.detail.contains(ReplacePreviewHitLimits.MAX_RULE_COUNT.toString()))
    }

    @Test
    fun `higher priority rule wins overlap and loser recorded in conflict pair`() {
        val rules = listOf(
            rule(1, "ab", replacement = "R1", priority = 10),
            rule(2, "b", replacement = "R2", priority = 90),
        )

        val state = ReplacePreviewResolver.resolve(text = "ab", rules = rules)

        val previewed = state as ReplacePreviewHitState.Previewed
        assertEquals(2, previewed.totalHits)
        assertEquals(1, previewed.hits.size)
        assertEquals(2, previewed.hits.first().ruleSeq)
        assertEquals("aR2", previewed.replacedText)
        assertEquals(1, previewed.conflicts.size)
        val conflict = previewed.conflicts.first()
        assertEquals(2, conflict.winnerSeq)
        assertEquals(1, conflict.loserSeq)
    }

    @Test
    fun `same priority tie breaks by smaller seq`() {
        val rules = listOf(
            rule(1, "ab", replacement = "R1", priority = 50),
            rule(2, "b", replacement = "R2", priority = 50),
        )

        val state = ReplacePreviewResolver.resolve(text = "ab", rules = rules)

        val previewed = state as ReplacePreviewHitState.Previewed
        assertEquals(1, previewed.hits.size)
        assertEquals(1, previewed.hits.first().ruleSeq)
        assertEquals("R1", previewed.hits.first().replacedText)
        val conflict = previewed.conflicts.first()
        assertEquals(1, conflict.winnerSeq)
        assertEquals(2, conflict.loserSeq)
    }

    @Test
    fun `conflict pair records overlap range`() {
        val rules = listOf(
            rule(1, "abc", replacement = "C1", priority = 90),
            rule(2, "b", replacement = "C2", priority = 10),
        )

        val state = ReplacePreviewResolver.resolve(text = "abc", rules = rules)

        val previewed = state as ReplacePreviewHitState.Previewed
        val conflict = previewed.conflicts.first()
        assertEquals(1, conflict.winnerSeq)
        assertEquals(2, conflict.loserSeq)
        assertEquals(1, conflict.overlapStart)
        assertEquals(2, conflict.overlapEnd)
    }

    @Test
    fun `non overlapping rules apply both replacements`() {
        val rules = listOf(
            rule(1, "甲", replacement = "A"),
            rule(2, "乙", replacement = "B"),
        )

        val state = ReplacePreviewResolver.resolve(text = "甲乙", rules = rules)

        val previewed = state as ReplacePreviewHitState.Previewed
        assertEquals(2, previewed.hits.size)
        assertEquals("AB", previewed.replacedText)
        assertTrue(previewed.conflicts.isEmpty())
    }

    @Test
    fun `adjacent intervals are not conflicts`() {
        val rules = listOf(
            rule(1, "ab", replacement = "X"),
            rule(2, "cd", replacement = "Y"),
        )

        val state = ReplacePreviewResolver.resolve(text = "abcd", rules = rules)

        val previewed = state as ReplacePreviewHitState.Previewed
        assertTrue(previewed.conflicts.isEmpty())
        assertEquals(2, previewed.totalHits)
    }

    @Test
    fun `literal rule keeps dollar reference verbatim without expansion`() {
        val state = ReplacePreviewResolver.resolve(
            text = "X",
            rules = listOf(rule(1, "X", replacement = "${'$'}1")),
        )

        val previewed = state as ReplacePreviewHitState.Previewed
        assertEquals("${'$'}1", previewed.replacedText)
    }

    @Test
    fun `winner decision is independent of input order`() {
        val rules = listOf(
            rule(2, "b", replacement = "R2", priority = 90),
            rule(1, "ab", replacement = "R1", priority = 10),
        )

        val state = ReplacePreviewResolver.resolve(text = "ab", rules = rules)

        val previewed = state as ReplacePreviewHitState.Previewed
        assertEquals(2, previewed.hits.first().ruleSeq)
        assertEquals(2, previewed.conflicts.first().winnerSeq)
    }

    @Test
    fun `resolve twice on same input yields identical state`() {
        val rules = listOf(
            rule(1, "ab", replacement = "R1", priority = 10),
            rule(2, "b", replacement = "R2", priority = 90),
        )

        val first = ReplacePreviewResolver.resolve(text = "ab", rules = rules)
        val second = ReplacePreviewResolver.resolve(text = "ab", rules = rules)

        assertEquals(first, second)
        val firstPreviewed = first as ReplacePreviewHitState.Previewed
        val secondPreviewed = second as ReplacePreviewHitState.Previewed
        assertEquals(firstPreviewed.hits, secondPreviewed.hits)
        assertEquals(firstPreviewed.conflicts, secondPreviewed.conflicts)
        assertEquals(firstPreviewed.replacedText, secondPreviewed.replacedText)
    }
}
