package io.legado.app.core.quote

import io.legado.app.core.quote.QuoteShareRejectReason.BODY_TOO_LONG
import io.legado.app.core.quote.QuoteShareRejectReason.BUDGET_NON_POSITIVE
import io.legado.app.core.quote.QuoteShareRejectReason.EMPTY_BODY
import io.legado.app.core.quote.QuoteShareRejectReason.RESERVATION_EXCEEDS_TOTAL
import io.legado.app.core.quote.QuoteShareRejectReason.SOURCE_TOO_LONG
import io.legado.app.core.quote.QuoteShareResult.Assembled
import io.legado.app.core.quote.QuoteShareResult.Degraded
import io.legado.app.core.quote.QuoteShareResult.Rejected
import io.legado.app.core.quote.QuoteShareSegment.ATTRIBUTION
import io.legado.app.core.quote.QuoteShareSegment.SOURCE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * [QuoteShareComposer] 引文分享文案拼装单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：段序固定 正文 → 出处 → 署名；先扣预留再装正文；截断优先句末
 * 标点后落刀，无句末硬切补省略号；缺出处 / 署名降级省略并留痕；正文空白 / 预算非正 /
 * 预留超总预算 / 正文超硬上限 / 出处超长各有封闭分支；同输入幂等、确定、不依赖哈希序。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class QuoteShareComposerTest {

    /** 快捷拼装；预算取默认阈值。 */
    private fun compose(
        body: String,
        source: String = "",
        attribution: String = "",
        totalChars: Int = SHARE_DEFAULT_TOTAL_CHARS,
        sourceReserve: Int = SHARE_DEFAULT_SOURCE_RESERVE,
        attributionReserve: Int = SHARE_DEFAULT_ATTRIBUTION_RESERVE,
    ): QuoteShareResult = QuoteShareComposer.compose(
        body = body,
        source = source,
        attribution = attribution,
        totalChars = totalChars,
        sourceReserve = sourceReserve,
        attributionReserve = attributionReserve,
    )

    @Test
    fun `三段齐全不截断成品含三段且未标截断`() {
        // 红点：段序被打乱、漏段、或未超额度误标截断，文案 / 截断标志 / 长度断言会红。
        val body = "君子博学而日参省乎己，则知明而行无过矣。"
        val result = compose(body = body, source = "《荀子·劝学》", attribution = "荀况") as Assembled
        assertTrue(result.text.startsWith(body))
        assertTrue(result.text.contains("《荀子·劝学》"))
        assertTrue(result.text.contains("荀况"))
        assertFalse(result.truncated)
        assertEquals(result.text.length, result.actualLength)
        assertTrue(result.actualLength <= SHARE_DEFAULT_TOTAL_CHARS)
    }

    @Test
    fun `正文超预算在句末标点后截断不加省略号`() {
        // 红点：句末优先落刀被改坏（硬切打断句子 / 补了省略号），正文段尾部标点 / 省略号断言会红。
        val body = "甲乙丙丁戊己庚辛壬癸。".repeat(5)
        val result = compose(
            body = body,
            source = "出处一段",
            attribution = "署名一段",
            totalChars = 60,
            sourceReserve = 4,
            attributionReserve = 4,
        ) as Assembled
        assertTrue(result.truncated)
        val bodySegment = result.text.split(SHARE_DEFAULT_SEGMENT_SEPARATOR).first()
        assertTrue(bodySegment.endsWith("。"))
        assertFalse(result.text.contains(SHARE_ELLIPSIS))
        assertTrue(result.actualLength <= 60)
    }

    @Test
    fun `无句末标点超额度硬切并补省略号`() {
        // 红点：无标点长串未硬切、或漏补省略号，正文段尾部符号 / 截断标志 / 长度断言会红。
        val body = "甲".repeat(50)
        val result = compose(
            body = body,
            source = "出处",
            attribution = "署名",
            totalChars = 40,
            sourceReserve = 2,
            attributionReserve = 2,
        ) as Assembled
        assertTrue(result.truncated)
        val bodySegment = result.text.split(SHARE_DEFAULT_SEGMENT_SEPARATOR).first()
        assertTrue(bodySegment.endsWith(SHARE_ELLIPSIS))
        assertTrue(result.actualLength <= 40)
    }

    @Test
    fun `缺出处降级省略出处段并留痕`() {
        // 红点：缺出处被整单拒绝，或静默留空不留痕，结果类型 / 留痕段 / 文案断言会红。
        val result = compose(body = "正文一段足以成文。", source = "", attribution = "荀况") as Degraded
        assertEquals(listOf(SOURCE), result.omittedSegments)
        assertTrue(result.text.contains("荀况"))
        assertFalse(result.text.contains("出处"))
        assertTrue(result.actualLength <= SHARE_DEFAULT_TOTAL_CHARS)
    }

    @Test
    fun `缺署名降级省略署名段并留痕`() {
        // 红点：缺署名被整单拒绝或漏记留痕，结果类型 / 留痕段断言会红。
        val result = compose(body = "正文一段足以成文。", source = "《荀子》", attribution = "") as Degraded
        assertEquals(listOf(ATTRIBUTION), result.omittedSegments)
        assertTrue(result.text.contains("《荀子》"))
    }

    @Test
    fun `出处署名两段皆缺降级双留痕`() {
        // 红点：双缺只记一段或走成已拼装，留痕清单 / 结果类型断言会红。
        val result = compose(body = "正文一段足以成文。") as Degraded
        assertEquals(listOf(SOURCE, ATTRIBUTION), result.omittedSegments)
        assertTrue(result.text.startsWith("正文一段足以成文。"))
    }

    @Test
    fun `成品总长度不超预算上限`() {
        // 红点：预留扣减 / 截断失准导致成品越界，长度断言会红。
        val source = "出".repeat(40)
        val attribution = "署".repeat(20)
        val body = "文".repeat(118)
        val result = compose(body = body, source = source, attribution = attribution) as Assembled
        assertFalse(result.truncated)
        assertEquals(SHARE_DEFAULT_TOTAL_CHARS, result.actualLength)
    }

    @Test
    fun `预留之和超总预算落拒绝`() {
        // 红点：预留越界被静默压进预算，结果类型 / 原因码断言会红。
        val result = compose(
            body = "正文",
            totalChars = 30,
            sourceReserve = 20,
            attributionReserve = 20,
        ) as Rejected
        assertEquals(RESERVATION_EXCEEDS_TOTAL, result.reasonCode)
        assertEquals(40, result.requested)
        assertEquals(30, result.limit)
    }

    @Test
    fun `预算非正落拒绝`() {
        // 红点：零 / 负预算被兜底成默认额度，结果类型 / 原因码断言会红。
        val zero = compose(body = "正文", totalChars = 0) as Rejected
        assertEquals(BUDGET_NON_POSITIVE, zero.reasonCode)
        val negative = compose(body = "正文", totalChars = -5) as Rejected
        assertEquals(BUDGET_NON_POSITIVE, negative.reasonCode)
    }

    @Test
    fun `正文为空或纯空白落拒绝`() {
        // 红点：空正文被兜底成空文案进入成功态，结果类型 / 原因码断言会红。
        val empty = compose(body = "") as Rejected
        assertEquals(EMPTY_BODY, empty.reasonCode)
        val blank = compose(body = "  　") as Rejected
        assertEquals(EMPTY_BODY, blank.reasonCode)
    }

    @Test
    fun `正文超硬上限落拒绝不裁剪`() {
        // 红点：超长正文被软截断吞掉、不进硬上限拒绝，结果类型 / 原因码 / 上下文断言会红。
        val result = compose(body = "字".repeat(SHARE_HARD_MAX_BODY_CHARS + 1)) as Rejected
        assertEquals(BODY_TOO_LONG, result.reasonCode)
        assertEquals(SHARE_HARD_MAX_BODY_CHARS + 1, result.requested)
        assertEquals(SHARE_HARD_MAX_BODY_CHARS, result.limit)
    }

    @Test
    fun `出处超长落拒绝不软裁`() {
        // 红点：超长出处被前缀裁剪保留，结果类型 / 原因码断言会红。
        val result = compose(
            body = "正文一段。",
            source = "出".repeat(SHARE_DEFAULT_SOURCE_RESERVE + 1),
        ) as Rejected
        assertEquals(SOURCE_TOO_LONG, result.reasonCode)
        assertEquals(SHARE_DEFAULT_SOURCE_RESERVE + 1, result.requested)
        assertEquals(SHARE_DEFAULT_SOURCE_RESERVE, result.limit)
    }

    @Test
    fun `同输入两次拼装逐字段一致幂等`() {
        // 红点：结果依赖可变状态或二次调用再次截断，两次字段断言会红。
        val body = "确定性第一句。确定性第二句。" + "甲".repeat(120)
        val first = compose(body = body, source = "《荀子》", attribution = "荀况")
        val second = compose(body = body, source = "《荀子》", attribution = "荀况")
        assertEquals(first::class, second::class)
        assertEquals((first as Assembled).text, (second as Assembled).text)
        assertEquals((first as Assembled).truncated, (second as Assembled).truncated)
        assertEquals((first as Assembled).actualLength, (second as Assembled).actualLength)
    }

    @Test
    fun `正文恰为额度不截断且成品贴满预算`() {
        // 红点：边界长度被误判超额度截断，或长度计算偏差，截断标志 / 长度断言会红。
        val body = "甲".repeat(34)
        val result = compose(
            body = body,
            source = "出处",
            attribution = "署名",
            totalChars = 40,
            sourceReserve = 2,
            attributionReserve = 2,
        ) as Assembled
        assertFalse(result.truncated)
        assertEquals(40, result.actualLength)
    }

    @Test
    fun `大样本抽样成品不越界且两次结果一致`() {
        // 红点：随机夹具下出现越界或结果不确定，长度 / 两次一致性断言会红。
        val random = Random(20261202)
        repeat(60) {
            val body = "句".repeat(random.nextInt(1, 300))
            val source = if (random.nextBoolean()) "出".repeat(random.nextInt(1, 30)) else ""
            val attribution = if (random.nextBoolean()) "署".repeat(random.nextInt(1, 15)) else ""
            val first = compose(body = body, source = source, attribution = attribution)
            val second = compose(body = body, source = source, attribution = attribution)
            assertEquals(first::class, second::class)
            if (first !is Rejected) {
                val actualLength = when (first) {
                    is Assembled -> first.actualLength
                    is Degraded -> first.actualLength
                    is Rejected -> 0
                }
                val text = when (first) {
                    is Assembled -> first.text
                    is Degraded -> first.text
                    is Rejected -> ""
                }
                assertTrue("样本 $it 越界: $actualLength", actualLength <= SHARE_DEFAULT_TOTAL_CHARS)
                assertEquals(actualLength, text.length)
                when (first) {
                    is Assembled -> assertEquals((second as Assembled).text, first.text)
                    is Degraded -> assertEquals((second as Degraded).omittedSegments, first.omittedSegments)
                    is Rejected -> Unit
                }
            }
        }
    }

    @Test
    fun `事件入口与散参直调结果一致`() {
        // 红点：事件入口另走一套校验 / 拼装口径，两路结果不一致会红。
        val quote = QuoteShareQuote(body = "正文一段。", source = "《荀子》", attribution = "荀况")
        val budget = QuoteShareBudget(totalChars = SHARE_DEFAULT_TOTAL_CHARS)
        val viaEvent = QuoteShareComposer.compose(QuoteShareEvent.Assemble(quote, budget))
        val direct = QuoteShareComposer.compose(quote, budget)
        assertEquals(direct::class, viaEvent::class)
        assertEquals((direct as Assembled).text, (viaEvent as Assembled).text)
        assertEquals((direct as Assembled).truncated, (viaEvent as Assembled).truncated)
        assertEquals((direct as Assembled).actualLength, (viaEvent as Assembled).actualLength)
    }

    @Test
    fun `署名超长降级省略署名段并留痕`() {
        // 红点：署名超长被保留越界，或漏记留痕，文案 / 留痕段断言会红。
        val result = compose(
            body = "正文一段。",
            source = "《荀子》",
            attribution = "署".repeat(SHARE_DEFAULT_ATTRIBUTION_RESERVE + 1),
        ) as Degraded
        assertEquals(listOf(ATTRIBUTION), result.omittedSegments)
        assertTrue(result.text.contains("《荀子》"))
        assertFalse(result.text.contains("署".repeat(SHARE_DEFAULT_ATTRIBUTION_RESERVE + 1)))
    }

    @Test
    fun `句末切点优先于额度硬切`() {
        // 红点：存在句末标点却落到无标点硬切（正文段尾部出现省略号），尾部符号断言会红。
        val body = "短句。".repeat(20)
        val result = compose(
            body = body,
            source = "出处",
            attribution = "署名",
            totalChars = 50,
            sourceReserve = 2,
            attributionReserve = 2,
        ) as Assembled
        assertTrue(result.truncated)
        val bodySegment = result.text.split(SHARE_DEFAULT_SEGMENT_SEPARATOR).first()
        assertTrue(bodySegment.endsWith("。"))
        assertFalse(result.text.contains(SHARE_ELLIPSIS))
    }

    @Test
    fun `降级成品段序固定正文在前出处署名在后`() {
        // 红点：降级拼装段序被集合遍历序打乱，位置先后断言会红。
        val result = compose(body = "正文段。", source = "出处段", attribution = "署名段") as Assembled
        val bodyPos = result.text.indexOf("正文段。")
        val sourcePos = result.text.indexOf("出处段")
        val attributionPos = result.text.indexOf("署名段")
        assertTrue(bodyPos >= 0)
        assertTrue(sourcePos > bodyPos)
        assertTrue(attributionPos > sourcePos)
    }
}
