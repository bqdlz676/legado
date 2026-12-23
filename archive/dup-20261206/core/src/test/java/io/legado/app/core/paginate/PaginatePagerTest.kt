package io.legado.app.core.paginate

import io.legado.app.core.paginate.measure.MonoMetrics
import io.legado.app.core.paginate.pager.PageCursor
import io.legado.app.core.paginate.pager.Paginator
import io.legado.app.core.paginate.pager.linesPerPage
import io.legado.app.core.paginate.pager.PageGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * pager 包单测：页数计算、末页不满、容量脏值兜底、pageOfLine 越界夹取、游标首尾边界、
 * 版心行数至少 1 行。纯 JVM，只用 org.junit。
 */
class PaginatePagerTest {

    @Test
    fun `按容量切出正确页数`() {
        // 红点：页数算多 / 算少，页表长度断言会红。
        val paginator = Paginator(linesPerPage = 3)
        val pages = paginator.paginate(totalLines = 10)
        assertEquals(4, pages.size)
    }

    @Test
    fun `末页行数可不满`() {
        // 红点：末页被补空行凑满容量，末页 lineCount 断言会红。
        val paginator = Paginator(linesPerPage = 3)
        val pages = paginator.paginate(totalLines = 10)
        assertEquals(1, pages.last().lineCount)
    }

    @Test
    fun `各页区间连续且半开`() {
        // 红点：区间重叠 / 留缝，逐页 start/end 断言会红。
        val paginator = Paginator(linesPerPage = 3)
        val pages = paginator.paginate(totalLines = 10)
        assertEquals(0, pages[0].startLine)
        assertEquals(3, pages[0].endLine)
        assertEquals(3, pages[1].startLine)
        assertEquals(10, pages.last().endLine)
    }

    @Test
    fun `每页行数为零兜底按一行`() {
        // 红点：容量 0 造出空页 / 除零，页数断言会红。
        val paginator = Paginator(linesPerPage = 0)
        val pages = paginator.paginate(totalLines = 5)
        assertEquals(5, pages.size)
    }

    @Test
    fun `每页行数为负数兜底按一行`() {
        // 红点：负容量未兜底，页数 / 区间断言会红。
        val paginator = Paginator(linesPerPage = -4)
        val pages = paginator.paginate(totalLines = 3)
        assertEquals(3, pages.size)
    }

    @Test
    fun `总行数为零返回空页表`() {
        // 红点：空流造出空页，页表断言会红。
        val paginator = Paginator(linesPerPage = 3)
        assertTrue(paginator.paginate(totalLines = 0).isEmpty())
    }

    @Test
    fun `总行数为负数返回空页表`() {
        // 红点：负行数进入分页造出区间倒置页，页表断言会红。
        val paginator = Paginator(linesPerPage = 3)
        assertTrue(paginator.paginate(totalLines = -2).isEmpty())
    }

    @Test
    fun `首页首行折算第零页`() {
        // 红点：首行被折到非零页，页号断言会红。
        val paginator = Paginator(linesPerPage = 3)
        paginator.paginate(totalLines = 10)
        assertEquals(0, paginator.pageOfLine(0))
    }

    @Test
    fun `越界行号夹到最后一页`() {
        // 红点：超末行返回越界页号 / 抛异常，页号断言会红。
        val paginator = Paginator(linesPerPage = 3)
        paginator.paginate(totalLines = 10)
        assertEquals(3, paginator.pageOfLine(999))
    }

    @Test
    fun `负行号归第零页`() {
        // 红点：负行号返回负页号 / 抛异常，页号断言会红。
        val paginator = Paginator(linesPerPage = 3)
        paginator.paginate(totalLines = 10)
        assertEquals(0, paginator.pageOfLine(-7))
    }

    @Test
    fun `游标 current 取首页`() {
        // 红点：游标初始位置不在首页，current 断言会红。
        val pages = Paginator(3).paginate(10)
        val cursor = PageCursor(pages)
        assertEquals(0, cursor.current()?.index)
    }

    @Test
    fun `游标 next 逐页翻到末页后返回空`() {
        // 红点：末页继续 next 越界翻页 / 抛异常，断言会红。
        val pages = Paginator(3).paginate(10)
        val cursor = PageCursor(pages)
        assertEquals(1, cursor.next()?.index)
        assertEquals(2, cursor.next()?.index)
        assertEquals(3, cursor.next()?.index)
        assertNull(cursor.next())
    }

    @Test
    fun `游标 prev 在首页返回空`() {
        // 红点：首页继续 prev 越界 / 抛异常，断言会红。
        val pages = Paginator(3).paginate(10)
        val cursor = PageCursor(pages)
        assertNull(cursor.prev())
    }

    @Test
    fun `游标 jump 合法页生效越界不动`() {
        // 红点：越界 jump 改动当前位置 / 抛异常，current 断言会红。
        val pages = Paginator(3).paginate(10)
        val cursor = PageCursor(pages)
        assertEquals(2, cursor.jump(2)?.index)
        assertNull(cursor.jump(99))
        assertEquals(2, cursor.current()?.index)
    }

    @Test
    fun `isLast 末页判定`() {
        // 红点：末页判定反了，isLast 断言会红。
        val pages = Paginator(3).paginate(10)
        val cursor = PageCursor(pages)
        assertFalse(cursor.isLast())
        cursor.jump(pages.lastIndex)
        assertTrue(cursor.isLast())
    }

    @Test
    fun `空页表游标全部取空且非末页`() {
        // 红点：空表 current / next / prev 抛异常或 isLast 误判，断言会红。
        val cursor = PageCursor(emptyList())
        assertNull(cursor.current())
        assertNull(cursor.next())
        assertNull(cursor.prev())
        assertFalse(cursor.isLast())
    }

    @Test
    fun `版心可用高度除以行高得行数`() {
        // 红点：行数漏减边距 / 除错行高，行数断言会红。
        val metrics = MonoMetrics(charWidth = 10f, lineHeightPx = 20f)
        val geometry = PageGeometry(widthPx = 300f, heightPx = 100f, marginPx = 10f)
        assertEquals(4, linesPerPage(metrics, geometry))
    }

    @Test
    fun `行高超出版心兜底至少一行`() {
        // 红点：算出 0 行 / 负行，行数断言会红。
        val metrics = MonoMetrics(charWidth = 10f, lineHeightPx = 200f)
        val geometry = PageGeometry(widthPx = 300f, heightPx = 100f, marginPx = 10f)
        assertEquals(1, linesPerPage(metrics, geometry))
    }

    @Test
    fun `行高为零兜底至少一行`() {
        // 红点：行高脏数据触发除零，用例崩溃 / 行数断言会红。
        val metrics = MonoMetrics(charWidth = 10f, lineHeightPx = 0f)
        val geometry = PageGeometry(widthPx = 300f, heightPx = 100f, marginPx = 10f)
        assertEquals(1, linesPerPage(metrics, geometry))
    }
}
