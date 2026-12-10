package io.legado.app.ui.map.globe.host

import io.legado.app.ui.map.globe.astro.cosmo.CosmoClock
import io.legado.app.ui.map.globe.astro.cosmo.Jieqi
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

/**
 * 道相 phase × mode 矩阵与 host 门面转发单测（切片-27 §七.1、§1.4 DoD；纯 JVM，不碰 Android / Compose）。
 *
 * 覆盖：全格判定、三类非法格回退、无 extra 默认 EARTH×MAP、退出道相残留快照 null、
 * 签切换幂等、节气吸附回传 utcMillis 与中央轻点回实时 null 两路。
 * 口径：CosmoClock 为进程级单例，用例后清注入，避免推演时刻泄漏到其它套件。
 */
class CosmoPhaseMatrixTest {

    private companion object {
        /** 验收手算时刻：2026-06-21 12:00:00 UTC+8（夏至锚日，不断言交节钟点，冲突 5）。 */
        val FIXED_UTC: Long = ZonedDateTime
            .of(2026, 6, 21, 12, 0, 0, 0, ZoneOffset.ofHours(8))
            .toInstant().toEpochMilli()
    }

    @After
    fun tearDown() {
        CosmoClock.setInjected(null)
    }

    // ───────────────────── 矩阵全格判定 ─────────────────────

    @Test
    fun `无extra回退地相地图基线`() {
        val resolved = CosmoPhaseMatrix.resolve(null, null)
        assertEquals(CosmoFocus.PHASE_EARTH, resolved.phase)
        assertEquals(CosmoPhaseMatrix.MODE_MAP, resolved.mode)
        assertTrue(resolved.legal)
        assertFalse(resolved.fellBack)
        assertFalse(resolved.isCosmo)
    }

    @Test
    fun `空白串extra同样回退基线`() {
        val resolved = CosmoPhaseMatrix.resolve("  ", "")
        assertEquals(CosmoFocus.PHASE_EARTH, resolved.phase)
        assertEquals(CosmoPhaseMatrix.MODE_MAP, resolved.mode)
        assertTrue(resolved.legal)
    }

    @Test
    fun `地图地相合法格`() {
        val resolved = CosmoPhaseMatrix.resolve(CosmoFocus.PHASE_EARTH, CosmoPhaseMatrix.MODE_MAP)
        assertTrue(resolved.legal)
        assertFalse(resolved.fellBack)
    }

    @Test
    fun `地图天相合法格`() {
        val resolved = CosmoPhaseMatrix.resolve(CosmoFocus.PHASE_SKY, CosmoPhaseMatrix.MODE_MAP)
        assertTrue(resolved.legal)
        assertFalse(resolved.fellBack)
    }

    @Test
    fun `国学道相合法格`() {
        val resolved = CosmoPhaseMatrix.resolve(CosmoFocus.PHASE_COSMO, CosmoPhaseMatrix.MODE_GUOXUE)
        assertTrue(resolved.legal)
        assertFalse(resolved.fellBack)
        assertTrue(resolved.isCosmo)
    }

    // ───────────────────── 非法格回退 ─────────────────────

    @Test
    fun `史相地图格非法回退基线`() {
        val resolved = CosmoPhaseMatrix.resolve(CosmoFocus.PHASE_SHI, CosmoPhaseMatrix.MODE_MAP)
        assertEquals(CosmoFocus.PHASE_EARTH, resolved.phase)
        assertEquals(CosmoPhaseMatrix.MODE_MAP, resolved.mode)
        assertFalse(resolved.legal)
        assertTrue(resolved.fellBack)
    }

    @Test
    fun `史相天相格非法回退基线`() {
        val resolved = CosmoPhaseMatrix.resolve(CosmoFocus.PHASE_SHI, CosmoPhaseMatrix.MODE_SKY)
        assertEquals(CosmoFocus.PHASE_EARTH, resolved.phase)
        assertEquals(CosmoPhaseMatrix.MODE_MAP, resolved.mode)
        assertTrue(resolved.fellBack)
    }

    @Test
    fun `史相国学格非法回退基线`() {
        val resolved = CosmoPhaseMatrix.resolve(CosmoFocus.PHASE_SHI, CosmoPhaseMatrix.MODE_GUOXUE)
        assertEquals(CosmoFocus.PHASE_EARTH, resolved.phase)
        assertEquals(CosmoPhaseMatrix.MODE_MAP, resolved.mode)
        assertTrue(resolved.fellBack)
    }

    @Test
    fun `国学天相非法格回退国学道相不叠加星空`() {
        val resolved = CosmoPhaseMatrix.resolve(CosmoFocus.PHASE_SKY, CosmoPhaseMatrix.MODE_GUOXUE)
        assertEquals(CosmoFocus.PHASE_COSMO, resolved.phase)
        assertEquals(CosmoPhaseMatrix.MODE_GUOXUE, resolved.mode)
        assertFalse(resolved.legal)
        assertTrue(resolved.fellBack)
        assertTrue(resolved.isCosmo)
    }

    @Test
    fun `道相地图非法格回退基线零残留`() {
        val resolved = CosmoPhaseMatrix.resolve(CosmoFocus.PHASE_COSMO, CosmoPhaseMatrix.MODE_MAP)
        assertEquals(CosmoFocus.PHASE_EARTH, resolved.phase)
        assertEquals(CosmoPhaseMatrix.MODE_MAP, resolved.mode)
        assertFalse(resolved.legal)
        assertTrue(resolved.fellBack)
        assertFalse(resolved.isCosmo)
    }

    @Test
    fun `道相天相非法格回退基线`() {
        val resolved = CosmoPhaseMatrix.resolve(CosmoFocus.PHASE_COSMO, CosmoPhaseMatrix.MODE_SKY)
        assertEquals(CosmoFocus.PHASE_EARTH, resolved.phase)
        assertEquals(CosmoPhaseMatrix.MODE_MAP, resolved.mode)
        assertTrue(resolved.fellBack)
    }

    @Test
    fun `未知模式键回退基线不猜组合`() {
        val resolved = CosmoPhaseMatrix.resolve(CosmoFocus.PHASE_EARTH, "moon")
        assertEquals(CosmoFocus.PHASE_EARTH, resolved.phase)
        assertEquals(CosmoPhaseMatrix.MODE_MAP, resolved.mode)
        assertTrue(resolved.fellBack)
    }

    @Test
    fun `未知相位键地图格回退基线`() {
        val resolved = CosmoPhaseMatrix.resolve("god", CosmoPhaseMatrix.MODE_MAP)
        assertEquals(CosmoFocus.PHASE_EARTH, resolved.phase)
        assertEquals(CosmoPhaseMatrix.MODE_MAP, resolved.mode)
        assertTrue(resolved.fellBack)
    }

    // ───────────────────── host 门面转发与零残留 ─────────────────────

    @Test
    fun `签切换幂等 重复进入道相状态非空`() {
        val host = GlobeHostController()
        host.enterCosmo()
        host.enterCosmo()
        assertNotNull(host.cosmoState)
        val snapshot = host.frame(0.016, FIXED_UTC)
        assertNotNull(snapshot.cosmo)
    }

    @Test
    fun `退出道相快照cosmo归null零残留`() {
        val host = GlobeHostController()
        host.enterCosmo()
        host.frame(0.016, FIXED_UTC)
        host.exitCosmo()

        val snapshot = host.frame(0.016, FIXED_UTC)
        assertNull(snapshot.cosmo)
    }

    @Test
    fun `吸附节气回传推演时刻与反算纯函数一致`() {
        val host = GlobeHostController()
        host.enterCosmo()
        host.setCosmoClock(FIXED_UTC)
        val jieqi = Jieqi.JIEQI_TABLE.first { it.name == "冬至" }

        host.snapCosmoToJieqi(jieqi)

        val state = host.cosmoState
        assertNotNull(state)
        val expected = CosmoClockResolver.jieqiUtcMillis(jieqi, FIXED_UTC)
        assertEquals(expected, state!!.utcMillis)
    }

    @Test
    fun `中央轻点回实时注入null时钟归观察态`() {
        val host = GlobeHostController()
        host.enterCosmo()
        host.setCosmoClock(FIXED_UTC)
        assertTrue(CosmoClock.hasInjection())

        host.resetCosmoClock()

        assertFalse(CosmoClock.hasInjection())
        assertNotNull(host.cosmoState)
    }
}
