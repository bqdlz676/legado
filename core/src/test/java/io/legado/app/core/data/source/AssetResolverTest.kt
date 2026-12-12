package io.legado.app.core.data.source

import io.legado.app.core.data.DataDomain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * [AssetResolver] 分级解析单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖五场景：清单缺失、域未登记、文件缺失、字节数漂移、正常路径；另附真实清单抽样
 * 20 条跨 calendar / entity / astro / map / people / dict 六域口径对版断言。
 */
class AssetResolverTest {

    /** 内存装配：files 为路径 → 字节；manifestJson 为空串时清单落空目录。 */
    private fun resolverWith(files: Map<String, ByteArray>, manifestJson: String?): AssetResolver {
        val source = MapAssetSource { path ->
            when (path) {
                ManifestCatalog.MANIFEST_PATH -> manifestJson?.toByteArray(Charsets.UTF_8)
                else -> files[path]
            }
        }
        val catalog = if (manifestJson == null) ManifestCatalog.empty() else ManifestCatalog.load(source)
        return AssetResolver(source, catalog)
    }

    /** 一件两条目样例清单：measure 33 字节、currency 33 字节。 */
    private val twoEntryManifest = """
        {
          "entries": [
            {"path": "entity/measure.tsv", "domain": "ENTITY", "rows": 3, "bytes": 33,
             "sha256": "a", "generator": "g", "snapshot": null},
            {"path": "entity/currency.tsv", "domain": "ENTITY", "rows": 4, "bytes": 33,
             "sha256": "b", "generator": "g", "snapshot": null}
          ]
        }
    """.trimIndent()

    @Test
    fun `清单缺失 在场文件落Unlisted 降级可读`() {
        val resolver = resolverWith(mapOf("entity/measure.tsv" to ByteArray(33)), null)
        val asset = resolver.resolve(DataDomain.MEASURE, "entity/measure.tsv")
        assertNotNull("解析结果不应为 null", asset)
        assertEquals("清单缺失应 Unlisted", ResolveStatus.Unlisted, asset!!.status)
        assertTrue("Unlisted 仍应带可读句柄", asset.handle != null)
        assertNull("Unlisted 无清单条目", asset.manifest)
        assertNotNull("降级原因应留痕", asset.degradeReason)
        assertFalse("Unlisted 不应标 healthy", asset.healthy)
    }

    @Test
    fun `域未登记 契约与清单双缺 降级可读`() {
        val resolver = resolverWith(mapOf("entity/animal.tsv" to ByteArray(20)), twoEntryManifest)
        // PERSON 域下查 animal 表：注册表契约无此资产，清单条目里也没有此路径。
        val asset = resolver.resolve(DataDomain.PERSON, "entity/animal.tsv")
        assertNotNull("解析结果不应为 null", asset)
        assertEquals("双缺应 Unlisted", ResolveStatus.Unlisted, asset!!.status)
        assertNull("契约未登记应为 null", asset.contract)
        assertTrue("未登记仍应带可读句柄", asset.handle != null)
        assertNotNull("降级原因应留痕", asset.degradeReason)
    }

    @Test
    fun `文件缺失 落Missing 句柄null并记issue`() {
        val resolver = resolverWith(emptyMap(), twoEntryManifest)
        val asset = resolver.resolve(DataDomain.CURRENCY, "entity/currency.tsv")
        assertNotNull("Missing 也应返回结果对象", asset)
        assertEquals("文件缺失应 Missing", ResolveStatus.Missing, asset!!.status)
        assertNull("Missing 句柄应为 null", asset.handle)
        assertNotNull("降级原因应留痕", asset.degradeReason)
        val snapshot = resolver.degradationSnapshot()
        assertTrue("Missing 应记入降级缓冲", snapshot.any { it.path == "entity/currency.tsv" })
    }

    @Test
    fun `字节数漂移 落Drifted 可读并记issue`() {
        val resolver = resolverWith(mapOf("entity/measure.tsv" to ByteArray(40)), twoEntryManifest)
        val asset = resolver.resolve(DataDomain.MEASURE, "entity/measure.tsv")
        assertEquals("字节不符应 Drifted", ResolveStatus.Drifted, asset!!.status)
        assertTrue("Drifted 仍应带可读句柄", asset.handle != null)
        assertNotNull("漂移原因应留痕", asset.degradeReason)
        val snapshot = resolver.degradationSnapshot()
        assertTrue("Drifted 应记入降级缓冲", snapshot.any { it.path == "entity/measure.tsv" })
    }

    @Test
    fun `正常路径 清单登记且字节相符 标healthy`() {
        val resolver = resolverWith(mapOf("entity/measure.tsv" to ByteArray(33)), twoEntryManifest)
        val asset = resolver.resolve(DataDomain.MEASURE, "entity/measure.tsv")
        assertEquals("相符应 Healthy", ResolveStatus.Healthy, asset!!.status)
        assertTrue("Healthy 应标 healthy", asset.healthy)
        assertNull("Healthy 无降级原因", asset.degradeReason)
        assertNotNull("Healthy 应带清单条目", asset.manifest)
    }

    @Test
    fun `真实清单抽样二十条 跨六域 口径对版`() {
        val assetsDir = locateAssetsDir()
        if (assetsDir != null) {
            // 完整检出：真实清单在场，跑 20 条跨六域抽样口径对版。
            val source = FileAssetSource(assetsDir)
            val catalog = ManifestCatalog.load(source)
            assertTrue("真实清单应在场", catalog.available)
            val resolver = AssetResolver(source, catalog)

            // 六域抽样：calendar 5 / entity 5 / astro 3 / map 2 / people 3 / dict 2，合计 20。
            // 域参数只影响注册表契约核对；清单核对按路径，无契约条目 contract=null 不阻断读取。
            val sample = listOf(
                "calendar/ganzhi_days.tsv" to DataDomain.CALENDAR,
                "calendar/ganzhi_years.tsv" to DataDomain.CALENDAR,
                "calendar/solar_terms.tsv" to DataDomain.CALENDAR,
                "calendar/new_moons.tsv" to DataDomain.CALENDAR,
                "calendar/shushu_tables.tsv" to DataDomain.CALENDAR,
                "entity/measure.tsv" to DataDomain.MEASURE,
                "entity/currency.tsv" to DataDomain.CURRENCY,
                "entity/animal.tsv" to DataDomain.INFRA,
                "entity/architecture.tsv" to DataDomain.INFRA,
                "entity/food.tsv" to DataDomain.INFRA,
                "astro/asterisms.csv" to DataDomain.ASTERISM,
                "astro/asterism_members.csv" to DataDomain.ASTERISM,
                "astro/stars.csv" to DataDomain.INFRA,
                "map/ancient/ancient_coords.tsv" to DataDomain.ANCIENT_COORD,
                "map/ancient/ancient_places.tsv" to DataDomain.INFRA,
                "person.txt" to DataDomain.PERSON,
                "person_core.txt" to DataDomain.PERSON,
                "people/person_relation.tsv" to DataDomain.PERSON,
                "char_dict.txt" to DataDomain.DICT,
                "char_pinyin.txt" to DataDomain.DICT,
            )
            assertEquals("抽样应正好 20 条", 20, sample.size)

            for ((path, domain) in sample) {
                assertNotNull("清单应登记 $path", catalog.entryOf(path))
                val check = catalog.verifySize(path, source)
                assertTrue("字节核对应 Match 或 Drifted：$path",
                    check is SizeCheck.Match || check is SizeCheck.Drifted)
                val asset = resolver.resolve(domain, path)
                assertNotNull("解析结果不应为 null：$path", asset)
                assertNotNull("应带可读句柄：$path", asset!!.handle)
                // 仅字节相符才标 healthy；实测漂移件降级可读，issue 已入降级缓冲。
                if (check is SizeCheck.Match) assertTrue("相符应标 healthy：$path", asset.healthy)
            }
        } else {
            // 缺件环境（core 纯 JVM 单测 / CI 稀疏树未检出仓内 assets）：
            // 不用 assumeTrue 静默跳过；显式钉住缺席契约——空目录 available=false；
            // 解析未在场文件落 Missing，句柄 null 并留可读降级原因。
            val emptyCatalog = ManifestCatalog.empty()
            assertFalse("缺清单目录 available 应为 false", emptyCatalog.available)
            val fallback = resolverWith(emptyMap(), null)
            val missing = fallback.resolve(DataDomain.CALENDAR, "calendar/ganzhi_days.tsv")
            assertNotNull("Missing 也应返回结果对象", missing)
            assertEquals("缺件应落 Missing", ResolveStatus.Missing, missing!!.status)
            assertNull("Missing 句柄应为 null", missing.handle)
            assertNotNull("缺件降级原因应留痕", missing.degradeReason)
        }
    }

    /** 沿 user.dir 向上最多六级找仓内 assets 目录；找不到返回 null。 */
    private fun locateAssetsDir(): File? {
        var dir = File(System.getProperty("user.dir"))
        repeat(6) {
            val candidate = File(dir, "app/src/main/assets")
            if (File(candidate, "data_manifest.json").isFile) return candidate
            dir = dir.parentFile ?: return null
        }
        return null
    }
}
