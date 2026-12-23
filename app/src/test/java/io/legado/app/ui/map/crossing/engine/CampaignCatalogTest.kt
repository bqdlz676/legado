package io.legado.app.ui.map.crossing.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 战役选仗目录单测（纯 JVM，无 Robolectric / Android 依赖）。
 * 把守：合法条目映射 title/era/side；缺 title/era 给兜底文案；空列表返回空目录而非 null；
 * 重复 id 去重保留首条；坏 JSON 降级不崩。
 */
class CampaignCatalogTest {

    private fun catalog(vararg raw: CampaignCatalogRaw): CampaignCatalog =
        CampaignCatalog(CampaignCatalogSource { raw.toList() })

    @Test
    fun `合法条目正确映射 title era 与对阵双方名`() {
        val entries = catalog(
            CampaignCatalogRaw("actium", ACTIUM_JSON),
            CampaignCatalogRaw("bibi", BIBI_JSON),
        ).entries()
        assertEquals(2, entries.size)
        assertEquals("actium", entries[0].key)
        assertEquals("亚克兴海战", entries[0].title)
        assertEquals("前31", entries[0].era)
        assertEquals(listOf("屋大维", "安东尼/埃及"), entries[0].sideNames)
        assertEquals("bibi", entries[1].key)
        assertEquals("柏壁之战", entries[1].title)
        assertEquals("619", entries[1].era)
        assertEquals(listOf("唐", "刘武周"), entries[1].sideNames)
    }

    @Test
    fun `缺 title 与 era 给兜底文案`() {
        val entries = catalog(
            CampaignCatalogRaw("no-meta", """{ "id": "no-meta", "sides": [] }"""),
        ).entries()
        assertEquals(1, entries.size)
        assertEquals("no-meta", entries[0].key)
        assertEquals("未名之战", entries[0].title)
        assertEquals("年代待考", entries[0].era)
        assertTrue(entries[0].sideNames.isEmpty())
    }

    @Test
    fun `空列表返回空目录而非 null`() {
        val entries = catalog().entries()
        assertNotNull(entries)
        assertTrue(entries.isEmpty())
    }

    @Test
    fun `重复 id 去重且保留首条`() {
        val entries = catalog(
            CampaignCatalogRaw("dup", """{ "id": "dup", "title": "首条", "era": "前200" }"""),
            CampaignCatalogRaw("dup", """{ "id": "dup", "title": "次条", "era": "1935" }"""),
        ).entries()
        assertEquals(1, entries.size)
        assertEquals("dup", entries[0].key)
        assertEquals("首条", entries[0].title)
        assertEquals("前200", entries[0].era)
    }

    @Test
    fun `目录枚举抛错记入诊断台账且回落空目录`() {
        val catalog = CampaignCatalog(CampaignCatalogSource { throw IllegalStateException("list-broken") })
        assertTrue(catalog.entries().isEmpty())
        assertTrue(
            "枚举异常类别应留痕进台账",
            catalog.catalogDiagnostics().any { it.contains("IllegalStateException") },
        )
    }

    @Test
    fun `并发枚举失败追加诊断台账不丢失 快照不泄内部可变引用`() {
        val catalog = CampaignCatalog(CampaignCatalogSource { throw IllegalStateException("list-broken") })
        val threads = 8
        val perThread = 25
        val workers = (1..threads).map {
            Thread {
                repeat(perThread) { catalog.entries() }
            }.apply { start() }
        }
        workers.forEach { it.join() }

        // 并发追加每条故障都留痕，不丢条。
        assertEquals(threads * perThread, catalog.catalogDiagnostics().size)

        // getter 快照是独立新表：每次取都是新实例，内容与内部台账一致。
        val snapshot = catalog.catalogDiagnostics()
        assertNotSame(snapshot, catalog.catalogDiagnostics())
        assertEquals(snapshot, catalog.catalogDiagnostics())
        assertEquals(threads * perThread, catalog.catalogDiagnostics().size)
    }

    @Test
    fun `条目 JSON 解析失败记入诊断台账且回落兜底条目`() {
        val catalog = CampaignCatalog(CampaignCatalogSource {
            listOf(CampaignCatalogRaw("broken", "{{{not json"))
        })
        val entries = catalog.entries()
        assertEquals(1, entries.size)
        assertTrue(
            "坏条目 key 与解析异常类别应留痕进台账",
            catalog.catalogDiagnostics().any { it.contains("broken") && it.contains("解析失败") },
        )
    }

    @Test
    fun `坏 JSON 与空原文降级不崩并回落兜底`() {
        val entries = catalog(
            CampaignCatalogRaw("broken", "{{{not json"),
            CampaignCatalogRaw("blank", null),
        ).entries()
        assertEquals(2, entries.size)
        assertTrue(entries.all { it.title == "未名之战" && it.era == "年代待考" })
        assertTrue(entries.all { it.sideNames.isEmpty() })
    }

    private companion object {
        const val ACTIUM_JSON = """
        {
          "id": "actium",
          "title": "亚克兴海战",
          "era": "前31",
          "sides": [
            { "id": "octavian", "name": "屋大维" },
            { "id": "antony", "name": "安东尼/埃及" }
          ]
        }
        """

        const val BIBI_JSON = """
        {
          "id": "bibi",
          "title": "柏壁之战",
          "era": "619",
          "sides": [
            { "id": "tang", "name": "唐" },
            { "id": "liu", "name": "刘武周" }
          ]
        }
        """
    }
}
