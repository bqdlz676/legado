package io.legado.app.core.port.impl.memory

import io.legado.app.core.port.ArtifactHit
import io.legado.app.core.port.ArtifactMatchSource
import io.legado.app.core.port.ArtifactQueryRequest
import io.legado.app.core.port.ArtifactQueryResult
import io.legado.app.core.port.FetchFailure
import io.legado.app.core.port.FetchOutcome
import io.legado.app.core.port.FetchRequest
import io.legado.app.core.port.GeoPoint
import io.legado.app.core.port.TerrainSnapshot
import io.legado.app.core.port.VisionOutcome
import io.legado.app.core.port.VisionQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * memory 档契约单测（纯 JVM）：钉死三件内存实现的查表语义、容量上限、最旧淘汰与整体清空；
 * 未登记入口一律落封闭失败 / 未知分型，不回 `null`。
 */
class MemoryPortsTest {

    private fun sampleHit(name: String) = ArtifactHit(
        id = name,
        primaryName = name,
        category = "草木",
        snippet = "注记-$name",
        source = ArtifactMatchSource.PRIMARY_NAME,
    )

    private val sampleSnapshot = TerrainSnapshot(emptyList(), available = true)
    private val observer = GeoPoint(30.0, 106.0, 500.0)
    private val targetA = GeoPoint(30.1, 106.1, 520.0)
    private val targetB = GeoPoint(30.2, 106.2, 540.0)

    // ---- ArtifactQueryPort ----

    @Test
    fun `memory artifact serves registered hits and reports size`() {
        val port = MemoryArtifactQueryPort()
        assertEquals(0, port.size())

        port.register("山", listOf(sampleHit("山")))
        assertEquals(1, port.size())

        val result = port.query(ArtifactQueryRequest(keyword = "山"))
        assertEquals(true, result is ArtifactQueryResult.Found)
        val hits = (result as ArtifactQueryResult.Found).hits
        assertEquals(1, hits.size)
        assertEquals("山", hits.first().primaryName)
    }

    @Test
    fun `memory artifact closes unknown keyword into NoHit`() {
        val port = MemoryArtifactQueryPort()
        port.register("山", listOf(sampleHit("山")))

        val result = port.query(ArtifactQueryRequest(keyword = "水"))
        assertEquals(true, result is ArtifactQueryResult.NoHit)
    }

    @Test
    fun `memory artifact evicts oldest beyond capacity`() {
        val port = MemoryArtifactQueryPort(capacity = 2)
        port.register("甲", listOf(sampleHit("甲")))
        port.register("乙", listOf(sampleHit("乙")))
        val evicted = port.register("丙", listOf(sampleHit("丙")))

        assertEquals("甲", evicted)
        assertEquals(2, port.size())
        assertEquals(true, port.query(ArtifactQueryRequest(keyword = "甲")) is ArtifactQueryResult.NoHit)
        assertEquals(true, port.query(ArtifactQueryRequest(keyword = "丙")) is ArtifactQueryResult.Found)
    }

    @Test
    fun `memory artifact clear empties registry`() {
        val port = MemoryArtifactQueryPort()
        port.register("山", listOf(sampleHit("山")))
        port.clear()

        assertEquals(0, port.size())
        assertEquals(true, port.query(ArtifactQueryRequest(keyword = "山")) is ArtifactQueryResult.NoHit)
    }

    // ---- FetchPort ----

    @Test
    fun `memory fetch serves registered outcome and closes unknown url into failure`() {
        val port = MemoryFetchPort()
        val success = FetchOutcome.Success(200, ByteArray(0), "text/plain")
        port.register("https://example.com/a", success)

        val hit = port.fetch(FetchRequest(url = "https://example.com/a"))
        assertEquals(true, hit is FetchOutcome.Success)
        assertEquals(200, (hit as FetchOutcome.Success).statusCode)

        val miss = port.fetch(FetchRequest(url = "https://example.com/b"))
        assertEquals(true, miss is FetchOutcome.Failure)
        assertEquals(FetchFailure.NETWORK_UNREACHABLE, (miss as FetchOutcome.Failure).reason)
    }

    @Test
    fun `memory fetch evicts oldest url beyond capacity and clear resets`() {
        val port = MemoryFetchPort(capacity = 1)
        port.register("https://example.com/1", FetchOutcome.Success(200, ByteArray(0), null))
        val evicted = port.register("https://example.com/2", FetchOutcome.Success(201, ByteArray(0), null))

        assertEquals("https://example.com/1", evicted)
        assertEquals(1, port.size())
        assertEquals(true, port.fetch(FetchRequest(url = "https://example.com/1")) is FetchOutcome.Failure)

        port.clear()
        assertEquals(0, port.size())
        assertEquals(true, port.fetch(FetchRequest(url = "https://example.com/2")) is FetchOutcome.Failure)
    }

    // ---- VisionPort ----

    @Test
    fun `memory vision serves registered outcome and closes unknown target into Unknown`() {
        val port = MemoryVisionPort()
        port.register(targetA, VisionOutcome.Visible(1.25))

        val hit = port.lineOfSight(VisionQuery(observer, targetA, sampleSnapshot))
        assertEquals(true, hit is VisionOutcome.Visible)
        assertEquals(1.25, (hit as VisionOutcome.Visible).distanceKm, 1e-9)

        val miss = port.lineOfSight(VisionQuery(observer, targetB, sampleSnapshot))
        assertEquals(true, miss is VisionOutcome.Unknown)
    }

    @Test
    fun `memory vision evicts oldest target beyond capacity and clear resets`() {
        val port = MemoryVisionPort(capacity = 1)
        port.register(targetA, VisionOutcome.Visible(1.0))
        val evicted = port.register(targetB, VisionOutcome.Visible(2.0))

        assertEquals(targetA, evicted)
        assertEquals(1, port.size())
        assertEquals(true, port.lineOfSight(VisionQuery(observer, targetA, sampleSnapshot)) is VisionOutcome.Unknown)

        port.clear()
        assertEquals(0, port.size())
        assertEquals(true, port.lineOfSight(VisionQuery(observer, targetB, sampleSnapshot)) is VisionOutcome.Unknown)
    }

    // ---- MemoryCapacity 直测 ----

    @Test
    fun `capacity tracker evicts oldest, tracks membership and clears`() {
        val tracker = MemoryCapacity<String>(2)
        assertEquals(2, tracker.maxEntries())

        tracker.insert("k1")
        tracker.insert("k2")
        assertEquals(2, tracker.size())
        assertTrue(tracker.contains("k1"))

        val evicted = tracker.insert("k3")
        assertEquals("k1", evicted)
        assertFalse(tracker.contains("k1"))
        assertTrue(tracker.contains("k3"))
        assertEquals(2, tracker.size())

        tracker.clear()
        assertEquals(0, tracker.size())
        assertFalse(tracker.contains("k3"))
        assertNull(tracker.insert("k4"))
    }
}
