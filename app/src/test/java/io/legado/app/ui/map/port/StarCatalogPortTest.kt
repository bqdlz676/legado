package io.legado.app.ui.map.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-241 [StarCatalogPort] 三态契约与 [InMemoryStarCatalogPort] 取样口径单测。
 *
 * 纯 JVM：不引 Android / 资产管理器类型。三态落点：未装载 → 空网格；装载中 → 稀疏 1/8；
 * 失败 → 网格 + 原因。每条断言给具体期望值，不断言恒真。
 */
class StarCatalogPortTest {

    private fun seed(count: Int): List<StarPoint> = List(count) { i ->
        StarPoint(
            id = "s%02d".format(i + 1),
            raDeg = (i * 10.0) % 360.0,
            decDeg = (i - 8) * 10.0,
            magnitude = 2.0,
        )
    }

    @Test
    fun `initial state is unloaded with empty grid`() {
        val catalog = InMemoryStarCatalogPort(seed(16))
        val state = catalog.load()
        assertEquals(CatalogPhase.UNLOADED, state.phase)
        assertTrue(state.stars.isEmpty())
        assertNull(state.reason)
        assertTrue(state.gridVisible)
    }

    @Test
    fun `unloaded sample returns empty list`() {
        val catalog = InMemoryStarCatalogPort(seed(16))
        assertTrue(catalog.sampleByFov(60f, 10).isEmpty())
    }

    @Test
    fun `loading state sparse keeps every eighth entry`() {
        val catalog = InMemoryStarCatalogPort(seed(16))
        catalog.beginLoading()
        val state = catalog.load()
        assertEquals(CatalogPhase.LOADING, state.phase)
        assertEquals(2, state.stars.size)
    }

    @Test
    fun `loading sparse entries are first and ninth of seed`() {
        val catalog = InMemoryStarCatalogPort(seed(16))
        catalog.beginLoading()
        val ids = catalog.load().stars.map { it.id }
        assertEquals(listOf("s01", "s09"), ids)
    }

    @Test
    fun `loading sample returns sparse slice under full fov`() {
        val catalog = InMemoryStarCatalogPort(seed(16))
        catalog.beginLoading()
        val sample = catalog.sampleByFov(180f, 10)
        assertEquals(2, sample.size)
        assertEquals(listOf("s01", "s09"), sample.map { it.id })
    }

    @Test
    fun `failed state carries nonblank reason`() {
        val catalog = InMemoryStarCatalogPort(seed(16))
        catalog.markFailed("assets/stars.csv 缺失")
        val state = catalog.load()
        assertEquals(CatalogPhase.FAILED, state.phase)
        assertEquals("assets/stars.csv 缺失", state.reason)
        assertTrue(state.stars.isEmpty())
    }

    @Test
    fun `failed sample returns empty list`() {
        val catalog = InMemoryStarCatalogPort(seed(16))
        catalog.markFailed("解析坏行")
        assertTrue(catalog.sampleByFov(60f, 10).isEmpty())
    }

    @Test
    fun `ready state exposes full seed`() {
        val catalog = InMemoryStarCatalogPort(seed(16))
        catalog.markReady()
        val state = catalog.load()
        assertEquals(CatalogPhase.READY, state.phase)
        assertEquals(16, state.stars.size)
    }

    @Test
    fun `ready sample is capped by maxCount`() {
        val catalog = InMemoryStarCatalogPort(seed(16))
        catalog.markReady()
        val sample = catalog.sampleByFov(180f, 5)
        assertEquals(5, sample.size)
        assertEquals("s01", sample.first().id)
    }

    @Test
    fun `ready sample filters declination band by fov`() {
        val catalog = InMemoryStarCatalogPort(seed(16))
        catalog.markReady()
        val sample = catalog.sampleByFov(20f, 10)
        assertEquals(listOf("s08", "s09", "s10"), sample.map { it.id })
    }

    @Test
    fun `maxCount zero returns empty list`() {
        val catalog = InMemoryStarCatalogPort(seed(16))
        catalog.markReady()
        assertTrue(catalog.sampleByFov(180f, 0).isEmpty())
    }

    @Test
    fun `negative maxCount returns empty list`() {
        val catalog = InMemoryStarCatalogPort(seed(16))
        catalog.markReady()
        assertTrue(catalog.sampleByFov(180f, -3).isEmpty())
    }

    @Test
    fun `empty seed ready sample is empty`() {
        val catalog = InMemoryStarCatalogPort(emptyList())
        catalog.markReady()
        assertTrue(catalog.sampleByFov(180f, 10).isEmpty())
        assertTrue(catalog.load().stars.isEmpty())
    }

    @Test
    fun `unloaded state keeps grid placeholder visible`() {
        val catalog = InMemoryStarCatalogPort(seed(16))
        assertTrue(catalog.load().gridVisible)
    }

    @Test
    fun `failed state still keeps grid visible`() {
        val catalog = InMemoryStarCatalogPort(seed(16))
        catalog.markFailed("离线包未就位")
        assertTrue(catalog.load().gridVisible)
    }
}
