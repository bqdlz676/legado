package io.legado.app.core.campaign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 围点打援节奏决策契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 * 口径：破城先于援军 → 急攻；相错临界 → Margin；援军先至且兵可分 → 分兵阻援，
 * 兵不可分 → 全师打援；持久力不可支 / 缺口不足 → Unviable；越界 / 粮道未知 → InsufficientData。
 */
class SiegeReliefContractTest {

    /** 请求构造器：默认攻城 200、耐久 200、援军 100、15 日到、粮道完好、不留缺口；边界用例逐项覆盖。 */
    private fun request(
        siegeStrength: Double = 200.0,
        wallDurability: Double = 200.0,
        reliefStrength: Double = 100.0,
        reliefArrivalDays: Int = 15,
        grainLine: SiegeReliefContract.GrainLineStatus = SiegeReliefContract.GrainLineStatus.INTACT,
        leaveGap: Boolean = false,
        gapGarrisonStrength: Double = 0.0,
    ) = SiegeReliefContract.SiegeRequest(
        siegeArmyId = "s1",
        siegeArmyName = "攻城军",
        siegeStrength = siegeStrength,
        wallDurability = wallDurability,
        reliefArmyId = "r1",
        reliefStrength = reliefStrength,
        reliefArrivalDays = reliefArrivalDays,
        grainLine = grainLine,
        leaveGap = leaveGap,
        gapGarrisonStrength = gapGarrisonStrength,
    )

    /** 建议进取度排序：全师打援最保守 → 分兵阻援 → 临界 → 急攻；随援军越远只升不降。 */
    private fun aggressiveness(outcome: SiegeReliefContract.SiegeOutcome): Int = when (outcome) {
        is SiegeReliefContract.SiegeOutcome.Advised -> when (outcome.plan) {
            SiegeReliefContract.SiegePlan.FULL_FORCE_RELIEF -> 0
            SiegeReliefContract.SiegePlan.DETACH_BLOCK -> 1
            SiegeReliefContract.SiegePlan.STORM_BEFORE_RELIEF -> 3
            SiegeReliefContract.SiegePlan.ABANDON_SIEGE -> -1
        }
        is SiegeReliefContract.SiegeOutcome.Margin -> 2
        is SiegeReliefContract.SiegeOutcome.Unviable -> -1
        is SiegeReliefContract.SiegeOutcome.InsufficientData -> -1
    }

    @Test
    fun `relief far away storms city before relief arrives`() {
        // 破城上限 3 日，援军第 15 日到：保守口径也早到一个临界带宽 → 急攻。
        val outcome = SiegeReliefContract.Contract.judge(request(reliefArrivalDays = 15))
        assertTrue("援军远至应建议急攻", outcome is SiegeReliefContract.SiegeOutcome.Advised)
        val advised = outcome as SiegeReliefContract.SiegeOutcome.Advised
        assertEquals(SiegeReliefContract.SiegePlan.STORM_BEFORE_RELIEF, advised.plan)
        assertTrue("破城上限应早于援军到达", advised.days.upperDays <= 15 - SiegeReliefContract.Contract.CRITICAL_MARGIN_DAYS)
    }

    @Test
    fun `relief near arrives before fall prefers full force relief`() {
        // 破城 [5,7] 日，援军第 2 日到；攻城 100 不足以分兵（援军 120 × 1.2 = 144）→ 全师打援。
        val outcome = SiegeReliefContract.Contract.judge(
            request(
                siegeStrength = 100.0,
                wallDurability = 300.0,
                reliefStrength = 120.0,
                reliefArrivalDays = 2,
            ),
        )
        assertTrue("援军先至且兵不可分应全师打援", outcome is SiegeReliefContract.SiegeOutcome.Advised)
        val advised = outcome as SiegeReliefContract.SiegeOutcome.Advised
        assertEquals(SiegeReliefContract.SiegePlan.FULL_FORCE_RELIEF, advised.plan)
    }

    @Test
    fun `break day equals relief arrival gives critical margin`() {
        // 破城 [1,3] 日，援军第 2 日到：端点相错在临界带宽内 → Margin。
        val outcome = SiegeReliefContract.Contract.judge(
            request(
                siegeStrength = 100.0,
                wallDurability = 100.0,
                reliefStrength = 80.0,
                reliefArrivalDays = 2,
            ),
        )
        assertTrue("日数相错应落临界窗口", outcome is SiegeReliefContract.SiegeOutcome.Margin)
        val margin = outcome as SiegeReliefContract.SiegeOutcome.Margin
        assertEquals(SiegeReliefContract.SiegePlan.DETACH_BLOCK, margin.plan)
        assertTrue("临界理由须写明带宽", margin.reason.contains("临界带宽"))
    }

    @Test
    fun `leave open gate splits garrison by ratio`() {
        // 留阙：攻城 200，缺口驻 60；建议留守 50（两成五），下限 30（一成五），攻城余 140。
        val outcome = SiegeReliefContract.Contract.judge(
            request(leaveGap = true, gapGarrisonStrength = 60.0),
        )
        assertTrue("缺口兵力达标应给出建议", outcome is SiegeReliefContract.SiegeOutcome.Advised)
        val advised = outcome as SiegeReliefContract.SiegeOutcome.Advised
        assertEquals(50.0, advised.allocation.recommendedGarrison.toDouble(), 1e-9)
        assertEquals(30.0, advised.allocation.minimumGarrison.toDouble(), 1e-9)
        assertEquals(140.0, advised.allocation.assaultStrength.toDouble(), 1e-9)
    }

    @Test
    fun `gap garrison below minimum rejects`() {
        // 缺口驻 10 < 下限 30（一成五）：诱敌不成反被突破 → Unviable，不按比例克扣放行。
        val outcome = SiegeReliefContract.Contract.judge(
            request(leaveGap = true, gapGarrisonStrength = 10.0),
        )
        assertTrue("缺口兵力不足应判不可行", outcome is SiegeReliefContract.SiegeOutcome.Unviable)
        val unviable = outcome as SiegeReliefContract.SiegeOutcome.Unviable
        assertTrue("理由须点明缺口下限", unviable.reason.contains("缺口"))
    }

    @Test
    fun `cut supply line accelerates durability decay shortens days`() {
        // 同兵力同耐久（400）：粮道断有效耐久折损两成五，破城区间两端均不得晚于完好口径。
        val intact = SiegeReliefContract.Contract.judge(
            request(wallDurability = 400.0, grainLine = SiegeReliefContract.GrainLineStatus.INTACT),
        )
        val cut = SiegeReliefContract.Contract.judge(
            request(wallDurability = 400.0, grainLine = SiegeReliefContract.GrainLineStatus.CUT_OFF),
        )
        assertTrue("完好口径应已定建议", intact is SiegeReliefContract.SiegeOutcome.Advised)
        assertTrue("断粮口径应已定建议", cut is SiegeReliefContract.SiegeOutcome.Advised)
        val intactDays = (intact as SiegeReliefContract.SiegeOutcome.Advised).days
        val cutDays = (cut as SiegeReliefContract.SiegeOutcome.Advised).days
        assertTrue("断粮后破城上限应提前", cutDays.upperDays < intactDays.upperDays)
        assertTrue("断粮后破城下限不得推后", cutDays.lowerDays <= intactDays.lowerDays)
    }

    @Test
    fun `insufficient staying power abandons siege`() {
        // 耐久 2000、攻城 100：保守口径 41 日，超 30 日旷日上限 → 弃围。
        val outcome = SiegeReliefContract.Contract.judge(
            request(siegeStrength = 100.0, wallDurability = 2000.0, reliefArrivalDays = 10),
        )
        assertTrue("旷日持久应判弃围", outcome is SiegeReliefContract.SiegeOutcome.Unviable)
    }

    @Test
    fun `zero siege strength rejected`() {
        val outcome = SiegeReliefContract.Contract.judge(request(siegeStrength = 0.0))
        assertTrue("攻城兵力 0 应拒绝", outcome is SiegeReliefContract.SiegeOutcome.InsufficientData)
    }

    @Test
    fun `zero wall durability rejected`() {
        val outcome = SiegeReliefContract.Contract.judge(request(wallDurability = 0.0))
        assertTrue("城防耐久 0 应拒绝", outcome is SiegeReliefContract.SiegeOutcome.InsufficientData)
    }

    @Test
    fun `zero relief arrival days rejected`() {
        val outcome = SiegeReliefContract.Contract.judge(request(reliefArrivalDays = 0))
        assertTrue("到达日数 0 应拒绝", outcome is SiegeReliefContract.SiegeOutcome.InsufficientData)
    }

    @Test
    fun `unknown grain line status rejected`() {
        val outcome = SiegeReliefContract.Contract.judge(
            request(grainLine = SiegeReliefContract.GrainLineStatus.UNKNOWN),
        )
        assertTrue("粮道未知应拒绝", outcome is SiegeReliefContract.SiegeOutcome.InsufficientData)
        val data = outcome as SiegeReliefContract.SiegeOutcome.InsufficientData
        assertTrue("理由须写明粮道情报缺失", data.reason.contains("粮道"))
    }

    @Test
    fun `same input yields deterministic outcome`() {
        val snapshot = request(siegeStrength = 160.0, wallDurability = 240.0, reliefArrivalDays = 12)
        val first = SiegeReliefContract.Contract.judge(snapshot)
        val second = SiegeReliefContract.Contract.judge(snapshot)
        assertEquals("同输入两次结论必须一致", first, second)
    }

    @Test
    fun `advice shifts toward storm as relief distance grows`() {
        // 固定攻城 200、耐久 500（破城 [4,6] 日）、援军 100：第 2 日到 → 分兵阻援；
        // 第 5 日到 → 临界；第 15 日到 → 急攻。进取度随距离只升不降。
        val early = SiegeReliefContract.Contract.judge(
            request(wallDurability = 500.0, reliefStrength = 100.0, reliefArrivalDays = 2),
        )
        val middle = SiegeReliefContract.Contract.judge(
            request(wallDurability = 500.0, reliefStrength = 100.0, reliefArrivalDays = 5),
        )
        val late = SiegeReliefContract.Contract.judge(
            request(wallDurability = 500.0, reliefStrength = 100.0, reliefArrivalDays = 15),
        )
        assertEquals(SiegeReliefContract.SiegePlan.DETACH_BLOCK,
            (early as SiegeReliefContract.SiegeOutcome.Advised).plan)
        assertTrue(middle is SiegeReliefContract.SiegeOutcome.Margin)
        assertEquals(SiegeReliefContract.SiegePlan.STORM_BEFORE_RELIEF,
            (late as SiegeReliefContract.SiegeOutcome.Advised).plan)
        assertTrue("进取度随援军距离单调不减",
            aggressiveness(early) <= aggressiveness(middle) && aggressiveness(middle) <= aggressiveness(late))
    }

    @Test
    fun `outnumbered relief detachment recommends detach block`() {
        // 援军第 2 日先至，攻城 200 ≥ 援军 100 × 1.2：可分一部扼援道，主力继续围城。
        val outcome = SiegeReliefContract.Contract.judge(
            request(wallDurability = 500.0, reliefStrength = 100.0, reliefArrivalDays = 2),
        )
        assertTrue("兵可分应分兵阻援", outcome is SiegeReliefContract.SiegeOutcome.Advised)
        val advised = outcome as SiegeReliefContract.SiegeOutcome.Advised
        assertEquals(SiegeReliefContract.SiegePlan.DETACH_BLOCK, advised.plan)
    }

    @Test
    fun `zero relief strength rejected`() {
        val outcome = SiegeReliefContract.Contract.judge(request(reliefStrength = 0.0))
        assertTrue("援军兵力 0 应拒绝", outcome is SiegeReliefContract.SiegeOutcome.InsufficientData)
    }
}
