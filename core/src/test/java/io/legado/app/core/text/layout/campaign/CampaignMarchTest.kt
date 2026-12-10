package io.legado.app.core.text.layout.campaign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 战役行军日程辎重单测：部队裁决、路况天候折减、逐日里程、辎重扣减、断粮折士气、
 * 解散停推与统计快照。纯 JVM 夹具，不读资产、不联网、不引用 core 任何兄弟包。
 */
class CampaignMarchTest {

    /** ① 兵员 ≤0 判 invalid 跳过：无队伍进入逐日循环，回执空。 */
    @Test
    fun `nonpositive troops are invalid and skipped`() {
        val force = Force.resolve(0, 20.0, 10, 80)
        assertTrue(force.invalid)
        assertNull(force.force)

        val march = March.march(force, Road.factor("官道"), Weather.factor("晴"), 5)
        assertTrue(march.invalid)
        assertEquals(0, march.days)
        assertEquals(0.0, march.totalKm, 0.0)
        assertEquals(-1, march.supplyOutDay)
        assertEquals(-1, march.disbandedDay)
    }

    /** ② 基速 ≤0 归 20 公里/日并标 assumed。 */
    @Test
    fun `nonpositive speed falls back to assumed twenty`() {
        val force = Force.resolve(100, 0.0, 10, 80)
        assertFalse(force.invalid)
        assertTrue(force.assumed)
        val troop = requireNotNull(force.force) { "兵员裁决后应在场" }
        assertEquals(Force.ASSUMED_SPEED, troop.speedBaseKmPerDay, 0.0)
    }

    /** ③ 给养天数 <0 钳 0 并标 clamped。 */
    @Test
    fun `negative supply days clamp to zero`() {
        val force = Force.resolve(100, 20.0, -3, 80)
        assertTrue(force.clamped)
        val troop = requireNotNull(force.force) { "兵员裁决后应在场" }
        assertEquals(0, troop.supplyDays)
    }

    /** ④ 士气越界钳到边界并标 clamped。 */
    @Test
    fun `out of range morale clamps to boundary`() {
        val low = Force.resolve(100, 20.0, 10, -7)
        assertTrue(low.clamped)
        val lowTroop = requireNotNull(low.force) { "低士气裁决后应在场" }
        assertEquals(Force.MORALE_MIN, lowTroop.morale)

        val high = Force.resolve(100, 20.0, 10, 150)
        assertTrue(high.clamped)
        val highTroop = requireNotNull(high.force) { "高士气裁决后应在场" }
        assertEquals(Force.MORALE_MAX, highTroop.morale)
    }

    /** ⑤ 未知路况归无路 0.2 并标 assumed。 */
    @Test
    fun `unknown road falls back to zero point two`() {
        val road = Road.factor("戈壁")
        assertTrue(road.assumed)
        assertEquals(Road.FALLBACK, road.coefficient, 0.0)
    }

    /** ⑥ 未知天候归晴 1.0 并标 assumed。 */
    @Test
    fun `unknown weather falls back to clear`() {
        val weather = Weather.factor("台风")
        assertTrue(weather.assumed)
        assertEquals(Weather.FALLBACK, weather.coefficient, 0.0)
    }

    /** ⑦ 日行程低于 5 公里下限标 stalled，当日里程 0，其余日照常推演。 */
    @Test
    fun `daily distance below floor marks stalled with zero mileage`() {
        val force = Force.resolve(100, 20.0, 10, 80)
        // 20 × 栈道 0.4 × 雪 0.5 = 4.0，低于下限 5。
        val march = March.march(force, Road.factor("栈道"), Weather.factor("雪"), 2)
        assertEquals(2, march.stalledCount)
        assertTrue(march.logs.all { it.stalled })
        assertEquals(0.0, march.totalKm, 0.0)
        assertEquals(2, march.days)
    }

    /** ⑧ 辎重按每日 troops×3 斤累减，给养用尽次日为断粮日。 */
    @Test
    fun `rations drain at three jin per man per day and supply out day matches`() {
        val force = Force.resolve(100, 20.0, 2, 80)
        // 日耗 300 斤，存粮 600 斤：第 1、2 日支用，第 3 日断粮。
        val march = March.march(force, Road.factor("官道"), Weather.factor("晴"), 4)
        assertEquals(3, march.supplyOutDay)
        assertEquals(300, march.logs[0].rationJin)
        assertEquals(300, march.logs[1].rationJin)
        assertEquals(0, march.logs[2].rationJin)
        assertTrue(march.logs[2].outOfSupply)
        assertTrue(march.logs[3].outOfSupply)
    }

    /** ⑨ 断粮后士气逐日减 5，归 0 标 disbanded 并停止推演，不出负士气。 */
    @Test
    fun `morale hits zero disbands and stops the march`() {
        val force = Force.resolve(100, 20.0, 1, 5)
        // 第 1 日有粮；第 2 日断粮不折损；第 3 日折 5 归 0，解散停推。
        val march = March.march(force, Road.factor("官道"), Weather.factor("晴"), 10)
        assertTrue(march.disbanded)
        assertEquals(3, march.disbandedDay)
        assertEquals(3, march.days)
        assertEquals(0, march.logs.last().moraleLeft)
        assertEquals(5, march.logs[1].moraleLeft)
    }

    /** ⑩ 天数 ≤0 判 invalid 返空。 */
    @Test
    fun `nonpositive days are invalid and empty`() {
        val force = Force.resolve(100, 20.0, 10, 80)
        val zero = March.march(force, Road.factor("官道"), Weather.factor("晴"), 0)
        assertTrue(zero.invalid)
        assertEquals(0, zero.days)

        val negative = March.march(force, Road.factor("官道"), Weather.factor("晴"), -2)
        assertTrue(negative.invalid)
        assertEquals(0, negative.logs.size)
    }

    /** ⑪ 统计与输入逐项一致；Empty 快照计数里程归零、序号 -1。 */
    @Test
    fun `stats match recorded inputs and empty snapshot is zeroed`() {
        assertTrue(CampaignStats.EMPTY.empty)
        assertEquals(0, CampaignStats.EMPTY.marchCount)
        assertEquals(-1, CampaignStats.EMPTY.supplyOutDay)
        assertEquals(-1, CampaignStats.EMPTY.disbandedDay)

        val stats = CampaignStats()
        val good = Force.resolve(100, 20.0, 10, 80)
        val marched = March.march(good, Road.factor("官道"), Weather.factor("晴"), 3)
        val bad = March.march(Force.resolve(-5, 20.0, 10, 80), Road.factor("官道"), Weather.factor("晴"), 3)
        stats.record(marched)
        stats.record(bad)

        val snapshot = stats.snapshot()
        assertEquals(2, snapshot.marchCount)
        assertEquals(1, snapshot.invalidCount)
        assertEquals(3, snapshot.days)
        assertEquals(60.0, snapshot.totalKm, 0.0)
        assertEquals(20.0, snapshot.averageKmPerDay, 0.0)
        assertFalse(snapshot.empty)
    }
}
