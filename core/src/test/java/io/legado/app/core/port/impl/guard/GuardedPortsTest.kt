package io.legado.app.core.port.impl.guard

import io.legado.app.core.port.ArtifactChapterRange
import io.legado.app.core.port.ArtifactHit
import io.legado.app.core.port.ArtifactMatchSource
import io.legado.app.core.port.ArtifactQueryRequest
import io.legado.app.core.port.ArtifactQueryResult
import io.legado.app.core.port.FetchFailure
import io.legado.app.core.port.FetchOutcome
import io.legado.app.core.port.FetchRequest
import io.legado.app.core.port.GeoPoint
import io.legado.app.core.port.MAX_QUERY_LIMIT
import io.legado.app.core.port.TerrainSnapshot
import io.legado.app.core.port.impl.memory.MemoryArtifactQueryPort
import io.legado.app.core.port.impl.memory.MemoryFetchPort
import io.legado.app.core.port.impl.memory.MemoryVisionPort
import io.legado.app.core.port.VisionOutcome
import io.legado.app.core.port.VisionQuery
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * guard 档契约单测（纯 JVM）：钉死三件守卫包装的参数收敛口径——空白 / 负值 / 超长 / 越界统一
 * 落封闭错误分型，不触达下游、不抛异常；调用次数与失败次数经 [CallCounter] 双路留痕。
 */
class GuardedPortsTest {

    private fun sampleHit() = ArtifactHit(
        id = "1",
        primaryName = "山",
        category = "草木",
        snippet = "南山",
        source = ArtifactMatchSource.PRIMARY_NAME,
    )

    private val snapshotOk = TerrainSnapshot(emptyList(), available = true)
    private val observer = GeoPoint(30.0, 106.0, 500.0)
    private val target = GeoPoint(30.1, 106.1, 520.0)

    // ---- CallCounter 直测 ----

    @Test
    fun `counter advances by Long deltas and derives successes`() {
        val counter = CallCounter()
        assertEquals(0L, counter.calls())
        assertEquals(0L, counter.failures())
        assertEquals(0L, counter.successes())

        counter.recordCall(5L)
        counter.recordFailure(2L)
        assertEquals(5L, counter.calls())
        assertEquals(2L, counter.failures())
        assertEquals(3L, counter.successes())
    }

    @Test
    fun `counter clamps negative deltas and reset zeroes both readings`() {
        val counter = CallCounter()
        counter.recordCall(5L)
        counter.recordFailure(2L)

        counter.recordCall(-3L)
        counter.recordFailure(-1L)
        assertEquals(5L, counter.calls())
        assertEquals(2L, counter.failures())

        counter.reset()
        assertEquals(0L, counter.calls())
        assertEquals(0L, counter.failures())
    }

    // ---- ArtifactQueryPort ----

    @Test
    fun `guard artifact delegates valid query and counts success`() {
        val counter = CallCounter()
        val delegate = MemoryArtifactQueryPort()
        delegate.register("山", listOf(sampleHit()))
        val guard = GuardedArtifactQueryPort(delegate, counter)

        val result = guard.query(ArtifactQueryRequest(keyword = "山"))
        assertEquals(true, result is ArtifactQueryResult.Found)
        assertEquals(1L, counter.calls())
        assertEquals(0L, counter.failures())
        assertEquals(1L, counter.successes())
    }

    @Test
    fun `guard artifact converges blank keyword into InsufficientData`() {
        val counter = CallCounter()
        val guard = GuardedArtifactQueryPort(MemoryArtifactQueryPort(), counter)

        val result = guard.query(ArtifactQueryRequest(keyword = "   "))
        assertEquals(true, result is ArtifactQueryResult.InsufficientData)
        assertEquals(1L, counter.calls())
        assertEquals(1L, counter.failures())
    }

    @Test
    fun `guard artifact converges non-positive and over-limit and oversized keyword`() {
        val counter = CallCounter()
        val guard = GuardedArtifactQueryPort(MemoryArtifactQueryPort(), counter)

        val zeroLimit = guard.query(ArtifactQueryRequest(keyword = "山", limit = 0))
        assertEquals(true, zeroLimit is ArtifactQueryResult.InsufficientData)

        val overLimit = guard.query(ArtifactQueryRequest(keyword = "山", limit = MAX_QUERY_LIMIT + 1))
        assertEquals(true, overLimit is ArtifactQueryResult.InsufficientData)

        val longKeyword = guard.query(ArtifactQueryRequest(keyword = "山".repeat(65)))
        assertEquals(true, longKeyword is ArtifactQueryResult.InsufficientData)

        assertEquals(3L, counter.calls())
        assertEquals(3L, counter.failures())
    }

    @Test
    fun `guard artifact converges reversed chapter range`() {
        val counter = CallCounter()
        val guard = GuardedArtifactQueryPort(MemoryArtifactQueryPort(), counter)

        val result = guard.query(
            ArtifactQueryRequest(
                keyword = "山",
                chapterRange = ArtifactChapterRange(fromChapter = 5, toChapter = 2),
            ),
        )
        assertEquals(true, result is ArtifactQueryResult.InsufficientData)
        assertEquals(1L, counter.failures())
    }

    @Test
    fun `guard artifact counts delegate Unavailable as failure`() {
        val counter = CallCounter()
        val delegate = MemoryArtifactQueryPort(ready = false)
        val guard = GuardedArtifactQueryPort(delegate, counter)

        val result = guard.query(ArtifactQueryRequest(keyword = "山"))
        assertEquals(true, result is ArtifactQueryResult.Unavailable)
        assertEquals(1L, counter.failures())
    }

    // ---- FetchPort ----

    @Test
    fun `guard fetch delegates valid request and counts success`() {
        val counter = CallCounter()
        val delegate = MemoryFetchPort()
        delegate.register("https://example.com/a", FetchOutcome.Success(200, ByteArray(0), "text/plain"))
        val guard = GuardedFetchPort(delegate, counter)

        val outcome = guard.fetch(FetchRequest(url = "https://example.com/a"))
        assertEquals(true, outcome is FetchOutcome.Success)
        assertEquals(1L, counter.calls())
        assertEquals(0L, counter.failures())
    }

    @Test
    fun `guard fetch converges blank and overlong url into malformed failure`() {
        val counter = CallCounter()
        val guard = GuardedFetchPort(MemoryFetchPort(), counter)

        val blank = guard.fetch(FetchRequest(url = "   "))
        assertEquals(true, blank is FetchOutcome.Failure)
        assertEquals(FetchFailure.MALFORMED_URL, (blank as FetchOutcome.Failure).reason)

        val long = guard.fetch(FetchRequest(url = "https://example.com/" + "x".repeat(2048)))
        assertEquals(true, long is FetchOutcome.Failure)
        assertEquals(FetchFailure.MALFORMED_URL, (long as FetchOutcome.Failure).reason)

        assertEquals(2L, counter.calls())
        assertEquals(2L, counter.failures())
    }

    @Test
    fun `guard fetch converges blank method and counts delegate failure`() {
        val counter = CallCounter()
        val delegate = MemoryFetchPort()
        val guard = GuardedFetchPort(delegate, counter)

        val blankMethod = guard.fetch(FetchRequest(url = "https://example.com/a", method = "  "))
        assertEquals(true, blankMethod is FetchOutcome.Failure)
        assertEquals(FetchFailure.UNKNOWN, (blankMethod as FetchOutcome.Failure).reason)

        val delegateMiss = guard.fetch(FetchRequest(url = "https://example.com/b"))
        assertEquals(true, delegateMiss is FetchOutcome.Failure)

        assertEquals(2L, counter.calls())
        assertEquals(2L, counter.failures())
    }

    // ---- VisionPort ----

    @Test
    fun `guard vision delegates valid query and counts success`() {
        val counter = CallCounter()
        val delegate = MemoryVisionPort()
        delegate.register(target, VisionOutcome.Visible(1.25))
        val guard = GuardedVisionPort(delegate, counter)

        val outcome = guard.lineOfSight(VisionQuery(observer, target, snapshotOk))
        assertEquals(true, outcome is VisionOutcome.Visible)
        assertEquals(1L, counter.calls())
        assertEquals(0L, counter.failures())
    }

    @Test
    fun `guard vision converges out-of-range coordinate and unavailable snapshot`() {
        val counter = CallCounter()
        val guard = GuardedVisionPort(MemoryVisionPort(), counter)

        val badCoord = guard.lineOfSight(
            VisionQuery(observer, GeoPoint(95.0, 106.0, null), snapshotOk),
        )
        assertEquals(true, badCoord is VisionOutcome.Unknown)

        val deadSnapshot = guard.lineOfSight(
            VisionQuery(observer, target, TerrainSnapshot(emptyList(), available = false)),
        )
        assertEquals(true, deadSnapshot is VisionOutcome.Unknown)

        assertEquals(2L, counter.calls())
        assertEquals(2L, counter.failures())
    }

    @Test
    fun `guard vision counts delegate Unknown as failure`() {
        val counter = CallCounter()
        val guard = GuardedVisionPort(MemoryVisionPort(), counter)

        val outcome = guard.lineOfSight(VisionQuery(observer, target, snapshotOk))
        assertEquals(true, outcome is VisionOutcome.Unknown)
        assertEquals(1L, counter.failures())
    }
}
