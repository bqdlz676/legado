package io.legado.app.core.data.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AncientCoords] 古地名坐标单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：同名异地全量返回、就近检索半径过滤、半径非正返空表、越界 / 非数值坐标跳过、
 * 同点距离为零、网格桶不做 O(n²) 全表扫；另附真实坐标表集成测。
 * 每条用例标注「改坏哪条检索规则会让它红」。
 */
class AncientCoordsTest {

    /** 地名样本：两条同名「万年县」（同名异地）、一条远距万载、一条越界、一条非数值。 */
    private val coordsSample = buildString {
        appendLine("# name\tkind\tlon\tlat\tmethod\tanchor\tconfidence")
        appendLine("万年县\tcounty\t117.00201\t28.69777\tmodern-county-seat\t今地万年县\thigh")
        appendLine("万载\tcounty\t114.34286\t28.23505\tmodern-county-seat\t今地万载县\thigh")
        appendLine("万年县\tcounty\t117.10000\t28.70000\tmodern-county-seat\t同名异地\tmedium")
        appendLine("越界\tterrain\t999.0\t28.0\tmethod\t经度越界应跳过\tlow")
        appendLine("非数值\tcounty\tabc\t28.0\tmethod\t经度非数值应跳过\tlow")
    }

    /** 装配内联样本。 */
    private fun load(): AncientCoords = AncientCoords.fromText(coordsSample)

    /** 同名异地：按名返回全部命中，不按年代筛（消歧归上层）。 */
    @Test
    fun `同名异地 全量返回`() {
        val places = load().coordOf("万年县")
        assertEquals(2, places.size)
        assertTrue("未登记地名返空表", load().coordOf("洛阳").isEmpty())
    }

    /** 就近检索：半径内命中近点，远距条目按大圆距离排除。 */
    @Test
    fun `就近检索 半径过滤 近点命中`() {
        val places = load().nearest(117.0, 28.7, 50.0)
        assertEquals("半径 50km 内只留两条万年县", 2, places.size)
        assertTrue("万载距约 255km，应被排除", places.none { it.name == "万载" })
        assertEquals("就近结果按距离升序", "万年县", places.first().name)
    }

    /** 半径非正：返空表，不进网格检索。 */
    @Test
    fun `半径非正 返空表`() {
        assertTrue(load().nearest(117.0, 28.7, 0.0).isEmpty())
        assertTrue(load().nearest(117.0, 28.7, -10.0).isEmpty())
    }

    /** 坏行：经度越界 / 非数值坐标跳过，不进索引。 */
    @Test
    fun `越界非数值 跳过不进索引`() {
        val coords = load()
        assertEquals("三条合法坐标入册", 3, coords.loaded["ancient_coords"])
        assertEquals("两条坏行", 2, coords.skipped["ancient_coords"])
        assertTrue("越界地名不可查", coords.coordOf("越界").isEmpty())
        assertTrue("非数值地名不可查", coords.coordOf("非数值").isEmpty())
    }

    /** 大圆距离：同点距离为零；已知两点距离落在常识区间。 */
    @Test
    fun `大圆距离 同点为零 常识区间`() {
        val zero = AncientCoords.haversineKm(117.0, 28.7, 117.0, 28.7)
        assertEquals(0.0, zero, 1e-9)
        // 北京（116.4, 39.9）→ 上海（121.5, 31.2）约 1067 km，落 900–1200 km 区间即口径正确。
        val beijingToShanghai = AncientCoords.haversineKm(116.4, 39.9, 121.5, 31.2)
        assertTrue("京沪距离应在 900–1200 km，实际 $beijingToShanghai", beijingToShanghai in 900.0..1200.0)
    }

    /** 网格邻域：查询点落在桶边界时仍能扫到邻格条目，不漏近点。 */
    @Test
    fun `网格桶边界 邻格不漏近点`() {
        // 117.002 与查询点 116.999 跨 1° 桶边界（116 桶 / 117 桶），仍应被邻格扫到。
        val places = load().nearest(116.999, 28.7, 50.0)
        assertEquals(2, places.size)
    }

    /** null 文本降级：空表，检索返空表，不抛异常。 */
    @Test
    fun `null文本 空表降级`() {
        val empty = AncientCoords.fromText(null)
        assertTrue(empty.coordOf("万年县").isEmpty())
        assertTrue(empty.nearest(117.0, 28.7, 50.0).isEmpty())
    }

    /** 集成测：真实坐标表存在时行数达契约下限；缺件 skip。 */
    @Test
    fun `集成测 真实古地名坐标表行数对账`() {
        val text = ParseTestAssets.readText("map/ancient/ancient_coords.tsv")
        if (text != null) {
            val coords = AncientCoords.fromText(text)
            assertTrue("坐标表 ≥10515，实际 ${coords.loaded["ancient_coords"]}", coords.loaded["ancient_coords"]!! >= 10515)
            assertTrue("真实表至少能就近出点", coords.nearest(110.0, 30.0, 500.0).isNotEmpty())
        } else {
            // null 文本降级：空表，检索返空表，不抛异常（AncientCoords.kt:125-126,133；
            // 对照本类 `null文本 空表降级`）。
            val empty = AncientCoords.fromText(null)
            assertTrue("缺件降级 地名检索返空表", empty.coordOf("万年县").isEmpty())
            assertTrue("缺件降级 就近检索返空表", empty.nearest(117.0, 28.7, 50.0).isEmpty())
        }
    }
}
