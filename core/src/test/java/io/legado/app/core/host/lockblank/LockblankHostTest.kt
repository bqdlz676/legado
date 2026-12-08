package io.legado.app.core.host.lockblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态判别单测：正例（三值齐备落版）/ 边界（外内相等、内框贴边、三值皆零）/
 * 非法（负值、三种空态优先级）三类齐，断言文案键与建议均为具体值。
 */
class LockblankHostTest {

    private fun host() = LockblankHost()

    private fun model(outer: Int, inner: Int, ringWidth: Int) =
        LockblankModel(outer, inner, ringWidth, 1700000000000L)

    @Test
    fun `ready complete frame carries ready copy key`() {
        val state = host().resolve(model(60, 30, 10))
        assertTrue(state is LockblankState.Ready)
        val stats = (state as LockblankState.Ready).stats
        assertEquals("lock.blank.ready", stats.copyKey)
        assertEquals("外内框与环宽齐备，回字纹可正常落版", stats.suggestion)
        assertEquals(60, stats.outer)
        assertEquals(30, stats.inner)
        assertEquals(10, stats.ringWidth)
    }

    @Test
    fun `ready wide frame keeps ready key`() {
        val state = host().resolve(model(100, 40, 15))
        val stats = (state as LockblankState.Ready).stats
        assertEquals("lock.blank.ready", stats.copyKey)
        assertEquals(15, stats.ringWidth)
    }

    @Test
    fun `ready minimal positive frame`() {
        val state = host().resolve(model(2, 1, 1))
        val stats = (state as LockblankState.Ready).stats
        assertEquals("lock.blank.ready", stats.copyKey)
        assertEquals(1, stats.inner)
    }

    @Test
    fun `empty outer zero picks outside zero key`() {
        val state = host().resolve(model(0, 10, 5))
        assertTrue(state is LockblankState.Empty)
        val empty = state as LockblankState.Empty
        assertEquals("lock.blank.outside.zero", empty.copyKey)
        assertEquals("请先设定外框边长，回字纹方可围版", empty.suggestion)
    }

    @Test
    fun `empty inner beyond outer picks illegal key`() {
        val state = host().resolve(model(30, 40, 5))
        val empty = state as LockblankState.Empty
        assertEquals("lock.blank.inner.illegal", empty.copyKey)
        assertEquals("内框须落在外框以内，请调小内框边长", empty.suggestion)
    }

    @Test
    fun `empty ring width zero picks ring zero key`() {
        val state = host().resolve(model(50, 20, 0))
        val empty = state as LockblankState.Empty
        assertEquals("lock.blank.ring.zero", empty.copyKey)
        assertEquals("环宽须为正整数，请加宽边道", empty.suggestion)
    }

    @Test
    fun `empty outer zero outranks inner illegal`() {
        val state = host().resolve(model(0, 99, 5))
        val empty = state as LockblankState.Empty
        assertEquals("lock.blank.outside.zero", empty.copyKey)
    }

    @Test
    fun `empty inner illegal outranks ring zero`() {
        val state = host().resolve(model(30, 40, 0))
        val empty = state as LockblankState.Empty
        assertEquals("lock.blank.inner.illegal", empty.copyKey)
    }

    @Test
    fun `ready inner equal outer stays legal`() {
        val state = host().resolve(model(30, 30, 5))
        assertTrue(state is LockblankState.Ready)
        val stats = (state as LockblankState.Ready).stats
        assertEquals("lock.blank.ready", stats.copyKey)
    }

    @Test
    fun `failed when outer is negative`() {
        val state = host().resolve(model(-1, 10, 5))
        assertTrue(state is LockblankState.Failed)
    }

    @Test
    fun `failed when inner is negative`() {
        val state = host().resolve(model(30, -2, 5))
        assertTrue(state is LockblankState.Failed)
    }

    @Test
    fun `failed when ring width is negative`() {
        val state = host().resolve(model(30, 10, -1))
        assertTrue(state is LockblankState.Failed)
    }

    @Test
    fun `failed negative outer beats zeros`() {
        val state = host().resolve(model(-3, 0, 0))
        assertTrue(state is LockblankState.Failed)
    }

    @Test
    fun `boundary all zeros falls to outside zero`() {
        val state = host().resolve(model(0, 0, 0))
        val empty = state as LockblankState.Empty
        assertEquals("lock.blank.outside.zero", empty.copyKey)
    }

    @Test
    fun `boundary inner just inside outer stays ready`() {
        val state = host().resolve(model(20, 19, 1))
        val stats = (state as LockblankState.Ready).stats
        assertEquals("lock.blank.ready", stats.copyKey)
        assertEquals(19, stats.inner)
    }

    @Test
    fun `boundary large complete frame ready`() {
        val state = host().resolve(model(300, 120, 30))
        val stats = (state as LockblankState.Ready).stats
        assertEquals("lock.blank.ready", stats.copyKey)
        assertEquals(30, stats.ringWidth)
    }

    @Test
    fun `ready eighty frame ring twelve`() {
        val state = host().resolve(model(80, 35, 12))
        val stats = (state as LockblankState.Ready).stats
        assertEquals("lock.blank.ready", stats.copyKey)
        assertEquals(35, stats.inner)
    }

    @Test
    fun `ready small ten frame ring two`() {
        val state = host().resolve(model(10, 4, 2))
        val stats = (state as LockblankState.Ready).stats
        assertEquals("lock.blank.ready", stats.copyKey)
        assertEquals(2, stats.ringWidth)
    }

    @Test
    fun `empty outer zero keeps outside key`() {
        val state = host().resolve(model(0, 5, 2))
        val empty = state as LockblankState.Empty
        assertEquals("lock.blank.outside.zero", empty.copyKey)
    }

    @Test
    fun `empty twenty inner twenty five illegal`() {
        val state = host().resolve(model(20, 25, 3))
        val empty = state as LockblankState.Empty
        assertEquals("lock.blank.inner.illegal", empty.copyKey)
    }

    @Test
    fun `empty forty frame ring zero`() {
        val state = host().resolve(model(40, 15, 0))
        val empty = state as LockblankState.Empty
        assertEquals("lock.blank.ring.zero", empty.copyKey)
    }

    @Test
    fun `ready fifteen inner fifteen`() {
        val state = host().resolve(model(15, 15, 4))
        val stats = (state as LockblankState.Ready).stats
        assertEquals("lock.blank.ready", stats.copyKey)
        assertEquals(4, stats.ringWidth)
    }

    @Test
    fun `empty outer zero inner zero ring eight`() {
        val state = host().resolve(model(0, 0, 8))
        val empty = state as LockblankState.Empty
        assertEquals("lock.blank.outside.zero", empty.copyKey)
    }

    @Test
    fun `empty inner illegal outranks ring zero again`() {
        val state = host().resolve(model(25, 26, 0))
        val empty = state as LockblankState.Empty
        assertEquals("lock.blank.inner.illegal", empty.copyKey)
    }

    @Test
    fun `ready two hundred frame ring twenty five`() {
        val state = host().resolve(model(200, 80, 25))
        val stats = (state as LockblankState.Ready).stats
        assertEquals("lock.blank.ready", stats.copyKey)
        assertEquals(80, stats.inner)
    }
}
