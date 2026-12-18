package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SandboxScreen 两段顶层纯逻辑的 JVM 单测守护。
 *
 * 判据来源：`SandboxScreen.kt` 内 `inkParticleProgress` 与 `sandboxEmptyReasonOf` 原实现。
 * 只断言函数返回值，不挂 Compose 运行时，不依赖屏幕 / 手势 / 状态。
 *
 * 边界口径（逐字对源文件注释）：
 *  - 墨粒：出生时刻未补 / 负龄 / now 不晚于出生一律回 0；进度按寿命常量折算后夹到 [0,1]；
 *  - 空态：场景 null → ASSET_MISSING；城池 / 遗址 / 关隘三层全空 → PLACES_EMPTY；
 *    河流 / 势力 / 尾迹不计入「有无地点」；FIELDS_DROPPED 档本壳不发，不在本测试覆盖。
 */
class SandboxScreenPureLogicTest {

    private companion object {
        /** 与源文件 `BURST_LIFE_MS` 同口径：一次墨爆总时长 620ms；寿命常量调整时须同步本值。 */
        const val BURST_LIFE_MS: Float = 620f

        /** 浮点断言容差（任务指定 1e-4f）。 */
        const val EPS: Float = 1e-4f
    }

    // ── 墨粒生命进度 inkParticleProgress ──

    @Test
    fun `出生时刻为零回 0`() {
        assertEquals(0f, inkParticleProgress(0L, 1000L), EPS)
    }

    @Test
    fun `出生时刻为负回 0`() {
        assertEquals(0f, inkParticleProgress(-5L, 1000L), EPS)
    }

    @Test
    fun `当前时刻早于出生时刻回 0`() {
        assertEquals(0f, inkParticleProgress(1000L, 500L), EPS)
    }

    @Test
    fun `当前时刻等于出生时刻零龄回 0`() {
        assertEquals(0f, inkParticleProgress(1000L, 1000L), EPS)
    }

    @Test
    fun `半程进度落在 0 到 1 之间且约为中点`() {
        val birth = 1000L
        val now = birth + (BURST_LIFE_MS / 2).toLong()
        val progress = inkParticleProgress(birth, now)

        assertTrue(progress > 0f && progress < 1f)
        assertEquals(0.5f, progress, EPS)
    }

    @Test
    fun `超过寿命进度夹到 1`() {
        val birth = 1000L
        val now = birth + (BURST_LIFE_MS * 2).toLong()

        assertEquals(1f, inkParticleProgress(birth, now), EPS)
    }

    // ── 空态分流 sandboxEmptyReasonOf ──

    /** 点位全空的最小合法场景；河流 / 势力喂种子数据，证明它们不计入「有无地点」。 */
    private fun emptyPlacesScene(
        cities: List<CityNode> = emptyList(),
        sites: List<SitePin> = emptyList(),
        chokes: List<ChokePoint> = emptyList(),
    ) = SandboxScene(
        powers = PowerLayer(SeedSandbox.powers),
        cities = cities,
        rivers = SeedSandbox.rivers,
        sites = sites,
        chokes = chokes,
        trails = emptyList(),
        elevation = TerrainElevation.Flat,
    )

    private fun sampleCity() = CityNode(
        id = "c1",
        name = "试城",
        lat = 34.0,
        lng = 110.0,
        tier = CityTier.COUNTY,
    )

    private fun sampleSite() = SitePin(
        id = "s1",
        name = "试址",
        lat = 34.0,
        lng = 110.0,
        kind = "battle",
        note = "试备注",
    )

    private fun sampleChoke() = ChokePoint(
        id = "p1",
        name = "试关",
        lat = 34.0,
        lng = 110.0,
        headingDeg = 90.0,
    )

    @Test
    fun `场景为 null 归为 ASSET_MISSING`() {
        assertEquals(SandboxEmptyReason.ASSET_MISSING, sandboxEmptyReasonOf(null))
    }

    @Test
    fun `城池遗址关隘全空归为 PLACES_EMPTY`() {
        assertEquals(SandboxEmptyReason.PLACES_EMPTY, sandboxEmptyReasonOf(emptyPlacesScene()))
    }

    @Test
    fun `有任一城池不再判为空态`() {
        val scene = emptyPlacesScene(cities = listOf(sampleCity()))
        assertNull(sandboxEmptyReasonOf(scene))
    }

    @Test
    fun `仅遗址有记录不再判为空态`() {
        val scene = emptyPlacesScene(sites = listOf(sampleSite()))
        assertNull(sandboxEmptyReasonOf(scene))
    }

    @Test
    fun `仅关隘有记录不再判为空态`() {
        val scene = emptyPlacesScene(chokes = listOf(sampleChoke()))
        assertNull(sandboxEmptyReasonOf(scene))
    }
}
