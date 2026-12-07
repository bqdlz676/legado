package io.legado.app.core.host.insertblank

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 夹页空态单测：逐条对照派单判据，断言文案键、命中原因、建议与统计具体值。
 */
class InsertblankHostTest {

    private fun host() = InsertblankHost()

    @Test
    fun `valid book reports ready with ready key`() {
        val h = host()
        val r = h.probe(3, 10, 1, 100L)
        assertEquals(BlankStage.Ready, h.stage())
        assertEquals("insert.ready", r.key)
        assertEquals("ok", r.reason)
        assertEquals(100L, r.nowMs)
    }

    @Test
    fun `no sheets reports empty stage and none key`() {
        val h = host()
        val r = h.probe(0, 10, 0, 100L)
        assertEquals(BlankStage.Empty, h.stage())
        assertEquals("insert.blank.none", r.key)
        assertEquals("none", r.reason)
    }

    @Test
    fun `zero thickness reports empty stage and thickness key`() {
        val h = host()
        val r = h.probe(2, 0, 0, 100L)
        assertEquals(BlankStage.Empty, h.stage())
        assertEquals("insert.blank.thickness", r.key)
        assertEquals("thickness", r.reason)
    }

    @Test
    fun `negative index reports empty stage and index key`() {
        val h = host()
        val r = h.probe(2, 5, -1, 100L)
        assertEquals(BlankStage.Empty, h.stage())
        assertEquals("insert.blank.index", r.key)
        assertEquals("index", r.reason)
    }

    @Test
    fun `index equal to count reports empty stage and index key`() {
        val h = host()
        val r = h.probe(2, 5, 2, 100L)
        assertEquals(BlankStage.Empty, h.stage())
        assertEquals("insert.blank.index", r.key)
    }

    @Test
    fun `negative count reports failed stage`() {
        val h = host()
        val r = h.probe(-1, 5, 0, 100L)
        assertEquals(BlankStage.Failed, h.stage())
        assertEquals("insert.blank.illegal", r.key)
        assertEquals("illegal", r.reason)
    }

    @Test
    fun `negative thickness reports failed stage`() {
        val h = host()
        val r = h.probe(2, -3, 0, 100L)
        assertEquals(BlankStage.Failed, h.stage())
        assertEquals("illegal", r.reason)
    }

    @Test
    fun `thin book reports degraded stage and thin key`() {
        val h = host()
        val r = h.probe(2, 1, 0, 100L)
        assertEquals(BlankStage.Degraded, h.stage())
        assertEquals("insert.blank.thin", r.key)
        assertEquals("thin", r.reason)
    }

    @Test
    fun `two thickness units stays ready`() {
        val h = host()
        val r = h.probe(2, 2, 0, 100L)
        assertEquals(BlankStage.Ready, h.stage())
        assertEquals("insert.ready", r.key)
    }

    @Test
    fun `stats count none thickness index and stages`() {
        val h = host()
        h.probe(0, 10, 0, 1L)
        h.probe(2, 0, 0, 2L)
        h.probe(2, 5, -1, 3L)
        h.probe(-1, 5, 0, 4L)
        h.probe(2, 1, 0, 5L)
        val snap = h.stats().snapshot()
        assertEquals(5, snap["events"])
        assertEquals(1, snap["noneCount"])
        assertEquals(1, snap["thicknessZero"])
        assertEquals(1, snap["indexIllegal"])
        assertEquals(3, snap["empty"])
        assertEquals(1, snap["failed"])
        assertEquals(1, snap["degraded"])
    }

    @Test
    fun `none state carries concrete message and suggestion`() {
        val h = host()
        val r = h.probe(0, 10, 0, 100L)
        assertEquals("当前书中没有夹页。", r.message)
        assertEquals("放入夹页后再查看夹页位置。", r.suggestion)
    }

    @Test
    fun `zero thickness carries concrete message and suggestion`() {
        val h = host()
        val r = h.probe(2, 0, 0, 100L)
        assertEquals("书厚为 0，无法排布夹页。", r.message)
        assertEquals("确认章节正文已加载，再重新打开书页。", r.suggestion)
    }

    @Test
    fun `illegal index carries concrete message and suggestion`() {
        val h = host()
        val r = h.probe(2, 5, 9, 100L)
        assertEquals("夹页索引无效。", r.message)
        assertEquals("在夹页列表中重新选择一张夹页。", r.suggestion)
    }

    @Test
    fun `illegal input carries concrete message and suggestion`() {
        val h = host()
        val r = h.probe(-2, 5, 0, 100L)
        assertEquals("夹页信息无效，已按异常处理。", r.message)
        assertEquals("返回书架重新打开本书。", r.suggestion)
    }

    @Test
    fun `thin book carries concrete suggestion`() {
        val h = host()
        val r = h.probe(2, 1, 0, 100L)
        assertEquals("书脊过薄，夹页可能夹不稳。", r.message)
        assertEquals("减少夹页数量或翻开较厚章节再试。", r.suggestion)
    }

    @Test
    fun `ready carries concrete message and suggestion`() {
        val h = host()
        val r = h.probe(3, 10, 1, 100L)
        assertEquals("夹页排布正常。", r.message)
        assertEquals("可以查看夹页伸出与露出角。", r.suggestion)
    }

    @Test
    fun `reset returns empty stage and blank state`() {
        val h = host()
        h.probe(3, 10, 1, 100L)
        h.accept(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage())
        assertEquals("", h.state().key)
        assertEquals("", h.state().message)
    }

    @Test
    fun `accept probe event routes to probe`() {
        val h = host()
        val event = BlankEvent.Probe(3, 10, 1, 7L)
        val r = h.accept(event)
        assertEquals(BlankStage.Ready, h.stage())
        assertEquals("insert.ready", r.key)
        assertEquals(7L, r.nowMs)
    }
}
