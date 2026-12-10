package io.legado.app.core.host.rafterblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 椽件空态兜底纯 JVM 单测：主路径（构件齐备 Ready）/ 边界（空清单、单构件、极跨）/
 * 场景码直取与未知码拒收三类齐，断言均为具体值。
 */
class RafterBlankHostTest {

    private fun host() = RafterBlankHost()

    /** 主路径：两根椽件跨度、宽、厚都在合理区间 → Ready，兜底不可见，场景码 0。 */
    @Test
    fun `ready when rafter members are within reasonable range`() {
        val h = host()
        val state = h.resolve(
            samples = listOf(
                BlankSample(span = 5.0, width = 0.10, depth = 0.12),
                BlankSample(span = 6.0, width = 0.12, depth = 0.14),
            ),
            nowMs = 0L,
        )
        assertTrue(state is BlankState.Ready)
        val model = (state as BlankState.Ready).model
        assertEquals(0, model.code)
        assertFalse(model.visible)
        assertEquals("rafter.blank.normal", model.key)
    }

    /** 边界：空清单 → Degraded 空构件场景，场景码 1，兜底可见。 */
    @Test
    fun `empty member list falls into empty list degraded`() {
        val h = host()
        val state = h.resolve(samples = emptyList(), nowMs = 0L)
        assertTrue(state is BlankState.Degraded)
        val degraded = state as BlankState.Degraded
        assertEquals("empty_list", degraded.reason)
        assertEquals(1, degraded.model.code)
        assertTrue(degraded.model.visible)
    }

    /** 边界：单构件 → Degraded 单构件场景，场景码 2。 */
    @Test
    fun `single member falls into single member degraded`() {
        val h = host()
        val state = h.resolve(
            samples = listOf(BlankSample(span = 5.0, width = 0.10, depth = 0.12)),
            nowMs = 0L,
        )
        assertTrue(state is BlankState.Degraded)
        val degraded = state as BlankState.Degraded
        assertEquals("single_member", degraded.reason)
        assertEquals(2, degraded.model.code)
    }

    /** 边界：跨度 13.0 米超过 12.0 上限 → Degraded 极跨场景，场景码 5。 */
    @Test
    fun `over span member falls into over span degraded`() {
        val h = host()
        val state = h.resolve(
            samples = listOf(
                BlankSample(span = 13.0, width = 0.10, depth = 0.12),
                BlankSample(span = 6.0, width = 0.12, depth = 0.14),
            ),
            nowMs = 0L,
        )
        assertTrue(state is BlankState.Degraded)
        val degraded = state as BlankState.Degraded
        assertEquals("over_span", degraded.reason)
        assertEquals(5, degraded.model.code)
    }

    /** 场景码直取：合法码 3 落 Degraded；未知码 99 拒收落 Failed。 */
    @Test
    fun `explicit scene code resolves and unknown code fails`() {
        val h = host()
        val known = h.resolveCode(code = 3, nowMs = 0L)
        assertTrue(known is BlankState.Degraded)
        assertEquals(3, (known as BlankState.Degraded).model.code)

        val unknown = h.resolveCode(code = 99, nowMs = 0L)
        assertTrue(unknown is BlankState.Failed)
        assertEquals("scene_unknown", (unknown as BlankState.Failed).reason)
    }
}
