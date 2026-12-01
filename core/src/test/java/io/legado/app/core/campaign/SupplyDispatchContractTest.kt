package io.legado.app.core.campaign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 多路补给调度契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：运力充足 → Dispatched（全量获批，推迟路带理由）；运力不足 → Overstretched
 * （回传缺口量，先救断粮最近者）；空队列 → NoDemand；字段越界 / 负值 / 标识空白 →
 * InsufficientData，不兜底成「全部派出」。
 */
class SupplyDispatchContractTest {

    private fun request(
        armyId: String = "army-1",
        armyName: String = "红一军团",
        deficitUnits: Double = 20.0,
        daysToStarvation: Double = 5.0,
        routeLength: Double = 100.0,
        terrainFactor: Double = 1.0,
    ) = SupplyDispatchContract.SupplyRequest(
        armyId = armyId,
        armyName = armyName,
        deficitUnits = deficitUnits,
        daysToStarvation = daysToStarvation,
        routeLength = routeLength,
        terrainFactor = terrainFactor,
    )

    @Test
    fun `single request dispatched in full when capacity suffices`() {
        // 主路径·单路派发：运力覆盖缺额，一路全量获批，无推迟记录。
        val outcome = SupplyDispatchContract.Contract.dispatch(
            listOf(request(deficitUnits = 20.0)),
            totalCapacity = 30.0,
        )
        assertTrue("运力充足应落 Dispatched",
            outcome is SupplyDispatchContract.DispatchOutcome.Dispatched)
        val dispatched = outcome as SupplyDispatchContract.DispatchOutcome.Dispatched
        assertEquals("获批计划一路", 1, dispatched.plans.size)
        assertEquals("实派运量 = 申请缺额", 20.0, dispatched.plans[0].allocatedUnits, 1e-9)
        assertTrue("运力充足时无推迟路", dispatched.deferred.isEmpty())
    }

    @Test
    fun `multi requests ordered by starvation countdown ascending`() {
        // 多路排序：倒计时 8 / 2 / 5 三路，获批顺序必须按断粮倒计时升序，不按申请顺序。
        val outcome = SupplyDispatchContract.Contract.dispatch(
            listOf(
                request(armyId = "a", daysToStarvation = 8.0),
                request(armyId = "b", daysToStarvation = 2.0),
                request(armyId = "c", daysToStarvation = 5.0),
            ),
            totalCapacity = 100.0,
        )
        assertTrue("运力充足应落 Dispatched",
            outcome is SupplyDispatchContract.DispatchOutcome.Dispatched)
        val plans = (outcome as SupplyDispatchContract.DispatchOutcome.Dispatched).plans
        assertEquals("获批顺序：b（2 日）→ c（5 日）→ a（8 日）",
            listOf("b", "c", "a"), plans.map { it.armyId })
    }

    @Test
    fun `nearest starvation army wins capacity under competition`() {
        // 断粮最近优先：运力只够一路时，倒计时 1 日者先获批，倒计时 6 日者整体推迟并计入缺口。
        val outcome = SupplyDispatchContract.Contract.dispatch(
            listOf(
                request(armyId = "near", daysToStarvation = 1.0, deficitUnits = 30.0),
                request(armyId = "far", daysToStarvation = 6.0, deficitUnits = 30.0),
            ),
            totalCapacity = 30.0,
        )
        assertTrue("运力不足应落 Overstretched",
            outcome is SupplyDispatchContract.DispatchOutcome.Overstretched)
        val over = outcome as SupplyDispatchContract.DispatchOutcome.Overstretched
        assertEquals("先救断粮最近者", "near", over.plans[0].armyId)
        assertEquals("缺口 = 未获批一路的缺额", 30.0, over.shortfall, 1e-9)
    }

    @Test
    fun `overstretched reports numeric shortfall when demand exceeds capacity`() {
        // 运力不足报缺口：两路各 20、运力 30，先急路全量、次急路部分派发，缺口 = 40 - 30。
        val outcome = SupplyDispatchContract.Contract.dispatch(
            listOf(
                request(armyId = "a", daysToStarvation = 2.0, deficitUnits = 20.0),
                request(armyId = "b", daysToStarvation = 5.0, deficitUnits = 20.0),
            ),
            totalCapacity = 30.0,
        )
        assertTrue("需求超出运力应落 Overstretched",
            outcome is SupplyDispatchContract.DispatchOutcome.Overstretched)
        val over = outcome as SupplyDispatchContract.DispatchOutcome.Overstretched
        assertEquals("缺口 = 总缺额 - 总实派", 10.0, over.shortfall, 1e-9)
        assertEquals("实派总量不得超过运力", 30.0,
            over.plans.sumOf { it.allocatedUnits }, 1e-9)
    }

    @Test
    fun `zero capacity reports every demand as shortfall`() {
        // 运力 0 硬分支：队列非空但无车可派，计划为空，缺口 = 全部申请缺额。
        val outcome = SupplyDispatchContract.Contract.dispatch(
            listOf(
                request(armyId = "a", deficitUnits = 15.0),
                request(armyId = "b", deficitUnits = 15.0),
            ),
            totalCapacity = 0.0,
        )
        assertTrue("运力为 0 应落 Overstretched",
            outcome is SupplyDispatchContract.DispatchOutcome.Overstretched)
        val over = outcome as SupplyDispatchContract.DispatchOutcome.Overstretched
        assertTrue("运力为 0 时无获批计划", over.plans.isEmpty())
        assertEquals("缺口 = 两路缺额之和", 30.0, over.shortfall, 1e-9)
    }

    @Test
    fun `negative deficit rejected as insufficient data`() {
        // 负运量拒绝：申请缺额为负属数据异常，落 InsufficientData，不做绝对值兜底。
        val outcome = SupplyDispatchContract.Contract.dispatch(
            listOf(request(deficitUnits = -5.0)),
            totalCapacity = 30.0,
        )
        assertTrue("负运量应落 InsufficientData",
            outcome is SupplyDispatchContract.DispatchOutcome.InsufficientData)
        assertTrue("理由须点明运量为负",
            (outcome as SupplyDispatchContract.DispatchOutcome.InsufficientData).reason.contains("运量为负"))
    }

    @Test
    fun `negative countdown rejected as insufficient data`() {
        // 负倒计时拒绝：断粮倒计时为负属数据异常，落 InsufficientData。
        val outcome = SupplyDispatchContract.Contract.dispatch(
            listOf(request(daysToStarvation = -1.0)),
            totalCapacity = 30.0,
        )
        assertTrue("负倒计时应落 InsufficientData",
            outcome is SupplyDispatchContract.DispatchOutcome.InsufficientData)
        assertTrue("理由须点明倒计时为负",
            (outcome as SupplyDispatchContract.DispatchOutcome.InsufficientData).reason.contains("倒计时为负"))
    }

    @Test
    fun `duplicate target requests merged into one plan`() {
        // 重复申请合并：同一目标两路申请归并为一路，缺额求和、倒计时取最小；计划只出一条。
        val outcome = SupplyDispatchContract.Contract.dispatch(
            listOf(
                request(armyId = "dup", deficitUnits = 12.0, daysToStarvation = 4.0),
                request(armyId = "dup", deficitUnits = 8.0, daysToStarvation = 2.0),
            ),
            totalCapacity = 30.0,
        )
        assertTrue("合并后运力充足应落 Dispatched",
            outcome is SupplyDispatchContract.DispatchOutcome.Dispatched)
        val dispatched = outcome as SupplyDispatchContract.DispatchOutcome.Dispatched
        assertEquals("同目标合并后只出一条计划", 1, dispatched.plans.size)
        assertEquals("合并缺额 = 12 + 8", 20.0, dispatched.plans[0].allocatedUnits, 1e-9)
        assertTrue("计划理由须记录合并来源",
            dispatched.plans[0].reason.contains("合并"))
    }

    @Test
    fun `empty request queue returns no demand`() {
        // 空队列：本回合无需求，落 NoDemand，不派计划、不造缺口。
        val outcome = SupplyDispatchContract.Contract.dispatch(
            emptyList(),
            totalCapacity = 30.0,
        )
        assertTrue("空队列应落 NoDemand",
            outcome is SupplyDispatchContract.DispatchOutcome.NoDemand)
    }

    @Test
    fun `deferred request carries explicit reason`() {
        // 推迟理由：无缺额申请显式推迟，DeferredRequest 必须带中文理由，不静默丢弃。
        val outcome = SupplyDispatchContract.Contract.dispatch(
            listOf(request(armyId = "rest", deficitUnits = 0.0)),
            totalCapacity = 30.0,
        )
        assertTrue("无缺额应落 Dispatched",
            outcome is SupplyDispatchContract.DispatchOutcome.Dispatched)
        val dispatched = outcome as SupplyDispatchContract.DispatchOutcome.Dispatched
        assertEquals("无缺额路进入推迟表", 1, dispatched.deferred.size)
        assertTrue("推迟理由不得为空", dispatched.deferred[0].reason.isNotBlank())
        assertTrue("理由须点明无缺额", dispatched.deferred[0].reason.contains("无缺额"))
    }

    @Test
    fun `allocated units never exceed total capacity`() {
        // 运量不超运力：四路竞争 25 单位运力，总实派 ≤ 运力，且每路实派 ≤ 自身缺额。
        val outcome = SupplyDispatchContract.Contract.dispatch(
            listOf(
                request(armyId = "a", daysToStarvation = 1.0, deficitUnits = 10.0),
                request(armyId = "b", daysToStarvation = 3.0, deficitUnits = 15.0),
                request(armyId = "c", daysToStarvation = 5.0, deficitUnits = 8.0),
                request(armyId = "d", daysToStarvation = 7.0, deficitUnits = 12.0),
            ),
            totalCapacity = 25.0,
        )
        assertTrue("运力不足应落 Overstretched",
            outcome is SupplyDispatchContract.DispatchOutcome.Overstretched)
        val over = outcome as SupplyDispatchContract.DispatchOutcome.Overstretched
        assertTrue("总实派不得超过运力",
            over.plans.sumOf { it.allocatedUnits } <= 25.0 + 1e-9)
        val demandById = mapOf("a" to 10.0, "b" to 15.0, "c" to 8.0, "d" to 12.0)
        over.plans.forEach { plan ->
            assertTrue("每路实派不得超过自身缺额",
                plan.allocatedUnits <= (demandById[plan.armyId] ?: 0.0) + 1e-9)
        }
    }

    @Test
    fun `dispatch result is deterministic for identical inputs`() {
        // 确定性：同一输入连跑两次，获批路序与实派运量必须逐路一致，不随遍历顺序漂移。
        val requests = listOf(
            request(armyId = "a", daysToStarvation = 2.0, deficitUnits = 12.0),
            request(armyId = "b", daysToStarvation = 4.0, deficitUnits = 9.0),
            request(armyId = "c", daysToStarvation = 1.0, deficitUnits = 14.0),
        )
        val first = SupplyDispatchContract.Contract.dispatch(requests, totalCapacity = 25.0)
        val second = SupplyDispatchContract.Contract.dispatch(requests, totalCapacity = 25.0)
        val firstPlans = (first as SupplyDispatchContract.DispatchOutcome.Overstretched).plans
        val secondPlans = (second as SupplyDispatchContract.DispatchOutcome.Overstretched).plans
        assertEquals("两次获批路序一致",
            firstPlans.map { it.armyId }, secondPlans.map { it.armyId })
        assertEquals("两次实派运量一致",
            firstPlans.map { it.allocatedUnits }, secondPlans.map { it.allocatedUnits })
    }

    @Test
    fun `exactly sufficient capacity dispatches all in full`() {
        // 边界·运力恰好够：运力 = 总缺额，两路全量获批，无缺口、无推迟。
        val outcome = SupplyDispatchContract.Contract.dispatch(
            listOf(
                request(armyId = "a", deficitUnits = 20.0),
                request(armyId = "b", deficitUnits = 15.0),
            ),
            totalCapacity = 35.0,
        )
        assertTrue("恰好够应落 Dispatched",
            outcome is SupplyDispatchContract.DispatchOutcome.Dispatched)
        val dispatched = outcome as SupplyDispatchContract.DispatchOutcome.Dispatched
        assertEquals("两路全部获批", 2, dispatched.plans.size)
        dispatched.plans.forEach { plan ->
            val demand = if (plan.armyId == "a") 20.0 else 15.0
            assertEquals("全量获批，实派 = 缺额", demand, plan.allocatedUnits, 1e-9)
        }
        assertTrue("恰好够时无推迟路", dispatched.deferred.isEmpty())
    }

    @Test
    fun `shortfall beyond report cap flagged in reason`() {
        // 缺口超上限：缺口 890 > 上报上限 500，Overstretched 理由须显式标注超出上限。
        val outcome = SupplyDispatchContract.Contract.dispatch(
            listOf(
                request(armyId = "a", daysToStarvation = 1.0, deficitUnits = 300.0),
                request(armyId = "b", daysToStarvation = 3.0, deficitUnits = 300.0),
                request(armyId = "c", daysToStarvation = 5.0, deficitUnits = 300.0),
            ),
            totalCapacity = 10.0,
        )
        assertTrue("大额缺口应落 Overstretched",
            outcome is SupplyDispatchContract.DispatchOutcome.Overstretched)
        val over = outcome as SupplyDispatchContract.DispatchOutcome.Overstretched
        assertEquals("缺口 = 900 - 10", 890.0, over.shortfall, 1e-9)
        assertTrue("理由须标注缺口超出上报上限", over.reason.contains("上限"))
    }

    @Test
    fun `negative capacity rejected as insufficient data`() {
        // 负运力拒绝：本回合运力为负属数据异常，落 InsufficientData，不按 0 运力兜底。
        val outcome = SupplyDispatchContract.Contract.dispatch(
            listOf(request(deficitUnits = 20.0)),
            totalCapacity = -1.0,
        )
        assertTrue("负运力应落 InsufficientData",
            outcome is SupplyDispatchContract.DispatchOutcome.InsufficientData)
    }

    @Test
    fun `blank army id rejected as insufficient data`() {
        // 标识空白拒绝：军队标识为空串，申请无法归属，落 InsufficientData。
        val outcome = SupplyDispatchContract.Contract.dispatch(
            listOf(request(armyId = "   ")),
            totalCapacity = 30.0,
        )
        assertTrue("标识空白应落 InsufficientData",
            outcome is SupplyDispatchContract.DispatchOutcome.InsufficientData)
    }

    @Test
    fun `same countdown shorter route dispatched first`() {
        // 路程折算次序：倒计时相同，路程短（折算送达日数少）者先获批。
        val outcome = SupplyDispatchContract.Contract.dispatch(
            listOf(
                request(armyId = "far", daysToStarvation = 3.0, routeLength = 120.0),
                request(armyId = "near", daysToStarvation = 3.0, routeLength = 60.0),
            ),
            totalCapacity = 100.0,
        )
        assertTrue("运力充足应落 Dispatched",
            outcome is SupplyDispatchContract.DispatchOutcome.Dispatched)
        val plans = (outcome as SupplyDispatchContract.DispatchOutcome.Dispatched).plans
        assertEquals("同倒计时下近路先派", "near", plans[0].armyId)
    }

    @Test
    fun `negative route length rejected as insufficient data`() {
        // 负路程拒绝：路程为负属数据异常，落 InsufficientData。
        val outcome = SupplyDispatchContract.Contract.dispatch(
            listOf(request(routeLength = -10.0)),
            totalCapacity = 30.0,
        )
        assertTrue("负路程应落 InsufficientData",
            outcome is SupplyDispatchContract.DispatchOutcome.InsufficientData)
    }

    @Test
    fun `terrain factor out of range rejected as insufficient data`() {
        // 地形系数越界拒绝：系数 ≤ 0 或 > 1.0 落 InsufficientData，不做补正。
        val low = SupplyDispatchContract.Contract.dispatch(
            listOf(request(terrainFactor = 0.0)),
            totalCapacity = 30.0,
        )
        assertTrue("系数 0 应落 InsufficientData",
            low is SupplyDispatchContract.DispatchOutcome.InsufficientData)
        val high = SupplyDispatchContract.Contract.dispatch(
            listOf(request(terrainFactor = 1.5)),
            totalCapacity = 30.0,
        )
        assertTrue("系数 1.5 应落 InsufficientData",
            high is SupplyDispatchContract.DispatchOutcome.InsufficientData)
    }
}
