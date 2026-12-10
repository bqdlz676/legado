package io.legado.app.core.host.exportshelf

import io.legado.app.core.host.exportshelf.ExportFormat
import io.legado.app.core.host.exportshelf.ExportRow
import io.legado.app.core.host.exportshelf.ExportShelfEvent
import io.legado.app.core.host.exportshelf.ExportShelfHost
import io.legado.app.core.host.exportshelf.ExportShelfMark
import io.legado.app.core.host.exportshelf.ExportShelfStage
import io.legado.app.core.host.exportshelf.ExportShelfStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架导出状态机单测：逐条对照派单判据；断言均为具体值，改坏行为即变红。
 */
class ExportShelfHostTest {

    private fun hostWith(vararg rows: ExportRow): ExportShelfHost {
        val h = ExportShelfHost()
        h.dispatch(ExportShelfEvent.DataReady(rows.toList()))
        return h
    }

    @Test
    fun `data ready loads rows into ready stage`() {
        val h = hostWith(ExportRow("1", "论语", "孔子弟子"))
        assertEquals(1, h.state.rows.size)
        assertEquals(ExportShelfStage.Ready, h.stage)
    }

    @Test
    fun `empty shelf stage empty`() {
        val h = ExportShelfHost()
        assertEquals(ExportShelfStage.Empty, h.stage)
        assertTrue(h.state.rows.isEmpty())
    }

    @Test
    fun `select unknown id rejected`() {
        val h = hostWith(ExportRow("1", "论语", "孔子弟子"))
        h.dispatch(ExportShelfEvent.Select("ghost"))
        assertTrue(h.state.selected.isEmpty())
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ExportShelfMark.REJECTED, h.lastMark)
    }

    @Test
    fun `select adds id to selection`() {
        val h = hostWith(ExportRow("1", "论语", "孔子弟子"), ExportRow("2", "孟子", "孟子"))
        h.dispatch(ExportShelfEvent.Select("1"))
        assertEquals(setOf("1"), h.state.selected)
    }

    @Test
    fun `select all selects every row`() {
        val h = hostWith(ExportRow("1", "论语", "孔子弟子"), ExportRow("2", "孟子", "孟子"))
        h.dispatch(ExportShelfEvent.SelectAll)
        assertEquals(setOf("1", "2"), h.state.selected)
    }

    @Test
    fun `select all over limit clamps to one thousand`() {
        val many = (1..1005).map { ExportRow("b$it", "书$it", "作者$it") }
        val h = ExportShelfHost()
        h.dispatch(ExportShelfEvent.DataReady(many))
        h.dispatch(ExportShelfEvent.SelectAll)
        assertEquals(1000, h.state.selected.size)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ExportShelfMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `clear select empties selection`() {
        val h = hostWith(ExportRow("1", "论语", "孔子弟子"))
        h.dispatch(ExportShelfEvent.Select("1"))
        h.dispatch(ExportShelfEvent.ClearSelect)
        assertTrue(h.state.selected.isEmpty())
    }

    @Test
    fun `set format rejected without selection`() {
        val h = hostWith(ExportRow("1", "论语", "孔子弟子"))
        h.dispatch(ExportShelfEvent.SetFormat(ExportFormat.CSV))
        assertEquals(ExportFormat.TXT, h.state.format)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `set format accepted with selection`() {
        val h = hostWith(ExportRow("1", "论语", "孔子弟子"))
        h.dispatch(ExportShelfEvent.Select("1"))
        h.dispatch(ExportShelfEvent.SetFormat(ExportFormat.JSON))
        assertEquals(ExportFormat.JSON, h.state.format)
    }

    @Test
    fun `finish rejected without selection`() {
        val h = hostWith(ExportRow("1", "论语", "孔子弟子"))
        h.dispatch(ExportShelfEvent.Finish("/backup/shelf.txt"))
        assertNull(h.state.lastPath)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `finish records path and clears selection`() {
        val h = hostWith(ExportRow("1", "论语", "孔子弟子"))
        h.dispatch(ExportShelfEvent.Select("1"))
        h.dispatch(ExportShelfEvent.Finish("/backup/shelf.txt"))
        assertEquals("/backup/shelf.txt", h.state.lastPath)
        assertTrue(h.state.selected.isEmpty())
        assertNotNull(h.lastExportLines)
        assertEquals(1, h.lastExportLines.size)
    }

    @Test
    fun `null author exported as fallback anonymous`() {
        val h = hostWith(ExportRow("1", "古诗集", null))
        h.dispatch(ExportShelfEvent.Select("1"))
        h.dispatch(ExportShelfEvent.Finish("/backup/shelf.txt"))
        assertEquals(1, h.stats.fallbackCount)
        assertTrue(h.lastExportLines[0].contains("佚名"))
        assertEquals(ExportShelfMark.FALLBACK, h.lastMark)
    }

    @Test
    fun `csv title with comma and quote escaped`() {
        val h = hostWith(ExportRow("1", "诗, \"选\"", "佚名氏"))
        h.dispatch(ExportShelfEvent.Select("1"))
        h.dispatch(ExportShelfEvent.SetFormat(ExportFormat.CSV))
        h.dispatch(ExportShelfEvent.Finish("/backup/shelf.csv"))
        assertEquals(1, h.stats.escapedCount)
        assertTrue(h.lastExportLines[0].contains("\"\""))
        assertTrue(h.lastExportLines[0].startsWith("\""))
        assertEquals(ExportShelfMark.ESCAPED, h.lastMark)
    }

    @Test
    fun `degraded stage after fallback or escape`() {
        val h = hostWith(ExportRow("1", "无题", null))
        h.dispatch(ExportShelfEvent.Select("1"))
        h.dispatch(ExportShelfEvent.Finish("/backup/shelf.txt"))
        assertEquals(ExportShelfStage.Degraded, h.stage)
    }

    @Test
    fun `reset clears rows selection format and path`() {
        val h = hostWith(ExportRow("1", "论语", "孔子弟子"))
        h.dispatch(ExportShelfEvent.Select("1"))
        h.dispatch(ExportShelfEvent.SetFormat(ExportFormat.CSV))
        h.dispatch(ExportShelfEvent.Finish("/backup/shelf.csv"))
        h.dispatch(ExportShelfEvent.Reset)
        assertTrue(h.state.rows.isEmpty())
        assertTrue(h.state.selected.isEmpty())
        assertEquals(ExportFormat.TXT, h.state.format)
        assertNull(h.state.lastPath)
        assertEquals(ExportShelfStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot counters and empty baseline all zero`() {
        val h = hostWith(ExportRow("1", "论语", "孔子弟子"))
        h.dispatch(ExportShelfEvent.Select("1"))
        h.dispatch(ExportShelfEvent.Finish("/backup/shelf.txt"))
        val snap = h.stats.snapshot()
        // eventTotal 计 dispatch 事件：hostWith 内 DataReady + Select + Finish 共 3 条
        assertEquals(3, snap["eventTotal"])
        // 依同件多数用例口径：DataReady 为就绪态事件，不计 success（复位兄弟用例 Select+Finish=2 同向）；success 仅 Select + Finish 计 2。
        assertEquals(2, snap["successCount"])
        val empty = ExportShelfStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `JSON 与 TXT 行格式按当前格式渲染`() {
        val json = hostWith(ExportRow("1", "论语", "孔子弟子"))
        json.dispatch(ExportShelfEvent.Select("1"))
        json.dispatch(ExportShelfEvent.SetFormat(ExportFormat.JSON))
        json.dispatch(ExportShelfEvent.Finish("/backup/shelf.json"))
        assertEquals("{\"title\":\"论语\",\"author\":\"孔子弟子\"}", json.lastExportLines.single())

        val txt = hostWith(ExportRow("2", "孟子", "孟子"))
        txt.dispatch(ExportShelfEvent.Select("2"))
        txt.dispatch(ExportShelfEvent.Finish("/backup/shelf.txt"))
        assertEquals("孟子 - 孟子", txt.lastExportLines.single())
    }

    @Test
    fun `复位保留累计统计快照键完整未知选择不清既有选择`() {
        val h = hostWith(ExportRow("1", "论语", "孔子弟子"))
        h.dispatch(ExportShelfEvent.Select("1"))
        h.dispatch(ExportShelfEvent.Finish("/backup/shelf.txt"))
        h.dispatch(ExportShelfEvent.Reset)
        val snap = h.stats.snapshot()
        // eventTotal：hostWith 内 DataReady + Select + Finish + Reset 共 4 条；Reset 不 bump successCount
        assertEquals(6, snap.size)
        assertEquals(4, snap["eventTotal"])
        assertEquals(2, snap["successCount"])

        val sel = hostWith(ExportRow("1", "论语", "孔子弟子"))
        sel.dispatch(ExportShelfEvent.Select("1"))
        sel.dispatch(ExportShelfEvent.Select("ghost"))
        assertEquals(setOf("1"), sel.state.selected)
    }
}
