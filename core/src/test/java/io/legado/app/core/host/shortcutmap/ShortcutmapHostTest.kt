package io.legado.app.core.host.shortcutmap

import io.legado.app.core.host.shortcutmap.MapEvent
import io.legado.app.core.host.shortcutmap.MapHit
import io.legado.app.core.host.shortcutmap.MapMark
import io.legado.app.core.host.shortcutmap.MapStage
import io.legado.app.core.host.shortcutmap.ShortcutmapHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 按键映射单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShortcutmapHostTest {

    private fun host() = ShortcutmapHost()

    @Test
    fun `initial snapshot is empty and unbound`() {
        val h = host()
        assertFalse(h.state.bound)
        assertEquals(MapHit.UNBOUND, h.state.hit)
        assertEquals("", h.state.actionId)
        assertEquals(MapStage.Empty, h.stage)
    }

    @Test
    fun `bound code matches its action`() {
        val h = host()
        h.dispatch(MapEvent.Bind(1, 65, "nextChapter"))
        h.dispatch(MapEvent.Match(1, 65, 10L))
        assertEquals(MapHit.HIT, h.state.hit)
        assertEquals("nextChapter", h.state.actionId)
        assertEquals(MapMark.HIT, h.lastMark)
        assertEquals(MapStage.Ready, h.stage)
        assertEquals(1, h.stats.hitCount)
    }

    @Test
    fun `unbound code marks unbound and degrades`() {
        val h = host()
        h.dispatch(MapEvent.Match(0, 88, 10L))
        assertEquals(MapHit.UNBOUND, h.state.hit)
        assertEquals("", h.state.actionId)
        assertEquals(MapMark.UNBOUND, h.lastMark)
        assertEquals(1, h.stats.unboundCount)
        assertEquals(MapStage.Degraded, h.stage)
    }

    @Test
    fun `stable code composes modifier and keycode`() {
        val h = host()
        h.dispatch(MapEvent.Bind(1, 65, "act"))
        h.dispatch(MapEvent.Match(1, 65, 10L))
        assertEquals((1 shl 16) or 65, h.state.code)
        assertEquals(1, h.state.modifiers)
        assertEquals(65, h.state.keyCode)
    }

    @Test
    fun `same modifiers and keycode always same code`() {
        val h = host()
        h.dispatch(MapEvent.Bind(6, 90, "actA"))
        h.dispatch(MapEvent.Bind(6, 90, "actB"))
        h.dispatch(MapEvent.Match(6, 90, 10L))
        assertEquals("actB", h.state.actionId)
        assertEquals(2, h.stats.finishedCount)
    }

    @Test
    fun `unbind removes binding and later match goes unbound`() {
        val h = host()
        h.dispatch(MapEvent.Bind(0, 66, "prevChapter"))
        h.dispatch(MapEvent.Unbind("prevChapter"))
        h.dispatch(MapEvent.Match(0, 66, 10L))
        assertEquals(MapHit.UNBOUND, h.state.hit)
        assertEquals(0, h.stats.rejectedCount)
    }

    @Test
    fun `unbind missing action is rejected and keeps snapshot`() {
        val h = host()
        h.dispatch(MapEvent.Bind(0, 67, "kept"))
        h.dispatch(MapEvent.Unbind("ghost"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(MapMark.REJECTED, h.lastMark)
        assertEquals("kept", h.state.actionId)
    }

    @Test
    fun `bind with negative keycode lands failed`() {
        val h = host()
        h.dispatch(MapEvent.Bind(0, -1, "act"))
        assertEquals(MapStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(MapMark.INVALID, h.lastMark)
    }

    @Test
    fun `bind with modifier above low nibble lands failed`() {
        val h = host()
        h.dispatch(MapEvent.Bind(16, 65, "act"))
        assertEquals(MapStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `bind with blank action id lands failed`() {
        val h = host()
        h.dispatch(MapEvent.Bind(0, 65, "   "))
        assertEquals(MapStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `match with negative nowms lands failed`() {
        val h = host()
        h.dispatch(MapEvent.Match(0, 65, -9L))
        assertEquals(MapStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `unbind with blank action id lands failed`() {
        val h = host()
        h.dispatch(MapEvent.Unbind(""))
        assertEquals(MapStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset restores empty snapshot`() {
        val h = host()
        h.dispatch(MapEvent.Bind(1, 65, "act"))
        h.dispatch(MapEvent.Match(1, 65, 10L))
        h.dispatch(MapEvent.Reset)
        assertFalse(h.state.bound)
        assertEquals(MapStage.Empty, h.stage)
        // onReset 仅复位 state/绑定表/阶段，累计统计留存不清零（Host.kt:169-182；stats 为只读累计）；Match 命中一次 hitCount=1。
        assertEquals(1, h.stats.hitCount)
    }

    @Test
    fun `snapshot keeps zero deferred and placeholder`() {
        val h = host()
        h.dispatch(MapEvent.Bind(0, 65, "act"))
        h.dispatch(MapEvent.Match(0, 65, 10L))
        val snap = h.stats.snapshot()
        assertEquals(0, snap["deferredCount"])
        assertEquals(0, snap["placeholderCount"])
    }

    // 主路径：键码 0 为下限等号（非负）合法绑定并命中，回读 keyCode=0，hitCount=1。
    @Test
    fun `keycode zero lower bound binds and matches`() {
        val h = host()
        h.dispatch(MapEvent.Bind(0, 0, "actZero"))
        h.dispatch(MapEvent.Match(0, 0, 10L))
        assertEquals(MapHit.HIT, h.state.hit)
        assertEquals(0, h.state.keyCode)
        assertEquals(1, h.stats.hitCount)
    }

    // 边界：修饰位 15 为低四位上限等号合法（0xF 全位），命中回读 modifiers=15。
    @Test
    fun `modifiers fifteen upper bound binds and matches`() {
        val h = host()
        h.dispatch(MapEvent.Bind(15, 65, "actF"))
        h.dispatch(MapEvent.Match(15, 65, 10L))
        assertEquals(MapHit.HIT, h.state.hit)
        assertEquals(15, h.state.modifiers)
        assertEquals((15 shl 16) or 65, h.state.code)
    }
}
