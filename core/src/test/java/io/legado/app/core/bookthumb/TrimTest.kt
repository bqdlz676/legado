package io.legado.app.core.bookthumb

import io.legado.app.core.bookthumb.trim.BookthumbTrim
import io.legado.app.core.bookthumb.trim.TrimQuoteState
import io.legado.app.core.bookthumb.trim.TrimResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BookthumbTrim] 裁切纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：空原文落 EmptySource；先裁空白再裁标点；成对引号
 * 整体保留、内侧标点照裁；孤立引号裁掉留痕；全裁空回退原句；同输入两次一致。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class TrimTest {

    /** 从 Trimmed 结论取结果；非 Trimmed 分支直接断言失败。 */
    private fun outcomeOf(result: TrimResult) = (result as TrimResult.Trimmed).outcome

    @Test
    fun `空原文返回 EmptySource 不出成品`() {
        // 红点：空串被当成正常裁切出空成品，本用例类型断言会红。
        val result = BookthumbTrim.trim("")
        assertTrue(result is TrimResult.EmptySource)
    }

    @Test
    fun `首尾半角空白被裁掉并计数`() {
        // 红点：空白未裁或计数错位，本用例成品与计数断言会红。
        val outcome = outcomeOf(BookthumbTrim.trim("  你好  "))
        assertEquals("你好", outcome.text)
        assertEquals(2, outcome.leadingStripped)
        assertEquals(2, outcome.trailingStripped)
    }

    @Test
    fun `首尾句读标点被裁掉`() {
        // 红点：首尾标点残留，或标点计数漏记，本用例成品与计数断言会红。
        val outcome = outcomeOf(BookthumbTrim.trim("……春江水暖。"))
        assertEquals("春江水暖", outcome.text)
        assertEquals(2, outcome.leadingStripped)
        assertEquals(1, outcome.trailingStripped)
    }

    @Test
    fun `成对引号整体保留在缩略首尾`() {
        // 红点：成对引号被当标点裁掉，或状态记错，本用例成品与状态断言会红。
        val outcome = outcomeOf(BookthumbTrim.trim("「东风拂面」"))
        assertEquals("「东风拂面」", outcome.text)
        assertEquals(TrimQuoteState.PAIRED_KEPT, outcome.quoteState)
        assertFalse(outcome.fallback)
    }

    @Test
    fun `成对引号内侧标点照常裁切`() {
        // 红点：内侧标点被误保留下，或引号被裁，本用例成品断言会红。
        val outcome = outcomeOf(BookthumbTrim.trim("“，山河依旧。，”"))
        assertEquals("“山河依旧。”", outcome.text)
        assertEquals(TrimQuoteState.PAIRED_KEPT, outcome.quoteState)
    }

    @Test
    fun `首部孤立单引号裁掉并记 UNPAIRED`() {
        // 红点：孤立引号被保留在首部，或状态未记 UNPAIRED，本用例断言会红。
        val outcome = outcomeOf(BookthumbTrim.trim("‘孤本"))
        assertEquals("孤本", outcome.text)
        assertEquals(TrimQuoteState.UNPAIRED_STRIPPED, outcome.quoteState)
    }

    @Test
    fun `尾部孤立闭引号裁掉并记 UNPAIRED`() {
        // 红点：尾部单引号残留，或状态记错，本用例成品与状态断言会红。
        val outcome = outcomeOf(BookthumbTrim.trim("孤本’"))
        assertEquals("孤本", outcome.text)
        assertEquals(TrimQuoteState.UNPAIRED_STRIPPED, outcome.quoteState)
    }

    @Test
    fun `全裁空回退原句并标记 fallback`() {
        // 红点：全标点句被裁成空串而不是回退原句，本用例成品与回退断言会红。
        val original = "——…"
        val outcome = outcomeOf(BookthumbTrim.trim(original))
        assertEquals(original, outcome.text)
        assertTrue(outcome.fallback)
        assertEquals(TrimQuoteState.NONE, outcome.quoteState)
    }

    @Test
    fun `全角空格随半角空白一并裁掉`() {
        // 红点：全角空格未纳入空白判定，首尾残留不可读空白，本用例断言会红。
        val outcome = outcomeOf(BookthumbTrim.trim("　留白　"))
        assertEquals("留白", outcome.text)
    }

    @Test
    fun `无标点无引号文本原样保留`() {
        // 红点：正常文本被误裁，本用例成品与回退标记断言会红。
        val outcome = outcomeOf(BookthumbTrim.trim("原样"))
        assertEquals("原样", outcome.text)
        assertFalse(outcome.fallback)
        assertEquals(TrimQuoteState.NONE, outcome.quoteState)
    }

    @Test
    fun `空白与标点叠在同一端时分步裁切计数正确`() {
        // 红点：先裁标点还是先裁空白顺序反了，计数与成品会错位，本用例断言会红。
        val outcome = outcomeOf(BookthumbTrim.trim("  ，笔记。  "))
        assertEquals("笔记", outcome.text)
        assertEquals(3, outcome.leadingStripped)
        // 尾部「。  」：先裁 2 个空格，再裁句读「。」，trailingStripped=3（TrimProcessor:37/76）。
        assertEquals(3, outcome.trailingStripped)
    }

    @Test
    fun `同输入两次结果逐字段一致`() {
        // 红点：裁切依赖不稳定源，两次结果不等，本用例相等断言会红。
        val first = BookthumbTrim.trim("「，留待下回。」")
        val second = BookthumbTrim.trim("「，留待下回。」")
        assertEquals(outcomeOf(first), outcomeOf(second))
    }
}
