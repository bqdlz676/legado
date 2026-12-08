package io.legado.app.core.host.pinyinblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PinyinBlankHost 单测：覆盖三类空态、命中分支、降级查表与优先级，断言文案键与建议具体值。
 */
class PinyinBlankHostTest {

    private val host = PinyinBlankHost()
    private val stamp = 1733500800000L

    @Test
    fun `条目为空返回EntryEmpty空态`() {
        val state = host.resolve("", "hlm", matched = false, nowMs = stamp)
        val empty = state as PinyinBlankState.Empty
        assertEquals(BlankKind.EntryEmpty, empty.kind)
        assertEquals("pinyin.blank.entry_empty", empty.copyKey)
    }

    @Test
    fun `查询为空返回QueryEmpty空态`() {
        val state = host.resolve("红楼梦", "", matched = false, nowMs = stamp)
        val empty = state as PinyinBlankState.Empty
        assertEquals(BlankKind.QueryEmpty, empty.kind)
        assertEquals("pinyin.blank.query_empty", empty.copyKey)
    }

    @Test
    fun `无命中返回NoHit空态`() {
        val state = host.resolve("红楼梦", "xyz", matched = false, nowMs = stamp)
        val empty = state as PinyinBlankState.Empty
        assertEquals(BlankKind.NoHit, empty.kind)
        assertEquals("pinyin.blank.no_hit", empty.copyKey)
    }

    @Test
    fun `命中返回Ready正常分支`() {
        val state = host.resolve("红楼梦", "hlm", matched = true, nowMs = stamp)
        val ready = state as PinyinBlankState.Ready
        assertEquals("pinyin.match.ok", ready.copyKey)
        assertEquals("已为你命中对应条目", ready.suggestion)
    }

    @Test
    fun `EntryEmpty建议文案为导入提示`() {
        val state = host.resolve("   ", "hlm", matched = false, nowMs = stamp)
        val empty = state as PinyinBlankState.Empty
        assertEquals("条目为空，请先导入书籍或作者", empty.suggestion)
    }

    @Test
    fun `纯空白条目按空条目处理`() {
        val state = host.resolve("   ", "hlm", matched = false, nowMs = stamp)
        assertEquals(BlankKind.EntryEmpty, (state as PinyinBlankState.Empty).kind)
    }

    @Test
    fun `纯空白查询按空查询处理`() {
        val state = host.resolve("红楼梦", "  ", matched = false, nowMs = stamp)
        assertEquals(BlankKind.QueryEmpty, (state as PinyinBlankState.Empty).kind)
    }

    @Test
    fun `QueryEmpty建议文案为输入提示`() {
        val state = host.resolve("红楼梦", "", matched = false, nowMs = stamp)
        val empty = state as PinyinBlankState.Empty
        assertEquals("输入首字母或汉字开始检索", empty.suggestion)
    }

    @Test
    fun `未登记文案键查表返回Degraded回退建议`() {
        val state = host.byKey("pinyin.blank.missing", stamp)
        val degraded = state as PinyinBlankState.Degraded
        assertEquals("pinyin.blank.missing", degraded.copyKey)
        assertEquals("暂无可用建议，请稍后再试", degraded.fallback)
    }

    @Test
    fun `已登记文案键查表返回Ready`() {
        val state = host.byKey("pinyin.blank.no_hit", stamp)
        val ready = state as PinyinBlankState.Ready
        assertEquals("未找到匹配结果，换个关键词试试", ready.suggestion)
    }

    @Test
    fun `Ready态时间戳由入参透传`() {
        val state = host.resolve("红楼梦", "hlm", matched = true, nowMs = stamp)
        assertEquals(stamp, state.nowMs)
    }

    @Test
    fun `条目空优先于查询空判定`() {
        val state = host.resolve("", "", matched = false, nowMs = stamp)
        assertEquals(BlankKind.EntryEmpty, (state as PinyinBlankState.Empty).kind)
    }

    @Test
    fun `NoHit文案键以blank前缀起头`() {
        val state = host.resolve("红楼梦", "xyz", matched = false, nowMs = stamp)
        val copyKey = (state as PinyinBlankState.Empty).copyKey
        assertTrue(copyKey.startsWith("pinyin.blank."))
    }

    @Test
    fun `统计分别累计三类空态次数`() {
        val stats = PinyinBlankStats.EMPTY
            .record(host.resolve("", "q", false, stamp))
            .record(host.resolve("书", "", false, stamp))
            .record(host.resolve("书", "x", false, stamp))
            .record(host.resolve("书", "s", true, stamp))
        assertEquals(4, stats.total)
        assertEquals(1, stats.entryEmpty)
        assertEquals(1, stats.queryEmpty)
        assertEquals(1, stats.noHit)
        assertEquals(1, stats.ready)
        assertEquals(3, stats.blankTotal)
    }

    @Test
    fun `NoHit建议文案为换词提示`() {
        val state = host.resolve("书", "xyz", matched = false, nowMs = stamp)
        val empty = state as PinyinBlankState.Empty
        assertEquals("未找到匹配结果，换个关键词试试", empty.suggestion)
    }

    @Test
    fun `零值统计各空态计数均为零`() {
        assertEquals(0, PinyinBlankStats.EMPTY.entryEmpty)
        assertEquals(0, PinyinBlankStats.EMPTY.queryEmpty)
        assertEquals(0, PinyinBlankStats.EMPTY.noHit)
        assertEquals(0, PinyinBlankStats.EMPTY.blankTotal)
    }
}
