package io.legado.app.core.host.shelfsearchfilter

import io.legado.app.core.host.shelfsearchfilter.FilterEvent
import io.legado.app.core.host.shelfsearchfilter.FilterKind
import io.legado.app.core.host.shelfsearchfilter.FilterRow
import io.legado.app.core.host.shelfsearchfilter.FilterStage
import io.legado.app.core.host.shelfsearchfilter.ShelfSearchFilterHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架搜索过滤单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 纯 JVM，不读数据库与控件。
 */
class ShelfSearchFilterHostTest {

    private fun row(id: String, title: String, author: String?, progress: Int): FilterRow =
        FilterRow(id = id, title = title, author = author, progress = progress, groupId = null)

    private fun seededHost(): ShelfSearchFilterHost {
        val host = ShelfSearchFilterHost()
        host.dispatch(
            FilterEvent.DataReady(
                listOf(
                    row("1", "山海集", "作者甲", 0),
                    row("2", "星河录", "作者乙", 50),
                    row("3", "旧事谈", "作者甲", 100),
                    row("4", "无名册", null, 30),
                ),
            ),
        )
        return host
    }

    @Test
    fun `unread kind keeps only progress zero`() {
        val host = seededHost()
        host.dispatch(FilterEvent.SetKind(FilterKind.UNREAD))
        assertEquals(1, host.state.matched)
        assertEquals("1", host.state.rows[0].id)
    }

    @Test
    fun `reading kind keeps progress between one and ninety nine`() {
        val host = seededHost()
        host.dispatch(FilterEvent.SetKind(FilterKind.READING))
        assertEquals(2, host.state.matched)
        assertTrue(host.state.rows.any { it.id == "2" })
        assertTrue(host.state.rows.any { it.id == "4" })
    }

    @Test
    fun `finished kind keeps progress at or above hundred`() {
        val host = seededHost()
        host.dispatch(FilterEvent.SetKind(FilterKind.FINISHED))
        assertEquals(1, host.state.matched)
        assertEquals("3", host.state.rows[0].id)
    }

    @Test
    fun `keyword matches title case insensitively`() {
        val host = ShelfSearchFilterHost()
        host.dispatch(FilterEvent.DataReady(listOf(row("9", "Dao De Jing", "佚名", 10))))
        host.dispatch(FilterEvent.SetKeyword("dao"))
        assertEquals(1, host.state.matched)
        assertEquals("9", host.state.rows[0].id)
    }

    @Test
    fun `keyword is trimmed and folded spaces counted normalized`() {
        val host = seededHost()
        host.dispatch(FilterEvent.SetKeyword("  山   海  "))
        assertEquals("山 海", host.state.keyword)
        assertEquals(1, host.stats.normalizedCount)
        assertEquals(FilterStage.Degraded, host.stage)
    }

    @Test
    fun `matched count always equals filtered rows size`() {
        val host = seededHost()
        host.dispatch(FilterEvent.SetKeyword("作者甲"))
        assertEquals(host.state.rows.size, host.state.matched)
        assertEquals(2, host.state.matched)
    }

    @Test
    fun `author kind matches author only not title`() {
        val host = seededHost()
        host.dispatch(FilterEvent.SetKind(FilterKind.AUTHOR))
        host.dispatch(FilterEvent.SetKeyword("作者乙"))
        assertEquals(1, host.state.matched)
        assertEquals("2", host.state.rows[0].id)
        assertEquals(1, host.stats.authorOnlyCount)
    }

    @Test
    fun `empty keyword passes every row`() {
        val host = seededHost()
        host.dispatch(FilterEvent.SetKeyword(""))
        assertEquals(4, host.state.matched)
    }

    @Test
    fun `no match result stays ready with matched zero`() {
        val host = seededHost()
        host.dispatch(FilterEvent.SetKeyword("不存在的书名"))
        assertEquals(0, host.state.matched)
        assertEquals(FilterStage.Ready, host.stage)
    }

    @Test
    fun `empty source data enters empty stage`() {
        val host = ShelfSearchFilterHost()
        host.dispatch(FilterEvent.DataReady(emptyList()))
        assertEquals(FilterStage.Empty, host.stage)
        assertEquals(0, host.state.matched)
    }

    @Test
    fun `set kind after data ready reapplies filter`() {
        val host = seededHost()
        host.dispatch(FilterEvent.SetKind(FilterKind.UNREAD))
        assertEquals(1, host.state.matched)
        host.dispatch(FilterEvent.SetKind(FilterKind.FINISHED))
        assertEquals(1, host.state.matched)
        assertEquals("3", host.state.rows[0].id)
    }

    @Test
    fun `reset returns to empty snapshot`() {
        val host = seededHost()
        host.dispatch(FilterEvent.SetKeyword("星河"))
        host.dispatch(FilterEvent.Reset)
        assertEquals(FilterStage.Empty, host.stage)
        assertEquals("", host.state.keyword)
        assertEquals(0, host.state.matched)
    }

    @Test
    fun `null author is excluded from author match`() {
        val host = seededHost()
        host.dispatch(FilterEvent.SetKind(FilterKind.AUTHOR))
        host.dispatch(FilterEvent.SetKeyword("任意"))
        assertEquals(0, host.state.matched)
    }

    // 主路径：进度 1 归 READING 下限等号，不计入 UNREAD。
    @Test
    fun `progress one belongs to reading not unread`() {
        val host = ShelfSearchFilterHost()
        host.dispatch(FilterEvent.DataReady(listOf(row("7", "一卷书", "作者丙", 1))))
        host.dispatch(FilterEvent.SetKind(FilterKind.READING))
        assertEquals(1, host.state.matched)
        host.dispatch(FilterEvent.SetKind(FilterKind.UNREAD))
        assertEquals(0, host.state.matched)
    }

    // 边界：进度 99 归 READING 上限等号，不计入 FINISHED。
    @Test
    fun `progress ninety nine belongs to reading not finished`() {
        val host = ShelfSearchFilterHost()
        host.dispatch(FilterEvent.DataReady(listOf(row("8", "九十九章", "作者丙", 99))))
        host.dispatch(FilterEvent.SetKind(FilterKind.READING))
        assertEquals(1, host.state.matched)
        host.dispatch(FilterEvent.SetKind(FilterKind.FINISHED))
        assertEquals(0, host.state.matched)
    }
}
