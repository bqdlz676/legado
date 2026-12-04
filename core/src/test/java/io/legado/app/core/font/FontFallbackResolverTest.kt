package io.legado.app.core.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FontFallbackResolver] 缺字回退链与不可覆盖兜底裁决单测（纯 JVM，只用 org.junit，不引平台 / ui 类型）。
 *
 * 断言回源生产件口径：主字体命中、逐级相邻回退不跳级、系统兜底开关、替代字一层不成环、不可覆盖
 * 显式列清单、代理对整体判定、孤立代理不可受理、组合附加符号跟随基字、相邻同字体合并、倒置 / 空
 * 区间剔除、CRLF 保留、长文确定性；每条用例标注「改坏哪条规则会让它红」。
 */
class FontFallbackResolverTest {

    // ---- 夹具：码位区间与候选字体 ----

    private fun iv(start: Int, end: Int) = CoverageInterval(start, end)

    private fun font(id: String, vararg ranges: CoverageInterval) = FontCandidate(id, ranges.toList())

    /** 宋体：CJK 基本区 + ASCII 拉丁 / 数字 / 常用标点。 */
    private val serif = font("serif", iv(0x4E00, 0x9FFF), iv(0x20, 0x7E))

    /** 扩展区字体：CJK 扩展 B。 */
    private val ext = font("ext", iv(0x20000, 0x2A6DF))

    /** emoji 字体：表情符号段。 */
    private val emoji = font("emoji", iv(0x1F300, 0x1FAFF))

    /** 数学符号字体：数学运算符段。 */
    private val math = font("math", iv(0x2200, 0x22FF))

    private fun resolve(
        text: String,
        chain: List<FontCandidate>,
        system: Boolean = true,
        substitution: Boolean = true,
        subs: Map<Int, Int> = emptyMap(),
    ) = FontFallbackResolver.resolve(text, chain, system, substitution, subs)

    /** 取成功态载荷；非成功态直接让断言红，避免假通过。 */
    private fun payloadOf(result: FallbackResolution): ResolutionPayload = when (result) {
        is FallbackResolution.Normal -> result.payload
        is FallbackResolution.PartiallyNonOverridable -> result.payload
        is FallbackResolution.AllNonOverridable -> result.payload
        is FallbackResolution.InsufficientData -> error("应为成功态，实落数据不足：${result.reason}")
        is FallbackResolution.NotAcceptable -> error("应为成功态，实落不可受理：${result.reason}")
    }

    private fun outcome(result: FallbackResolution, index: Int): CodepointOutcome =
        payloadOf(result).outcomes[index]

    @Test
    fun `空文本落数据不足不造空白态`() {
        // 红点：空串被静默当正常空结论，本断言红。
        val result = resolve("", listOf(serif))
        assertTrue(result is FallbackResolution.InsufficientData)
        assertTrue((result as FallbackResolution.InsufficientData).reason.isNotBlank())
    }

    @Test
    fun `单汉字主字体命中落主字体级`() {
        // 红点：链序优先被改成最近距离择优，或主字体级标记丢失，本断言红。
        val result = resolve("汉", listOf(serif, ext, emoji))
        val outcome = outcome(result, 0)
        assertEquals("serif", outcome.fontId)
        assertTrue(outcome.level is FallbackLevel.Primary)
        assertFalse(outcome.nonOverridable)
        assertFalse(outcome.substituted)
    }

    @Test
    fun `主字体未覆盖一级回退命中记回退1`() {
        // 红点：回退名次从 0 起算或跳级直落末级，本断言红。
        val result = resolve("∈", listOf(serif, math))
        val outcome = outcome(result, 0)
        assertEquals("math", outcome.fontId)
        assertTrue(outcome.level is FallbackLevel.Fallback)
        assertEquals(1, (outcome.level as FallbackLevel.Fallback).rank)
    }

    @Test
    fun `逐级下探二级回退命中不跳级`() {
        // 红点：扩展字被主字体直跳兜底，或回退名次记成 1，本断言红。
        val result = resolve("𠀀", listOf(serif, emoji, ext))
        val outcome = outcome(result, 0)
        assertEquals("ext", outcome.fontId)
        assertTrue(outcome.level is FallbackLevel.Fallback)
        assertEquals(2, (outcome.level as FallbackLevel.Fallback).rank)
    }

    @Test
    fun `全链未覆盖允许系统兜底落系统级且非不可覆盖`() {
        // 红点：系统兜底被记成不可覆盖，或标识空串冒充，本断言红。
        val result = resolve("∈", listOf(serif))
        val outcome = outcome(result, 0)
        assertEquals(FontFallbackResolver.SYSTEM_FALLBACK_ID, outcome.fontId)
        assertTrue(outcome.level is FallbackLevel.SystemFallback)
        assertFalse(outcome.nonOverridable)
    }

    @Test
    fun `禁系统兜底未覆盖字符判不可覆盖并列入清单`() {
        // 红点：禁兜底时缺字被静默变方框或落系统级，本断言红。
        val result = resolve("∈", listOf(serif), system = false)
        val payload = payloadOf(result)
        val outcome = payload.outcomes[0]
        assertNull(outcome.fontId)
        assertTrue(outcome.level is FallbackLevel.Unresolved)
        assertTrue(outcome.nonOverridable)
        assertEquals(1, payload.nonOverridableCount)
        assertEquals(1, payload.nonOverridable.size)
        assertEquals(0x2208, payload.nonOverridable[0].codepoint)
    }

    @Test
    fun `替代字被链覆盖落替代标记与替代建议`() {
        // 红点：替代路径未打 substituted 标记，或替代字建议丢失，本断言红。
        val result = resolve("𠀀", listOf(serif), subs = mapOf(0x20000 to 0x6C49))
        val outcome = outcome(result, 0)
        assertTrue(outcome.substituted)
        assertEquals("汉", outcome.substitution)
        assertEquals("serif", outcome.fontId)
        assertTrue(outcome.level is FallbackLevel.Primary)
    }

    @Test
    fun `禁止替代时替代表有映射仍不落替代`() {
        // 红点：禁替代仍走替代路径打标记，本断言红。
        val result = resolve("𠀀", listOf(serif), substitution = false, subs = mapOf(0x20000 to 0x6C49))
        val outcome = outcome(result, 0)
        assertFalse(outcome.substituted)
        assertTrue(outcome.level is FallbackLevel.SystemFallback)
        assertEquals("汉", outcome.substitution)
    }

    @Test
    fun `替代字本身亦未覆盖回落不可覆盖`() {
        // 红点：替代字缺字被当成已承接，本断言红。
        val result = resolve("𠀀", listOf(serif), system = false, subs = mapOf(0x20000 to 0x2208))
        val outcome = outcome(result, 0)
        assertTrue(outcome.nonOverridable)
        assertEquals("∈", outcome.substitution)
        assertFalse(outcome.substituted)
    }

    @Test
    fun `替代表不成环一轮为止`() {
        // 红点：替代递归套表 A→B→A 死循环或二次替代，本断言红。
        val cycle = mapOf(0x20000 to 0x20001, 0x20001 to 0x20000)
        val result = resolve("𠀀", listOf(serif), system = false, subs = cycle)
        val outcome = outcome(result, 0)
        assertTrue(outcome.nonOverridable)
        assertFalse(outcome.substituted)
    }

    @Test
    fun `空链落数据不足`() {
        // 红点：空链被猜默认字体兜底，本断言红。
        val result = resolve("汉", emptyList())
        assertTrue(result is FallbackResolution.InsufficientData)
    }

    @Test
    fun `覆盖表全空落数据不足`() {
        // 红点：全空覆盖表被当成可承接，本断言红。
        val result = resolve("汉", listOf(font("empty", *emptyList<CoverageInterval>())))
        assertTrue(result is FallbackResolution.InsufficientData)
    }

    @Test
    fun `链条目标识空白落数据不足`() {
        // 红点：空白标识字体被放行参与裁决，本断言红。
        val result = resolve("汉", listOf(font(" ", *listOf(iv(0, 0x10FFFF)))))
        assertTrue(result is FallbackResolution.InsufficientData)
    }

    @Test
    fun `倒置区间无效不参与覆盖判定`() {
        // 红点：start>end 区间被翻转后参与覆盖，本断言红。
        val chain = listOf(font("bad", *listOf(iv(0x9FFF, 0x4E00))))
        val result = resolve("汉", chain, system = false)
        val outcome = outcome(result, 0)
        assertTrue(outcome.nonOverridable)
        assertNull(outcome.fontId)
    }

    @Test
    fun `重叠区间并集覆盖中段码位`() {
        // 红点：重叠区间去重 / 并集口径丢失，跨段码位判缺，本断言红。
        val chain = listOf(font("merge", *listOf(iv(0x4E00, 0x6000), iv(0x5FFF, 0x9FFF))))
        val result = resolve("字", chain)
        assertEquals("merge", outcome(result, 0).fontId)
    }

    @Test
    fun `单字体空区间表不影响其余字体承接`() {
        // 红点：某字体空区间表连累整链判缺，本断言红。
        val result = resolve("汉", listOf(serif, font("empty", *emptyList<CoverageInterval>())))
        assertEquals("serif", outcome(result, 0).fontId)
    }

    @Test
    fun `emoji 代理对整体判定单条结果`() {
        // 红点：代理对被拆成半个码位， outcomes 计数或码位错误，本断言红。
        val result = resolve("😀", listOf(emoji))
        val payload = payloadOf(result)
        assertEquals(1, payload.outcomes.size)
        val outcome = payload.outcomes[0]
        assertEquals(0x1F600, outcome.codepoint)
        assertEquals("😀", outcome.label)
        assertEquals("emoji", outcome.fontId)
    }

    @Test
    fun `孤立高代理落不可受理`() {
        // 红点：畸形 UTF-16 被猜默认码位或静默跳过，本断言红。
        val result = resolve("\uD83D", listOf(serif))
        assertTrue(result is FallbackResolution.NotAcceptable)
        assertTrue((result as FallbackResolution.NotAcceptable).reason.isNotBlank())
    }

    @Test
    fun `组合附加符号跟随前一基字字体`() {
        // 红点：附加符号独立判缺或另起层级，本断言红。
        val result = resolve("e\u0301", listOf(serif))
        val payload = payloadOf(result)
        assertEquals(2, payload.outcomes.size)
        val mark = payload.outcomes[1]
        assertTrue(mark.attachedToPrevious)
        assertEquals("serif", mark.fontId)
        assertTrue(mark.level is FallbackLevel.Primary)
    }

    @Test
    fun `全 emoji 相邻同字体合并为单区间`() {
        // 红点：相邻同 emoji 字体被切成两段，本断言红。
        val result = resolve("😀📚", listOf(emoji))
        val payload = payloadOf(result)
        assertEquals(1, payload.runs.size)
        assertEquals(2, payload.runs[0].count)
        assertEquals("emoji", payload.runs[0].fontId)
    }

    @Test
    fun `全扩展区生僻字禁兜底落全部不可覆盖`() {
        // 红点：部分态 / 正常态误判，或计数与清单不一致，本断言红。
        val result = resolve("𠀀𠀁", listOf(serif), system = false)
        assertTrue(result is FallbackResolution.AllNonOverridable)
        val payload = payloadOf(result)
        assertEquals(2, payload.nonOverridableCount)
        assertEquals(2, payload.nonOverridable.size)
    }

    @Test
    fun `部分可覆盖部分不可覆盖落部分态计数清单一致`() {
        // 红点：部分态被并成正常或全部不可覆盖，清单缺条，本断言红。
        val result = resolve("汉∈", listOf(serif), system = false)
        assertTrue(result is FallbackResolution.PartiallyNonOverridable)
        val payload = payloadOf(result)
        assertEquals(1, payload.nonOverridableCount)
        assertEquals(0x2208, payload.nonOverridable[0].codepoint)
        assertFalse(payload.outcomes[0].nonOverridable)
    }

    @Test
    fun `相邻同字体合并混排同字体被隔开成两段`() {
        // 红点：同字体两段被错误合并，或连续同字体未合并，本断言红。
        val merged = resolve("汉A", listOf(serif))
        assertEquals(1, payloadOf(merged).runs.size)
        val split = resolve("汉∈汉", listOf(serif, math))
        val runs = payloadOf(split).runs
        assertEquals(3, runs.size)
        assertEquals("serif", runs[0].fontId)
        assertEquals("math", runs[1].fontId)
        assertEquals("serif", runs[2].fontId)
    }

    @Test
    fun `十万长文逐码位裁决且两次结果确定一致`() {
        // 红点：长文性能炸栈 / 结果随次序漂移，本断言红。
        val longText = "汉".repeat(100_000) + "𠀀"
        val first = payloadOf(resolve(longText, listOf(serif, ext)))
        val second = payloadOf(resolve(longText, listOf(serif, ext)))
        assertEquals(100_001, first.outcomes.size)
        assertEquals(first.outcomes.size, second.outcomes.size)
        assertEquals(first.runs.size, second.runs.size)
        assertEquals("ext", first.outcomes.last().fontId)
    }

    @Test
    fun `CRLF 两个控制符各自成条标签保留`() {
        // 红点：换行符被吞掉或并入相邻字符，本断言红。
        val result = resolve("a\r\nb", listOf(serif))
        val outcomes = payloadOf(result).outcomes
        assertEquals(4, outcomes.size)
        assertEquals(0x0D, outcomes[1].codepoint)
        assertEquals("\r", outcomes[1].label)
        assertEquals(0x0A, outcomes[2].codepoint)
        assertEquals("\n", outcomes[2].label)
    }

    @Test
    fun `拉丁数字与数学符号按区间分流`() {
        // 红点：拉丁 / 数字被数学字体承接，或数学符号落主字体，本断言红。
        val result = resolve("A0∈", listOf(serif, math))
        val outcomes = payloadOf(result).outcomes
        assertEquals("serif", outcomes[0].fontId)
        assertEquals("serif", outcomes[1].fontId)
        assertEquals("math", outcomes[2].fontId)
    }

    @Test
    fun `正常态不可覆盖计数为零清单为空`() {
        // 红点：正常态残留不可覆盖条目，本断言红。
        val result = resolve("汉A", listOf(serif))
        assertTrue(result is FallbackResolution.Normal)
        val payload = payloadOf(result)
        assertEquals(0, payload.nonOverridableCount)
        assertTrue(payload.nonOverridable.isEmpty())
    }

    @Test
    fun `区间两端点码位闭区间包含命中`() {
        // 红点：闭区间被当成开区间，端点码位判缺，本断言红。
        val result = resolve("∀⋿", listOf(math))
        val outcomes = payloadOf(result).outcomes
        assertEquals(0x2200, outcomes[0].codepoint)
        assertEquals(0x22FF, outcomes[1].codepoint)
        assertTrue(outcomes.all { it.fontId == "math" })
    }

    @Test
    fun `链长超上限落数据不足不截断静默取用`() {
        // 红点：超长链被截断后继续裁决，本断言红。
        val chain = (0..FontFallbackResolver.MAX_CHAIN_LENGTH).map { font("f$it", *listOf(iv(0, 0x10FFFF))) }
        val result = resolve("汉", chain)
        assertTrue(result is FallbackResolution.InsufficientData)
    }
}
