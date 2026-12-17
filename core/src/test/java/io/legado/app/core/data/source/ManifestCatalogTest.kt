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

    /** `\uXXXX` 基本解码：BMP 汉字按码位还原，大小写 hex 均可，四位 hex 全部被消费。 */
    @Test
    fun `Unicode转义 基本码位解码为汉字`() {
        // 红点：hex 未消费导致字面十六进制泄漏，或码位换算错位，断言红。
        val upper = ManifestJson.parse("{\"s\":\"\\u4E2D\"}")
        val lower = ManifestJson.parse("{\"s\":\"\\u4e2d\"}")
        assertEquals("大写 hex 解码为 中", "中", ManifestJson.str(ManifestJson.obj(upper)["s"]))
        assertEquals("小写 hex 解码为 中", "中", ManifestJson.str(ManifestJson.obj(lower)["s"]))
    }

    /** 代理对：高位 + 低位 `\u` 拼成增补平面 emoji，UTF-16 两 Char 依次落串。 */
    @Test
    fun `Unicode转义 高低位代理对拼成增补字符`() {
        // 红点：第二个 \u 的反斜杠 / u 未消费，或代理对劈成两个孤立代理，断言红。
        val root = ManifestJson.parse("{\"s\":\"\\ud83d\\ude00\"}")
        assertEquals("代理对拼成 😀", "😀", ManifestJson.str(ManifestJson.obj(root)["s"]))
    }

    /** 非法 `\u`：不足四位 / 非 hex / 孤立高位代理，抛异常由入口收口为 null。 */
    @Test
    fun `畸形输入 非法Unicode转义返null`() {
        // 红点：非法 \u 被放行成字面泄漏或落残缺串，断言红。
        assertNull("hex 不足四位返 null", ManifestJson.parse("\"\\u4e2\""))
        assertNull("hex 含非 hex 字符返 null", ManifestJson.parse("\"\\u4g2d\""))
        assertNull("孤立高位代理返 null", ManifestJson.parse("\"\\ud83d\""))
    }
}
