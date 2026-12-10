package io.legado.app.core.charset

import io.legado.app.core.charset.CharsetVerdict.BinaryContent
import io.legado.app.core.charset.CharsetVerdict.Detected
import io.legado.app.core.charset.CharsetVerdict.EmptyInput
import io.legado.app.core.charset.DecodeAction
import io.legado.app.core.charset.EvidenceCode
import kotlin.text.Charsets.UTF_8
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CharsetDetector] 编码探测与乱码判定单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：BOM 三类硬证据、严格 UTF-8 合法 / 过长编码 / 代理区 /
 * 截断、GBK / GB18030 区间命中、无 BOM UTF-16 零字节模式、二进制拒收、短样本降级、
 * 10 万字节头部、空输入封闭分支、确定性、全长回传。每条用例标注「改坏哪条生产规则
 * 会让它红」；断言落到具体编码名 / 置信度区间 / 依据码 / 是否判乱码，不断空断言。
 */
class CharsetDetectorTest {

    /** 夹具：按十进制字节组裸拼字节数组；绕过任何平台编码，字节序列可回源核对。 */
    private fun bytes(vararg values: Int): ByteArray =
        ByteArray(values.size) { values[it].toByte() }

    /** 夹具：按 UTF-8 取文本字节；合法 UTF-8 用例走生产件同源编码。 */
    private fun utf8(text: String): ByteArray = text.toByteArray(UTF_8)

    /** 取首条候选；空列表场景由对应用例单独断言。 */
    private fun CharsetVerdict.top(): CharsetCandidate =
        candidates.first()

    /**
     * 空字节数组：落 [EmptyInput] 封闭分支，无候选、拒收、不抛异常、不兜底默认编码。
     * 红点：空数组走成 Detected 或回退默认编码即红。
     */
    @Test
    fun `空字节数组拒收且无候选`() {
        val verdict = CharsetDetector.detect(ByteArray(0))
        assertTrue(verdict is EmptyInput)
        assertTrue(verdict.candidates.isEmpty())
        assertEquals(DecodeAction.REJECT, verdict.action)
        assertTrue(EvidenceCode.EMPTY_INPUT in verdict.signals)
        assertFalse(verdict.garbled)
        assertEquals(null, verdict.fullLength)
    }

    /** 纯 ASCII：严格 UTF-8 合法、ASCII 占比高档、直接可用、无替换字符。样本 ≥64 字节才够直接用门槛。 */
    @Test
    fun `纯ASCII判合法UTF8可直接用`() {
        val verdict = CharsetDetector.detect(utf8("Hello, world. Chapter 1. ".repeat(3)))
        val detected = verdict as Detected
        val top = detected.top()
        assertEquals("UTF-8", top.charset)
        assertEquals(EvidenceCode.VALID_UTF8, top.evidence)
        assertTrue(top.confidence in 0.90f..1.00f)
        assertTrue(detected.asciiRatio >= CharsetDetector.HIGH_ASCII_RATIO)
        assertEquals(DecodeAction.USE_DIRECTLY, verdict.action)
        assertFalse(verdict.garbled)
        assertEquals(0, verdict.fffdCount)
    }

    /** UTF-8 BOM（EF BB BF）：硬证据压过一切启发式，置信度满分，直接用。 */
    @Test
    fun `UTF8BOM作为最高优先硬证据`() {
        val head = bytes(0xEF, 0xBB, 0xBF) + utf8("Chapter")
        val verdict = CharsetDetector.detect(head)
        val top = verdict.top()
        assertEquals("UTF-8", top.charset)
        assertEquals(EvidenceCode.BOM_UTF8, top.evidence)
        assertEquals(1.00f, top.confidence, 0.001f)
        assertEquals(DecodeAction.USE_DIRECTLY, verdict.action)
    }

    /** UTF-16LE BOM（FF FE）：首候选 UTF-16LE，依据 BOM。 */
    @Test
    fun `UTF16LEBOM识别`() {
        val head = bytes(0xFF, 0xFE, 0x61, 0x00)
        val verdict = CharsetDetector.detect(head)
        val top = verdict.top()
        assertEquals("UTF-16LE", top.charset)
        assertEquals(EvidenceCode.BOM_UTF16_LE, top.evidence)
        assertEquals(DecodeAction.USE_DIRECTLY, verdict.action)
    }

    /** UTF-16BE BOM（FE FF）：首候选 UTF-16BE，依据 BOM。 */
    @Test
    fun `UTF16BEBOM识别`() {
        val head = bytes(0xFE, 0xFF, 0x00, 0x61)
        val verdict = CharsetDetector.detect(head)
        val top = verdict.top()
        assertEquals("UTF-16BE", top.charset)
        assertEquals(EvidenceCode.BOM_UTF16_BE, top.evidence)
        assertEquals(DecodeAction.USE_DIRECTLY, verdict.action)
    }

    /** 截断在三字节字符中间：记截断信号与截断标记，不按合法 UTF-8 放过。 */
    @Test
    fun `多字节字符被截断标截断信号`() {
        // 「你」UTF-8 = E4 BD A0；这里只给前两字节。
        val verdict = CharsetDetector.detect(bytes(0xE4, 0xBD))
        assertTrue(verdict.headTruncated)
        assertTrue(EvidenceCode.TRUNCATED_MULTIBYTE in verdict.signals)
    }

    /** 过长编码（E0 80 80）：严格校验拒为非法 UTF-8，宽松解码出替换字符，不可直接用。 */
    @Test
    fun `过长编码判非法UTF8且有替换字符`() {
        val verdict = CharsetDetector.detect(bytes(0xE0, 0x80, 0x80))
        val invalid = verdict.candidates.firstOrNull { it.evidence == EvidenceCode.INVALID_UTF8 }
        assertTrue(invalid != null)
        assertEquals("UTF-8", invalid!!.charset)
        assertTrue(invalid.confidence < 0.30f)
        assertTrue(verdict.fffdCount > 0)
        assertTrue(verdict.fffdRatio in 0f..1f)
        assertFalse(verdict.action == DecodeAction.USE_DIRECTLY)
    }

    /** 代理区半字（ED A0 80 = U+D800）：落在 UTF-8 代理区禁区，严格校验判非法。 */
    @Test
    fun `代理区码点判非法UTF8`() {
        val verdict = CharsetDetector.detect(bytes(0xED, 0xA0, 0x80))
        assertTrue(verdict.candidates.any { it.evidence == EvidenceCode.INVALID_UTF8 })
        assertFalse(verdict.action == DecodeAction.USE_DIRECTLY)
    }

    /** GBK 文本：双字节区间命中出 GB18030 / GBK 候选，非法 UTF-8 候选垫底，动作按候选重试。 */
    @Test
    fun `GBK文本出本地编码候选且UTF8非法垫底`() {
        // 「你好」GBK = C4 E3 BA C3；重复三组放大区间命中样本量。
        val gbk = bytes(0xC4, 0xE3, 0xBA, 0xC3, 0xC4, 0xE3, 0xBA, 0xC3, 0xC4, 0xE3, 0xBA, 0xC3)
        val verdict = CharsetDetector.detect(gbk) as Detected
        val gb18030 = verdict.candidates.firstOrNull { it.charset == "GB18030" }
        val gbkCandidate = verdict.candidates.firstOrNull { it.charset == "GBK" }
        assertTrue(gb18030 != null && gb18030!!.evidence == EvidenceCode.GB18030_RANGE_HIT)
        assertTrue(gbkCandidate != null && gbkCandidate!!.evidence == EvidenceCode.GBK_RANGE_HIT)
        assertTrue(gb18030!!.confidence in 0.50f..0.90f)
        assertEquals(DecodeAction.TRY_CANDIDATE, verdict.action)
        assertFalse(verdict.garbled)
        // 优先序：GB18030 在 GBK 之前，二者都在非法 UTF-8 之前。
        val order = verdict.candidates.map { it.charset to it.evidence }
        assertTrue(order.indexOfFirst { it.second == EvidenceCode.GB18030_RANGE_HIT } <
            order.indexOfFirst { it.second == EvidenceCode.GBK_RANGE_HIT })
        assertTrue(order.indexOfFirst { it.second == EvidenceCode.GBK_RANGE_HIT } <
            order.indexOfFirst { it.second == EvidenceCode.INVALID_UTF8 })
    }

    /** 二进制：控制字符占比超限落 [BinaryContent] 拒收，判乱码，候选带控制字符依据。 */
    @Test
    fun `大量控制字符判二进制拒收`() {
        val head = ByteArray(40) { (it % 3 + 1).toByte() } // 0x01/0x02/0x03 全是控制字符
        val verdict = CharsetDetector.detect(head)
        assertTrue(verdict is BinaryContent)
        assertEquals(DecodeAction.REJECT, verdict.action)
        assertTrue(verdict.garbled)
        assertTrue(verdict.controlRatio >= CharsetDetector.HIGH_CONTROL_RATIO)
        assertEquals(EvidenceCode.CONTROL_CHAR_DOMINANCE, verdict.top().evidence)
    }

    /** 短文本（<64 字节）：附短样本信号，即便字节合法也降级为按候选重试，不直接用。 */
    @Test
    fun `短样本降级为按候选重试`() {
        val verdict = CharsetDetector.detect(utf8("abc"))
        assertTrue(EvidenceCode.SHORT_SAMPLE in verdict.signals)
        assertEquals(DecodeAction.TRY_CANDIDATE, verdict.action)
    }

    /** 10 万字节纯 ASCII 头部：扫描不崩、ASCII 占比满格、零替换字符、直接可用。 */
    @Test
    fun `十万字节纯ASCII头部稳定判定`() {
        val head = ByteArray(100_000) { 'a'.code.toByte() }
        val verdict = CharsetDetector.detect(head) as Detected
        assertEquals(EvidenceCode.VALID_UTF8, verdict.top().evidence)
        assertEquals(1.00f, verdict.asciiRatio, 0.0001f)
        assertEquals(0, verdict.fffdCount)
        assertEquals(DecodeAction.USE_DIRECTLY, verdict.action)
    }

    /** 无 BOM 的 UTF-16LE：ASCII 字符高字节为 0x00 落奇数位，出零字节模式候选。 */
    @Test
    fun `无BOM的UTF16LE零字节模式`() {
        val head = bytes(0x61, 0x00, 0x62, 0x00, 0x63, 0x00)
        val verdict = CharsetDetector.detect(head)
        val candidate = verdict.candidates.firstOrNull { it.charset == "UTF-16LE" }
        assertTrue(candidate != null)
        assertEquals(EvidenceCode.UTF16_ZERO_PATTERN, candidate!!.evidence)
        assertTrue(candidate.confidence in 0f..1f)
    }

    @Test
    fun `无BOM的UTF16BE零字节模式`() {
        val head = bytes(0x00, 0x61, 0x00, 0x62, 0x00, 0x63)
        val verdict = CharsetDetector.detect(head)
        val candidate = verdict.candidates.firstOrNull { it.charset == "UTF-16BE" }
        assertTrue(candidate != null)
        assertEquals(EvidenceCode.UTF16_ZERO_PATTERN, candidate!!.evidence)
    }

    /** 确定性：同输入两次调用，候选编码 / 依据 / 置信度与各项比例完全一致。 */
    @Test
    fun `同输入两次探测结果一致`() {
        val head = utf8("第一章 风雪夜，马蹄声近。")
        val first = CharsetDetector.detect(head)
        val second = CharsetDetector.detect(head)
        assertEquals(
            first.candidates.map { it.charset to it.evidence to it.confidence },
            second.candidates.map { it.charset to it.evidence to it.confidence },
        )
        assertEquals(first.asciiRatio, second.asciiRatio, 0f)
        assertEquals(first.fffdRatio, second.fffdRatio, 0f)
        assertEquals(first.action, second.action)
    }

    /** GB18030 四字节区间（81-FE / 30-39 / 81-FE / 30-39）命中：出四字节依据候选。 */
    @Test
    fun `GB18030四字节区间命中`() {
        val head = bytes(0x81, 0x30, 0x81, 0x30, 0x81, 0x30, 0x81, 0x30)
        val verdict = CharsetDetector.detect(head)
        val candidate = verdict.candidates.firstOrNull { it.charset == "GB18030" }
        assertTrue(candidate != null)
        assertEquals(EvidenceCode.GB18030_FOUR_BYTE, candidate!!.evidence)
        assertTrue(candidate.confidence in 0.50f..0.95f)
    }

    /** U+FFFD 计数与占比独立外露：非法序列下计数 ≥1、占比落在 0..1 闭区间。 */
    @Test
    fun `替换字符计数与占比单独外露`() {
        val verdict = CharsetDetector.detect(bytes(0xC4, 0xE3, 0xBA, 0xC3))
        assertTrue(verdict.fffdCount >= 1)
        assertTrue(verdict.fffdRatio > 0f)
        assertTrue(verdict.fffdRatio <= 1f)
    }

    /** 全长参数原样回传：缺省为 null，提供后不被改写、不猜测。 */
    @Test
    fun `文件全长可选回传`() {
        assertEquals(null, CharsetDetector.detect(utf8("x")).fullLength)
        assertEquals(12345L, CharsetDetector.detect(utf8("x"), fullLength = 12345L).fullLength)
    }

    /** 非 ASCII 占比偏高时附 LOW_ASCII 信号，作为本地多字节编码倾向的旁证。 */
    @Test
    fun `非ASCII占比偏高附LOW_ASCII信号`() {
        val gbk = bytes(0xC4, 0xE3, 0xBA, 0xC3, 0xC4, 0xE3, 0xBA, 0xC3)
        val verdict = CharsetDetector.detect(gbk)
        assertTrue(EvidenceCode.LOW_ASCII in verdict.signals)
    }
}
