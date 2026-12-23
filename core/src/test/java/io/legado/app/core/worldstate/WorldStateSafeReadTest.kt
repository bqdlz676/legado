package io.legado.app.core.worldstate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SafeWorldStateReader] 安全回落与同源联动单测（纯 JVM，零 Android 依赖）。
 *
 * 断言回源 MAP-STATE-01：kill switch「状态读取失败回落内置默认预设」；
 * 「改一处状态全联动；冰面渲染与通行判定同源」。每条标注改坏推演。
 */
class WorldStateSafeReadTest {

    @Test
    fun `读取抛异常回落默认预设且置回落标记`() {
        // 红点：异常未被吞住直接抛出，或回落时没置 fellBack，渲染层会跟着抖动 / 观测不到降级。
        val reader = SafeWorldStateReader { throw RuntimeException("source boom") }
        val snap = reader.snapshot
        assertEquals(Season.SPRING, snap.season)
        assertEquals(Weather.CLEAR, snap.weather)
        assertEquals(12, snap.hour)
        assertTrue(reader.fellBack)
    }

    @Test
    fun `读取返回 null 回落默认预设`() {
        // 红点：null 被原样传下去触发空指针，或回落未置标记，断言会红。
        val reader = SafeWorldStateReader { null }
        val snap = reader.snapshot
        assertEquals(ZoomLevel.L0_CHANGAN, snap.zoomLevel)
        assertTrue(reader.fellBack)
        assertNotNull(reader.lastReason)
    }

    @Test
    fun `正常读取原样返回同一实例且回落标记为 false`() {
        // 红点：读取件每次包装出新副本，渲染 / 通行规则读到不同引用，同实例断言会红。
        val source = WorldStateSnapshot.default().withZoom(ZoomLevel.L1_CHINA)
        val reader = SafeWorldStateReader { source }
        assertSame(source, reader.snapshot)
        assertFalse(reader.fellBack)
        assertNull(reader.lastReason)
    }

    @Test
    fun `异常带具体原因时回落原因可观测`() {
        // 红点：lastReason 只记固定串、丢掉异常类型 / 消息，排查降级来源时无法回源。
        val reader = SafeWorldStateReader { throw IllegalStateException("cache missing") }
        reader.snapshot
        assertNotNull(reader.lastReason)
        assertTrue(reader.lastReason!!.contains("IllegalStateException"))
        assertTrue(reader.lastReason!!.contains("cache missing"))
    }

    @Test
    fun `读取失败不向调用方传播异常`() {
        // 红点：catch 漏掉 Error 或自定义异常类型，调用方拿不到快照，测试会直接抛红。
        val reader = SafeWorldStateReader { throw AssertionError("hard failure") }
        val snap = reader.snapshot
        assertNotNull(snap)
        assertTrue(reader.fellBack)
    }

    @Test
    fun `失败后下次读取恢复成功则清回落标记`() {
        // 红点：恢复后 fellBack 残留 true，上层长期误判处于降级态；或恢复后不更新实例。
        val recovered = WorldStateSnapshot.default().withSeason(Season.AUTUMN)
        var failOnce = true
        val reader = SafeWorldStateReader {
            if (failOnce) {
                failOnce = false
                throw RuntimeException("transient")
            }
            recovered
        }
        reader.snapshot
        assertTrue(reader.fellBack)
        assertSame(recovered, reader.snapshot)
        assertFalse(reader.fellBack)
        assertNull(reader.lastReason)
    }

    @Test
    fun `改季节天气后派生视图全联动且旧实例不变`() {
        // 红点：派生视图与状态各算一套，夏雨没落到水面 / 冬雨没结成冰面，或替换写回旧实例，断言会红。
        val base = WorldStateSnapshot.default()
        val summerRain = base.withSeason(Season.SUMMER).withWeather(Weather.RAIN)
        val winterSnow = base.withSeason(Season.WINTER).withWeather(Weather.SNOW)

        assertEquals(SurfaceState.WATER, summerRain.terrain.surface)
        assertFalse(summerRain.terrain.passable)
        assertEquals(SurfaceState.ICE, winterSnow.terrain.surface)
        assertTrue(winterSnow.terrain.passable)

        // 旧实例未被替换改动：联动只产生新快照，原事实保持不变。
        assertEquals(Season.SPRING, base.season)
        assertEquals(Weather.CLEAR, base.weather)
    }

    @Test
    fun `安全读取件可实现只读视图接口`() {
        // 红点：实现没接 WorldStateReader，渲染 / 卡片 / 回放无法只依赖只读接口取同源快照。
        val source = WorldStateSnapshot.default().withSelectedObject("obj-3")
        val reader: WorldStateReader = SafeWorldStateReader { source }
        assertSame(source, reader.snapshot)
        assertEquals("obj-3", reader.snapshot.selectedObjectId)
    }

    @Test
    fun `回落快照的地表派生与同源纯函数一致`() {
        // 红点：回落默认预设走了另一套派生，与 deriveTerrain 结果不一致，回环断言会红。
        val reader = SafeWorldStateReader { null }
        val snap = reader.snapshot
        assertEquals(
            deriveTerrain(snap.season, snap.weather, snap.weatherIntensity),
            snap.terrain
        )
    }
}
