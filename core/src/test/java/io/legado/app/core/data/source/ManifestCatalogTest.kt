package io.legado.app.core.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ManifestCatalog] 清单目录单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：条目索引字段口径、域汇总、字节数核对三态（Match / Drifted / Unlisted）；
 * 清单缺失与畸形 JSON 回落空目录且 available=false，不抛异常。
 */
class ManifestCatalogTest {

    /** 样例清单：历法一条 + 名物一条，字段口径对齐 data_manifest.json。 */
    private val sampleManifest = """
        {
          "schemaVersion": 1,
          "entryCount": 2,
          "domains": {
            "CALENDAR": {"label": "历法", "files": 1, "rows": 2, "bytes": 22},
            "ENTITY": {"label": "名物", "files": 1, "rows": 3, "bytes": 33}
          },
          "entries": [
            {"path": "calendar/ganzhi_years.tsv", "domain": "CALENDAR", "rows": 2, "bytes": 22,
             "sha256": "abc123", "generator": "legacy:no-generator", "snapshot": null},
            {"path": "entity/measure.tsv", "domain": "ENTITY", "rows": 3, "bytes": 33,
             "sha256": "def456", "generator": "build-measure-table", "snapshot": "2026-12-03"}
          ]
        }
    """.trimIndent()

    /** 样例文件字节：measure 33 字节、years 22 字节，与清单口径对齐。 */
    private fun sampleSource() = MapAssetSource { path ->
        when (path) {
            ManifestCatalog.MANIFEST_PATH -> sampleManifest.toByteArray(Charsets.UTF_8)
            "entity/measure.tsv" -> ByteArray(33)
            "calendar/ganzhi_years.tsv" -> ByteArray(22)
            else -> null
        }
    }

    @Test
    fun `清单载入 条目字段与域汇总对齐`() {
        val catalog = ManifestCatalog.load(sampleSource())
        assertTrue("清单在场应 available", catalog.available)
        assertEquals("登记条目数应为 2", 2, catalog.size())

        val entry = catalog.entryOf("entity/measure.tsv")
        assertEquals("域应登记为 ENTITY", "ENTITY", entry?.domain)
        assertEquals("行数应回源清单", 3, entry?.rows)
        assertEquals("字节数应回源清单", 33L, entry?.bytes)
        assertEquals("摘要应回源清单", "def456", entry?.sha256)
        assertEquals("生成器应回源清单", "build-measure-table", entry?.generator)
        assertEquals("快照应回源清单", "2026-12-03", entry?.snapshot)

        val stat = catalog.domainStats("CALENDAR")
        assertEquals("域展示名应回源清单", "历法", stat?.label)
        assertEquals("域文件数应回源清单", 1, stat?.files)
        assertEquals("域行数应回源清单", 2L, stat?.rows)
        assertEquals("域字节数应回源清单", 22L, stat?.bytes)
    }

    @Test
    fun `字节数核对 相符落Match 不符落Drifted 无登记落Unlisted`() {
        val catalog = ManifestCatalog.load(sampleSource())
        val source = sampleSource()

        assertTrue("字节相符应 Match", catalog.verifySize("entity/measure.tsv", source) is SizeCheck.Match)

        val driftedSource = MapAssetSource { path ->
            if (path == "entity/measure.tsv") ByteArray(40) else null
        }
        val drifted = catalog.verifySize("entity/measure.tsv", driftedSource)
        assertTrue("字节不符应 Drifted", drifted is SizeCheck.Drifted)
        assertEquals("期望字节应取清单口径", 33L, (drifted as SizeCheck.Drifted).expected)
        assertEquals("实测字节应取源口径", 40L, drifted.actual)

        assertTrue("清单无登记路径应 Unlisted",
            catalog.verifySize("entity/unknown.tsv", source) is SizeCheck.Unlisted)
    }

    @Test
    fun `清单缺失 回落空目录不抛异常`() {
        val source = MapAssetSource { null }
        val catalog = ManifestCatalog.load(source)
        assertFalse("缺清单应 available=false", catalog.available)
        assertEquals("空目录条目数为 0", 0, catalog.size())
        assertNull("缺清单条目应 null", catalog.entryOf("entity/measure.tsv"))
        assertNull("缺清单域汇总应 null", catalog.domainStats("CALENDAR"))
        assertTrue("缺清单核对应 Unlisted",
            catalog.verifySize("entity/measure.tsv", source) is SizeCheck.Unlisted)
    }

    @Test
    fun `清单畸形JSON 回落空目录不抛异常`() {
        val broken = MapAssetSource {
            if (it == ManifestCatalog.MANIFEST_PATH) "{ 这不是 JSON".toByteArray() else null
        }
        val catalog = ManifestCatalog.load(broken)
        assertFalse("畸形清单应 available=false", catalog.available)
        assertEquals("空目录条目数为 0", 0, catalog.size())
    }
}
