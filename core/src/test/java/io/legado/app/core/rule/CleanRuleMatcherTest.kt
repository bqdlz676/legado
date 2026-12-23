package io.legado.app.core.rule

import io.legado.app.core.rule.CleanRuleMatcher.CleanDecision
import io.legado.app.core.rule.CleanRuleMatcher.CleanRule
import io.legado.app.core.rule.CleanRuleMatcher.RuleScope
import io.legado.app.core.rule.CleanRuleMatcher.RuleType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CleanRuleMatcher] 净化规则匹配纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：四类作用域互不相串；正则删除 / 正则替换（`$1` 反向引用，
 * 组号不得越界）/ 纯字串替换（字面不走正则）；留痕含规则序、命中次数、首命中区间，
 * 留痕前 50 处；边界态：正则非法、引用越界、无规则、空文本、命中超量截断；同输入确定性。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class CleanRuleMatcherTest {

    /** 构造一条规则；order 与列表下标保持一致，留痕 / 报错回源都用它。 */
    private fun rule(order: Int, scope: RuleScope, type: RuleType): CleanRule =
        CleanRule(order = order, scope = scope, type = type)

    /**
     * 正文规则只作用正文：正文广告被删，书名 / 下一章链接 / 替换字串逐字不动。
     * 改坏哪条：作用域串用（正文规则扫到书名）会让书名断言红。
     */
    @Test
    fun bodyRuleOnlyAffectsBody() {
        val rules = listOf(rule(0, RuleScope.BODY, RuleType.RegexDelete("广告")))
        val decision = CleanRuleMatcher.match(
            title = "雪山飞狐",
            body = "正文开头广告中段正文结尾",
            nextLink = "/book/next广告",
            replaceText = "广告替换串",
            rules = rules,
        )
        assertEquals(true, decision is CleanDecision.Applied)
        val applied = decision as CleanDecision.Applied
        assertEquals("正文开头中段正文结尾", applied.body)
        assertEquals("雪山飞狐", applied.title)
        assertEquals("/book/next广告", applied.nextLink)
        assertEquals("广告替换串", applied.replaceText)
        assertEquals(1, applied.traces.size)
        assertEquals(1, applied.traces[0].hitCount)
    }

    /**
     * 书名规则不误伤正文：书名里的广告被删，正文里同一片广告原样保留。
     * 改坏哪条：书名规则下扫了正文，会让正文断言红。
     */
    @Test
    fun titleRuleDoesNotTouchBody() {
        val rules = listOf(rule(0, RuleScope.BOOK_TITLE, RuleType.RegexDelete("广告")))
        val decision = CleanRuleMatcher.match(
            title = "广告雪山飞狐广告",
            body = "广告开头正文广告结尾",
            nextLink = "",
            replaceText = "",
            rules = rules,
        )
        assertEquals(true, decision is CleanDecision.Applied)
        val applied = decision as CleanDecision.Applied
        assertEquals("雪山飞狐", applied.title)
        assertEquals("广告开头正文广告结尾", applied.body)
    }

    /**
     * 下一章链接规则只作用链接；替换字串规则只作用替换串。
     * 改坏哪条：两类作用域任一串用，对应未受影响段断言红。
     */
    @Test
    fun nextLinkAndReplaceScopeAreIsolated() {
        val rules = listOf(
            rule(0, RuleScope.NEXT_LINK, RuleType.RegexDelete("尾缀")),
            rule(1, RuleScope.REPLACE, RuleType.LiteralReplace("旧词", "新词")),
        )
        val decision = CleanRuleMatcher.match(
            title = "",
            body = "正文中含尾缀与旧词",
            nextLink = "/chapter/12尾缀",
            replaceText = "旧词换旧词",
            rules = rules,
        )
        assertEquals(true, decision is CleanDecision.Applied)
        val applied = decision as CleanDecision.Applied
        assertEquals("/chapter/12", applied.nextLink)
        assertEquals("新词换新词", applied.replaceText)
        assertEquals("正文中含尾缀与旧词", applied.body)
    }

    /**
     * 正则删除：所有命中片段整体删去，非命中文本保留。
     * 改坏哪条：删除路径误留命中片段或误删非命中文本，文本断言红。
     */
    @Test
    fun regexDeleteRemovesAllMatches() {
        val rules = listOf(rule(0, RuleScope.BODY, RuleType.RegexDelete("【广告】")))
        val decision = CleanRuleMatcher.match(
            title = "",
            body = "前文【广告】中段【广告】尾",
            nextLink = "",
            replaceText = "",
            rules = rules,
        )
        val applied = decision as CleanDecision.Applied
        assertEquals("前文中段尾", applied.body)
        assertEquals(2, applied.traces[0].hitCount)
    }

    /**
     * 正则替换带 `$1` 反向引用：命中片段按捕获组改写。
     * 改坏哪条：替换串未取捕获组（整段回写 / 丢组），文本断言红。
     */
    @Test
    fun regexReplaceSupportsGroupReference() {
        val rules = listOf(
            rule(0, RuleScope.BODY, RuleType.RegexReplace("第(\\d+)章", "[$1]")),
        )
        val decision = CleanRuleMatcher.match(
            title = "",
            body = "第3章 正文起，第12章 正文续",
            nextLink = "",
            replaceText = "",
            rules = rules,
        )
        val applied = decision as CleanDecision.Applied
        assertEquals("[3] 正文起，[12] 正文续", applied.body)
        assertEquals(2, applied.traces[0].hitCount)
    }

    /**
     * 正则替换支持 `${1}` 花括号组号写法。
     * 改坏哪条：引用扫描只认 `$1` 不认 `${1}`，替换结果断言红。
     */
    @Test
    fun regexReplaceSupportsBraceGroupReference() {
        val rules = listOf(
            rule(0, RuleScope.BODY, RuleType.RegexReplace("卷(\\d+)", "卷${'$'}{1}辑")),
        )
        val decision = CleanRuleMatcher.match(
            title = "",
            body = "卷7开篇",
            nextLink = "",
            replaceText = "",
            rules = rules,
        )
        val applied = decision as CleanDecision.Applied
        assertEquals("卷7辑开篇", applied.body)
    }

    /**
     * 引用越界：替换串引用第 2 组，正则只有 1 个捕获组，落引用越界态并带规则序 / 组数。
     * 改坏哪条：越界校验缺失会跑到替换路径抛异常或静默回写，状态断言红。
     */
    @Test
    fun referenceOutOfRangeIsRejected() {
        val rules = listOf(
            rule(3, RuleScope.BODY, RuleType.RegexReplace("(\\d+)", "[$2]")),
        )
        val decision = CleanRuleMatcher.match(
            title = "",
            body = "正文 123",
            nextLink = "",
            replaceText = "",
            rules = rules,
        )
        assertEquals(true, decision is CleanDecision.ReferenceOutOfRange)
        val out = decision as CleanDecision.ReferenceOutOfRange
        assertEquals(3, out.ruleIndex)
        assertEquals(1, out.groupCount)
        assertEquals("[$2]", out.replacement)
    }

    /**
     * 字串替换不走正则：待匹配字面里的 `.` 按普通字符对待，`acb` 这类正则通配形态不被误伤。
     * 改坏哪条：字面路径误用正则匹配，`acb` 会被 `.` 通配打中，文本断言红。
     */
    @Test
    fun literalReplaceTreatsMetacharactersAsPlain() {
        val rules = listOf(
            rule(0, RuleScope.BODY, RuleType.LiteralReplace("a.b", "X")),
        )
        val decision = CleanRuleMatcher.match(
            title = "",
            body = "a.b 与 acb 并列 a.b",
            nextLink = "",
            replaceText = "",
            rules = rules,
        )
        val applied = decision as CleanDecision.Applied
        assertEquals("X 与 acb 并列 X", applied.body)
        assertEquals(2, applied.traces[0].hitCount)
    }

    /**
     * 命中留痕首区间：首命中的起止下标与命中片段逐字可回源。
     * 改坏哪条：区间偏移 / 片段错记，首区间字段断言红。
     */
    @Test
    fun traceRecordsFirstHitInterval() {
        val rules = listOf(rule(0, RuleScope.BODY, RuleType.RegexDelete("广告")))
        val decision = CleanRuleMatcher.match(
            title = "",
            body = "前文广告后缀广告尾",
            nextLink = "",
            replaceText = "",
            rules = rules,
        )
        val applied = decision as CleanDecision.Applied
        val trace = applied.traces[0]
        assertEquals(2, trace.hitCount)
        assertEquals(2, trace.firstHit?.start)
        assertEquals(4, trace.firstHit?.end)
        assertEquals("广告", trace.firstHit?.matchedText)
        assertEquals(2, trace.retainedHits.size)
    }

    /**
     * 留痕 50 上限：51 处命中时总数照记 51，留存区间只留前 50 处。
     * 改坏哪条：留存表不截上限（内存爆）或截错计数，size / hitCount 断言红。
     */
    @Test
    fun retainedHitsCappedAtTraceLimit() {
        val body = "x".repeat(51)
        val rules = listOf(
            rule(0, RuleScope.BODY, RuleType.LiteralReplace("x", "y")),
        )
        val decision = CleanRuleMatcher.match(
            title = "",
            body = body,
            nextLink = "",
            replaceText = "",
            rules = rules,
        )
        val applied = decision as CleanDecision.Applied
        val trace = applied.traces[0]
        assertEquals(51, trace.hitCount)
        assertEquals(CleanRuleMatcher.TRACE_LIMIT, trace.retainedHits.size)
        assertEquals(0, trace.retainedHits.first().start)
        assertEquals(1, trace.retainedHits.first().end)
    }

    /**
     * 正则非法：未闭合分组落正则非法态，带规则序与正则原文。
     * 改坏哪条：编译失败被吞成空匹配或抛未捕获异常，状态断言红。
     */
    @Test
    fun invalidRegexIsRejected() {
        val rules = listOf(
            rule(1, RuleScope.BODY, RuleType.RegexDelete("([a-z]+")),
        )
        val decision = CleanRuleMatcher.match(
            title = "",
            body = "正文",
            nextLink = "",
            replaceText = "",
            rules = rules,
        )
        assertEquals(true, decision is CleanDecision.RegexInvalid)
        val bad = decision as CleanDecision.RegexInvalid
        assertEquals(1, bad.ruleIndex)
        assertEquals("([a-z]+", bad.pattern)
    }

    /**
     * 无规则：规则集为空落无规则态，不产留痕。
     * 改坏哪条：空规则集跑到应用遍产出空留痕成功态，状态断言红。
     */
    @Test
    fun emptyRuleSetIsNoRules() {
        val decision = CleanRuleMatcher.match(
            title = "书名",
            body = "正文",
            nextLink = "链接",
            replaceText = "替换",
            rules = emptyList(),
        )
        assertEquals(true, decision is CleanDecision.NoRules)
        assertTrue((decision as CleanDecision.NoRules).reason.contains("规则集为空"))
    }

    /**
     * 空文本：四段入参全为空串落空文本态。
     * 改坏哪条：空输入跑到扫描路径产空痕成功态，状态断言红。
     */
    @Test
    fun allEmptyInputIsEmptyInputState() {
        val rules = listOf(rule(0, RuleScope.BODY, RuleType.RegexDelete("广告")))
        val decision = CleanRuleMatcher.match(
            title = "",
            body = "",
            nextLink = "",
            replaceText = "",
            rules = rules,
        )
        assertEquals(true, decision is CleanDecision.EmptyInput)
    }

    /**
     * 命中超量截断：5001 处命中落命中超量态，带回已完成部分并标截断；超量规则之前的
     * 留痕仍在，超量规则本身不写入留痕。
     * 改坏哪条：超量不截断（死扫）或丢已完成部分，状态 / 截断标记 / 留痕数断言红。
     */
    @Test
    fun hitOverflowReturnsCompletedPartWithTruncation() {
        val body = "a".repeat(CleanRuleMatcher.MAX_HITS + 1)
        val rules = listOf(rule(0, RuleScope.BODY, RuleType.RegexDelete("a")))
        val decision = CleanRuleMatcher.match(
            title = "",
            body = body,
            nextLink = "",
            replaceText = "",
            rules = rules,
        )
        assertEquals(true, decision is CleanDecision.HitOverflow)
        val overflow = decision as CleanDecision.HitOverflow
        assertEquals(0, overflow.ruleIndex)
        assertEquals(CleanRuleMatcher.MAX_HITS + 1, overflow.hitCount)
        assertEquals(true, overflow.partial.truncated)
        assertEquals(0, overflow.partial.traces.size)
        assertEquals(body, overflow.partial.body)
    }

    /**
     * 多规则顺序：同作用域两条规则按入参序先后作用，后一条在前一条改完的文本上继续扫。
     * 改坏哪条：规则乱序 / 并行互踩，最终文本或留痕序断言红。
     */
    @Test
    fun rulesApplyInGivenOrder() {
        val rules = listOf(
            rule(0, RuleScope.BODY, RuleType.RegexDelete("广告")),
            rule(1, RuleScope.BODY, RuleType.LiteralReplace("水印", "痕")),
        )
        val decision = CleanRuleMatcher.match(
            title = "",
            body = "广告水印尾巴",
            nextLink = "",
            replaceText = "",
            rules = rules,
        )
        val applied = decision as CleanDecision.Applied
        assertEquals("痕尾巴", applied.body)
        assertEquals(2, applied.traces.size)
        assertEquals(0, applied.traces[0].ruleIndex)
        assertEquals(1, applied.traces[1].ruleIndex)
        assertEquals(1, applied.traces[0].hitCount)
        assertEquals(1, applied.traces[1].hitCount)
    }

    /**
     * 确定性：同一入参两次调用，结论逐字段一致（含留痕区间与计数）。
     * 改坏哪条：实现引入哈希遍历序 / 时钟 / 可变共享状态，两次结论不等。
     */
    @Test
    fun sameInputProducesIdenticalDecisionTwice() {
        val rules = listOf(
            rule(0, RuleScope.BODY, RuleType.RegexReplace("(旧)", "[$1]")),
            rule(1, RuleScope.BOOK_TITLE, RuleType.LiteralReplace("副标-", "")),
        )
        val first = CleanRuleMatcher.match(
            title = "副标-雪山飞狐",
            body = "旧事旧人旧文",
            nextLink = "",
            replaceText = "",
            rules = rules,
        )
        val second = CleanRuleMatcher.match(
            title = "副标-雪山飞狐",
            body = "旧事旧人旧文",
            nextLink = "",
            replaceText = "",
            rules = rules,
        )
        assertEquals(first, second)
        val applied = second as CleanDecision.Applied
        assertEquals("雪山飞狐", applied.title)
        assertEquals("[旧]事[旧]人[旧]文", applied.body)
    }

    /**
     * 未命中规则留零痕：正则 / 字面都打不中时，留痕 hitCount=0、首区间为 `null`，文本原样。
     * 改坏哪条：未命中规则被跳过不留痕，或文本被改动，留痕字段断言红。
     */
    @Test
    fun unmatchedRuleLeavesZeroHitTrace() {
        val rules = listOf(
            rule(0, RuleScope.BODY, RuleType.RegexDelete("不存在的词")),
            rule(1, RuleScope.NEXT_LINK, RuleType.LiteralReplace("站外", "站内")),
        )
        val decision = CleanRuleMatcher.match(
            title = "",
            body = "平实正文一段",
            nextLink = "/chapter/9",
            replaceText = "",
            rules = rules,
        )
        val applied = decision as CleanDecision.Applied
        assertEquals(2, applied.traces.size)
        assertEquals(0, applied.traces[0].hitCount)
        assertEquals(null, applied.traces[0].firstHit)
        assertEquals(0, applied.traces[1].hitCount)
        assertEquals("平实正文一段", applied.body)
        assertEquals("/chapter/9", applied.nextLink)
    }

    /**
     * 残缺规则：字串替换待匹配字面为空，落规则残缺态，不进入空匹配死循环。
     * 改坏哪条：空字面被放行，扫描死循环或删空文本，状态断言红。
     */
    @Test
    fun emptyLiteralIsMalformedRule() {
        val rules = listOf(
            rule(2, RuleScope.BODY, RuleType.LiteralReplace("", "新")),
        )
        val decision = CleanRuleMatcher.match(
            title = "",
            body = "正文",
            nextLink = "",
            replaceText = "",
            rules = rules,
        )
        assertEquals(true, decision is CleanDecision.MalformedRule)
        assertEquals(2, (decision as CleanDecision.MalformedRule).ruleIndex)
    }
}
