package io.legado.app.core.a2.enc64

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * enc64 三件（Base642 / Base322 / PaddingCheck2 + Enc64Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：Base64 标准与 URL 安全变体固定向量对齐 RFC 4648 同口径；
 * Base32 固定向量对齐 RFC 4648；填充校验按长度模数与填充个数回执；
 * 非法字符 / 填充残缺标 INVALID 且回执空字节；空输入标 ASSUMED。
 */
class Enc64Test {

    private fun bytes(s: String): ByteArray = s.toByteArray(Charsets.UTF_8)

    // —— 正例：Base64 编码 ——

    /** 推定：空字节串编码回执空串、解码回执空字节，均标 ASSUMED；空记录器快照即 Empty 基线。 */
    @Test
    fun b64EmptyAssumed() {
        val enc = Base642.encode(ByteArray(0), EncVariant2.STANDARD)
        val dec = Base642.decode("", EncVariant2.STANDARD)
        assertEquals(EncMark2.ASSUMED, enc.mark)
        assertEquals("", enc.text)
        assertEquals(EncMark2.ASSUMED, dec.mark)
        assertArrayEquals(ByteArray(0), dec.bytes)
        assertEquals(Enc64Stats2.Empty, Enc64Stats2Recorder().snapshot())
    }

    /** 正例：Base64("f") = "Zg=="。 */
    @Test
    fun b64EncodeF() {
        val recorder = Enc64Stats2Recorder()
        val r = Base642.encode(bytes("f"), EncVariant2.STANDARD)
        recorder.recordB64(r.mark)
        assertEquals(EncMark2.PLAIN, r.mark)
        assertEquals("Zg==", r.text)
        assertEquals(1, recorder.snapshot().b64Ops)
    }

    /** 正例：Base64("fo") = "Zm8="。 */
    @Test
    fun b64EncodeFo() {
        val r = Base642.encode(bytes("fo"), EncVariant2.STANDARD)
        assertEquals(EncMark2.PLAIN, r.mark)
        assertEquals("Zm8=", r.text)
    }

    /** 正例：Base64("foo") = "Zm9v"。 */
    @Test
    fun b64EncodeFoo() {
        val r = Base642.encode(bytes("foo"), EncVariant2.STANDARD)
        assertEquals(EncMark2.PLAIN, r.mark)
        assertEquals("Zm9v", r.text)
    }

    /** 正例：Base64("foobar") = "Zm9vYmFy"。 */
    @Test
    fun b64EncodeFoobar() {
        val r = Base642.encode(bytes("foobar"), EncVariant2.STANDARD)
        assertEquals(EncMark2.PLAIN, r.mark)
        assertEquals("Zm9vYmFy", r.text)
    }

    /** 正例：标准变体下 ">>>" = "Pj4+"（含 '+'）。 */
    @Test
    fun b64StandardAngle() {
        val r = Base642.encode(bytes(">>>"), EncVariant2.STANDARD)
        assertEquals(EncMark2.PLAIN, r.mark)
        assertEquals("Pj4+", r.text)
    }

    /** 正例：URL 安全变体下 ">>>" = "Pj4-"（'+' 替换为 '-'）。 */
    @Test
    fun b64UrlSafeAngle() {
        val r = Base642.encode(bytes(">>>"), EncVariant2.URL_SAFE)
        assertEquals(EncMark2.PLAIN, r.mark)
        assertEquals("Pj4-", r.text)
    }

    // —— 正例：Base64 解码 ——

    /** 正例：解码 "Zm9v" 还原 "foo" 三字节。 */
    @Test
    fun b64DecodeFoo() {
        val r = Base642.decode("Zm9v", EncVariant2.STANDARD)
        assertEquals(EncMark2.PLAIN, r.mark)
        assertArrayEquals(bytes("foo"), r.bytes)
    }

    /** 正例：URL 安全变体解码 "Pj4-" 还原 ">>>" 三字节。 */
    @Test
    fun b64DecodeUrlSafeAngle() {
        val r = Base642.decode("Pj4-", EncVariant2.URL_SAFE)
        assertEquals(EncMark2.PLAIN, r.mark)
        assertArrayEquals(bytes(">>>"), r.bytes)
    }

    // —— 正例：Base32 ——

    /** 正例：Base32("f") = "MY======"。 */
    @Test
    fun b32EncodeF() {
        val recorder = Enc64Stats2Recorder()
        val r = Base322.encode(bytes("f"))
        recorder.recordB32(r.mark)
        assertEquals(EncMark2.PLAIN, r.mark)
        assertEquals("MY======", r.text)
        assertEquals(1, recorder.snapshot().b32Ops)
    }

    /** 正例：Base32("foobar") = "MZXW6YTBOI======"。 */
    @Test
    fun b32EncodeFoobar() {
        val r = Base322.encode(bytes("foobar"))
        assertEquals(EncMark2.PLAIN, r.mark)
        assertEquals("MZXW6YTBOI======", r.text)
    }

    /** 正例：解码 "MZXW6YTB" 还原 "fooba" 五字节。 */
    @Test
    fun b32DecodeFooba() {
        val r = Base322.decode("MZXW6YTB")
        assertEquals(EncMark2.PLAIN, r.mark)
        assertArrayEquals(bytes("fooba"), r.bytes)
    }

    // —— 填充校验 / 非法 ——

    /** 边界："Zg==" 填充合法 PLAIN；"A===" 三个填充符判 INVALID。 */
    @Test
    fun padCheckBase64() {
        val recorder = Enc64Stats2Recorder()
        val ok = PaddingCheck2.base64("Zg==")
        recorder.recordPad(ok)
        assertEquals(EncMark2.PLAIN, ok)
        val bad = PaddingCheck2.base64("A===")
        recorder.recordPad(bad)
        assertEquals(EncMark2.INVALID, bad)
        assertEquals(1, recorder.snapshot().invalidCount)
    }

    /** 非法："Zm9!" 含字母表外字符 '!'，解码回执空字节并标 INVALID。 */
    @Test
    fun b64DecodeIllegalChar() {
        val r = Base642.decode("Zm9!", EncVariant2.STANDARD)
        assertEquals(EncMark2.INVALID, r.mark)
        assertArrayEquals(ByteArray(0), r.bytes)
    }

    /** 边界："MZXW6===" Base32 填充合法 PLAIN；"MZXW" 长度非 8 倍数判 INVALID。 */
    @Test
    fun padCheckBase32() {
        val recorder = Enc64Stats2Recorder()
        val ok = PaddingCheck2.base32("MZXW6===")
        recorder.recordPad(ok)
        assertEquals(EncMark2.PLAIN, ok)
        val bad = PaddingCheck2.base32("MZXW")
        recorder.recordPad(bad)
        assertEquals(EncMark2.INVALID, bad)
        assertEquals(1, recorder.snapshot().padOps)
    }
}
