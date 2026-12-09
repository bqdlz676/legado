package io.legado.app.core.privacyveil.mask

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [Masker] 遮蔽串构造与替换单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：空白源串、纯空白遮蔽串、零长 / 越界区间显式分流；码点口径替换，
 * 全角字与代理对不被截断；多段乱序 / 重叠归并、越界钳制、头尾重叠整串遮蔽逐条覆盖；
 * 时间入参传入，测试内不读系统钟。每条用例标注「改坏哪条生产规则会让它红」。
 */
class MaskerTest {

    private val atMs = 5_000L

    @Test
    fun `中段遮蔽头尾原样保留`() {
        // 红点：头尾取错区间，或遮蔽长度算成整串。
        val result = Masker.maskHeadTail("LegadoReader", keepHead = 3, keepTail = 2, token = "*", atMs)
        assertTrue(result is MaskResult.Masked)
        val masked = result as MaskResult.Masked
        assertEquals("Leg*******er", masked.output)
        assertEquals(7, masked.maskedCodePoints)
        assertEquals(atMs, masked.atMs)
    }

    @Test
    fun `全角代理对按码点替换不截断`() {
        // 红点：按 char 切分把代理对 𠀀 拦腰截断，或输出码点数变少 / 出现半截乱码。
        val raw = "汉A𠀀B字"
        assertEquals(5, raw.codePointArray().size)
        val result = Masker.maskSpans(raw, listOf(MaskSpan(1, 4)), token = "·", atMs)
        val masked = result as MaskResult.Masked
        assertEquals(5, masked.output.codePointArray().size)
        assertEquals("汉···字", masked.output)
        assertEquals(3, masked.maskedCodePoints)
    }

    @Test
    fun `空遮蔽串退化为定长圆点`() {
        // 红点：空串走进拼接分支产出空遮蔽段，或退化成非圆点占位。
        val result = Masker.maskHeadTail("LegadoReader", keepHead = 3, keepTail = 2, token = "", atMs)
        val masked = result as MaskResult.Masked
        assertEquals("Leg•••••••er", masked.output)
    }

    @Test
    fun `多段乱序重叠归并后替换`() {
        // 红点：乱序未排序导致区间错位；重叠段重复铺遮蔽串。
        val result = Masker.maskSpans(
            "abcdefgh",
            listOf(MaskSpan(5, 7), MaskSpan(1, 3), MaskSpan(2, 4)),
            token = "*",
            atMs,
        )
        val masked = result as MaskResult.Masked
        assertEquals("a***e**h", masked.output)
        assertEquals(5, masked.maskedCodePoints)
        assertEquals(listOf(MaskSpan(1, 4), MaskSpan(5, 7)), masked.spans)
    }

    @Test
    fun `越界区间钳制到有效范围`() {
        // 红点：越界下标直接 substring 越界抛异常，或未钳制保留界外码点。
        val result = Masker.maskSpans(
            "abcdefgh",
            listOf(MaskSpan(-2, 2), MaskSpan(6, 20)),
            token = "*",
            atMs,
        )
        val masked = result as MaskResult.Masked
        assertEquals("**cdef**", masked.output)
        assertEquals(2, masked.clampedSpans)
        assertEquals(listOf(MaskSpan(0, 2), MaskSpan(6, 8)), masked.spans)
    }

    @Test
    fun `头尾重叠整串遮蔽不越界`() {
        // 红点：head+tail 超长度仍按区间切分，尾部截取位置越界或遮蔽段算成负值。
        val result = Masker.maskHeadTail("abcdefgh", keepHead = 4, keepTail = 4, token = "#", atMs)
        val masked = result as MaskResult.Masked
        assertEquals("########", masked.output)
        assertEquals(8, masked.maskedCodePoints)
    }

    @Test
    fun `空串分流 SourceBlank`() {
        // 红点：空串走进遮蔽分支产出空展示串，上层无因可溯。
        val result = Masker.maskSpans("", listOf(MaskSpan(0, 1)), token = "*", atMs)
        assertTrue(result is MaskResult.SourceBlank)
        assertTrue((result as MaskResult.SourceBlank).reason.isNotBlank())
    }

    @Test
    fun `全空白串分流 SourceBlank`() {
        // 红点：纯空白串被当成正常原文做遮蔽。
        val result = Masker.maskHeadTail("   ", keepHead = 1, keepTail = 1, token = "*", atMs)
        assertTrue(result is MaskResult.SourceBlank)
        assertTrue((result as MaskResult.SourceBlank).reason.isNotBlank())
    }

    @Test
    fun `纯空白遮蔽串分流 TokenInvalid`() {
        // 红点：空格遮蔽串混进结果，遮蔽串与原文无法区分。
        val result = Masker.maskHeadTail("LegadoReader", keepHead = 3, keepTail = 2, token = "   ", atMs)
        assertTrue(result is MaskResult.TokenInvalid)
        assertTrue((result as MaskResult.TokenInvalid).reason.isNotBlank())
    }

    @Test
    fun `整体越界区间分流 SpanInvalid`() {
        // 红点：整体落在串外的区间未拦截，归一后仍误判为可遮蔽。
        val result = Masker.maskSpans("abcd", listOf(MaskSpan(9, 12)), token = "*", atMs)
        assertTrue(result is MaskResult.SpanInvalid)
        assertTrue((result as MaskResult.SpanInvalid).reason.isNotBlank())
    }

    @Test
    fun `空区间列表分流 SpanInvalid`() {
        // 红点：空表走进装配分支，遮蔽集合为空却返回正常态。
        val result = Masker.maskSpans("abcd", emptyList(), token = "*", atMs)
        assertTrue(result is MaskResult.SpanInvalid)
        assertTrue((result as MaskResult.SpanInvalid).reason.isNotBlank())
    }

    @Test
    fun `负保留量分流 SpanInvalid`() {
        // 红点：负 head 未拦截，区间方向反转。
        val result = Masker.maskHeadTail("abcd", keepHead = -1, keepTail = 2, token = "*", atMs)
        assertTrue(result is MaskResult.SpanInvalid)
        assertTrue((result as MaskResult.SpanInvalid).reason.isNotBlank())
    }

    @Test
    fun `极端值头尾全不保留整串遮蔽`() {
        // 红点：0/0 边界漏留头尾判断，产出非整串遮蔽。
        val result = Masker.maskHeadTail("abcd", keepHead = 0, keepTail = 0, token = "*", atMs)
        val masked = result as MaskResult.Masked
        assertEquals("****", masked.output)
        assertEquals(4, masked.maskedCodePoints)
    }

    @Test
    fun `同输入两次调用逐字一致`() {
        // 红点：区间归一或拼接含不确定遍历，两次输出不等。
        val first = Masker.maskSpans("abcdefgh", listOf(MaskSpan(5, 7), MaskSpan(1, 3)), token = "*", atMs)
        val second = Masker.maskSpans("abcdefgh", listOf(MaskSpan(5, 7), MaskSpan(1, 3)), token = "*", atMs)
        assertEquals(first, second)
    }
}
