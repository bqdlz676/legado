package io.legado.app.help.place

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 审计缺口 18-5 · 世界地名批量入库通路验收。覆盖：正常解析（英/汉双字段）、表头剥离、
 * 坏行丢弃计数、越界经纬丢弃、真实资产 ≥500 条双键可查、空输入兜底、灌入 D3 目录可查且参考层恒 low。
 * 宿主 JVM 纯逻辑测试，不依赖 android.Context。
 */
class WorldPlacesTsvTest {

    private val header = "# name\tname_zh\tlon\tlat\tkind\tepoch\tsource\tconfidence"

    @Test
    fun `解析正常样例行 英名汉名与坐标出处字段落位`() {
        val lines = listOf(
            header,
            "Abu Dhabi\tAbu Dhabi\t54.39696\t24.45118\tsettlement\t\tgeonames:zip:AE\thigh",
            "Kyoto\t京都\t135.76800\t35.01160\tcapital\t\tworld_place.txt\tmedium",
        ).asSequence()

        val result = WorldPlacesTsv.parse(lines)
        assertEquals(2, result.loaded)
        assertEquals(0, result.skipped)
        assertNotNull(result.header)

        val abu = result.places.first()
        assertEquals("Abu Dhabi", abu.name)
        assertEquals(54.39696, abu.lon, 0.00001)
        assertEquals(24.45118, abu.lat, 0.00001)
        assertEquals("settlement", abu.kind)
        assertEquals("geonames:zip:AE", abu.source)
        assertEquals("high", abu.confidence)

        val kyoto = result.places.last()
        assertEquals("Kyoto", kyoto.name)
        assertEquals("京都", kyoto.nameZh)
        assertEquals("medium", kyoto.confidence)

        val index = WorldPlacesIndex(result.places)
        assertTrue(index.findByName("Kyoto").isNotEmpty())
        assertTrue(index.findByNameZh("京都").isNotEmpty())
        assertTrue(index.find("Abu Dhabi").isNotEmpty())
    }

    @Test
    fun `表头行剥离记录 不进入库列表`() {
        val result = WorldPlacesTsv.parse(
            listOf(header, "Osaka\t大阪\t135.50230\t34.69370\tcapital\t\tworld_place.txt\tmedium").asSequence()
        )
        assertEquals(header, result.header)
        assertEquals(1, result.loaded)
        assertEquals(0, result.skipped)
        assertEquals("Osaka", result.places.first().name)
    }

    @Test
    fun `坏行按列数不足 非数坐标 空名 计数丢弃不崩`() {
        val lines = listOf(
            "OnlyName\tOnlyName",
            "BadLon\tBadLon\tnot-a-number\t24.45\tsettlement\t\tgeonames:zip:XX\tlow",
            "\tBlank\t54.39\t24.45\tsettlement\t\tgeonames:zip:XX\tlow",
        ).asSequence()
        val result = WorldPlacesTsv.parse(lines)
        assertEquals(0, result.loaded)
        assertEquals(3, result.skipped)
        assertTrue(result.places.isEmpty())
    }

    @Test
    fun `经度纬度越界 计入丢弃不入库`() {
        val lines = listOf(
            "LonOutOfRange\tLonOutOfRange\t181.00000\t24.45118\tsettlement\t\tgeonames:zip:XX\tlow",
            "LatOutOfRange\tLatOutOfRange\t54.39696\t-91.00000\tsettlement\t\tgeonames:zip:XX\tlow",
            "Valid\tValid\t54.39696\t24.45118\tsettlement\t\tgeonames:zip:AE\thigh",
        ).asSequence()
        val result = WorldPlacesTsv.parse(lines)
        assertEquals(1, result.loaded)
        assertEquals(2, result.skipped)
        assertEquals("Valid", result.places.first().name)
    }

    @Test
    fun `真实合并表 五百条以上 英名汉名索引均可查`() {
        val file = projectPath("app/src/main/assets/map/modern/world_places_merged.tsv")
        val result = WorldPlacesTsv.parse(file.readText().lineSequence())
        assertTrue("入库条数应 ≥500，实得 ${result.loaded}", result.loaded >= 500)
        assertTrue("坏行/重复条数不应为负：${result.skipped}", result.skipped >= 0)

        val index = WorldPlacesIndex(result.places)
        assertEquals(result.loaded, index.size)
        assertTrue("英名应可查：Abu Dhabi", index.findByName("Abu Dhabi").isNotEmpty())
        assertTrue("汉名应可查：万隆", index.findByNameZh("万隆").isNotEmpty())
        assertTrue("双键合流应可查：京都", index.find("京都").isNotEmpty())
    }

    @Test
    fun `空输入 返回空结果 索引查询不崩`() {
        val result = WorldPlacesTsv.parse(emptySequence())
        assertEquals(0, result.loaded)
        assertEquals(0, result.skipped)
        assertEquals(null, result.header)
        val index = WorldPlacesIndex(result.places)
        assertEquals(0, index.size)
        assertTrue(index.find("任何地名").isEmpty())
        assertTrue(index.findByName("").isEmpty())
    }

    @Test
    fun `灌入 D3 目录后 PlaceDict 与 PlaceStore 双口可查 参考层恒 low`() {
        val places = listOf(
            WorldPlace("Nagasaki", "长崎", 129.87370, 32.75030, "capital", "", "world_place.txt", "medium"),
            WorldPlace("Test Harbor", "试港", 100.0, 13.0, "settlement", "前31", "geonames:zip:XX", "high"),
        )
        val idx = WorldPlacesLoader.registerPlaces(places)

        val entries = PlaceDict.find("长崎")
        assertTrue("D3 目录应按汉名命中长崎", entries.isNotEmpty())
        val entry = entries.first()
        assertTrue("世界地名登记为今址参考层", entry.refLayer)
        assertEquals("参考层置信度恒 low", PlaceConfidence.LOW, entry.confidence)
        assertNotNull(entry.geo?.lng)
        assertNotNull(entry.geo?.lat)

        val storeHits = WorldPlacesLoader.store().queryByName("长崎")
        assertTrue("PlaceStore 分域口应可查长崎", storeHits.isNotEmpty())
        assertTrue("PlaceStore 分域口为共享单例（21-3）", WorldPlacesLoader.store() === WorldPlacesLoader.store())
        assertEquals(129.87370, storeHits.first().longitude!!, 0.00001)
        assertFalse(idx.findByName("Nagasaki").isEmpty())
    }

    private fun projectPath(path: String): File {
        var root = File(requireNotNull(System.getProperty("user.dir")))
        repeat(6) {
            val candidate = File(root, path)
            if (candidate.exists()) return candidate
            root = root.parentFile ?: error("Project root not found for: $path")
        }
        error("Project path not found: $path")
    }
}
