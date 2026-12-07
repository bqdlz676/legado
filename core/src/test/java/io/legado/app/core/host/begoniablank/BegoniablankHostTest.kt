package io.legado.app.core.host.begoniablank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态文案单测：正例（三种空态文案键）/ 边界（预览态、负时间戳降级）/
 * 非法（场景号未知）三类齐，断言均为具体值。
 */
class BegoniablankHostTest {

    private val host = BegoniablankHost()
    private val funnel = BegoniablankStatsFunnel()

    @Test
    fun `scene one resolves to petal zero copy`() {
        val state = host.resolve(scene = 1, nowMs = 1700000003000L)
        assertTrue(state is BlankState.Empty)
        val model = (state as BlankState.Empty).model
        assertEquals(1, model.code)
        assertEquals("begonia.blank.petal_zero", model.key)
        assertEquals("瓣数为 0：请先定下瓣数，再排海棠纹。", model.suggestion)
        assertEquals(1700000003000L, model.nowMs)
    }

    @Test
    fun `scene two resolves to diameter invalid copy`() {
        val state = host.resolve(scene = 2, nowMs = 1700000003001L)
        assertTrue(state is BlankState.Empty)
        val model = (state as BlankState.Empty).model
        assertEquals(2, model.code)
        assertEquals("begonia.blank.diameter_invalid", model.key)
        assertEquals("花径非法：请填正整数毫米花径。", model.suggestion)
    }

    @Test
    fun `scene three resolves to flower zero copy`() {
        val state = host.resolve(scene = 3, nowMs = 1700000003002L)
        assertTrue(state is BlankState.Empty)
        val model = (state as BlankState.Empty).model
        assertEquals(3, model.code)
        assertEquals("begonia.blank.flower_zero", model.key)
        assertEquals("花数为 0：请先定下花数，再排枝层。", model.suggestion)
    }

    @Test
    fun `scene zero fails as unknown`() {
        val state = host.resolve(scene = 0, nowMs = 1700000003003L)
        assertTrue(state is BlankState.Failed)
        val failed = state as BlankState.Failed
        assertEquals("scene_unknown", failed.reason)
        assertEquals(1700000003003L, failed.nowMs)
    }

    @Test
    fun `negative scene number fails as unknown`() {
        val state = host.resolve(scene = -1, nowMs = 1700000003004L)
        assertTrue(state is BlankState.Failed)
        assertEquals("scene_unknown", (state as BlankState.Failed).reason)
    }

    @Test
    fun `scene four fails as unknown`() {
        val state = host.resolve(scene = 4, nowMs = 1700000003005L)
        assertTrue(state is BlankState.Failed)
        assertEquals("scene_unknown", (state as BlankState.Failed).reason)
    }

    @Test
    fun `preview holds ready copy without empty frame`() {
        val state = host.preview(scene = 1, nowMs = 1700000003006L)
        assertTrue(state is BlankState.Ready)
        assertEquals("begonia.blank.petal_zero", (state as BlankState.Ready).model.key)
    }

    @Test
    fun `preview unknown scene still fails`() {
        val state = host.preview(scene = 9, nowMs = 1700000003007L)
        assertTrue(state is BlankState.Failed)
        assertEquals("scene_unknown", (state as BlankState.Failed).reason)
    }

    @Test
    fun `negative injected timestamp degrades valid scene`() {
        val state = host.resolve(scene = 2, nowMs = -1L)
        assertTrue(state is BlankState.Degraded)
        val degraded = state as BlankState.Degraded
        assertEquals("clock_injection_negative", degraded.reason)
        assertEquals(2, degraded.model.code)
    }

    @Test
    fun `degraded preview still carries copy key`() {
        val state = host.preview(scene = 3, nowMs = -5L)
        assertTrue(state is BlankState.Degraded)
        assertEquals("begonia.blank.flower_zero", (state as BlankState.Degraded).model.key)
    }

    @Test
    fun `empty state reason marks blank scene`() {
        val state = host.resolve(scene = 1, nowMs = 1700000003008L)
        assertEquals("blank_scene", (state as BlankState.Empty).reason)
    }

    @Test
    fun `funnel tallies states and per scene hits`() {
        val items = listOf(
            host.resolve(1, 1700000003009L),
            host.resolve(2, 1700000003010L),
            host.resolve(3, 1700000003011L),
            host.preview(1, 1700000003012L),
            host.resolve(9, 1700000003013L),
        )
        val stats = funnel.tally(items)
        assertEquals(5, stats.total)
        assertEquals(1, stats.ready)
        assertEquals(0, stats.degraded)
        assertEquals(3, stats.empty)
        assertEquals(1, stats.failed)
        assertEquals(2, stats.hitOf(1))
        assertEquals(1, stats.hitOf(2))
        assertEquals(1, stats.hitOf(3))
    }

    @Test
    fun `funnel counts degraded scene under degraded bucket`() {
        val items = listOf(
            host.resolve(1, -10L),
            host.preview(2, -20L),
        )
        val stats = funnel.tally(items)
        assertEquals(2, stats.total)
        assertEquals(2, stats.degraded)
        assertEquals(1, stats.hitOf(1))
        assertEquals(1, stats.hitOf(2))
    }

    @Test
    fun `empty funnel reports zero hits`() {
        val stats = funnel.tally(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0, stats.hitOf(1))
        assertEquals(0, stats.hitOf(2))
        assertEquals(0, stats.hitOf(3))
    }

    @Test
    fun `snapshot carries stable scene hit keys`() {
        val snapshot = BegoniablankStats.Empty.snapshot()
        assertEquals(0, snapshot["total"])
        assertEquals(0, snapshot["hitPetalZero"])
        assertEquals(0, snapshot["hitDiameterInvalid"])
        assertEquals(0, snapshot["hitFlowerZero"])
    }

    @Test
    fun `failed state echoes injected timestamp`() {
        val state = host.resolve(scene = 7, nowMs = 1700000003014L)
        assertEquals(1700000003014L, (state as BlankState.Failed).nowMs)
    }

    @Test
    fun `scene three preview returns ready flower zero copy`() {
        val state = host.preview(scene = 3, nowMs = 1700000003015L)
        assertTrue(state is BlankState.Ready)
        assertEquals("begonia.blank.flower_zero", (state as BlankState.Ready).model.key)
    }

    @Test
    fun `snapshot reports failed bucket count`() {
        val stats = funnel.tally(listOf(host.resolve(4, 1700000003016L)))
        assertEquals(1, stats.failed)
        assertEquals(1, stats.snapshot()["failed"])
    }

    @Test
    fun `scene two preview returns ready diameter invalid copy`() {
        val state = host.preview(scene = 2, nowMs = 1700000003017L)
        assertTrue(state is BlankState.Ready)
        assertEquals("begonia.blank.diameter_invalid", (state as BlankState.Ready).model.key)
        assertEquals(2, (state as BlankState.Ready).model.code)
    }
}
