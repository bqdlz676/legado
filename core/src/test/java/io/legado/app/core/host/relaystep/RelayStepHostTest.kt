package io.legado.app.core.host.relaystep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 传递阶宿主验收：重点盯五阶边界与等值归属，另覆盖非法入参、幂等与批量统计。
 */
class RelayStepHostTest {

    private fun request(miles: Double, hours: Double, id: String = "件") =
        StepRequest(routeId = id, miles = miles, deadlineHours = hours)

    @Test
    fun `低紧迫度落入步递`() {
        val r = RelayStepHost.classify(request(5.0, 1.0))
        assertTrue(r.isOk)
        assertEquals(RelayTier.BUBU, r.tier)
        assertEquals(1, r.rank)
    }

    @Test
    fun `边界值二十整归步递即等值归属低阶`() {
        val r = RelayStepHost.classify(request(20.0, 1.0))
        assertEquals(RelayTier.BUBU, r.tier)
    }

    @Test
    fun `刚越过二十升入马递`() {
        val r = RelayStepHost.classify(request(20.01, 1.0))
        assertEquals(RelayTier.MADI, r.tier)
    }

    @Test
    fun `边界值五十整归马递`() {
        val r = RelayStepHost.classify(request(50.0, 1.0))
        assertEquals(RelayTier.MADI, r.tier)
    }

    @Test
    fun `边界值八十整归急脚`() {
        val r = RelayStepHost.classify(request(80.0, 1.0))
        assertEquals(RelayTier.JIJIAO, r.tier)
    }

    @Test
    fun `边界值一百整归金字牌`() {
        val r = RelayStepHost.classify(request(100.0, 1.0))
        assertEquals(RelayTier.JINZIPAI, r.tier)
    }

    @Test
    fun `刚越过一百升入飞骑`() {
        val r = RelayStepHost.classify(request(100.01, 1.0))
        assertEquals(RelayTier.FEIQI, r.tier)
    }

    @Test
    fun `高紧迫度落入飞骑`() {
        val r = RelayStepHost.classify(request(300.0, 2.0))
        assertEquals(RelayTier.FEIQI, r.tier)
    }

    @Test
    fun `空白单号回 EMPTY_ROUTE 且兜底阶非空`() {
        val r = RelayStepHost.classify(request(10.0, 1.0, id = "  "))
        assertNotNull(r)
        assertEquals(StepErrorCode.EMPTY_ROUTE, r.code)
        assertEquals(RelayTier.BUBU, r.tier)
    }

    @Test
    fun `NaN 里程回 NON_FINITE_MILES`() {
        val r = RelayStepHost.classify(request(Double.NaN, 1.0))
        assertEquals(StepErrorCode.NON_FINITE_MILES, r.code)
    }

    @Test
    fun `负里程回 NEGATIVE_MILES`() {
        val r = RelayStepHost.classify(request(-4.0, 1.0))
        assertEquals(StepErrorCode.NEGATIVE_MILES, r.code)
    }

    @Test
    fun `NaN 时限回 NON_FINITE_DEADLINE`() {
        val r = RelayStepHost.classify(request(10.0, Double.NaN))
        assertEquals(StepErrorCode.NON_FINITE_DEADLINE, r.code)
    }

    @Test
    fun `零时限回 NON_POSITIVE_DEADLINE`() {
        val r = RelayStepHost.classify(request(10.0, 0.0))
        assertEquals(StepErrorCode.NON_POSITIVE_DEADLINE, r.code)
    }

    @Test
    fun `同一公文两次落阶一致即幂等`() {
        val req = request(66.0, 1.5)
        val first = RelayStepHost.classify(req)
        val second = RelayStepHost.classify(req)
        assertEquals(first.tier, second.tier)
        assertEquals(first.urgency, second.urgency, 1e-9)
    }

    @Test
    fun `批量统计各阶计数正确`() {
        val results = listOf(
            RelayStepHost.classify(request(10.0, 1.0)),
            RelayStepHost.classify(request(30.0, 1.0)),
            RelayStepHost.classify(request(90.0, 1.0))
        )
        val stats = RelayStepStats.summarize(results)
        assertEquals(3, stats.validCount)
        assertEquals(1, stats.countsByTier[RelayTier.BUBU])
        assertEquals(1, stats.countsByTier[RelayTier.MADI])
        // 紧迫度 90 越过急脚界 80、落入金牌牌（≤100），急脚无命中，金牌牌 1 次。
        assertEquals(0, stats.countsByTier[RelayTier.JIJIAO])
        assertEquals(1, stats.countsByTier[RelayTier.JINZIPAI])
    }

    @Test
    fun `平均阶次按 rank 算术平均`() {
        val results = listOf(
            RelayStepHost.classify(request(10.0, 1.0)),
            RelayStepHost.classify(request(100.0, 1.0))
        )
        val stats = RelayStepStats.summarize(results)
        assertEquals(2.5, stats.averageRank, 1e-9)
    }

    @Test
    fun `有效件百分比合计为一百`() {
        val results = listOf(
            RelayStepHost.classify(request(10.0, 1.0)),
            RelayStepHost.classify(request(60.0, 1.0))
        )
        val stats = RelayStepStats.summarize(results)
        assertEquals(100.0, RelayStepStats.percentSum(stats), 1e-9)
    }

    @Test
    fun `急件及以上计数只含急脚金字牌飞骑`() {
        val results = listOf(
            RelayStepHost.classify(request(10.0, 1.0)),
            RelayStepHost.classify(request(85.0, 1.0)),
            RelayStepHost.classify(request(120.0, 1.0))
        )
        val stats = RelayStepStats.summarize(results)
        assertEquals(2, RelayStepStats.urgentCount(stats))
    }

    @Test
    fun `边界常量为二十五十八十一百`() {
        assertEquals(listOf(20.0, 50.0, 80.0, 100.0), RelayStepHost.boundaries())
    }

    @Test
    fun `zero urgency stays valid at lower bound`() {
        val r = RelayStepHost.classify(request(0.0, 1.0))
        assertTrue(r.isOk)
        assertEquals(RelayTier.BUBU, r.tier)
        assertEquals(0.0, r.urgency, 1e-9)
    }

    @Test
    fun `feasible holds when needed speed equals tier upper bound`() {
        val req = request(100.0, 1.0)
        val r = RelayStepHost.classify(req)
        assertEquals(RelayTier.JINZIPAI, r.tier)
        assertTrue(RelayStepHost.feasible(req, r))
    }
}
