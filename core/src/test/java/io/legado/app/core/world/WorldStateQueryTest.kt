package io.legado.app.core.world

import io.legado.app.core.data.source.AssetSource
import io.legado.app.core.data.source.MapAssetSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MAP-STATE-01 单一世界状态单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖（对齐派单 §6.0 MAP-STATE-01 验收锚点）：
 * 1. 改季节 → 渲染 / 通行 / 知识卡 / 回放四消费者全联动；
 * 2. 改天气 → 雾浓度 / 水面结冰联动；
 * 3. 改时间 → 天光强度与回放时刻窗联动；
 * 4. 改选中对象 → 知识卡标题与回放筛选联动；
 * 5. 冰面渲染材质与通行布尔同源（合法快照 + 边界快照各一）；
 * 6. 读取异常 / 缺预设回落内置默认（kill switch），不抛穿透、不留空白；
 * 7. 快照不可变、版本号随单向更新递增；
 * 8. 天气枚举缺件回落、回放通配筛选、知识卡保底不空。
 */
class WorldStateQueryTest {

    /** 内存资产源：春 / 冬两份预设在场，其余季节缺件回落兜底。 */
    private fun source(): AssetSource = MapAssetSource { path ->
        when (path) {
            "${SeasonPreset.PRESET_DIR}/spring.json" -> springJson().toByteArray(Charsets.UTF_8)
            "${SeasonPreset.PRESET_DIR}/winter.json" -> winterJson().toByteArray(Charsets.UTF_8)
            else -> null
        }
    }

    private fun springJson(): String = """
        {"season": "spring", "fog_start": 260.0, "fog_end": 900.0,
         "fog_color": "#DCE8D8", "flora_tokens": [{"token": "peach_blossom", "label": "春桃"}],
         "surface_material": "grass_spring"}
    """.trimIndent()

    private fun winterJson(): String = """
        {"season": "winter", "fog_start": 200.0, "fog_end": 700.0,
         "fog_color": "#E7ECF3", "flora_tokens": [{"token": "snowflake", "label": "冬雪"}],
         "surface_material": "snow_winter"}
    """.trimIndent()

    @Test
    fun `改季节 四消费者全联动变化`() {
        val service = WorldStateService(source())
        val spring = service.snapshot(Season.SPRING, timeOfDay = 12.0)
        val winter = service.snapshot(Season.WINTER, timeOfDay = 12.0)

        // 渲染：地表材质键随季节联动。
        val renderSpring = RenderStateQuery(spring)
        val renderWinter = RenderStateQuery(winter)
        assertEquals("grass_spring", renderSpring.groundMaterialKey)
        assertEquals("snow_winter", renderWinter.groundMaterialKey)
        assertNotEquals(renderSpring.groundMaterialKey, renderWinter.groundMaterialKey)

        // 通行：冬季水面结冰可过，春季开放水面不可过。
        assertFalse(PassageRuleQuery(spring).waterPassable())
        assertTrue(PassageRuleQuery(winter).waterPassable())

        // 知识卡：标题与季节物象要点随季节联动。
        val cardSpring = KnowledgeCardQuery(spring).card()
        val cardWinter = KnowledgeCardQuery(winter).card()
        assertNotEquals(cardSpring.title, cardWinter.title)
        assertTrue(cardSpring.points.any { it.contains("春桃") })
        assertTrue(cardWinter.points.any { it.contains("冬雪") })

        // 回放：季节窗只筛出同季事件。
        val events = listOf(
            ReplayEvent("e-winter", Season.WINTER, null, null, 0.0, 24.0, "cam-w", "wx-w"),
            ReplayEvent("e-spring", Season.SPRING, null, null, 0.0, 24.0, "cam-s", "wx-s"),
        )
        val winterHits = EventReplayQuery(winter).filter(events)
        assertEquals(1, winterHits.size)
        assertEquals("e-winter", winterHits[0].id)
    }

    @Test
    fun `改天气 雾浓度与水面结冰联动`() {
        val service = WorldStateService(source())
        val clear = service.snapshot(Season.SUMMER, weather = Weather.CLEAR)
        val snow = service.snapshot(Season.SUMMER, weather = Weather.SNOW)

        val renderClear = RenderStateQuery(clear)
        val renderSnow = RenderStateQuery(snow)
        assertNotEquals(renderClear.fogDensity, renderSnow.fogDensity)
        assertTrue(renderSnow.fogDensity > renderClear.fogDensity)

        assertFalse(PassageRuleQuery(clear).waterPassable())
        assertTrue(PassageRuleQuery(snow).waterPassable())
    }

    @Test
    fun `改时间 天光强度与回放时刻窗联动`() {
        val service = WorldStateService(source())
        val noon = service.snapshot(Season.SPRING, timeOfDay = 12.0)
        val night = service.snapshot(Season.SPRING, timeOfDay = 23.0)

        assertEquals(1.0, RenderStateQuery(noon).daylight, 1e-9)
        assertEquals(0.0, RenderStateQuery(night).daylight, 1e-9)

        val events = listOf(
            ReplayEvent("noon-only", null, null, null, 11.0, 13.0, "cam-noon", "wx-day"),
        )
        assertEquals(1, EventReplayQuery(noon).filter(events).size)
        assertEquals(0, EventReplayQuery(night).filter(events).size)
    }

    @Test
    fun `改选中对象 知识卡标题与回放筛选联动`() {
        val service = WorldStateService(source())
        val withObject = service.snapshot(Season.SPRING, selectedObjectId = "daguanyuan")
        val noObject = service.snapshot(Season.SPRING)

        assertEquals("daguanyuan", KnowledgeCardQuery(withObject).card().title)
        assertNotEquals("daguanyuan", KnowledgeCardQuery(noObject).card().title)

        val events = listOf(
            ReplayEvent("obj-only", null, null, "daguanyuan", 0.0, 24.0, "cam-obj", "wx-obj"),
        )
        assertEquals(1, EventReplayQuery(withObject).filter(events).size)
        assertEquals(0, EventReplayQuery(noObject).filter(events).size)
    }

    @Test
    fun `冰面同源 合法冬季快照 渲染材质与通行布尔同值`() {
        val service = WorldStateService(source())
        val snap = service.snapshot(Season.WINTER, weather = Weather.CLEAR)

        val render = RenderStateQuery(snap)
        val rule = PassageRuleQuery(snap)

        assertTrue(rule.waterFrozen())
        assertTrue(rule.waterPassable())
        assertEquals(SurfaceState.MATERIAL_ICE, render.waterSurface.renderMaterialKey)
        // 同源断言：两侧取值出自同一推导结果，不可分叉。
        assertEquals(render.waterSurface.frozen, rule.waterFrozen())
        assertEquals(render.waterSurface.passable, rule.waterPassable())
    }

    @Test
    fun `冰面同源 边界盛夏晴天 开放水面不可通行`() {
        val service = WorldStateService(source())
        val snap = service.snapshot(Season.SUMMER, weather = Weather.CLEAR)

        val render = RenderStateQuery(snap)
        val rule = PassageRuleQuery(snap)

        assertFalse(rule.waterFrozen())
        assertFalse(rule.waterPassable())
        assertEquals(SurfaceState.MATERIAL_WATER, render.waterSurface.renderMaterialKey)
        assertEquals(render.waterSurface.frozen, rule.waterFrozen())
        assertEquals(render.waterSurface.passable, rule.waterPassable())
    }

    @Test
    fun `读取异常 回落内置默认预设不抛穿透`() {
        val boom = MapAssetSource { throw RuntimeException("asset source boom") }
        val service = WorldStateService(boom)

        val preset = service.presetFor(Season.SPRING)
        assertEquals(SeasonPreset.FALLBACK, preset)

        val snap = service.currentSnapshot()
        assertNotNull(snap)
        assertEquals(Season.SPRING, snap.season)
        assertEquals(SeasonPreset.FALLBACK, snap.preset)
    }

    @Test
    fun `缺预设 回落内置默认快照不留空白`() {
        val service = WorldStateService(MapAssetSource { null })
        val snap = service.defaultSnapshot()

        assertEquals(Season.SPRING, snap.season)
        assertEquals(SeasonPreset.FALLBACK, snap.preset)
        assertTrue(snap.preset.floraTokens.isEmpty())
    }

    @Test
    fun `快照不可变 版本号随单向更新递增`() {
        val service = WorldStateService(MapAssetSource { null })

        val first = service.update(Season.SPRING)
        val second = service.update(Season.WINTER)
        assertEquals(1, first.version)
        assertEquals(2, second.version)
        // 纯工厂口产出版本 0，不污染换代计数。
        assertEquals(0, service.snapshot(Season.SPRING).version)

        // 旧快照不被回写：换代后首份快照季节仍是春季。
        assertEquals(Season.SPRING, first.season)
        assertEquals(Season.WINTER, second.season)
    }

    @Test
    fun `天气未知串 枚举回落晴`() {
        assertEquals(Weather.CLEAR, Weather.fromWire(null))
        assertEquals(Weather.CLEAR, Weather.fromWire("hail"))
        assertEquals(Weather.SNOW, Weather.fromWire(" Snow "))
    }

    @Test
    fun `回放筛选 季节天气时刻对象通配与命中`() {
        val service = WorldStateService(source())
        val events = listOf(
            ReplayEvent("spring-morning", Season.SPRING, Weather.CLEAR, null, 8.0, 10.0, "cam-a", "wx-a"),
            ReplayEvent("winter-night", Season.WINTER, Weather.SNOW, "daguanyuan", 20.0, 22.0, "cam-b", "wx-b"),
            ReplayEvent("always", null, null, null, 0.0, 24.0, "cam-c", "wx-c"),
        )

        val springNoon = service.snapshot(Season.SPRING, timeOfDay = 12.0, weather = Weather.CLEAR)
        val springHits = EventReplayQuery(springNoon).filter(events)
        assertEquals(1, springHits.size)
        assertEquals("always", springHits[0].id)

        val winterNight = service.snapshot(
            Season.WINTER, timeOfDay = 21.0, weather = Weather.SNOW, selectedObjectId = "daguanyuan",
        )
        val winterHits = EventReplayQuery(winterNight).filter(events)
        assertEquals(2, winterHits.size)
        assertTrue(winterHits.any { it.id == "winter-night" })
        assertTrue(winterHits.any { it.id == "always" })
    }

    @Test
    fun `知识卡 未选中对象 保底要点不空`() {
        val service = WorldStateService(source())
        val card = KnowledgeCardQuery(service.snapshot(Season.AUTUMN)).card()

        assertTrue(card.points.size >= 3)
        assertTrue(card.points.any { it.startsWith("季节：") })
        assertTrue(card.points.any { it.startsWith("天气：") })
        assertTrue(card.points.any { it.startsWith("时刻：") })
    }
}
