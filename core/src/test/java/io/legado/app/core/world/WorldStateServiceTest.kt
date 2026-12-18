package io.legado.app.core.world

import io.legado.app.core.data.source.AssetSource
import io.legado.app.core.data.source.FileAssetSource
import io.legado.app.core.data.source.MapAssetSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * 世界状态只读快照单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖（对齐 GAP-P0-20261218-05 小单 1 验收锚点）：
 * 1. 四季预设可解析：雾曲线 / 物象键 / 地表材质键逐字段落进快照；
 * 2. 缺字段回落内置默认，缺预设 / 畸形 JSON 不崩；
 * 3. 快照不可变 + 不变量：fog_end > fog_start、timeOfDay ∈ [0,24]、zoomTier ≥ 0；
 * 4. 仓内真实资产回源：四份 shipped JSON 可被同一读取口解析，物象名与总纲口径一致。
 */
class WorldStateServiceTest {

    /** 按季节 wire 键装配内存资产源；null 表示缺件，回落内置默认。 */
    private fun sourceWith(seasonJson: Map<String, String?>): AssetSource =
        MapAssetSource { path ->
            seasonJson.entries.firstOrNull { path == "${SeasonPreset.PRESET_DIR}/${it.key}.json" }
                ?.value?.toByteArray(Charsets.UTF_8)
        }

    private fun springJson(): String = """
        {
          "schema_version": 1,
          "season": "spring",
          "label": "春",
          "fog_start": 260.0,
          "fog_end": 900.0,
          "fog_color": "#DCE8D8",
          "flora_tokens": [
            { "token": "peach_blossom", "label": "春桃" }
          ],
          "surface_material": "grass_spring"
        }
    """.trimIndent()

    @Test
    fun `四季预设 逐字段落进快照`() {
        val source = sourceWith(
            mapOf(
                "spring" to springJson(),
                "summer" to """
                    {"season": "summer", "fog_start": 280.0, "fog_end": 960.0,
                     "fog_color": "#D8EFE8", "flora_tokens": [{"token": "lotus", "label": "夏荷"}],
                     "surface_material": "grass_summer"}
                """.trimIndent(),
                "autumn" to """
                    {"season": "autumn", "fog_start": 240.0, "fog_end": 820.0,
                     "fog_color": "#EADFC6", "flora_tokens": [{"token": "chrysanthemum", "label": "秋菊"}],
                     "surface_material": "soil_autumn"}
                """.trimIndent(),
                "winter" to """
                    {"season": "winter", "fog_start": 200.0, "fog_end": 700.0,
                     "fog_color": "#E7ECF3", "flora_tokens": [{"token": "snowflake", "label": "冬雪"}],
                     "surface_material": "snow_winter"}
                """.trimIndent(),
            ),
        )
        val service = WorldStateService(source)

        val spring = service.presetFor(Season.SPRING)
        assertEquals(260.0, spring.fogStart, 1e-9)
        assertEquals(900.0, spring.fogEnd, 1e-9)
        assertEquals("#DCE8D8", spring.fogColor)
        assertEquals("grass_spring", spring.surfaceMaterial)
        assertEquals(1, spring.floraTokens.size)
        assertEquals("peach_blossom", spring.floraTokens[0].token)
        assertEquals("春桃", spring.floraTokens[0].label)

        val summer = service.presetFor(Season.SUMMER)
        assertEquals("夏荷", summer.floraTokens[0].label)
        val autumn = service.presetFor(Season.AUTUMN)
        assertEquals("秋菊", autumn.floraTokens[0].label)
        val winter = service.presetFor(Season.WINTER)
        assertEquals("冬雪", winter.floraTokens[0].label)
    }

    @Test
    fun `整份预设缺失 回落内置兜底不抛`() {
        val service = WorldStateService(MapAssetSource { null })
        val preset = service.presetFor(Season.SPRING)

        assertEquals(SeasonPreset.DEFAULT_FOG_START, preset.fogStart, 1e-9)
        assertEquals(SeasonPreset.DEFAULT_FOG_END, preset.fogEnd, 1e-9)
        assertEquals(SeasonPreset.DEFAULT_FOG_COLOR, preset.fogColor)
        assertEquals(SeasonPreset.DEFAULT_SURFACE_MATERIAL, preset.surfaceMaterial)
        assertTrue("物象列表为空", preset.floraTokens.isEmpty())
    }

    @Test
    fun `畸形JSON 回落内置兜底不抛`() {
        val source = sourceWith(mapOf("spring" to "{ this is not json ,,,"))
        val preset = WorldStateService(source).presetFor(Season.SPRING)

        assertEquals(SeasonPreset.FALLBACK, preset)
    }

    @Test
    fun `缺字段 逐字段回落内置默认`() {
        // 只给 fog_start；其余字段全部缺考，应逐字段落默认，不连坐整份预设。
        val source = sourceWith(mapOf("spring" to """{"fog_start": 180.0}"""))
        val preset = WorldStateService(source).presetFor(Season.SPRING)

        assertEquals(180.0, preset.fogStart, 1e-9)
        assertEquals(SeasonPreset.DEFAULT_FOG_END, preset.fogEnd, 1e-9)
        assertEquals(SeasonPreset.DEFAULT_FOG_COLOR, preset.fogColor)
        assertEquals(SeasonPreset.DEFAULT_SURFACE_MATERIAL, preset.surfaceMaterial)
        assertTrue("缺物象键时列表为空", preset.floraTokens.isEmpty())
    }

    @Test
    fun `雾终点不大于起点 终点回落默认 守住曲线不变量`() {
        // fog_end 给定值 ≤ fog_start，属非法曲线；终点回落默认，不把非法区间带进快照。
        val source = sourceWith(
            mapOf("spring" to """{"fog_start": 300.0, "fog_end": 120.0}"""),
        )
        val preset = WorldStateService(source).presetFor(Season.SPRING)

        assertEquals(300.0, preset.fogStart, 1e-9)
        assertEquals(SeasonPreset.DEFAULT_FOG_END, preset.fogEnd, 1e-9)
        assertTrue("fog_end 必须大于 fog_start", preset.fogEnd > preset.fogStart)
    }

    @Test
    fun `快照不可变 同入参两次产出逐字段一致`() {
        val service = WorldStateService(sourceWith(mapOf("spring" to springJson())))

        val first = service.snapshot(Season.SPRING, timeOfDay = 10.0, zoomTier = 2)
        val second = service.snapshot(Season.SPRING, timeOfDay = 10.0, zoomTier = 2)

        assertEquals("两次快照应相等", first, second)
        assertEquals(Season.SPRING, first.season)
        assertEquals("peach_blossom", first.preset.floraTokens[0].token)
        assertNull("未选中对象应为 null", first.selectedObjectId)
    }

    @Test
    fun `时刻与档位越界 构造侧收束到合法区间`() {
        val service = WorldStateService(sourceWith(emptyMap()))

        val early = service.snapshot(Season.WINTER, timeOfDay = -3.0, zoomTier = -5)
        assertEquals(0.0, early.timeOfDay, 1e-9)
        assertEquals(0, early.zoomTier)

        val late = service.snapshot(Season.WINTER, timeOfDay = 27.5, zoomTier = 4)
        assertEquals(24.0, late.timeOfDay, 1e-9)
        assertEquals(4, late.zoomTier)

        val carried = service.snapshot(Season.AUTUMN, selectedObjectId = "xiaoxiangguan")
        assertEquals("xiaoxiangguan", carried.selectedObjectId)
    }

    @Test
    fun `默认快照 春季兜底季正午零档`() {
        val snapshot = WorldStateService(MapAssetSource { null }).defaultSnapshot()

        assertEquals(Season.SPRING, snapshot.season)
        assertEquals(WorldSnapshot.DEFAULT_TIME_OF_DAY, snapshot.timeOfDay, 1e-9)
        assertEquals(WorldSnapshot.DEFAULT_ZOOM_TIER, snapshot.zoomTier)
    }

    @Test
    fun `季节wire未知串 回落春季`() {
        assertEquals(Season.SPRING, Season.fromWire("winter-unknown"))
        assertEquals(Season.SPRING, Season.fromWire(null))
        assertEquals(Season.WINTER, Season.fromWire("  Winter "))
    }

    @Test
    fun `仓内四季真实资产 同一读取口可解析`() {
        val assetsDir = locateAssetsDir()
        assumeTrue("仓内 assets 目录未定位到，跳过真实资产回源核对", assetsDir != null)
        val source: AssetSource = FileAssetSource(assetsDir!!)
        val service = WorldStateService(source)

        val expected = mapOf(
            Season.SPRING to "春桃",
            Season.SUMMER to "夏荷",
            Season.AUTUMN to "秋菊",
            Season.WINTER to "冬雪",
        )
        expected.forEach { (season, label) ->
            val preset = service.presetFor(season)
            assertTrue("${season.wire} 雾曲线必须合法", preset.fogEnd > preset.fogStart)
            assertEquals("${season.wire} 物象名", label, preset.floraTokens.firstOrNull()?.label)
            assertNotNull("${season.wire} 地表材质键", preset.surfaceMaterial)
            assertFalse("${season.wire} 物象列表不应为空", preset.floraTokens.isEmpty())
        }
    }

    /** 沿 user.dir 向上最多六级找仓内 assets 根；找不到返回 null（测试侧跳过）。 */
    private fun locateAssetsDir(): File? {
        var dir = File(System.getProperty("user.dir"))
        repeat(6) {
            val candidate = File(dir, "app/src/main/assets")
            if (candidate.isDirectory) return candidate
            dir = dir.parentFile ?: return null
        }
        return null
    }
}
