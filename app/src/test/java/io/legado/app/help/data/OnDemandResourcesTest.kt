package io.legado.app.help.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 按需下载大资源清单（切片 21-7 / 审计缺口 21-7）宿主 JVM 单测。
 *
 * 覆盖口径：
 *  1. 清单非空且 id / 入口键唯一，元数据字段不空缺；
 *  2. 未知 id / 未知入口键返 null，不抛、不崩；
 *  3. 缺件条目能命中离线占位，占位为程序化 / 种子口径；
 *  4. 首启必需集不含任何按需项，missable 条目不参与首启必需判定；
 *  5. 登记入口键对齐代码里真实存在的读取点（globe 种类名 / assets 路径）；
 *  6. 瓦片族按目录前缀反查命中。
 *
 * 本类只测纯 JVM 清单层；真机飞行模式冷启动链路仍归人判缺口，不在此冒充运行时结论。
 */
class OnDemandResourcesTest {

    @Test
    fun `清单非空且 id 与入口键唯一`() {
        val catalog = OnDemandResources.catalog
        assertTrue("清单至少登记一条按需大资源", catalog.size >= 2)

        val ids = catalog.map { it.id }
        assertEquals("id 有重复", ids.toSet().size, ids.size)

        val entryKeys = catalog.map { it.entryKey }
        assertEquals("入口键有重复", entryKeys.toSet().size, entryKeys.size)

        catalog.forEach { res ->
            assertTrue("id 为空：$res", res.id.isNotBlank())
            assertTrue("标题为空：${res.id}", res.title.isNotBlank())
            assertTrue("入口键为空：${res.id}", res.entryKey.isNotBlank())
            assertTrue("数据域为空：${res.id}", res.domain.isNotBlank())
            assertNotNull("缺离线占位：${res.id}", res.placeholder)
            assertTrue("占位类别键为空：${res.id}", res.placeholder.kind.isNotBlank())
            assertTrue("占位说明为空：${res.id}", res.placeholder.label.isNotBlank())
        }
    }

    @Test
    fun `未知 id 返回 null 且不崩`() {
        val unknown = "no-such-resource-${System.nanoTime()}"
        assertNull(OnDemandResources.get(unknown))
        assertNull(OnDemandResources.placeholderFor(unknown))
        assertFalse("未登记 id 不应判为可缺", OnDemandResources.isMissable(unknown))
        assertNull(OnDemandResources.byEntryKey(unknown))
        assertNull(OnDemandResources.placeholderForEntry(unknown))
        assertNull(OnDemandResources.findByAssetPath(unknown))
    }

    @Test
    fun `缺件条目命中离线占位且为程序化兜底`() {
        val entry = OnDemandResources.get("day_satellite")
        assertNotNull(entry)
        assertEquals("day_satellite", entry!!.id)

        val placeholder = OnDemandResources.placeholderFor("day_satellite")
        assertNotNull(placeholder)
        assertTrue("占位必须可离线成图", placeholder!!.procedural)
        assertTrue(placeholder.kind.isNotBlank())

        // DataAssets 族：按完整路径反查世界地名表占位。
        val placePlaceholder =
            OnDemandResources.placeholderForEntry("map/modern/world_places_merged.tsv")
        assertNotNull(placePlaceholder)
        assertTrue(placePlaceholder!!.procedural)
    }

    @Test
    fun `首启必需集不包含任何按需可缺项`() {
        val required = OnDemandResources.firstStartRequiredIds()
        assertNotNull(required)
        assertTrue("按需大资源一律不进首启必需集", required.isEmpty())

        OnDemandResources.catalog.forEach { res ->
            assertTrue("清单条目应首启可缺：${res.id}", res.missable)
            assertTrue("清单条目应判为 missable：${res.id}", OnDemandResources.isMissable(res.id))
            assertFalse(
                "清单条目不应参与首启必需集：${res.id}",
                OnDemandResources.requiredForFirstStart(res.id),
            )
            assertFalse(
                "首启必需集不应收录按需项：${res.id}",
                res.id in required,
            )
        }
    }

    @Test
    fun `登记入口键对齐真实读取点`() {
        // globe offline 族：入口键 = TextureKind 枚举名。
        assertEquals("DAY_SATELLITE", OnDemandResources.byEntryKey("DAY_SATELLITE")?.entryKey)
        assertEquals("sky_density_l9", OnDemandResources.byEntryKey("SKY_DENSITY_L9")?.id)
        assertEquals("sky_density_l11", OnDemandResources.byEntryKey("SKY_DENSITY_L11")?.id)

        // DataAssets 族：入口键 = assets 相对路径。
        assertEquals(
            "world_places_merged",
            OnDemandResources.byEntryKey("map/modern/world_places_merged.tsv")?.id,
        )
        assertEquals(
            "terrain_dem_world",
            OnDemandResources.byEntryKey("map/heightmaps/world/")?.id,
        )
        assertEquals(
            "terrain_dem_battle",
            OnDemandResources.byEntryKey("map/heightmaps/battle/")?.id,
        )
    }

    @Test
    fun `瓦片族路径按目录前缀反查命中`() {
        val worldTile = "map/heightmaps/world/z6/123_45.png"
        assertEquals("terrain_dem_world", OnDemandResources.findByAssetPath(worldTile)?.id)

        val battleTile = "map/heightmaps/battle/z10/actium/569_390.png"
        assertEquals("terrain_dem_battle", OnDemandResources.findByAssetPath(battleTile)?.id)

        // 前缀边界：其它目录路径不应被高程瓦片前缀误命中。
        assertNull(OnDemandResources.findByAssetPath("map/satellite/z0.jpg"))
    }
}
