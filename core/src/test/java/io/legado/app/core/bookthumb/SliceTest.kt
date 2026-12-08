package io.legado.app.core.bookthumb

import io.legado.app.core.bookthumb.slice.BookthumbSlice
import io.legado.app.core.bookthumb.slice.SliceResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BookthumbSlice] 切片纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：空全文落 EmptySource；窗口 ≤0 落 InvalidWindow；
 * 锚点居中开窗；贴章首 / 贴章尾；窗口宽于全文整段返回；越界百分比钳位并留痕；
 * 单字符文本退化；同输入两次一致。每条用例标注「改坏哪条生产规则会让它红」。
 */
class SliceTest {

    /** 固定全长全文，便于逐下标核对窗口区间。 */
    private val full = "一二三四五六七八九十"

    /** 从 Decided 结论取窗口；非 Decided 分支直接断言失败。 */
    private fun windowOf(result: SliceResult) = (result as SliceResult.Decided).window

    @Test
    fun `空全文返回 EmptySource 不出窗口`() {
        // 红点：空串被当成正常切片出零长度窗口，本用例类型断言会红。
        val result = BookthumbSlice.slice("", 50.0, 4)
        assertTrue(result is SliceResult.EmptySource)
    }

    @Test
    fun `窗口字符数非正返回 InvalidWindow`() {
        // 红点：非正窗口被静默取默认长度兜底，本用例类型断言会红。
        val result = BookthumbSlice.slice(full, 50.0, 0)
        assertTrue(result is SliceResult.InvalidWindow)
    }

    @Test
    fun `居中窗口取锚点两侧定长区间`() {
        // 红点：窗口中心偏移或区间左右界记错，本用例子串与下标断言会红。
        val result = BookthumbSlice.slice(full, 50.0, 4)
        val window = windowOf(result)
        // 锚点：50%×(10-1)=4.5，Math.round 四舍五入落 charIndex=5（AnchorLocator:29）；
        // half=2，start=5-2=3、end=7（WindowPlanner:27），子串下标 3..6 为「四五六七」。
        assertEquals("四五六七", window.text)
        assertEquals(3, window.start)
        assertEquals(7, window.end)
        assertFalse(window.headSnapped)
        assertFalse(window.tailSnapped)
    }

    @Test
    fun `进度 0 窗口贴章首`() {
        // 红点：贴首判定丢失，或窗口左界未钳到 0，本用例子串与贴边断言会红。
        val result = BookthumbSlice.slice(full, 0.0, 4)
        val window = windowOf(result)
        assertEquals("一二三四", window.text)
        assertTrue(window.headSnapped)
        assertFalse(window.tailSnapped)
    }

    @Test
    fun `进度 100 窗口贴章尾`() {
        // 红点：贴尾判定丢失，或窗口右界未钳到全文长度，本用例子串与贴边断言会红。
        val result = BookthumbSlice.slice(full, 100.0, 4)
        val window = windowOf(result)
        assertEquals("七八九十", window.text)
        assertTrue(window.tailSnapped)
        assertFalse(window.headSnapped)
    }

    @Test
    fun `窗口宽于全文整段返回两端贴边`() {
        // 红点：宽窗口被截成定长而不是整段全文，本用例子串与双贴边断言会红。
        val result = BookthumbSlice.slice(full, 50.0, 20)
        val window = windowOf(result)
        assertEquals(full, window.text)
        assertTrue(window.headSnapped)
        assertTrue(window.tailSnapped)
    }

    @Test
    fun `负百分比钳到 0 并留痕 clamped`() {
        // 红点：负百分比未钳位或未留痕，本用例标记与锚点断言会红。
        val result = BookthumbSlice.slice(full, -5.0, 4)
        val decided = result as SliceResult.Decided
        assertTrue(decided.anchor.percentClamped)
        assertEquals(0.0, decided.anchor.percent, 1e-12)
        assertEquals(0, decided.anchor.charIndex)
    }

    @Test
    fun `超 100 百分比钳到 100 锚点落末位`() {
        // 红点：超界百分比未钳位，锚点下标算出负或越界，本用例断言会红。
        val result = BookthumbSlice.slice(full, 150.0, 4)
        val decided = result as SliceResult.Decided
        assertTrue(decided.anchor.percentClamped)
        assertEquals(100.0, decided.anchor.percent, 1e-12)
        assertEquals(9, decided.anchor.charIndex)
    }

    @Test
    fun `单字符文本窗口退化为整段`() {
        // 红点：长度 1 时区间端点按 -1 参与乘法出现除零或越界，本用例断言会红。
        val result = BookthumbSlice.slice("甲", 50.0, 3)
        val window = windowOf(result)
        assertEquals("甲", window.text)
        assertEquals(0, window.start)
        assertEquals(1, window.end)
    }

    @Test
    fun `锚点下标随比例线性落在区间内`() {
        // 红点：比例乘法漏乘长度 -1，锚点下标恒定或跳变，本用例断言会红。
        val result = BookthumbSlice.slice(full, 25.0, 4)
        val decided = result as SliceResult.Decided
        assertEquals(2, decided.anchor.charIndex)
    }

    @Test
    fun `同输入两次结论逐字段一致`() {
        // 红点：定位 / 开窗依赖不稳定源，两次结论不等，本用例相等断言会红。
        val first = BookthumbSlice.slice(full, 33.0, 5)
        val second = BookthumbSlice.slice(full, 33.0, 5)
        assertEquals(windowOf(first), windowOf(second))
        assertEquals((first as SliceResult.Decided).anchor, (second as SliceResult.Decided).anchor)
    }

    @Test
    fun `窗口子串与全文对应区间逐字一致`() {
        // 红点：子串与区间脱节（start/end 对不上 text），本用例回源断言会红。
        val result = BookthumbSlice.slice(full, 70.0, 3)
        val window = windowOf(result)
        assertEquals(full.substring(window.start, window.end), window.text)
    }
}
