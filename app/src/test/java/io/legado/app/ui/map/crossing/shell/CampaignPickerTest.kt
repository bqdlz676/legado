package io.legado.app.ui.map.crossing.shell

import io.legado.app.ui.map.crossing.engine.CampaignRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P2-10 选仗目录接线壳层单测（纯 JVM，不启 Compose / Robolectric）。
 *
 * 把守：目录条目 → 行视图映射；sideNames 空走占位文案；title/era 缺项回落既有兜底；
 * 空源返空列表不抛；坏行丢弃后剩余顺序与源一致；同 id 去重保留首条；key 归一化；
 * 装配兜底三路径（reader 抛错 / 返 null / 空 armies）均落到降级控制器，壳层不抛异常。
 */
class CampaignPickerTest {

    private val files = mapOf(
        "actium.json" to ACTIUM_JSON,
        "bibi.json" to BIBI_JSON,
        "no-meta.json" to NO_META_JSON,
        "dup.json" to DUP_FIRST_JSON,
        "dup2.json" to DUP_SECOND_JSON,
        "broken.json" to BROKEN_JSON,
    )

    private val reader = CampaignAssetReader { path ->
        files[path.removePrefix("map/campaigns/")]
    }

    private val lister = CampaignAssetLister {
        files.keys.toTypedArray()
    }

    private fun entries() = CampaignShellAssets.catalog(reader, lister).entries()

    @Test
    fun `entry view carries title era and opponents joined`() {
        val views = mapCampaignEntries(entries())
        assertEquals(5, views.size)
        val first = views.first { it.key == "actium" }
        assertEquals("亚克兴海战", first.title)
        assertEquals("前31", first.era)
        assertEquals("屋大维 / 安东尼/埃及", first.opponents)
    }

    @Test
    fun `empty side names fall back to placeholder label`() {
        val views = mapCampaignEntries(entries())
        val noMeta = views.first { it.key == "no-meta" }
        assertEquals(OPPONENTS_PLACEHOLDER, noMeta.opponents)
        assertTrue(noMeta.opponents.isNotBlank())
    }

    @Test
    fun `fallback title and era preserved through view mapping`() {
        val views = mapCampaignEntries(entries())
        val noMeta = views.first { it.key == "no-meta" }
        assertEquals("未名之战", noMeta.title)
        assertEquals("年代待考", noMeta.era)
    }

    @Test
    fun `empty source returns empty list without throwing`() {
        val emptyLister = CampaignAssetLister { emptyArray() }
        val emptyEntries = CampaignShellAssets.catalog(reader, emptyLister).entries()
        assertTrue(emptyEntries.isEmpty())
        assertTrue(mapCampaignEntries(emptyEntries).isEmpty())
    }

    @Test
    fun `bad rows kept order and duplicates keep first occurrence`() {
        val views = mapCampaignEntries(entries())
        // 枚举按文件名排序：actium / bibi / broken / dup（dup2 同 id 被去重）/ no-meta
        val ordered = views.map { it.key }
        assertEquals(listOf("actium", "bibi", "broken", "dup", "no-meta"), ordered)
        val dup = views.first { it.key == "dup" }
        assertEquals("首条", dup.title)
        assertEquals("前200", dup.era)
    }

    @Test
    fun `key normalization strips extension trims and lowercases`() {
        assertEquals("actium", CampaignShellAssets.normalizeCampaignKey("Actium.JSON"))
        assertEquals("chishui", CampaignShellAssets.normalizeCampaignKey("  chishui.json "))
        assertEquals("gaixia", CampaignShellAssets.normalizeCampaignKey("gaixia"))
        assertNull(CampaignShellAssets.normalizeCampaignKey(".json"))
        assertNull(CampaignShellAssets.normalizeCampaignKey("  "))
        assertNull(CampaignShellAssets.normalizeCampaignKey(null))
    }

    @Test
    fun `enumeration keeps json files only and sorted`() {
        val mixed = CampaignAssetLister {
            arrayOf("bibi.json", "actium.JSON", "notes.txt", "dup.json")
        }
        val names = CampaignShellAssets.enumerateJsonFiles(mixed)
        assertEquals(listOf("actium.JSON", "bibi.json", "dup.json"), names)
    }

    @Test
    fun `reader throwing falls back to degraded controller`() {
        val throwing = CampaignAssetReader { throw IllegalStateException("boom") }
        val controller = CampaignShellAssets.repository(throwing).load("boom", ownSideId = null)
        assertTrue(controller.degraded)
        assertTrue(controller.warnings.any { it.isNotBlank() })
    }

    @Test
    fun `reader returning null falls back to degraded controller`() {
        val nullReader = CampaignAssetReader { null }
        val controller = CampaignShellAssets.repository(nullReader).load("missing", ownSideId = null)
        assertTrue(controller.degraded)
    }

    @Test
    fun `empty armies falls back to degraded controller`() {
        val repo: CampaignRepository = CampaignShellAssets.repository(CampaignAssetReader { EMPTY_ARMIES_JSON })
        val controller = repo.load("empty", ownSideId = null)
        assertTrue(controller.definition.armies.isEmpty())
        assertTrue(controller.definition.degraded)
        assertTrue(controller.definition.warnings.any { it.contains("armies") })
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

        const val NO_META_JSON = """
        { "id": "no-meta", "sides": [] }
        """

        const val DUP_FIRST_JSON = """
        { "id": "dup", "title": "首条", "era": "前200" }
        """

        const val DUP_SECOND_JSON = """
        { "id": "dup", "title": "次条", "era": "1935" }
        """

        const val BROKEN_JSON = "{{{not json"

        const val EMPTY_ARMIES_JSON = """
        {
          "id": "empty",
          "title": "空阵",
          "era": "1935",
          "armies": []
        }
        """
    }
}
