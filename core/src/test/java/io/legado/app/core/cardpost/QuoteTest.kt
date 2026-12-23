package io.legado.app.core.cardpost

import io.legado.app.core.cardpost.quote.QuoteAnchor
import io.legado.app.core.cardpost.quote.QuoteClip
import io.legado.app.core.cardpost.quote.QuoteCutResult
import io.legado.app.core.cardpost.quote.QuoteCutter
import io.legado.app.core.cardpost.quote.QuoteCutterConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QuoteCutter] 引文裁切单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：整段保留、句界落刀、不在句中硬切、引号整对保护、
 * 首尾省略号、上限可调、空片段、非法上限、确定性；每条用例标注「改坏哪条规则会让它红」。
 */
class QuoteTest {

    private fun cut(text: String, maxChars: Int, anchor: QuoteAnchor = QuoteAnchor.HEAD) =
        QuoteCutter.cut(text, QuoteCutterConfig(maxChars = maxChars, anchor = anchor))

    private fun clip(result: QuoteCutResult): QuoteClip =
        (result as QuoteCutResult.Clipped).clip

    @Test
    fun `未超上限整段保留两侧不出省略号`() {
        // 红点：短文被误加省略号或截断，标记与字数断言会红。
        val result = cut("你好。", 10)
        assertTrue(result is QuoteCutResult.Clipped)
        val clip = clip(result)
        assertEquals("你好。", clip.text)
        assertFalse(clip.headEllipsis)
        assertFalse(clip.tailEllipsis)
        assertEquals(3, clip.retainedChars)
        assertEquals(0, clip.droppedChars)
    }

    @Test
    fun `超长按句界裁保留整句尾部出省略号`() {
        // 红点：切点落进句中，或整句被拦腰切，保留文本与句界标记断言会红。
        val result = cut("第一句。第二句。第三句。", 5)
        val clip = clip(result)
        assertEquals("第一句。…", clip.text)
        assertTrue(clip.tailEllipsis)
        assertTrue(clip.cutAtSentenceBoundary)
        assertEquals(4, clip.retainedChars)
        assertEquals(8, clip.droppedChars)
    }

    @Test
    fun `句界累加超上限即停不拼下一句`() {
        // 红点：为凑上限把下一句截半塞进来，保留长度断言会红。
        val clip = clip(cut("第一句。第二句。第三句。", 6))
        assertEquals("第一句。", clip.text.trimEnd('…'))
        assertEquals(4, clip.retainedChars)
    }

    @Test
    fun `上限放宽可保留两句`() {
        // 红点：句界累加漏句或重复句，保留长度断言会红。
        val clip = clip(cut("第一句。第二句。第三句。", 8))
        assertEquals(8, clip.retainedChars)
        assertEquals("第一句。第二句。", clip.text.trimEnd('…'))
    }

    @Test
    fun `切点落在引号对内整对回退不留半开引号`() {
        // 红点：回退规则失效，片段残留开引号「，引号完整性断言会红。
        val text = "他说「一二三四五六七八九」收尾。"
        val clip = clip(cut(text, 7))
        assertEquals("他说", clip.text.trimEnd('…'))
        assertFalse(clip.text.contains("「"))
        assertFalse(clip.text.contains("」"))
    }

    @Test
    fun `首句即超上限硬切兜底标记非句界`() {
        // 红点：硬切被误标为句界裁切，回退规则判读会红。
        val clip = clip(cut("无标点长文甲乙丙丁戊己庚", 4))
        assertFalse(clip.cutAtSentenceBoundary)
        assertEquals(4, clip.retainedChars)
    }

    @Test
    fun `上限可调保留字数随上限变化`() {
        // 红点：上限参数被忽略，两次裁切结果一致，字数断言会红。
        val small = clip(cut("甲乙丙丁戊己庚辛壬癸", 3))
        val large = clip(cut("甲乙丙丁戊己庚辛壬癸", 7))
        assertEquals(3, small.retainedChars)
        assertTrue(large.retainedChars > small.retainedChars)
    }

    @Test
    fun `空文本返回空片段两侧无省略号`() {
        // 红点：空串被兜底抛异常或加省略号，片段断言会红。
        val clip = clip(cut("", 5))
        assertEquals("", clip.text)
        assertEquals(0, clip.retainedChars)
        assertFalse(clip.headEllipsis)
        assertFalse(clip.tailEllipsis)
    }

    @Test
    fun `尾锚点保留末段首部出省略号`() {
        // 红点：尾锚点仍从头裁，或首省略号缺失，锚点方向断言会红。
        val clip = clip(cut("甲。乙。丙。", 4, QuoteAnchor.TAIL))
        assertTrue(clip.headEllipsis)
        assertFalse(clip.tailEllipsis)
        assertEquals("乙。丙。", clip.text.removePrefix("…"))
    }

    @Test
    fun `未闭合开引号不产区间不误伤`() {
        // 红点：半开引号被当成成对区间回退掉整段，保留字数断言会红。
        val clip = clip(cut("他说「未闭合的长文内容", 5))
        assertEquals(5, clip.retainedChars)
    }

    @Test
    fun `上限非正走数据不足分支`() {
        // 红点：零上限被兜底成默认上限裁切，分支断言会红。
        val result = cut("正文", 0)
        assertTrue(result is QuoteCutResult.InsufficientData)
    }

    @Test
    fun `同输入两次裁切逐位一致确定性可复现`() {
        // 红点：裁切混入随机抖动导致两次结果发散，相等断言会红。
        val first = cut("第一句。第二句。", 5)
        val second = cut("第一句。第二句。", 5)
        assertEquals(first, second)
    }
}
