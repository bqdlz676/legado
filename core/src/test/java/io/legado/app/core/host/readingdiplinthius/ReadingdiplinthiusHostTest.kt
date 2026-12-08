package io.legado.app.core.host.readingdiplinthius

import io.legado.app.core.host.readingdiplinthius.ReadingdiplinthiusEvent
import io.legado.app.core.host.readingdiplinthius.ReadingdiplinthiusHost
import io.legado.app.core.host.readingdiplinthius.ReadingdiplinthiusMark
import io.legado.app.core.host.readingdiplinthius.ReadingdiplinthiusStage
import io.legado.app.core.host.readingdiplinthius.ReadingdiplinthiusStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双砖道状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingdiplinthiusHostTest {

    @Test
    fun `fresh host starts empty with zero flow and not jostling`() {
        val h = ReadingdiplinthiusHost()
        assertEquals(ReadingdiplinthiusStage.Empty, h.stage)
        assertEquals(0f, h.state.flow, 1e-6f)
        assertFalse(h.state.jostling)
    }

    @Test
    fun `set rows lands ready with configured rows`() {
        val h = ReadingdiplinthiusHost()
        h.dispatch(ReadingdiplinthiusEvent.SetRows(5))
        assertEquals(ReadingdiplinthiusStage.Ready, h.stage)
        assertEquals(5, h.state.spec.rows)
    }

    @Test
    fun `full aisle and one row compute full flow`() {
        val h = ReadingdiplinthiusHost()
        h.dispatch(ReadingdiplinthiusEvent.SetRows(1))
        h.dispatch(ReadingdiplinthiusEvent.SetAisle(2400))
        assertEquals(1f, h.state.flow, 1e-6f)
        assertEquals(ReadingdiplinthiusStage.Ready, h.stage)
    }

    @Test
    fun `narrow aisle and ten rows compute low flow`() {
        val h = ReadingdiplinthiusHost()
        h.dispatch(ReadingdiplinthiusEvent.SetRows(10))
        h.dispatch(ReadingdiplinthiusEvent.SetAisle(500))
        assertEquals(0.1458f, h.state.flow, 1e-3f)
    }

    @Test
    fun `mid aisle and five rows compute mid flow`() {
        val h = ReadingdiplinthiusHost()
        h.dispatch(ReadingdiplinthiusEvent.SetRows(5))
        h.dispatch(ReadingdiplinthiusEvent.SetAisle(1450))
        assertEquals(0.5896f, h.state.flow, 1e-3f)
    }

    @Test
    fun `rows below one and above ten both clamp`() {
        val h = ReadingdiplinthiusHost()
        h.dispatch(ReadingdiplinthiusEvent.SetRows(0))
        assertEquals(1, h.state.spec.rows)
        h.dispatch(ReadingdiplinthiusEvent.SetRows(12))
        assertEquals(10, h.state.spec.rows)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingdiplinthiusStage.Degraded, h.stage)
    }

    @Test
    fun `aisle below five hundred and above twenty four hundred both clamp`() {
        val h = ReadingdiplinthiusHost()
        h.dispatch(ReadingdiplinthiusEvent.SetRows(5))
        h.dispatch(ReadingdiplinthiusEvent.SetAisle(300))
        assertEquals(500, h.state.spec.aisleMm)
        h.dispatch(ReadingdiplinthiusEvent.SetAisle(3000))
        assertEquals(2400, h.state.spec.aisleMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `narrow aisle marks jostling and counts`() {
        val h = ReadingdiplinthiusHost()
        h.dispatch(ReadingdiplinthiusEvent.SetRows(5))
        h.dispatch(ReadingdiplinthiusEvent.SetAisle(700))
        assertTrue(h.state.jostling)
        assertEquals(1, h.stats.jostlingCount)
        assertEquals(ReadingdiplinthiusStage.Degraded, h.stage)
        assertEquals(ReadingdiplinthiusMark.JOSTLING, h.lastMark)
    }

    @Test
    fun `aisle at eight hundred stays not jostling`() {
        val h = ReadingdiplinthiusHost()
        h.dispatch(ReadingdiplinthiusEvent.SetRows(5))
        h.dispatch(ReadingdiplinthiusEvent.SetAisle(800))
        assertFalse(h.state.jostling)
        assertEquals(0, h.stats.jostlingCount)
    }

    @Test
    fun `repeated same rows is idempotent and state unchanged`() {
        val h = ReadingdiplinthiusHost()
        h.dispatch(ReadingdiplinthiusEvent.SetRows(5))
        val before = h.state.flow
        h.dispatch(ReadingdiplinthiusEvent.SetRows(5))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingdiplinthiusMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.flow, 1e-6f)
        assertEquals(5, h.state.spec.rows)
    }

    @Test
    fun `repeated same aisle is idempotent`() {
        val h = ReadingdiplinthiusHost()
        h.dispatch(ReadingdiplinthiusEvent.SetRows(5))
        h.dispatch(ReadingdiplinthiusEvent.SetAisle(1450))
        h.dispatch(ReadingdiplinthiusEvent.SetAisle(1450))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1450, h.state.spec.aisleMm)
    }

    @Test
    fun `aisle before rows is rejected and stays empty`() {
        val h = ReadingdiplinthiusHost()
        h.dispatch(ReadingdiplinthiusEvent.SetAisle(1450))
        assertEquals(ReadingdiplinthiusStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingdiplinthiusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingdiplinthiusHost()
        h.dispatch(ReadingdiplinthiusEvent.SetRows(0))
        h.dispatch(ReadingdiplinthiusEvent.SetAisle(300))
        h.dispatch(ReadingdiplinthiusEvent.Reset)
        assertEquals(ReadingdiplinthiusStage.Empty, h.stage)
        assertEquals(0, h.state.spec.rows)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingdiplinthiusHost()
        h.dispatch(ReadingdiplinthiusEvent.SetRows(0))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingdiplinthiusStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设排数 + 设过道两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingdiplinthiusHost()
        h.dispatch(ReadingdiplinthiusEvent.SetRows(5))
        h.dispatch(ReadingdiplinthiusEvent.SetAisle(1450))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设排数 1、过道未设取 0，顺畅度 = 0/2400×0.7 + (10−1)/9×0.3 = 0.3。
    @Test
    fun `rows only blends zero aisle part`() {
        val h = ReadingdiplinthiusHost()
        h.dispatch(ReadingdiplinthiusEvent.SetRows(1))
        assertEquals(0.3f, h.state.flow, 1e-6f)
    }
}
