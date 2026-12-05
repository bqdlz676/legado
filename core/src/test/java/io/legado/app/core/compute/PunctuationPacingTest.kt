package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PunctuationPacing] 标点密度与阅读节奏分析内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：句均字数、逗号间隔均值 / 方差、长句占比与锚点段序句序、
 * 连续短句簇、感叹 / 疑问 / 对话占比、舒缓 / 适中 / 急促三档、分页避长句与加宽行距建议、
 * 空正文 / 非法阈值 / 段数超上限显式分支、两次调用确定一致。每条用例标注「改坏哪条生产
 * 规则会让它红」。本文件不改动生产件，不跑编译、不接渲染层。
 */
class PunctuationPacingTest {

    /** 取指标快照：Analyzed / Flagged / Degraded 都交 metrics；InsufficientData 走 fail。 */
    private fun metricsOf(result: PacingOutcome): PacingMetrics = when (result) {
        is PacingOutcome.Analyzed -> result.metrics
        is PacingOutcome.Flagged -> result.metrics
        is PacingOutcome.Degraded -> result.metrics
        is PacingOutcome.InsufficientData -> error("不应落到 InsufficientData：${result.reason}")
    }

    /** 取 Flagged 分支：非 Flagged 走 fail，供长句锚点断言。 */
    private fun flaggedOf(result: PacingOutcome): PacingOutcome.Flagged = when (result) {
        is PacingOutcome.Flagged -> result
        else -> error("应落到 Flagged，实得：${result::class.simpleName}")
    }

    @Test
    fun `句均字数按汉字总数除以句数`() {
        // 红点：句均字数把标点计入长度，或分母用段落数，本用例红。
        val result = PunctuationPacing.analyze(listOf("春风又绿江南岸。明月何时照我还。"))
        val metrics = metricsOf(result)
        assertEquals(2, metrics.sentenceCount)
        assertEquals(14, metrics.hanziCount)
        assertEquals(7.0, metrics.avgCharsPerSentence, 0.0001)
    }

    @Test
    fun `逗号间隔均值取相邻逗号之间汉字数`() {
        // 红点：逗号间隔把段首 / 段尾残句算进间隔，或把标点计入长度，均值断言会红。
        val result = PunctuationPacing.analyze(
            listOf("古道西风瘦马，小桥流水人家，断肠人在天涯。天。"),
        )
        val metrics = metricsOf(result)
        // 口径：相邻逗号之间汉字数均值；两段间隔各 6 字，均值 6.0（段首 / 段尾残句不计入间隔）。
        assertEquals(6.0, metrics.commaIntervalMean, 0.0001)
    }

    @Test
    fun `逗号间隔方差按总体方差计算`() {
        // 红点：方差用样本方差（除以 n-1）或均值取错，0.25 断言会红。
        val result = PunctuationPacing.analyze(
            listOf("一二三四五，七八九十，山。水。"),
        )
        val metrics = metricsOf(result)
        assertEquals(4.5, metrics.commaIntervalMean, 0.0001)
        assertEquals(0.25, metrics.commaIntervalVariance, 0.0001)
    }

    @Test
    fun `长句占比为超长句数除以句数`() {
        // 红点：长短句口径反了（≤ 阈算长句），或占比分母用汉字数，本用例红。
        val result = PunctuationPacing.analyze(
            paragraphs = listOf("江南好。风光秀丽山川壮美人物风流。"),
            longSentenceChars = 5,
            shortSentenceChars = 2,
        )
        val metrics = metricsOf(result)
        assertEquals(1, metrics.longSentenceCount)
        assertEquals(0.5, metrics.longSentenceRatio, 0.0001)
    }

    @Test
    fun `长句锚点带回段序句序与字数`() {
        // 红点：锚点段序 / 句序错位，或字数把标点计入，本用例红。
        val result = PunctuationPacing.analyze(
            paragraphs = listOf("江南好。风光秀丽山川壮美人物风流。"),
            longSentenceChars = 5,
            shortSentenceChars = 2,
        )
        val flagged = flaggedOf(result)
        assertEquals(1, flagged.longSentences.size)
        val anchor = flagged.longSentences.single()
        assertEquals(0, anchor.paragraphIndex)
        assertEquals(1, anchor.sentenceIndex)
        assertEquals(12, anchor.charCount)
        assertTrue(anchor.snippet.isNotEmpty())
    }

    @Test
    fun `连续短句簇按段内连发计数跨段不延续`() {
        // 红点：跨段把短句串成一簇，或簇长 1 也计簇，本用例红。
        val result = PunctuationPacing.analyze(
            paragraphs = listOf("你好。来了。快走。风。"),
            shortSentenceChars = 3,
            longSentenceChars = 10,
        )
        val metrics = metricsOf(result)
        assertEquals(1, metrics.shortClusterCount)
    }

    @Test
    fun `感叹句占比按句末感叹号计数`() {
        // 红点：感叹占比按字符数或把冒号 / 顿号误判为感叹，本用例红。
        val result = PunctuationPacing.analyze(listOf("快走！站住。别动！"))
        val metrics = metricsOf(result)
        assertEquals(2.0 / 3.0, metrics.exclamationRatio, 0.0001)
    }

    @Test
    fun `疑问句占比按句末问号计数`() {
        // 红点：疑问占比分母用段落数，或把反问提示语计入，本用例红。
        val result = PunctuationPacing.analyze(listOf("是谁？何处去。为何来？"))
        val metrics = metricsOf(result)
        assertEquals(2.0 / 3.0, metrics.questionRatio, 0.0001)
    }

    @Test
    fun `对话占比为引号内汉字占总汉字比例`() {
        // 红点：引号外汉字计入对话，或占比分母用句数，本用例红。
        val result = PunctuationPacing.analyze(
            listOf("他说：“青山依旧在。”林梢风过。"),
        )
        val metrics = metricsOf(result)
        assertEquals(11, metrics.hanziCount)
        assertEquals(5.0 / 11.0, metrics.dialogueRatio, 0.0001)
    }

    @Test
    fun `长句为主且句均够长判舒缓`() {
        // 红点：舒缓 / 急促档位串档，或舒缓不要求长句占比，本用例红。
        val longSentence = "天地玄黄宇宙洪荒日月盈昃辰宿列张寒来暑往秋收冬藏闰余成岁律吕调阳"
        val result = PunctuationPacing.analyze(
            paragraphs = listOf(longSentence + "。", longSentence + "。"),
            longSentenceChars = 30,
            shortSentenceChars = 10,
        )
        val label = when (result) {
            is PacingOutcome.Analyzed -> result.label
            is PacingOutcome.Flagged -> result.label
            else -> error("舒缓夹具不应退化：${result::class.simpleName}")
        }
        assertEquals(RhythmLabel.SLOW, label)
    }

    @Test
    fun `句长居中且无长句判适中`() {
        // 红点：中等句长被误判舒缓或急促，本用例红。
        val mediumSentence = "白日依山尽黄河入海流欲穷千里目更上一层楼"
        val result = PunctuationPacing.analyze(
            listOf(mediumSentence + "。", mediumSentence + "。"),
        )
        val analyzed = result as PacingOutcome.Analyzed
        assertEquals(RhythmLabel.NEUTRAL, analyzed.label)
    }

    @Test
    fun `短句连发判急促`() {
        // 红点：急促档位要求感叹占比过高导致纯短句连发落不到急促，本用例红。
        val result = PunctuationPacing.analyze(listOf("你好。来了。快走。"))
        val metrics = metricsOf(result)
        assertEquals(RhythmLabel.HURRIED, when (result) {
            is PacingOutcome.Analyzed -> result.label
            is PacingOutcome.Flagged -> result.label
            else -> error("急促夹具不应退化：${result::class.simpleName}")
        })
        assertTrue(metrics.avgCharsPerSentence <= 14.0)
    }

    @Test
    fun `检出超长句建议分页避开长句跨页`() {
        // 红点：有长句却不出避跨页建议，或无长句反而建议避跨页，本用例红。
        val result = PunctuationPacing.analyze(
            paragraphs = listOf("江南好。风光秀丽山川壮美人物风流。"),
            longSentenceChars = 5,
            shortSentenceChars = 2,
        )
        val flagged = flaggedOf(result)
        assertTrue(flagged.advice.avoidLongSentencePageBreak)
    }

    @Test
    fun `急促节奏建议加宽行距`() {
        // 红点：急促密排不出加宽行距建议，或舒缓 / 适中也建议加宽，本用例红。
        val result = PunctuationPacing.analyze(listOf("你好。来了。快走。"))
        val advice = when (result) {
            is PacingOutcome.Analyzed -> result.advice
            is PacingOutcome.Flagged -> result.advice
            else -> error("急促夹具不应退化：${result::class.simpleName}")
        }
        assertTrue(advice.widenLineSpacing)
    }

    @Test
    fun `空段落列表拒绝走InsufficientData`() {
        // 红点：空列表被兜底成零指标 Analyzed，或落 Degraded，本用例红。
        val result = PunctuationPacing.analyze(emptyList())
        assertTrue(result is PacingOutcome.InsufficientData)
        assertTrue((result as PacingOutcome.InsufficientData).reason.isNotEmpty())
    }

    @Test
    fun `纯空白正文拒绝走InsufficientData`() {
        // 红点：纯空白被统计成零句指标，本用例红。
        val result = PunctuationPacing.analyze(listOf("   \t\n　"))
        assertTrue(result is PacingOutcome.InsufficientData)
    }

    @Test
    fun `超长阈为零拒绝并带原因`() {
        // 红点：超长阈 ≤0 被兜底成默认阈值继续分析，本用例红。
        val result = PunctuationPacing.analyze(
            paragraphs = listOf("风。"),
            longSentenceChars = 0,
        )
        assertTrue(result is PacingOutcome.InsufficientData)
        assertTrue((result as PacingOutcome.InsufficientData).reason.contains("超长阈"))
    }

    @Test
    fun `短句阈越界拒绝含短于零与不短于超长阈两口径`() {
        // 红点：短句阈 ≥ 超长阈时长短两句集合重叠仍放行，本用例红。
        val zeroShort = PunctuationPacing.analyze(
            paragraphs = listOf("风。"),
            longSentenceChars = 10,
            shortSentenceChars = 0,
        )
        assertTrue(zeroShort is PacingOutcome.InsufficientData)

        val overlap = PunctuationPacing.analyze(
            paragraphs = listOf("风。"),
            longSentenceChars = 10,
            shortSentenceChars = 10,
        )
        assertTrue(overlap is PacingOutcome.InsufficientData)
    }

    @Test
    fun `段数超上限走Degraded只算前缀并登记剔除`() {
        // 红点：超上限静默吞掉余段仍出 Analyzed，或前缀段数不对，本用例红。
        val result = PunctuationPacing.analyze(
            paragraphs = listOf("风。", "雨。"),
            maxParagraphs = 1,
        )
        assertTrue(result is PacingOutcome.Degraded)
        val degraded = result as PacingOutcome.Degraded
        assertEquals(1, degraded.metrics.paragraphCount)
        assertTrue(degraded.reason.contains("上限"))
    }

    @Test
    fun `同输入两次调用结果确定一致`() {
        // 红点：分析引入随机 / 可变状态，两次指标或锚点不一致，本用例红。
        val input = listOf("古道西风瘦马，小桥流水人家。断肠人在天涯。")
        val first = PunctuationPacing.analyze(input)
        val second = PunctuationPacing.analyze(input)
        assertEquals(metricsOf(first), metricsOf(second))
        val firstAnchors = when (first) {
            is PacingOutcome.Flagged -> first.longSentences
            else -> emptyList()
        }
        val secondAnchors = when (second) {
            is PacingOutcome.Flagged -> second.longSentences
            else -> emptyList()
        }
        assertEquals(firstAnchors, secondAnchors)
    }
}
