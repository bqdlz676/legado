package io.legado.app.ui.map.globe.astro.cosmo

import io.legado.app.ui.map.globe.GlobeController
import io.legado.app.ui.map.globe.astro.contract.SkyViewMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

/**
 * 帧快照 cosmo 字段装配单测（N-020 S2；切片-27 §4.6.3 只增不改项、冲突 13 零残留）。
 *
 * 覆盖：默认 cosmo=null 不破坏既有构造、注入后同字段可读、既有多字段仍原值、copy 幂等；
 * 门面 enterCosmo / exitCosmo / setCosmoClock 与快照注入链路。纯 JVM，不碰 Android / Compose。
 */
class FrameSnapshotCosmoTest {

    private companion object {
        /** 验收手算时刻：2026-06-21 12:00:00 UTC+8（夏至锚日，不断言交节钟点，冲突 5）。 */
        val FIXED_UTC: Long = ZonedDateTime
            .of(2026, 6, 21, 12, 0, 0, 0, ZoneOffset.ofHours(8))
            .toInstant().toEpochMilli()
    }

    @After
    fun tearDown() {
        // CosmoClock 是进程级单例；测试后清注入，避免推演时刻泄漏到其它用例。
        CosmoClock.setInjected(null)
    }

    @Test
    fun `默认快照cosmo为空 既有构造不破坏`() {
        val controller = GlobeController()
        val snapshot = controller.nextFrame(0.016, FIXED_UTC)
        assertNull(snapshot.cosmo)
    }

    @Test
    fun `copy注入cosmo后同字段可读`() {
        val controller = GlobeController()
        val base = controller.nextFrame(0.016, FIXED_UTC)
        val state = CosmoState.derive(FIXED_UTC)

        val injected = base.copy(cosmo = state)

        assertNotNull(injected.cosmo)
        assertEquals(state, injected.cosmo)
    }

    @Test
    fun `copy幂等 两次copy cosmo逐字段相等`() {
        val controller = GlobeController()
        val base = controller.nextFrame(0.016, FIXED_UTC)
        val state = CosmoState.derive(FIXED_UTC)

        val once = base.copy(cosmo = state)
        val twice = once.copy()

        assertEquals(once.cosmo, twice.cosmo)
        assertEquals(state.jieqi.name, twice.cosmo!!.jieqi.name)
    }

    @Test
    fun `既有lod字段原值保留`() {
        val controller = GlobeController()
        val base = controller.nextFrame(0.016, FIXED_UTC)
        val injected = base.copy(cosmo = CosmoState.derive(FIXED_UTC))
        assertEquals(base.lod, injected.lod)
    }

    @Test
    fun `既有sunDir字段原值保留`() {
        val controller = GlobeController()
        val base = controller.nextFrame(0.016, FIXED_UTC)
        val injected = base.copy(cosmo = CosmoState.derive(FIXED_UTC))
        assertEquals(base.sunDir, injected.sunDir)
    }

    @Test
    fun `既有sky字段原值保留`() {
        val controller = GlobeController()
        controller.enterSky(SkyViewMode.SKY_HEAVEN)
        val base = controller.nextFrame(0.016, FIXED_UTC)
        val injected = base.copy(cosmo = CosmoState.derive(FIXED_UTC))
        assertEquals(base.sky, injected.sky)
    }

    @Test
    fun `既有markers字段原值保留`() {
        val controller = GlobeController()
        val base = controller.nextFrame(0.016, FIXED_UTC)
        val injected = base.copy(cosmo = CosmoState.derive(FIXED_UTC))
        assertEquals(base.markers, injected.markers)
    }

    @Test
    fun `既有ocean字段原值保留`() {
        val controller = GlobeController()
        val base = controller.nextFrame(0.016, FIXED_UTC)
        val injected = base.copy(cosmo = CosmoState.derive(FIXED_UTC))
        assertEquals(base.ocean, injected.ocean)
    }

    @Test
    fun `既有atmosphere字段原值保留`() {
        val controller = GlobeController()
        val base = controller.nextFrame(0.016, FIXED_UTC)
        val injected = base.copy(cosmo = CosmoState.derive(FIXED_UTC))
        assertEquals(base.atmosphere, injected.atmosphere)
    }

    @Test
    fun `既有route与routeProgress字段原值保留`() {
        val controller = GlobeController()
        val base = controller.nextFrame(0.016, FIXED_UTC)
        val injected = base.copy(cosmo = CosmoState.derive(FIXED_UTC))
        assertEquals(base.route, injected.route)
        assertEquals(base.routeProgress, injected.routeProgress, 1e-9)
    }

    @Test
    fun `既有cloudRotationDeg字段原值保留`() {
        val controller = GlobeController()
        val base = controller.nextFrame(0.016, FIXED_UTC)
        val injected = base.copy(cosmo = CosmoState.derive(FIXED_UTC))
        assertEquals(base.cloudRotationDeg, injected.cloudRotationDeg, 1e-9)
    }

    @Test
    fun `copy不传cosmo保留已注入原值`() {
        val controller = GlobeController()
        val base = controller.nextFrame(0.016, FIXED_UTC)
        val state = CosmoState.derive(FIXED_UTC)
        val injected = base.copy(cosmo = state)

        val retained = injected.copy()

        assertEquals(state, retained.cosmo)
    }

    @Test
    fun `门面进入道相后快照cosmo非空`() {
        val controller = GlobeController()
        controller.enterCosmo()
        val snapshot = controller.nextFrame(0.016, FIXED_UTC)
        assertNotNull(snapshot.cosmo)
    }

    @Test
    fun `门面退出道相后快照cosmo归null零残留`() {
        val controller = GlobeController()
        controller.enterCosmo()
        controller.nextFrame(0.016, FIXED_UTC)
        controller.exitCosmo()

        val snapshot = controller.nextFrame(0.016, FIXED_UTC)
        assertNull(snapshot.cosmo)
    }

    @Test
    fun `setCosmoClock注入时刻 派生状态utcMillis相等`() {
        val controller = GlobeController()
        controller.enterCosmo()
        controller.setCosmoClock(FIXED_UTC)

        val state = controller.cosmoState
        assertNotNull(state)
        assertEquals(FIXED_UTC, state!!.utcMillis)
    }

    @Test
    fun `派生状态节气卦律五行非空`() {
        val controller = GlobeController()
        controller.enterCosmo()
        controller.setCosmoClock(FIXED_UTC)
        val state = controller.cosmoState!!

        assertNotNull(state.jieqi)
        assertNotNull(state.guaQi)
        assertNotNull(state.lü)
        assertNotNull(state.reigningElement)
        assertTrue(state.monthGanzhi.isNotEmpty())
        assertTrue(state.dayGanzhi.isNotEmpty())
    }
}
