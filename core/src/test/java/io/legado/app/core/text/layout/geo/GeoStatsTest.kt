package io.legado.app.core.text.layout.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 地名对照统计单测（纯 JVM，只用 org.junit）。
 *
 * 统计口径：提及总数 / 可解析数（唯一 + 歧义）/ 歧义数 / 首选平均分 / 最常见级别。
 */
class GeoStatsTest {

    private val resolver = PlaceResolver()

    private fun mention(
        raw: String,
        level: PlaceLevel = PlaceLevel.XIAN,
        context: String = "青州临淄",
    ) = PlaceMention(raw, "汉", level, 100, context)

    private fun place(name: String = "临淄") = ModernPlace(
        name, 36.0, 118.0, PlaceLevel.XIAN, "山东", "青州",
        dynastyLabel = "汉", eraStart = -100, eraEnd = 300,
    )

    /** ⑪ 统计与输入一致：唯一 1、歧义 1、无候选 1；平均分 0.80，众数级别 XIAN。 */
    @Test
    fun `stats match recorded inputs`() {
        // 改坏：歧义计入 resolved 口径错误，或平均分漏算 / 多算条目 → 本用例红。
        val stats = GeoStats()

        val unique = resolver.resolve(mention("临淄"), listOf(place()))
        stats.record(mention("临淄"), unique)

        val ambiguous = resolver.resolve(mention("临淄"), listOf(place(), place()))
        stats.record(mention("临淄"), ambiguous)

        val none = resolver.resolve(mention("南郭"), emptyList())
        stats.record(mention("南郭"), none)

        val snapshot = stats.snapshot()
        assertEquals(3, snapshot.mentions)
        assertEquals(2, snapshot.resolved)
        assertEquals(1, snapshot.ambiguous)
        assertEquals(0.80, snapshot.averageScore, 1e-9)
        assertEquals(PlaceLevel.XIAN, snapshot.topLevel)
    }

    /** 附：空输入快照全零，众数级别留空。 */
    @Test
    fun `empty stats snapshot is zeroed`() {
        val snapshot = GeoStats().snapshot()
        assertEquals(0, snapshot.mentions)
        assertEquals(0, snapshot.resolved)
        assertEquals(0, snapshot.ambiguous)
        assertEquals(0.0, snapshot.averageScore, 1e-9)
        assertNull(snapshot.topLevel)
    }
}
