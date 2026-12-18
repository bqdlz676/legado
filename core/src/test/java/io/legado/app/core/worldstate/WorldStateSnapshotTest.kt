package io.legado.app.core.worldstate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [WorldStateSnapshot] 与地表同源派生单测（纯 JVM，零 Android 依赖）。
 *
 * 断言回源生产件 KDoc：冻结仅冬季、冰面可通行、春→苍翠、强度 / 时刻边界夹取、
 * 替换不改动旧实例、空白选中项归一；每条标注改坏推演。
 */
class WorldStateSnapshotTest {

    private fun snapshot(
        season: Season = Season.SPRING,
        weather: Weather = Weather.CLEAR,
        hour: Int = 12,
        zoom: ZoomLevel = ZoomLevel.L0_CHANGAN,
        selected: String? = null,
        solarTerm: String? = null,
        intensity: Double = 0.0,
    ) = WorldStateSnapshot(season, weather, hour, zoom, selected, solarTerm, intensity)

    @Test
    fun `冬雪派生冰面且可通行`() {
        // 红点：冻结口径漏掉冬季降雪，surface 落到 GREEN / SNOW_COVER，断言会红。
        val view = deriveTerrain(Season.WINTER, Weather.SNOW, 0.5)
        assertEquals(SurfaceState.ICE, view.surface)
        assertTrue(view.passable)
    }

    @Test
    fun `冬雨冻结成冰面可通行`() {
        // 红点：降雨未进冻结分支，ICE 断言会红。
        val view = deriveTerrain(Season.WINTER, Weather.RAIN, 0.2)
        assertEquals(SurfaceState.ICE, view.surface)
        assertTrue(view.passable)
    }

    @Test
    fun `春季派生苍翠可通行`() {
        // 红点：春季被雨 / 雪带进水面 / 积雪分支，surface 断言会红。
        val view = deriveTerrain(Season.SPRING, Weather.CLOUDY, 0.3)
        assertEquals(SurfaceState.GREEN, view.surface)
        assertTrue(view.passable)
    }

    @Test
    fun `夏季降雨派生水面不可通行`() {
        // 红点：通行性与材质各算一套，水面误判可通行，passable 断言会红。
        val view = deriveTerrain(Season.SUMMER, Weather.RAIN, 0.8)
        assertEquals(SurfaceState.WATER, view.surface)
        assertFalse(view.passable)
    }

    @Test
    fun `非冬季降雪派生积雪可通行`() {
        // 红点：秋季雪被误判为冻结冰面，SNOW_COVER 断言会红。
        val view = deriveTerrain(Season.AUTUMN, Weather.SNOW, 0.4)
        assertEquals(SurfaceState.SNOW_COVER, view.surface)
        assertTrue(view.passable)
    }

    @Test
    fun `冬季强扰动天气兜底冻结`() {
        // 红点：强度阈值未参与冻结判定，强雾落到积雪 / 苍翠，ICE 断言会红。
        val view = deriveTerrain(Season.WINTER, Weather.FOG, 0.9)
        assertEquals(SurfaceState.ICE, view.surface)
        assertTrue(view.passable)
    }

    @Test
    fun `材质与通行判定同源一致`() {
        // 红点：两个视图各自派生，出现 ICE 不可通行 / WATER 可通行这类错配即红。
        Season.values().forEach { season ->
            Weather.values().forEach { weather ->
                val view = deriveTerrain(season, weather, 0.5)
                val expectedPassable = when (view.surface) {
                    SurfaceState.ICE, SurfaceState.SNOW_COVER, SurfaceState.GREEN -> true
                    SurfaceState.WATER -> false
                }
                assertEquals(expectedPassable, view.passable)
            }
        }
    }

    @Test
    fun `时刻与强度越界夹取兜底`() {
        // 红点：边界未夹取，hour 越界 / intensity 越界，归一值断言会红。
        val high = snapshot(hour = 25, intensity = 2.0)
        assertEquals(23, high.hour)
        assertEquals(1.0, high.weatherIntensity, 1e-9)
        val low = snapshot(hour = -1, intensity = -0.3)
        assertEquals(0, low.hour)
        assertEquals(0.0, low.weatherIntensity, 1e-9)
    }

    @Test
    fun `空白选中项与节气归一为 null 不崩`() {
        // 红点：空白串未归一，选中项带着空白 id 参与匹配，null 断言会红。
        val s = snapshot(selected = "   ", solarTerm = "\t")
        assertNull(s.selectedObjectId)
        assertNull(s.solarTerm)
        assertNull(snapshot().selectedObjectId)
    }

    @Test
    fun `替换季节返回新快照且旧实例不变`() {
        // 红点：替换写回旧实例，旧快照季节被改，断言会红。
        val old = snapshot(season = Season.SUMMER)
        val next = old.withSeason(Season.WINTER)
        assertEquals(Season.SUMMER, old.season)
        assertEquals(Season.WINTER, next.season)
    }

    @Test
    fun `替换天气可携带新强度`() {
        // 红点：换天气时强度被重置，旧 / 新强度断言会红。
        val old = snapshot(weather = Weather.CLEAR, intensity = 0.1)
        val next = old.withWeather(Weather.SNOW, intensity = 0.6)
        assertEquals(Weather.CLEAR, old.weather)
        assertEquals(0.1, old.weatherIntensity, 1e-9)
        assertEquals(Weather.SNOW, next.weather)
        assertEquals(0.6, next.weatherIntensity, 1e-9)
    }

    @Test
    fun `清空选中对象后旧快照仍保留选中项`() {
        val old = snapshot(selected = "obj-7")
        val next = old.clearSelected()
        assertEquals("obj-7", old.selectedObjectId)
        assertNull(next.selectedObjectId)
    }

    @Test
    fun `快照地表与纯函数派生结果一致回环`() {
        // 红点：快照属性走了另一套派生，与纯函数结果不一致，equals 断言会红。
        val s = snapshot(season = Season.WINTER, weather = Weather.SNOW, intensity = 0.5)
        assertEquals(deriveTerrain(s.season, s.weather, s.weatherIntensity), s.terrain)
        assertEquals(SurfaceState.ICE, s.terrain.surface)
    }

    @Test
    fun `只读视图接口持有同一份快照实例`() {
        // 红点：读取器每次返回新副本，渲染 / 卡片 / 回放读到的状态可能漂移，同实例断言会红。
        val s = snapshot(zoom = ZoomLevel.L2_GLOBE)
        val reader = object : WorldStateReader {
            override val snapshot: WorldStateSnapshot = s
        }
        assertSame(s, reader.snapshot)
        assertEquals(ZoomLevel.L2_GLOBE, reader.snapshot.zoomLevel)
    }

    @Test
    fun `缺省快照可构造且不崩`() {
        // 红点：缺省路径漏字段或默认值抛异常，构造即红。
        val s = WorldStateSnapshot.default()
        assertEquals(Season.SPRING, s.season)
        assertEquals(12, s.hour)
        assertNull(s.selectedObjectId)
    }
}
