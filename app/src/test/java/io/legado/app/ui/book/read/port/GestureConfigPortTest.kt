package io.legado.app.ui.book.read.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-213 [ZoneConfig] / [defaultZoneConfig] 纯 JVM 单测：默认口径、比例钳制、
 * 三态落点与失败回退。断言全部给具体期望值；不依赖 View / Android 运行时。
 */
class GestureConfigPortTest {

    @Test
    fun `默认配置左右各保底15%`() {
        val config = defaultZoneConfig()

        assertEquals(0.15f, config.sideRatio, 0.0001f)
    }

    @Test
    fun `默认配置上下横带比例为12%`() {
        val config = defaultZoneConfig()

        assertEquals(0.12f, config.topBottomRatio, 0.0001f)
    }

    @Test
    fun `默认配置带区保底宽度为48px`() {
        val config = defaultZoneConfig()

        assertEquals(48, config.minZonePx)
    }

    @Test
    fun `构造配置三字段具体值可回读`() {
        val config = ZoneConfig(minZonePx = 60, topBottomRatio = 0.1f, sideRatio = 0.2f)

        assertEquals(60, config.minZonePx)
        assertEquals(0.1f, config.topBottomRatio, 0.0001f)
        assertEquals(0.2f, config.sideRatio, 0.0001f)
    }

    @Test
    fun `sideRatioSafe 超上限钳到0点5`() {
        val config = ZoneConfig(48, 0.12f, 0.8f)

        assertEquals(0.5f, config.sideRatioSafe(), 0.0001f)
    }

    @Test
    fun `sideRatioSafe 低于下限钳到0`() {
        val config = ZoneConfig(48, 0.12f, -0.2f)

        assertEquals(0f, config.sideRatioSafe(), 0.0001f)
    }

    @Test
    fun `topBottomRatioSafe 超上限钳到1`() {
        val config = ZoneConfig(48, 1.6f, 0.15f)

        assertEquals(1f, config.topBottomRatioSafe(), 0.0001f)
    }

    @Test
    fun `topBottomRatioSafe 低于下限钳到0`() {
        val config = ZoneConfig(48, -0.3f, 0.15f)

        assertEquals(0f, config.topBottomRatioSafe(), 0.0001f)
    }

    @Test
    fun `初始 store 未就绪 当前配置回退默认配置`() {
        val store = GestureConfigStore()

        assertTrue(store.isNotReady())
        assertFalse(store.isReady())
        assertFalse(store.isFailed())
        assertEquals(0.15f, store.currentConfig().sideRatio, 0.0001f)
    }

    @Test
    fun `attach 后落地就绪态 回读附着配置`() {
        val store = GestureConfigStore()
        val custom = ZoneConfig(minZonePx = 64, topBottomRatio = 0.1f, sideRatio = 0.18f)

        store.attach(custom)

        assertTrue(store.isReady())
        assertEquals(64, store.currentConfig().minZonePx)
        assertEquals(0.18f, store.currentConfig().sideRatio, 0.0001f)
    }

    @Test
    fun `detach 回到未就绪态`() {
        val store = GestureConfigStore()
        store.attach(ZoneConfig(64, 0.1f, 0.18f))

        store.detach()

        assertTrue(store.isNotReady())
        assertEquals(null, store.error)
    }

    @Test
    fun `markFailure 进入失败态 携带明确原因`() {
        val store = GestureConfigStore()

        store.markFailure("手势布局参数非法")

        assertTrue(store.isFailed())
        assertEquals("手势布局参数非法", store.error)
    }

    @Test
    fun `失败态当前配置仍回退配置 不返回null`() {
        val store = GestureConfigStore()
        store.markFailure("手势布局参数非法")

        val config = store.currentConfig()

        assertEquals(48, config.minZonePx)
        assertEquals(0.15f, config.sideRatio, 0.0001f)
    }

    @Test
    fun `失败后 attach 恢复就绪态`() {
        val store = GestureConfigStore()
        store.markFailure("手势布局参数非法")

        store.attach(ZoneConfig(56, 0.11f, 0.16f))

        assertFalse(store.isFailed())
        assertTrue(store.isReady())
        assertEquals(null, store.error)
    }

    @Test
    fun `默认配置常量口径一致 保底15% 带区48px`() {
        val config = defaultZoneConfig()

        assertEquals(ZoneConfig.DEFAULT_SIDE_RATIO, config.sideRatioSafe(), 0.0001f)
        assertEquals(ZoneConfig.DEFAULT_MIN_ZONE_PX, config.minZonePx)
        assertEquals(0.15f, ZoneConfig.DEFAULT_SIDE_RATIO, 0.0001f)
    }
}
