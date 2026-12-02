package io.legado.app.core.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SpeechChunkPlanner] 朗读断句排队单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：句末 / 逗号 / 空白 / 硬切四级边界、代理对不切半、续读部分块偏移、
 * 块区间首尾相接且拼接等于原文、空正文 / 全空白 / 下标越界钳位 / 超量拒绝 / 上限非法五类边界态、
 * 序号单调递增、确定性；每条用例标注「改坏哪条规则会让它红」。
 */
class SpeechChunkPlannerTest {

    /** 取 Ready 分支结论；非 Ready 态直接红，避免空断言冒充通过。 */
    private fun ready(result: SpeechChunkResult): SpeechChunkResult.Ready {
        assertTrue(result is SpeechChunkResult.Ready)
        return result as SpeechChunkResult.Ready
    }

    @Test
    fun `句末标点收口成块且次块标记句首`() {
        // 红点：句末标点未主动收口，或次块句首标记丢失，本断言红。
        val body = "春风又绿江南岸。明月何时照我还。"
        val chunks = ready(SpeechChunkPlanner.plan(body)).chunks
        assertEquals(2, chunks.size)
        assertEquals("春风又绿江南岸。", chunks[0].text)
        assertEquals(ChunkBoundary.SENTENCE_END, chunks[0].boundary)
        assertTrue(chunks[0].startsSentence)
        assertEquals("明月何时照我还。", chunks[1].text)
        assertEquals(ChunkBoundary.SENTENCE_END, chunks[1].boundary)
        assertTrue(chunks[1].startsSentence)
    }

    @Test
    fun `超上限时逗号类标点收口`() {
        // 红点：逗号类边界被漏判，或退化为硬切，本断言红。
        val body = "甲乙丙丁戊己，庚辛壬癸子丑。"
        val chunks = ready(SpeechChunkPlanner.plan(body, maxChars = 8)).chunks
        assertEquals("甲乙丙丁戊己，", chunks[0].text)
        assertEquals(ChunkBoundary.COMMA_PAUSE, chunks[0].boundary)
        assertEquals("庚辛壬癸子丑。", chunks[1].text)
        assertEquals(ChunkBoundary.SENTENCE_END, chunks[1].boundary)
    }

    @Test
    fun `超上限时空白收口`() {
        // 红点：空白边界被漏判，或与逗号 / 句末边界混淆，本断言红。
        val body = "一二三四五 六七八九"
        val chunks = ready(SpeechChunkPlanner.plan(body, maxChars = 6)).chunks
        assertEquals("一二三四五 ", chunks[0].text)
        assertEquals(ChunkBoundary.WHITESPACE, chunks[0].boundary)
        assertEquals("六七八九", chunks[1].text)
    }

    @Test
    fun `无标点无空白超长句按字数硬切并留痕`() {
        // 红点：硬切未置留痕标志，或切点跌破上限口径，本断言红。
        val body = "一二三四五六七八九十"
        val chunks = ready(SpeechChunkPlanner.plan(body, maxChars = 5)).chunks
        assertEquals(2, chunks.size)
        assertEquals("一二三四五", chunks[0].text)
        assertEquals(ChunkBoundary.HARD_CUT, chunks[0].boundary)
        assertTrue(chunks[0].hardCut)
        assertEquals("六七八九十", chunks[1].text)
        assertTrue(chunks[1].hardCut)
    }

    @Test
    fun `硬切不切开代理对`() {
        // 红点：切点落在高低代理中间，emoji 被劈成两个半码点，拼接或码点计数本断言红。
        val body = "一二三四😀五六七八"
        val chunks = ready(SpeechChunkPlanner.plan(body, maxChars = 5)).chunks
        assertEquals(6, chunks[0].sourceEndExclusive)
        assertEquals(6, chunks[1].sourceStart)
        assertEquals("一二三四😀", chunks[0].text)
        assertEquals(5, chunks[0].text.codePointCount(0, chunks[0].text.length))
        assertEquals("五六七八", chunks[1].text)
        assertEquals(body, chunks.joinToString("") { it.text })
    }

    @Test
    fun `续读从句子中部开始首块为部分块并带原句偏移`() {
        // 红点：部分块标志丢失，或原句偏移算错，本断言红。
        val body = "甲。一二三四五六七八九。"
        val result = ready(SpeechChunkPlanner.plan(body, startOffset = 4))
        val first = result.chunks.first()
        assertEquals(4, first.sourceStart)
        assertTrue(first.partial)
        assertEquals(2, first.sentenceOffset)
        assertEquals(false, first.startsSentence)
    }

    @Test
    fun `全部块按序拼接等于原文且区间首尾相接`() {
        // 红点：切块丢字 / 叠字 / 区间脱接，拼接不等于原文，本断言红。
        val body = "断竹续竹，飞土逐肉。逐禽于林，担而归。"
        val chunks = ready(SpeechChunkPlanner.plan(body)).chunks
        assertEquals(body, chunks.joinToString("") { it.text })
        for (index in 0 until chunks.size - 1) {
            assertEquals(chunks[index].sourceEndExclusive, chunks[index + 1].sourceStart)
        }
        assertEquals(0, chunks.first().sourceStart)
        assertEquals(body.length, chunks.last().sourceEndExclusive)
    }

    @Test
    fun `空正文落无正文态`() {
        // 红点：空串被塞默认切块或空集合冒充就绪，本断言红。
        val result = SpeechChunkPlanner.plan("")
        assertTrue(result is SpeechChunkResult.NoBody)
        assertTrue((result as SpeechChunkResult.NoBody).reason.isNotEmpty())
    }

    @Test
    fun `全空白落无正文态`() {
        // 红点：纯空白被当作有效正文切块，本断言红。
        val result = SpeechChunkPlanner.plan("  \n\t ")
        assertTrue(result is SpeechChunkResult.NoBody)
        assertTrue((result as SpeechChunkResult.NoBody).reason.isNotEmpty())
    }

    @Test
    fun `负下标越界钳位留痕`() {
        // 红点：越界下标被静默当作 0，不回原请求值与钳位值，本断言红。
        val body = "甲。乙。"
        val result = SpeechChunkPlanner.plan(body, startOffset = -3)
        assertTrue(result is SpeechChunkResult.OffsetOutOfRange)
        val out = result as SpeechChunkResult.OffsetOutOfRange
        assertEquals(-3, out.requestedOffset)
        assertEquals(0, out.clampedOffset)
        assertTrue(out.reason.isNotEmpty())
    }

    @Test
    fun `超出长度下标越界钳位留痕`() {
        // 红点：超长下标未钳位到文末，或不留痕，本断言红。
        val body = "甲。乙。"
        val result = SpeechChunkPlanner.plan(body, startOffset = body.length + 7)
        assertTrue(result is SpeechChunkResult.OffsetOutOfRange)
        val out = result as SpeechChunkResult.OffsetOutOfRange
        assertEquals(body.length + 7, out.requestedOffset)
        assertEquals(body.length, out.clampedOffset)
    }

    @Test
    fun `切块数超阈值落超量拒绝态`() {
        // 红点：超量后静默截断照算，不回实际块数，本断言红。
        val body = "啊。".repeat(SpeechChunkPlanner.MAX_CHUNKS + 1)
        val result = SpeechChunkPlanner.plan(body)
        assertTrue(result is SpeechChunkResult.TooManyChunks)
        val out = result as SpeechChunkResult.TooManyChunks
        assertEquals(SpeechChunkPlanner.MAX_CHUNKS + 1, out.chunkCount)
        assertTrue(out.reason.isNotEmpty())
    }

    @Test
    fun `上限零与负数落上限非法态`() {
        // 红点：≤ 0 上限被按默认值静默收口，本断言红。
        val body = "一二三四五六。"
        val zero = SpeechChunkPlanner.plan(body, maxChars = 0)
        assertTrue(zero is SpeechChunkResult.InvalidLimit)
        assertEquals(0, (zero as SpeechChunkResult.InvalidLimit).maxChars)
        val neg = SpeechChunkPlanner.plan(body, maxChars = -4)
        assertTrue(neg is SpeechChunkResult.InvalidLimit)
        assertEquals(-4, (neg as SpeechChunkResult.InvalidLimit).maxChars)
    }

    @Test
    fun `同输入两次结果逐字段一致`() {
        // 红点：切块顺序 / 边界 / 偏移受外部状态影响出现两次不一致，本断言红。
        val body = "城阙辅三秦，风烟望五津。与君离别意，同是宦游人。"
        assertEquals(SpeechChunkPlanner.plan(body), SpeechChunkPlanner.plan(body))
    }

    @Test
    fun `续读起点落在句首则非部分块`() {
        // 红点：句首起点被误标为截头部分块，本断言红。
        val body = "甲。乙丙丁。"
        val first = ready(SpeechChunkPlanner.plan(body, startOffset = 2)).chunks.first()
        assertEquals(2, first.sourceStart)
        assertEquals(false, first.partial)
        assertEquals(0, first.sentenceOffset)
        assertTrue(first.startsSentence)
    }

    @Test
    fun `块序号从零单调递增`() {
        // 红点：序号回跳 / 重复 / 不从零起，本断言红。
        val body = "一曰。二曰。三曰。四曰。"
        val chunks = ready(SpeechChunkPlanner.plan(body)).chunks
        assertEquals((0 until chunks.size).toList(), chunks.map { it.seq })
    }

    @Test
    fun `起点落在文末落无正文态`() {
        // 红点：文末起点被产出空 Ready 冒充就绪，本断言红。
        val body = "甲乙丙丁。"
        val result = SpeechChunkPlanner.plan(body, startOffset = body.length)
        assertTrue(result is SpeechChunkResult.NoBody)
        assertTrue((result as SpeechChunkResult.NoBody).reason.isNotEmpty())
    }

    @Test
    fun `续读只返回从起始下标起的块`() {
        // 红点：续读首块起点早于请求下标，本断言红。
        val body = "甲乙丙丁。戊己庚辛。"
        val first = ready(SpeechChunkPlanner.plan(body, startOffset = 5)).chunks.first()
        assertEquals(5, first.sourceStart)
        assertEquals("戊己庚辛。", first.text)
    }
}
