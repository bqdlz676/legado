package io.legado.app.ui.map.globe.astro.ui

import io.legado.app.data.entities.StarEntity
import io.legado.app.ui.map.globe.astro.data.StarCatalog
import io.legado.app.ui.map.globe.astro.data.StarStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Sheet 坐标行回退链纯 JVM 单测（§十四.4：星名 / 星官 / 星等 / 赤经赤纬）。
 *
 * 覆盖：实体坐标优先；实体缺失回落目录索引；store 为空 / 主键未收录返回 null（不渲染坐标行）。
 * 纯 JVM：不碰 Compose 运行时与 AssetManager。
 */
class SkySheetCoordsTest {

    private fun catalogRow(id: Long, ra: String, dec: String): Array<String> = arrayOf(
        id.toString(), "TYC", ra, dec, "1.0", "", "", "25", "224750", "0.3", "", "81.37", "And",
    )

    private fun storeWith(id: Long, ra: String, dec: String): StarStore =
        StarStore(StarCatalog.parseRows(listOf(catalogRow(id, ra, dec))))

    private fun entity(id: Long = 1L, ra: Double, dec: Double) = StarEntity(
        id = id,
        raDeg = ra,
        decDeg = dec,
        magVt = 1.0,
        constellation = "And",
    )

    @Test
    fun `实体坐标优先 格式化为 RA Dec 串`() {
        val e = entity(ra = 20.0, dec = 30.0)
        assertEquals("RA 20.00° Dec +30.00°", resolveSheetCoords(null, e, 1L))
    }

    @Test
    fun `实体缺失 回落目录索引坐标`() {
        val store = storeWith(1L, "20.0", "30.0")
        assertEquals("RA 20.00° Dec +30.00°", resolveSheetCoords(store, null, 1L))
    }

    @Test
    fun `store 为空 返回 null 不渲染坐标行`() {
        assertNull(resolveSheetCoords(null, null, 1L))
    }

    @Test
    fun `主键未收录目录 返回 null`() {
        val store = storeWith(1L, "20.0", "30.0")
        assertNull(resolveSheetCoords(store, null, 7L))
    }
}
