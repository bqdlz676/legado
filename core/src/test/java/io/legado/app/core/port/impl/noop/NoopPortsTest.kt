package io.legado.app.core.port.impl.noop

import io.legado.app.core.port.ArtifactQueryPort
import io.legado.app.core.port.ArtifactQueryRequest
import io.legado.app.core.port.ArtifactQueryResult
import io.legado.app.core.port.FetchOutcome
import io.legado.app.core.port.FetchFailure
import io.legado.app.core.port.FetchPort
import io.legado.app.core.port.FetchRequest
import io.legado.app.core.port.GeoPoint
import io.legado.app.core.port.TerrainSnapshot
import io.legado.app.core.port.VisionOutcome
import io.legado.app.core.port.VisionPort
import io.legado.app.core.port.VisionQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * noop 档契约单测（纯 JVM）：钉死三件空实现的返回值语义——恒封闭分型、绝不 `null`、绝不抛；
 * 工厂按类型取件且每次给新实例。
 */
class NoopPortsTest {

    private val sampleRequest = ArtifactQueryRequest(keyword = "山")
    private val sampleFetch = FetchRequest(url = "https://example.com/sample")
    private val sampleVision = VisionQuery(
        observer = GeoPoint(30.0, 106.0, 500.0),
        target = GeoPoint(30.1, 106.1, 520.0),
        snapshot = TerrainSnapshot(emptyList(), available = true),
    )

    // ---- ArtifactQueryPort ----

    @Test
    fun `noop artifact reports data source not ready`() {
        val port = NoopArtifactQueryPort()
        assertFalse(port.isDataSourceReady())
    }

    @Test
    fun `noop artifact query closes into Unavailable without null or throw`() {
        val port = NoopArtifactQueryPort()
        val result = port.query(sampleRequest)
        assertNotNull(result)
        assertEquals(true, result is ArtifactQueryResult.Unavailable)
        assertTrue((result as ArtifactQueryResult.Unavailable).reason.isNotBlank())
    }

    @Test
    fun `noop artifact exposes an empty hit list constant`() {
        assertEquals(0, NoopArtifactQueryPort.EMPTY_HITS.size)
    }

    // ---- FetchPort ----

    @Test
    fun `noop fetch closes into unreachable failure without null or throw`() {
        val port = NoopFetchPort()
        val outcome = port.fetch(sampleFetch)
        assertNotNull(outcome)
        assertEquals(true, outcome is FetchOutcome.Failure)
        val failure = outcome as FetchOutcome.Failure
        assertEquals(FetchFailure.NETWORK_UNREACHABLE, failure.reason)
        assertNotNull(failure.detail)
        assertTrue(failure.detail!!.isNotBlank())
    }

    // ---- VisionPort ----

    @Test
    fun `noop vision closes into Unknown without null or throw`() {
        val port = NoopVisionPort()
        val outcome = port.lineOfSight(sampleVision)
        assertNotNull(outcome)
        assertEquals(true, outcome is VisionOutcome.Unknown)
        assertTrue((outcome as VisionOutcome.Unknown).reason.isNotBlank())
    }

    // ---- NoopFactory ----

    @Test
    fun `factory returns typed noop instances for every port`() {
        val artifact: ArtifactQueryPort = NoopFactory.artifactQuery()
        val fetch: FetchPort = NoopFactory.fetch()
        val vision: VisionPort = NoopFactory.vision()

        assertEquals(true, artifact is NoopArtifactQueryPort)
        assertEquals(true, fetch is NoopFetchPort)
        assertEquals(true, vision is NoopVisionPort)
    }

    @Test
    fun `factory hands out a fresh instance on each call`() {
        val first = NoopFactory.artifactQuery()
        val second = NoopFactory.artifactQuery()
        assertNotSame(first, second)
    }
}
