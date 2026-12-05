package io.legado.app.core.rate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SpeechRatePolicy] 语速档位与时长估算单测（纯 JVM，只用 org.junit，不引平台 / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：估算公式（字数 × 基准 ÷ 倍率 + 停顿）、最近档吸附与等距取低档、
 * 连续值钳制、体裁减速系数、四类标点停顿表、码点计数、八类 sealed 边界态、超长与切句阈值、
 * 估算溢出闸、确定性；每条用例标注「改坏哪条规则会让它红」。
 */
class SpeechRatePolicyTest {

    /** 取 Ready 分支结论；非 Ready 态直接红，避免空断言冒充通过。 */
    private fun ready(result: SpeechRateResult): SpeechRateResult.Ready {
        assertTrue(result is SpeechRateResult.Ready)
        return result as SpeechRateResult.Ready
    }

    @Test
    fun `正文档基准档位估算含朗读时长与标点停顿`() {
        // 红点：公式漏除倍率、停顿漏算或档位号漂移，本断言红。
        val body = "床前明月光，疑是地上霜。"
        val r = ready(SpeechRatePolicy.evaluate(
            text = body,
            kind = FragmentKind.BODY,
            requestedRate = 1.0,
            perCharMs = 300L,
        ))
        assertEquals(2, r.levelIndex)
        assertEquals(1.0, r.resolvedRate.toDouble(), 1e-9)
        assertEquals(1.0, r.effectiveRate.toDouble(), 1e-9)
        assertEquals(10, r.spokenChars)
        assertEquals(2, r.punctuationCount)
        assertEquals(380L, r.pauseTotalMs)
        assertEquals(3380L, r.estimatedMs)
        assertTrue(!r.overLengthHint)
        assertTrue(!r.resplitSuggestion)
    }

    @Test
    fun `离散拖动吸附到最近档`() {
        // 红点：1.37 距 1.25 为 0.12、距 1.5 为 0.13，错吸到 1.5 或档位号错位，本断言红。
        val r = ready(SpeechRatePolicy.evaluate(
            text = "一二三四五",
            requestedRate = 1.37,
            perCharMs = 300L,
        ))
        assertEquals(3, r.levelIndex)
        assertEquals(1.25, r.resolvedRate.toDouble(), 1e-9)
        assertTrue(r.snapped)
    }

    @Test
    fun `吸附等距取低档稳定序`() {
        // 红点：1.125 与 1.0 / 1.25 等距，取高档或序号不稳，本断言红。
        val r = ready(SpeechRatePolicy.evaluate(
            text = "一二三四五",
            requestedRate = 1.125,
            perCharMs = 300L,
        ))
        assertEquals(2, r.levelIndex)
        assertEquals(1.0, r.resolvedRate.toDouble(), 1e-9)
    }

    @Test
    fun `连续模式保留连续值不吸附且档位号留痕负一`() {
        // 红点：连续模式被强行吸附，或档位号未留 -1，本断言红。
        val r = ready(SpeechRatePolicy.evaluate(
            text = "一二三四五",
            requestedRate = 1.37,
            perCharMs = 300L,
            snapToPreset = false,
        ))
        assertEquals(-1, r.levelIndex)
        assertEquals(1.37, r.resolvedRate.toDouble(), 1e-9)
        assertTrue(!r.snapped)
        assertTrue(!r.clamped)
    }

    @Test
    fun `超上界倍率离散吸附到最大档并钳位留痕`() {
        // 红点：超界未钳到 3.0，或钳位标记丢失，本断言红。
        val r = ready(SpeechRatePolicy.evaluate(
            text = "一二三四五",
            requestedRate = 5.0,
            perCharMs = 300L,
        ))
        assertEquals(6, r.levelIndex)
        assertEquals(3.0, r.resolvedRate.toDouble(), 1e-9)
        assertTrue(r.clamped)
    }

    @Test
    fun `低于下界倍率钳到最小档`() {
        // 红点：低于 0.5 未钳到 0.5，或误入非法态，本断言红。
        val r = ready(SpeechRatePolicy.evaluate(
            text = "一二三四五",
            requestedRate = 0.1,
            perCharMs = 300L,
        ))
        assertEquals(0, r.levelIndex)
        assertEquals(0.5, r.resolvedRate.toDouble(), 1e-9)
        assertTrue(r.clamped)
    }

    @Test
    fun `倍率为零落 InvalidRate`() {
        // 红点：0 倍率被当 1.0 兜底或落入 Ready，本断言红。
        val r = SpeechRatePolicy.evaluate("一二三四五", requestedRate = 0.0, perCharMs = 300L)
        assertTrue(r is SpeechRateResult.InvalidRate)
        assertEquals(0.0, (r as SpeechRateResult.InvalidRate).requestedRate, 1e-9)
    }

    @Test
    fun `倍率负数落 InvalidRate`() {
        // 红点：负倍率被钳到最小档冒充就绪，本断言红。
        val r = SpeechRatePolicy.evaluate("一二三四五", requestedRate = -0.75, perCharMs = 300L)
        assertTrue(r is SpeechRateResult.InvalidRate)
        assertEquals(-0.75, (r as SpeechRateResult.InvalidRate).requestedRate, 1e-9)
    }

    @Test
    fun `基准时长为零落 InvalidBaseline`() {
        // 红点：基准 0 被当默认时长静默照算，本断言红。
        val r = SpeechRatePolicy.evaluate("一二三四五", requestedRate = 1.0, perCharMs = 0L)
        assertTrue(r is SpeechRateResult.InvalidBaseline)
        assertEquals(0L, (r as SpeechRateResult.InvalidBaseline).perCharMs)
    }

    @Test
    fun `基准时长负数落 InvalidBaseline`() {
        // 红点：负基准时长未拦，本断言红。
        val r = SpeechRatePolicy.evaluate("一二三四五", requestedRate = 1.0, perCharMs = -20L)
        assertTrue(r is SpeechRateResult.InvalidBaseline)
        assertEquals(-20L, (r as SpeechRateResult.InvalidBaseline).perCharMs)
    }

    @Test
    fun `空文本落 EmptyText`() {
        // 红点：空串产出空 Ready，本断言红。
        val r = SpeechRatePolicy.evaluate("", requestedRate = 1.0, perCharMs = 300L)
        assertTrue(r is SpeechRateResult.EmptyText)
    }

    @Test
    fun `纯空白落 BlankText`() {
        // 红点：纯空白被计成 0 字 Ready，本断言红。
        val r = SpeechRatePolicy.evaluate("   \t ", requestedRate = 1.0, perCharMs = 300L)
        assertTrue(r is SpeechRateResult.BlankText)
    }

    @Test
    fun `纯标点落 PurePunctuation 估算为停顿合计`() {
        // 红点：纯标点混入正文态，或停顿类别漏算，本断言红。
        val r = SpeechRatePolicy.evaluate("，。—…", requestedRate = 1.0, perCharMs = 300L)
        assertTrue(r is SpeechRateResult.PurePunctuation)
        val p = r as SpeechRateResult.PurePunctuation
        assertEquals(4, p.punctuationCount)
        assertEquals(1100L, p.pauseTotalMs)
        assertEquals(1100L, p.estimatedMs)
    }

    @Test
    fun `档位表为空落 EmptyLevelTable`() {
        // 红点：空表回退默认档静默照算，本断言红。
        val r = SpeechRatePolicy.evaluate(
            text = "一二三四五",
            requestedRate = 1.0,
            perCharMs = 300L,
            levels = emptyList(),
        )
        assertTrue(r is SpeechRateResult.EmptyLevelTable)
    }

    @Test
    fun `十万字超长估算不溢出且触发超长提示`() {
        // 红点：长文估算溢出、误判溢出闸，或超长提示未置位，本断言红。
        val longText = "一".repeat(100_000)
        val r = ready(SpeechRatePolicy.evaluate(longText, requestedRate = 1.0, perCharMs = 300L))
        assertEquals(100_000, r.spokenChars)
        assertEquals(30_000_000L, r.estimatedMs)
        assertTrue(r.overLengthHint)
        assertTrue(r.resplitSuggestion)
    }

    @Test
    fun `emoji 与代理对按码点计一字`() {
        // 红点：代理对被按两个 UTF-16 单位计字，emoji 字数虚高，本断言红。
        val r = ready(SpeechRatePolicy.evaluate("一二😀三四", requestedRate = 1.0, perCharMs = 300L))
        assertEquals(5, r.spokenChars)
    }

    @Test
    fun `四类标点停顿分别入账合计`() {
        // 红点：任一类标点停顿漏查表或毫秒数错位，合计本断言红。
        val r = ready(SpeechRatePolicy.evaluate("a,b。c—d…e", requestedRate = 1.0, perCharMs = 300L))
        assertEquals(5, r.spokenChars)
        assertEquals(4, r.punctuationCount)
        assertEquals(1100L, r.pauseTotalMs)
        assertEquals(2600L, r.estimatedMs)
    }

    @Test
    fun `标题体裁相对减速生效`() {
        // 红点：标题未乘减速系数 0.85，或估算未按减速后倍率重算，本断言红。
        val r = ready(SpeechRatePolicy.evaluate(
            text = "床前明月光",
            kind = FragmentKind.TITLE,
            requestedRate = 1.0,
            perCharMs = 300L,
        ))
        assertEquals(0.85, r.effectiveRate.toDouble(), 1e-9)
        assertEquals(5, r.spokenChars)
        assertEquals(1765L, r.estimatedMs)
    }

    @Test
    fun `注释体裁轻度减速`() {
        // 红点：注释未乘 0.95，或与标题系数混淆，本断言红。
        val r = ready(SpeechRatePolicy.evaluate(
            text = "床前明月光",
            kind = FragmentKind.NOTE,
            requestedRate = 1.0,
            perCharMs = 300L,
        ))
        assertEquals(0.95, r.effectiveRate.toDouble(), 1e-9)
        assertEquals(1579L, r.estimatedMs)
    }

    @Test
    fun `估算溢出落 EstimateOverflow 不静默截断`() {
        // 红点：乘积超 Long 安全界或合计超 Int 上界时被截断照算，本断言红。
        val r = SpeechRatePolicy.evaluate(
            text = "一二三四五六七八九十",
            requestedRate = 1.0,
            perCharMs = 300_000_000L,
        )
        assertTrue(r is SpeechRateResult.EstimateOverflow)
        assertEquals(10, (r as SpeechRateResult.EstimateOverflow).spokenChars)
    }

    @Test
    fun `同输入两次结果逐字段一致确定性`() {
        // 红点：估算或档位含随机 / 时钟成分，两次结果漂移，本断言红。
        val a = ready(SpeechRatePolicy.evaluate("春眠不觉晓，处处闻啼鸟。", requestedRate = 1.25, perCharMs = 300L))
        val b = ready(SpeechRatePolicy.evaluate("春眠不觉晓，处处闻啼鸟。", requestedRate = 1.25, perCharMs = 300L))
        assertEquals(b.effectiveRate, a.effectiveRate, 1e-9)
        assertEquals(b.levelIndex, a.levelIndex)
        assertEquals(b.spokenChars, a.spokenChars)
        assertEquals(b.pauseTotalMs, a.pauseTotalMs)
        assertEquals(b.estimatedMs, a.estimatedMs)
    }

    @Test
    fun `超切句阈值长无标点片段建议重新切句`() {
        // 红点：120 字以上无标点片段未给重切建议，或短片段误报，本断言红。
        val longNoPunct = "一".repeat(130)
        val r = ready(SpeechRatePolicy.evaluate(longNoPunct, requestedRate = 1.0, perCharMs = 300L))
        assertTrue(r.resplitSuggestion)
        assertTrue(!r.overLengthHint)
    }

    @Test
    fun `档位表乱序时吸附序号按排序后稳定序`() {
        // 红点：吸附未先排序，乱序表下标错位，本断言红。
        val r = ready(SpeechRatePolicy.evaluate(
            text = "一二三四五",
            requestedRate = 0.9,
            perCharMs = 300L,
            levels = listOf(1.5, 0.5, 1.0),
        ))
        assertEquals(1, r.levelIndex)
        assertEquals(1.0, r.resolvedRate.toDouble(), 1e-9)
    }

    @Test
    fun `连续模式超界钳到档位表上界`() {
        // 红点：连续超界未钳位，或误置吸附标记，本断言红。
        val r = ready(SpeechRatePolicy.evaluate(
            text = "一二三四五",
            requestedRate = 9.0,
            perCharMs = 300L,
            snapToPreset = false,
        ))
        assertEquals(-1, r.levelIndex)
        assertEquals(3.0, r.resolvedRate.toDouble(), 1e-9)
        assertTrue(!r.snapped)
        assertTrue(r.clamped)
    }
}
