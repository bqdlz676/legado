package io.legado.app.ui.map.globe.host

import io.legado.app.ui.map.globe.astro.cosmo.CosmoClock
import io.legado.app.ui.map.globe.astro.cosmo.CosmoFrame
import io.legado.app.ui.map.globe.astro.cosmo.CosmoState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

/**
 * 道相降级闸门单测（验收判红项：`frame()` 降级计数必须只在真进道相时累计）。
 *
 * 为什么必须有这条闸：宿主帧节拍在星空 / 地球仪态也在跑，若照样喂 [CosmoDegrade]，
 * 用户还没进道相档位就被推到 L4，一进道相开局即残档——这是“看起来能跑、实际一进就坏”的典型。
 * 因此三向都断言：未入道相不累计、入道相按阈值逐级降、退出后不再累计（已降的档位不回弹，符合阶梯只降不升）。
 */
class CosmoDegradeGateTest {

    private companion object {
        val FIXED_UTC: Long = ZonedDateTime
            .of(2026, 6, 21, 12, 0, 0, 0, ZoneOffset.ofHours(8))
            .toInstant().toEpochMilli()

        /** 50ms 帧间隔：远超 16ms 预算，用于把阶梯推进。 */
        const val SLOW_FRAME_SEC: Double = 0.05

        /** 5ms 帧间隔：远低于预算，用于清连续超支计数。 */
        const val FAST_FRAME_SEC: Double = 0.005
    }

    @After
    fun tearDown() {
        CosmoClock.setInjected(null)
    }

    @Test
    fun `未入道相时连续慢帧不推进降级档`() {
        val host = GlobeHostController()
        repeat(12) { host.frame(SLOW_FRAME_SEC, FIXED_UTC) }
        assertEquals(CosmoDegrade.Level.L0, host.cosmoDegrade.level)
    }

    @Test
    fun `入道相后连续超预算满三帧进一档`() {
        val host = GlobeHostController()
        host.enterCosmo()
        repeat(3) { host.frame(SLOW_FRAME_SEC, FIXED_UTC) }
        assertEquals(CosmoDegrade.Level.L1, host.cosmoDegrade.level)

        repeat(3) { host.frame(SLOW_FRAME_SEC, FIXED_UTC) }
        assertEquals(CosmoDegrade.Level.L2, host.cosmoDegrade.level)

        repeat(3) { host.frame(SLOW_FRAME_SEC, FIXED_UTC) }
        assertEquals(CosmoDegrade.Level.L3, host.cosmoDegrade.level)

        repeat(3) { host.frame(SLOW_FRAME_SEC, FIXED_UTC) }
        assertEquals(CosmoDegrade.Level.L4, host.cosmoDegrade.level)

        // 到底不越界
        repeat(6) { host.frame(SLOW_FRAME_SEC, FIXED_UTC) }
        assertEquals(CosmoDegrade.Level.L4, host.cosmoDegrade.level)
    }

    @Test
    fun `中途回到预算内只清计数不回档`() {
        val host = GlobeHostController()
        host.enterCosmo()
        repeat(3) { host.frame(SLOW_FRAME_SEC, FIXED_UTC) }
        assertEquals(CosmoDegrade.Level.L1, host.cosmoDegrade.level)

        repeat(2) { host.frame(SLOW_FRAME_SEC, FIXED_UTC) } // 只差一帧到阈值
        host.frame(FAST_FRAME_SEC, FIXED_UTC)              // 清掉连续计数
        repeat(2) { host.frame(SLOW_FRAME_SEC, FIXED_UTC) } // 重新累计 2 帧，不足以进档
        assertEquals(CosmoDegrade.Level.L1, host.cosmoDegrade.level)
    }

    @Test
    fun `退出道相后慢帧不再累计且已降档位保持`() {
        val host = GlobeHostController()
        host.enterCosmo()
        repeat(3) { host.frame(SLOW_FRAME_SEC, FIXED_UTC) }
        assertEquals(CosmoDegrade.Level.L1, host.cosmoDegrade.level)

        host.exitCosmo()
        repeat(12) { host.frame(SLOW_FRAME_SEC, FIXED_UTC) }
        assertEquals(CosmoDegrade.Level.L1, host.cosmoDegrade.level)
    }

    @Test
    fun `CosmoFrame 契约名可直接承载 CosmoState`() {
        val host = GlobeHostController()
        val snapshot = host.frame(SLOW_FRAME_SEC, FIXED_UTC)
        assertNull("普通进入不挂道相快照，零残留", snapshot.cosmo)

        val state = CosmoState.derive(FIXED_UTC)
        val frame: CosmoFrame = state
        assertEquals(state.utcMillis, frame.utcMillis)
        assertNotNull(snapshot.copy(cosmo = frame).cosmo)
    }
}
