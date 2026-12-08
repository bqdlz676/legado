package io.legado.app.core.host.inktable

import io.legado.app.core.host.inktable.InktableEvent
import io.legado.app.core.host.inktable.InktableHost
import io.legado.app.core.host.inktable.InktableMark
import io.legado.app.core.host.inktable.InktableStage
import io.legado.app.core.host.inktable.InktableStats
import io.legado.app.core.host.inktable.TableItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 墨案书案单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InktableHostTest {

    private fun host() = InktableHost()

    @Test
    fun `initial state is empty at default desk width`() {
        val h = host()
        assertEquals(0, h.state.items.size)
        assertEquals(480f, h.state.deskWidth, 0.0001f)
        assertEquals(InktableStage.Empty, h.stage)
        assertEquals(InktableMark.PLAIN, h.lastMark)
    }

    @Test
    fun `data ready with two items leaves ready`() {
        val h = host()
        h.dispatch(
            InktableEvent.DataReady(
                listOf(
                    TableItem(name = "砚台", x = 0.2f, y = 0.3f),
                    TableItem(name = "笔架", x = 0.7f, y = 0.6f),
                ),
            ),
        )
        assertEquals(2, h.state.items.size)
        assertEquals(InktableStage.Ready, h.stage)
        assertEquals(InktableMark.PLAIN, h.lastMark)
    }

    @Test
    fun `desk width below minimum clamps to lower bound`() {
        val h = host()
        h.dispatch(InktableEvent.DataReady(listOf(TableItem("砚台", 0.2f, 0.3f))))
        h.dispatch(InktableEvent.SetDesk(100f))
        assertEquals(320f, h.state.deskWidth, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InktableStage.Degraded, h.stage)
    }

    @Test
    fun `desk width above maximum clamps to upper bound`() {
        val h = host()
        h.dispatch(InktableEvent.DataReady(listOf(TableItem("砚台", 0.2f, 0.3f))))
        h.dispatch(InktableEvent.SetDesk(2000f))
        assertEquals(1600f, h.state.deskWidth, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `coordinates out of range clamp to unit bounds`() {
        val h = host()
        h.dispatch(InktableEvent.DataReady(listOf(TableItem("镇纸", 1.6f, -0.3f))))
        val item = h.state.items.first()
        assertEquals(1f, item.x, 0.0001f)
        assertEquals(0f, item.y, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InktableMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `duplicate name keeps first arrival`() {
        val h = host()
        h.dispatch(
            InktableEvent.DataReady(
                listOf(
                    TableItem("砚台", 0.2f, 0.2f),
                    TableItem("砚台", 0.8f, 0.8f),
                ),
            ),
        )
        assertEquals(1, h.state.items.size)
        assertEquals(0.2f, h.state.items.first().x, 0.0001f)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(InktableMark.DEDUPED, h.lastMark)
    }

    @Test
    fun `more than six items trim to first six`() {
        val h = host()
        val raw = (0 until 7).map { TableItem("器物$it", 0.1f * it, 0.5f) }
        h.dispatch(InktableEvent.DataReady(raw))
        assertEquals(6, h.state.items.size)
        assertEquals("器物0", h.state.items.first().name)
        assertEquals("器物5", h.state.items.last().name)
        assertEquals(1, h.stats.trimmedCount)
        assertEquals(InktableMark.TRIMMED, h.lastMark)
    }

    @Test
    fun `desk width change remaps x proportionally and leaves y`() {
        val h = host()
        h.dispatch(InktableEvent.DataReady(listOf(TableItem("笔架", 0.5f, 0.3f))))
        h.dispatch(InktableEvent.SetDesk(960f))
        assertEquals(1.0f, h.state.items.first().x, 0.0001f)
        assertEquals(0.3f, h.state.items.first().y, 0.0001f)
        assertEquals(1, h.stats.remappedCount)
        assertEquals(InktableMark.REMAPPED, h.lastMark)
    }

    @Test
    fun `non finite desk width rejected`() {
        val h = host()
        h.dispatch(InktableEvent.SetDesk(Float.NaN))
        assertEquals(480f, h.state.deskWidth, 0.0001f)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InktableMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset restores empty desk`() {
        val h = host()
        h.dispatch(InktableEvent.DataReady(listOf(TableItem("砚台", 0.2f, 0.3f))))
        h.dispatch(InktableEvent.SetDesk(900f))
        h.dispatch(InktableEvent.Reset)
        assertEquals(0, h.state.items.size)
        assertEquals(480f, h.state.deskWidth, 0.0001f)
        assertEquals(InktableStage.Empty, h.stage)
    }

    @Test
    fun `empty data ready leaves empty`() {
        val h = host()
        h.dispatch(InktableEvent.DataReady(emptyList()))
        assertEquals(0, h.state.items.size)
        assertEquals(InktableStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot keys and empty companion`() {
        val h = host()
        h.dispatch(InktableEvent.DataReady(listOf(TableItem("砚台", 0.2f, 0.3f))))
        h.dispatch(InktableEvent.SetDesk(900f))
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertEquals(2, snap["eventTotal"])
        val empty = InktableStats.Empty
        assertEquals(0, empty.eventTotal)
        assertFalse(empty.snapshot().values.any { it != 0 })
    }

    @Test
    fun `set desk with no items does not remap`() {
        val h = host()
        h.dispatch(InktableEvent.SetDesk(960f))
        assertEquals(960f, h.state.deskWidth, 0.0001f)
        assertEquals(0, h.stats.remappedCount)
        assertEquals(InktableMark.PLAIN, h.lastMark)
    }

    @Test
    fun `non finite coordinate item rejected and dropped`() {
        val h = host()
        h.dispatch(
            InktableEvent.DataReady(
                listOf(
                    TableItem("笔架", Float.NaN, 0.5f),
                    TableItem("镇纸", 0.2f, 0.3f),
                ),
            ),
        )
        assertEquals(1, h.state.items.size)
        assertEquals("镇纸", h.state.items.first().name)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `desk width at lower and upper bounds stay plain`() {
        val h = host()
        h.dispatch(InktableEvent.SetDesk(InktableHost.DESK_MIN))
        assertEquals(320f, h.state.deskWidth, 0.0001f)
        h.dispatch(InktableEvent.SetDesk(InktableHost.DESK_MAX))
        assertEquals(1600f, h.state.deskWidth, 0.0001f)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `infinite coordinate item rejected and dropped`() {
        val h = host()
        h.dispatch(
            InktableEvent.DataReady(
                listOf(
                    TableItem("笔架", 0.2f, Float.POSITIVE_INFINITY),
                    TableItem("镇纸", 0.2f, 0.3f),
                ),
            ),
        )
        assertEquals(1, h.state.items.size)
        assertEquals(1, h.stats.rejectedCount)
    }
}
