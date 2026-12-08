package io.legado.app.core.data.budget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BudgetPlanner] / [BudgetVerdict] / [BudgetReport] 内存预算裁决纯函数单测（纯 JVM，
 * 只用 org.junit）。
 *
 * 断言回源生产件口径：优先档降序、同档小字节先装、常驻装不下降索引、索引再装不下按需、
 * 剩余永不为负、非法设备参数钳制且 sane=false、whyNot 报缺口与挤占来源、同输入两次一致。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class BudgetPlannerTest {

    /** 造一条域诉求：标识 / 优先档 / 常驻字节 / 索引字节 / 是否申请常驻。 */
    private fun req(
        id: String,
        priority: Int,
        resident: Long,
        index: Long = 0L,
        wantResident: Boolean = true,
    ): BudgetRequest = BudgetRequest(
        domainId = id,
        wantResident = wantResident,
        residentBytes = resident,
        indexOnlyBytes = index,
        priority = priority,
    )

    /** 造设备快照：堆上限即总内存口径，保留字节默认 0。 */
    private fun device(heap: Long, total: Long = heap, reserved: Long = 0L): DeviceBudget =
        DeviceBudget(totalMemBytes = total, heapLimitBytes = heap, reservedBytes = reserved)

    @Test
    fun `优先级高者先常驻`() {
        // 红点：排序换成优先档升序或均分，低优先域会反占常驻名额。
        val plan = BudgetPlanner.plan(
            requests = listOf(
                req("low", priority = 1, resident = 600),
                req("high", priority = 9, resident = 600),
            ),
            device = device(heap = 600),
        )
        val high = requireNotNull(plan.entryOf("high")) { "高位诉求应入档" }
        val low = requireNotNull(plan.entryOf("low")) { "低位诉求应入档" }
        assertEquals(ResidentTier.RESIDENT, high.tier)
        assertEquals(false, low.tier == ResidentTier.RESIDENT)
        assertTrue(BudgetVerdict.canResident(plan, "high"))
        assertFalse(BudgetVerdict.canResident(plan, "low"))
    }

    @Test
    fun `同优先级取常驻字节少者`() {
        // 红点：同档按字节降序或按 id 排序，大字节域会先占名额挤掉小字节域。
        val plan = BudgetPlanner.plan(
            requests = listOf(
                req("big", priority = 5, resident = 400, index = 50),
                req("small", priority = 5, resident = 200, index = 50),
            ),
            device = device(heap = 400),
        )
        val small = requireNotNull(plan.entryOf("small")) { "小字节诉求应入档" }
        val big = requireNotNull(plan.entryOf("big")) { "大字节诉求应入档" }
        assertEquals(ResidentTier.RESIDENT, small.tier)
        assertEquals(false, big.tier == ResidentTier.RESIDENT)
    }

    @Test
    fun `常驻装不下降索引档`() {
        // 红点：常驻失败后直接落按需，索引档这条退路被跳过。
        val plan = BudgetPlanner.plan(
            requests = listOf(
                req("big", priority = 5, resident = 600, index = 100),
                req("small", priority = 5, resident = 100, index = 50),
            ),
            device = device(heap = 500),
        )
        val big = requireNotNull(plan.entryOf("big")) { "溢出诉求应入档" }
        assertEquals(ResidentTier.INDEX_ONLY, big.tier)
        assertEquals(100L, big.usedBytes)
    }

    @Test
    fun `索引再装不下降按需`() {
        // 红点：索引装不下仍占索引档，按需退路缺失。
        val plan = BudgetPlanner.plan(
            requests = listOf(
                req("huge", priority = 5, resident = 600, index = 200),
            ),
            device = device(heap = 100),
        )
        val huge = requireNotNull(plan.entryOf("huge")) { "超量诉求应入档" }
        assertEquals(ResidentTier.ON_DEMAND, huge.tier)
        assertEquals(0L, huge.usedBytes)
        assertEquals(100L, huge.indexShortfallBytes)
    }

    @Test
    fun `剩余字节永不为负且占用不超可用`() {
        // 红点：扣字节路径少钳一次负，剩余会穿底；或占用合计越过设备可用预算。
        val plan = BudgetPlanner.plan(
            requests = listOf(
                req("d1", priority = 5, resident = 200, index = 100),
                req("d2", priority = 5, resident = 200, index = 100),
                req("d3", priority = 5, resident = 200, index = 100),
                req("d4", priority = 5, resident = 200, index = 100),
                req("d5", priority = 5, resident = 200, index = 100),
            ),
            device = device(heap = 500),
        )
        assertTrue(plan.remainingBytes >= 0L)
        val usedSum = plan.entries.sumOf { it.usedBytes }
        assertTrue(usedSum <= plan.device.availableBytes)
    }

    @Test
    fun `非法设备参数钳制且 sane 为 false`() {
        // 红点：非法入参抛异常，或钳制后仍标 sane=true，体检页看不到快照不可信。
        val broken = DeviceBudget(totalMemBytes = 0, heapLimitBytes = -5, reservedBytes = 100)
        assertEquals(false, broken.sane)
        assertEquals(0L, broken.availableBytes)

        val overflow = DeviceBudget(totalMemBytes = 1000, heapLimitBytes = 2000, reservedBytes = 500)
        assertEquals(false, overflow.sane)
        // 堆上限钳到总内存 1000，保留钳到 500，可用 500。
        assertEquals(500L, overflow.availableBytes)
    }

    @Test
    fun `whyNot 报差多少字节与被谁挤掉`() {
        // 红点：缺口算成 0，或挤占来源清单为空，原因句不可回源。
        val plan = BudgetPlanner.plan(
            requests = listOf(
                req("blocker", priority = 9, resident = 600),
                req("victim", priority = 1, resident = 300, index = 50),
            ),
            device = device(heap = 600),
        )
        assertFalse(BudgetVerdict.canResident(plan, "victim"))
        val why = requireNotNull(BudgetVerdict.whyNot(plan, "victim")) { "whyNot 应留痕原因句" }
        assertTrue(why.contains("300"))
        assertTrue(why.contains("blocker"))
        assertEquals(null, BudgetVerdict.whyNot(plan, "blocker"))
    }

    @Test
    fun `同输入两次 plan 结果一致且与输入顺序无关`() {
        // 红点：排序缺兜底键或就地改入参，调换输入顺序后档位 / 缺口 / 剩余错位。
        val first = listOf(
            req("a", priority = 5, resident = 200, index = 40),
            req("b", priority = 9, resident = 300, index = 60),
            req("c", priority = 5, resident = 150, index = 30),
        )
        val second = first.reversed()
        val plan1 = BudgetPlanner.plan(first, device(heap = 400))
        val plan2 = BudgetPlanner.plan(second, device(heap = 400))

        assertEquals(plan1.remainingBytes, plan2.remainingBytes)
        assertEquals(plan1.entries.size, plan2.entries.size)
        plan1.entries.zip(plan2.entries) { x, y ->
            assertEquals(x.domainId, y.domainId)
            assertEquals(x.tier, y.tier)
            assertEquals(x.usedBytes, y.usedBytes)
            assertEquals(x.blockedBy, y.blockedBy)
        }
    }

    @Test
    fun `未申请常驻者不参与常驻抢占`() {
        // 红点：wantResident=false 仍被塞进常驻档。
        val plan = BudgetPlanner.plan(
            requests = listOf(
                req("lazy", priority = 9, resident = 800, index = 100, wantResident = false),
            ),
            device = device(heap = 1000),
        )
        val lazy = requireNotNull(plan.entryOf("lazy")) { "未常驻诉求应入档" }
        assertEquals(false, lazy.tier == ResidentTier.RESIDENT)
        assertEquals(ResidentTier.INDEX_ONLY, lazy.tier)
    }

    @Test
    fun `摘要一行含各域档位占用与剩余字节`() {
        // 红点：摘要丢档位标签或剩余字节，日志总览不可读。
        val plan = BudgetPlanner.plan(
            requests = listOf(
                req("zhu_shu", priority = 9, resident = 300, index = 60),
                req("gu_dian", priority = 3, resident = 600, index = 80),
            ),
            device = device(heap = 300),
        )
        val summary = BudgetReport.summarize(plan)
        assertTrue(summary.contains("zhu_shu=常驻"))
        assertTrue(summary.contains("剩余"))
        assertTrue(summary.endsWith("字节"))
    }
}
