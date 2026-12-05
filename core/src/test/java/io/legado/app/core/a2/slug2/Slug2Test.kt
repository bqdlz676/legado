package io.legado.app.core.a2.slug2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * slug2 三件（Slugger2 / Model / SlugStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：标点空白降级为单分隔符并归并；大小写折叠；白名单保留；
 * 空结果走兜底词记 ASSUMED；超长钳制记 CLAMPED；重名追加序号；非法分隔符 / 空兜底记 INVALID；
 * 统计分项对账。
 */
class Slug2Test {

    // ---- 正例 ----

    /** 正常：逗号、空格、叹号剔除降级，折叠小写，单短横线连接。 */
    @Test
    fun basicPunctuationAndSpaceFold() {
        val r = Slugger2.slugify("Hello, World!")
        assertEquals("hello-world", r.slug)
        assertEquals(SlugMark2.PLAIN, r.mark)
        assertEquals(3, r.removedCount)
        assertFalse(r.fallbackUsed)
        assertEquals(0, r.sequence)
    }

    /** 正常：混合大小写折成小写，字母数字原样保留。 */
    @Test
    fun caseFoldLower() {
        val r = Slugger2.slugify("MixedCASE")
        assertEquals("mixedcase", r.slug)
        assertEquals(0, r.removedCount)
    }

    /** 正常：UPPER 口径折大写，中文不受折叠影响。 */
    @Test
    fun upperModeKeepsUppercase() {
        val r = Slugger2.slugify("abc 中文", case = SlugCase2.UPPER)
        assertEquals("ABC-中文", r.slug)
    }

    /** 正常：下划线、点号、连字符在白名单中原样保留。 */
    @Test
    fun whitelistCharsRetained() {
        val r = Slugger2.slugify("a_b.c-1")
        assertEquals("a_b.c-1", r.slug)
        assertEquals(0, r.removedCount)
    }

    /** 正常：CJK 字母按可留字符保留，空格降级为短横线。 */
    @Test
    fun cjkLettersRetained() {
        val r = Slugger2.slugify("唐诗 三百首")
        assertEquals("唐诗-三百首", r.slug)
    }

    // ---- 边界 ----

    /** 边界：连续空白与连续标点归并成单分隔符，不出现双短横线。 */
    @Test
    fun repeatedSeparatorsCollapsed() {
        val r = Slugger2.slugify("a   b,,c")
        assertEquals("a-b-c", r.slug)
        assertEquals(5, r.removedCount)
    }

    /** 边界：首尾白名单连字符与叹号一并裁掉，标识不挂边缀。 */
    @Test
    fun edgeSeparatorsTrimmed() {
        val r = Slugger2.slugify("---abc!!!")
        assertEquals("abc", r.slug)
        assertEquals(3, r.removedCount)
    }

    /** 边界：整串无任何可留字符，启用兜底词，记 ASSUMED。 */
    @Test
    fun allPunctuationFallsBack() {
        val r = Slugger2.slugify("!!!@@@###")
        assertEquals("item", r.slug)
        assertTrue(r.fallbackUsed)
        assertEquals(SlugMark2.ASSUMED, r.mark)
    }

    /** 边界：原名撞已占用集，追加序号 1，回执带回序号。 */
    @Test
    fun uniqueAppendsSequenceOnCollision() {
        val u = Slugger2.unique("item", seen = setOf("item"))
        assertEquals("item-1", u.slug)
        assertEquals(1, u.sequence)
        assertEquals(SlugMark2.ASSUMED, u.mark)
    }

    /** 边界：标识超长按 maxLen 截到合法长度，记 CLAMPED。 */
    @Test
    fun maxLenClampsSlug() {
        val r = Slugger2.slugify("abcdefghij", maxLen = 5)
        assertEquals("abcde", r.slug)
        assertEquals(SlugMark2.CLAMPED, r.mark)
    }

    /** 边界：批量两条同名，第二条追加序号，顺序保持入参一致。 */
    @Test
    fun slugifyAllDeduplicatesIdentical() {
        val all = Slugger2.slugifyAll(listOf("Note", "Note"))
        assertEquals("note", all[0].slug)
        assertEquals(0, all[0].sequence)
        assertEquals("note-1", all[1].slug)
        assertEquals(1, all[1].sequence)
        assertEquals(SlugMark2.ASSUMED, all[1].mark)
    }

    // ---- 非法 ----

    /** 非法：纯空白输入且兜底词为空，回执空串记 INVALID。 */
    @Test
    fun blankRawWithBlankFallbackInvalid() {
        val r = Slugger2.slugify("   ", fallback = "")
        assertEquals("", r.slug)
        assertEquals(SlugMark2.INVALID, r.mark)
        assertTrue(r.fallbackUsed)
    }

    /** 非法：分隔符取空白字符不可用，整趟判 INVALID。 */
    @Test
    fun whitespaceSeparatorInvalid() {
        val r = Slugger2.slugify("abc", separator = ' ')
        assertEquals("", r.slug)
        assertEquals(SlugMark2.INVALID, r.mark)
    }

    /** 非法：空入参列表返空表；空记录器快照等于 Empty 基线。 */
    @Test
    fun emptyInputYieldsEmptyList() {
        val all = Slugger2.slugifyAll(emptyList())
        assertTrue(all.isEmpty())
        assertEquals(SlugStats2.Empty, SlugStats2Recorder().snapshot())
    }

    /** 非法 + 对账：普通 / 兜底 / 非法三条混录，快照分项落账。 */
    @Test
    fun statsRecorderAccumulatesMixed() {
        val recorder = SlugStats2Recorder()
        recorder.record(Slugger2.slugify("abc"))
        recorder.record(Slugger2.slugify("!!!@@@"))
        recorder.record(Slugger2.slugify("abc", separator = ' '))
        val s = recorder.snapshot()
        assertEquals(3, s.rounds)
        assertEquals(3, s.slugCount)
        assertEquals(1, s.fallbackCount)
        assertEquals(1, s.assumedCount)
        assertEquals(0, s.clampedCount)
        assertEquals(1, s.invalidCount)
        assertEquals(0, s.duplicateCount)
    }
}
