package io.legado.app.core.host.orchisblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 兰纹空态单测：六种兜底场景逐条命中、正常样本放行、未知码失败，
 * 幂等与汇总计数齐，断言均为具体值。
 */
class OrchisBlankHostTest {

    private val host = OrchisBlankHost()
    private val funnel = OrchisBlankStatsFunnel()

    @Test
    fun `empty list degrades with empty scene copy`() {
        val state = host.resolve(emptyList(), 1700000004000L)
        assertTrue(state is BlankState.Degraded)
        val model = (state as BlankState.Degraded).model
        assertEquals(1, model.code)
        assertTrue(model.visible)
        assertTrue(model.suggestion.isNotEmpty())
    }

    @Test
    fun `all identical samples degrade with identical scene`() {
        val samples = listOf(BlankSample(10.0, 0.0, 0.0, 0.0), BlankSample(10.0, 0.0, 0.0, 0.0))
        val state = host.resolve(samples, 1700000004001L)
        assertEquals(2, (state as BlankState.Degraded).model.code)
    }

    @Test
    fun `all NaN coordinates degrade with nan coord scene`() {
        val samples = listOf(
            BlankSample(10.0, 0.0, Double.NaN, Double.NaN),
            BlankSample(10.0, 1.0, Double.NaN, Double.NaN),
        )
        val state = host.resolve(samples, 1700000004002L)
        assertEquals(3, (state as BlankState.Degraded).model.code)
    }

    @Test
    fun `single sample degrades with single scene`() {
        val state = host.resolve(listOf(BlankSample(10.0, 0.0, 5.0, 5.0)), 1700000004003L)
        assertEquals(4, (state as BlankState.Degraded).model.code)
    }

    @Test
    fun `crowded samples degrade with too dense scene`() {
        val samples = listOf(
            BlankSample(0.5, 0.0, 0.0, 0.0),
            BlankSample(0.5, 90.0, 1.0, 1.0),
        )
        val state = host.resolve(samples, 1700000004004L)
        assertEquals(5, (state as BlankState.Degraded).model.code)
    }

    @Test
    fun `scattered samples degrade with too sparse scene`() {
        val samples = listOf(
            BlankSample(600.0, 0.0, 0.0, 0.0),
            BlankSample(600.0, 90.0, 1.0, 1.0),
        )
        val state = host.resolve(samples, 1700000004005L)
        assertEquals(6, (state as BlankState.Degraded).model.code)
    }

    @Test
    fun `normal samples stay ready with code zero`() {
        val samples = listOf(
            BlankSample(10.0, 0.0, 0.0, 0.0),
            BlankSample(10.0, 90.0, 3.0, 4.0),
        )
        val state = host.resolve(samples, 1700000004006L)
        assertTrue(state is BlankState.Ready)
        assertEquals(0, (state as BlankState.Ready).model.code)
    }

    @Test
    fun `explicit codes one through six all give visible models`() {
        for (code in 1..6) {
            val state = host.resolveCode(code, 1700000004007L)
            val model = (state as BlankState.Degraded).model
            assertEquals(code, model.code)
            assertTrue(model.visible)
        }
    }

    @Test
    fun `unknown scene code fails`() {
        val state = host.resolveCode(7, 1700000004008L)
        assertTrue(state is BlankState.Failed)
        assertEquals("scene_unknown", (state as BlankState.Failed).reason)
    }

    @Test
    fun `mixed NaN and valid coords do not hit nan scene`() {
        val samples = listOf(
            BlankSample(10.0, 0.0, Double.NaN, Double.NaN),
            BlankSample(10.0, 90.0, 3.0, 4.0),
        )
        val state = host.resolve(samples, 1700000004009L)
        assertTrue(state is BlankState.Ready)
    }

    @Test
    fun `resolution is idempotent for the same input`() {
        val samples = listOf(
            BlankSample(10.0, 0.0, 0.0, 0.0),
            BlankSample(10.0, 90.0, 3.0, 4.0),
        )
        assertEquals(host.resolve(samples, 1700000004010L), host.resolve(samples, 1700000004010L))
    }

    @Test
    fun `funnel tallies scenarios separately`() {
        val items = listOf(
            host.resolve(emptyList(), 1700000004011L),
            host.resolve(listOf(BlankSample(10.0, 0.0, 0.0, 0.0)), 1700000004012L),
            host.resolveCode(9, 1700000004013L),
            host.resolve(
                listOf(
                    BlankSample(10.0, 0.0, 0.0, 0.0),
                    BlankSample(10.0, 90.0, 3.0, 4.0),
                ),
                1700000004014L,
            ),
        )
        val stats = funnel.tally(items)
        assertEquals(4, stats.total)
        assertEquals(1, stats.emptyList)
        assertEquals(1, stats.single)
        assertEquals(1, stats.failed)
        assertEquals(1, stats.normal)
    }

    @Test
    fun `empty funnel reports zero snapshot keys`() {
        val snapshot = OrchisBlankStats.Empty.snapshot()
        assertEquals(0, snapshot["total"])
        assertEquals(0, snapshot["dense"])
        assertEquals(0, snapshot["sparse"])
    }

    @Test
    fun `single sample model keeps injected timestamp`() {
        val state = host.resolve(listOf(BlankSample(10.0, 0.0, 5.0, 5.0)), 1700000004015L)
        assertEquals(1700000004015L, (state as BlankState.Degraded).model.nowMs)
    }
}
