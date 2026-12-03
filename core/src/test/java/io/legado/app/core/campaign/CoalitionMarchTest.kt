package io.legado.app.core.campaign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 多方合兵与并进编排契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 * 口径：全员同日 → Converged；有迟到方 → Delayed；路径 / 出发地 / 歧义 → Failed；越界字段 → InsufficientData。
 */
class CoalitionMarchTest {

    /** 路线构造器：[size] 个连续里程碑，下标 0..size-1，标识 m0..m<size-1>。 */
    private fun route(size: Int): List<CoalitionMarchContract.RouteMilestone> =
        (0 until size).map { index ->
            CoalitionMarchContract.RouteMilestone(
                milestoneId = "m$index", name = "里程碑$index", index = index,
            )
        }
    /** 部队构造器：默认出发地 m0、副将衔、军令优先级 1；边界用例逐项覆盖。 */
    private fun army(
        id: String,
        name: String,
        days: Int,
        strength: Double,
        rank: CoalitionMarchContract.OfficerRank = CoalitionMarchContract.OfficerRank.COLONEL,
        priority: Int = 1,
        origin: String = "m0",
    ) = CoalitionMarchContract.CoalitionArmy(
        armyId = id, armyName = name, originId = origin, marchDays = days,
        strength = strength, rank = rank, orderPriority = priority,
    )

    @Test
    fun `two armies arrive together converges`() {
        // 两方同时到：各 2 日，公约 2 落下标 1；全员同日 → Converged。
        val armies = listOf(
            army("a", "左翼军", days = 2, strength = 100.0, rank = CoalitionMarchContract.OfficerRank.GENERAL),
            army("b", "右翼军", days = 2, strength = 80.0, rank = CoalitionMarchContract.OfficerRank.COLONEL),
        )
        val outcome = CoalitionMarchContract.Contract.plan(armies, route(size = 3))
        assertTrue("两方同日到位应会合", outcome is CoalitionMarchContract.CoalitionOutcome.Converged)
        val converged = outcome as CoalitionMarchContract.CoalitionOutcome.Converged
        assertEquals("原定合兵日 = 最早到达日", 2, converged.join.plannedDay)
        assertEquals("实际合兵日 = 最晚到达日", 2, converged.join.convergeDay)
        assertEquals("并进队列人数 = 2", 2, converged.order.size)
    }

    @Test
    fun `three armies arrive together converges`() {
        // 三方同时到：各 3 日，公约 3 落下标 2；队列与合并兵力随附。
        val armies = listOf(
            army("a", "前军", days = 3, strength = 120.0, rank = CoalitionMarchContract.OfficerRank.GENERAL),
            army("b", "中军", days = 3, strength = 150.0, rank = CoalitionMarchContract.OfficerRank.COLONEL),
            army("c", "后军", days = 3, strength = 90.0, rank = CoalitionMarchContract.OfficerRank.LIEUTENANT),
        )
        val outcome = CoalitionMarchContract.Contract.plan(armies, route(size = 3))
        assertTrue("三方同日到位应会合", outcome is CoalitionMarchContract.CoalitionOutcome.Converged)
        val converged = outcome as CoalitionMarchContract.CoalitionOutcome.Converged
        assertEquals("并进队列人数 = 3", 3, converged.order.size)
        assertEquals("合兵点下标 = 公约 3 映射的下标 2", 2, converged.join.index)
    }

    @Test
    fun `one army late postpones join day`() {
        // 一方迟到：甲 2 日、乙 4 日；合兵日由第 2 日顺延至第 4 日，落 Delayed。
        val armies = listOf(
            army("a", "先到军", days = 2, strength = 100.0),
            army("b", "迟到军", days = 4, strength = 80.0),
        )
        val outcome = CoalitionMarchContract.Contract.plan(armies, route(size = 3))
        assertTrue("存在迟到方应延迟待命", outcome is CoalitionMarchContract.CoalitionOutcome.Delayed)
        val delayed = outcome as CoalitionMarchContract.CoalitionOutcome.Delayed
        assertEquals("原定合兵日 = 2", 2, delayed.join.plannedDay)
        assertEquals("顺延合兵日 = 4", 4, delayed.join.convergeDay)
        assertTrue("理由应写明顺延", delayed.reason.contains("顺延"))
    }

    @Test
    fun `early army marked waiting late army pending`() {
        // 先到方进 waiting（present=true），迟到方进 pending（present=false）。
        val armies = listOf(
            army("a", "先到军", days = 2, strength = 100.0),
            army("b", "迟到军", days = 4, strength = 80.0),
        )
        val delayed = CoalitionMarchContract.Contract.plan(armies, route(size = 3))
            as CoalitionMarchContract.CoalitionOutcome.Delayed
        assertEquals("待命方 = 先到军", listOf("a"), delayed.waiting.map { it.armyId })
        assertEquals("迟到方 = 迟到军", listOf("b"), delayed.pending.map { it.armyId })
        assertTrue("待命方已到位", delayed.waiting.first().present)
        assertTrue("迟到方尚未到位", !delayed.pending.first().present)
    }

    @Test
    fun `advance order sorts by strength when priority equal`() {
        // 军令优先级同为 1，兵力高者在前。
        val armies = listOf(
            army("a", "弱军", days = 2, strength = 100.0, priority = 1, rank = CoalitionMarchContract.OfficerRank.COLONEL),
            army("b", "强军", days = 2, strength = 160.0, priority = 1, rank = CoalitionMarchContract.OfficerRank.GENERAL),
        )
        val converged = CoalitionMarchContract.Contract.plan(armies, route(size = 3))
            as CoalitionMarchContract.CoalitionOutcome.Converged
        assertEquals("兵力高者排首", "b", converged.order.first().armyId)
        assertEquals("兵力低者排次", "a", converged.order.last().armyId)
    }

    @Test
    fun `advance order sorts by command priority before strength`() {
        // 优先级 1 虽兵力少，仍排在优先级 2 的重兵之前。
        val armies = listOf(
            army("a", "优先军", days = 2, strength = 100.0, priority = 1, rank = CoalitionMarchContract.OfficerRank.GENERAL),
            army("b", "重兵军", days = 2, strength = 200.0, priority = 2, rank = CoalitionMarchContract.OfficerRank.COLONEL),
        )
        val converged = CoalitionMarchContract.Contract.plan(armies, route(size = 3))
            as CoalitionMarchContract.CoalitionOutcome.Converged
        assertEquals("军令优先级高者排首", "a", converged.order.first().armyId)
    }

    @Test
    fun `strength merges after convergence`() {
        // 合兵后总兵力 = 各方兵力之和。
        val armies = listOf(
            army("a", "一军", days = 2, strength = 120.5, rank = CoalitionMarchContract.OfficerRank.GENERAL),
            army("b", "二军", days = 2, strength = 80.25, rank = CoalitionMarchContract.OfficerRank.COLONEL),
            army("c", "三军", days = 2, strength = 49.25, rank = CoalitionMarchContract.OfficerRank.LIEUTENANT),
        )
        val converged = CoalitionMarchContract.Contract.plan(armies, route(size = 3))
            as CoalitionMarchContract.CoalitionOutcome.Converged
        assertEquals("合并兵力 = 三方之和", 250.0, converged.command.mergedStrength, 1e-9)
    }

    @Test
    fun `commander picked by higher rank`() {
        // 副将带重兵仍归统帅节制。
        val armies = listOf(
            army("a", "副将重兵", days = 2, strength = 300.0,
                rank = CoalitionMarchContract.OfficerRank.COLONEL),
            army("b", "统帅轻兵", days = 2, strength = 60.0,
                rank = CoalitionMarchContract.OfficerRank.GENERAL),
        )
        val converged = CoalitionMarchContract.Contract.plan(armies, route(size = 3))
            as CoalitionMarchContract.CoalitionOutcome.Converged
        assertEquals("主帅为统帅", "b", converged.command.commanderId)
    }

    @Test
    fun `same rank earlier arrival wins commander`() {
        // 同级取先到：两队副将，先到军经补位会合后为主帅，迟到军兵力更高不改择定。
        val armies = listOf(
            army("a", "先到副将", days = 2, strength = 100.0),
            army("b", "迟到副将", days = 4, strength = 180.0),
        )
        val delayed = CoalitionMarchContract.Contract.plan(armies, route(size = 3))
        assertTrue("应先落延迟待命", delayed is CoalitionMarchContract.CoalitionOutcome.Delayed)
        val admitted = CoalitionMarchContract.Contract.admitLate(delayed, listOf("b"))
        assertTrue("迟到方到位后应会合", admitted is CoalitionMarchContract.CoalitionOutcome.Converged)
        val converged = admitted as CoalitionMarchContract.CoalitionOutcome.Converged
        assertEquals("同级先到者为主帅", "a", converged.command.commanderId)
    }

    @Test
    fun `empty army list rejected insufficient data`() {
        // 部队 0 拒绝：空表落 InsufficientData，不出空白队列。
        val outcome = CoalitionMarchContract.Contract.plan(emptyList(), route(size = 3))
        assertTrue("空部队表应数据不足",
            outcome is CoalitionMarchContract.CoalitionOutcome.InsufficientData)
        assertTrue("理由应点明部队表为空", (outcome as CoalitionMarchContract.CoalitionOutcome.InsufficientData).reason.contains("部队表为空"))
    }

    @Test
    fun `non positive march days rejected insufficient data`() {
        // 日数 0 / 负为显式边界分支，落 InsufficientData。
        val zeroOutcome = CoalitionMarchContract.Contract.plan(
            listOf(army("a", "零日军", days = 0, strength = 100.0),
                army("b", "正常军", days = 2, strength = 80.0)), route(size = 3))
        assertTrue("日数 0 应数据不足",
            zeroOutcome is CoalitionMarchContract.CoalitionOutcome.InsufficientData)
        val negativeOutcome = CoalitionMarchContract.Contract.plan(
            listOf(army("a", "负日军", days = -3, strength = 100.0),
                army("b", "正常军", days = 2, strength = 80.0)), route(size = 3))
        assertTrue("日数为负应数据不足",
            negativeOutcome is CoalitionMarchContract.CoalitionOutcome.InsufficientData)
    }

    @Test
    fun `join point beyond route rejected failed`() {
        // 公约 4 映射下标 3，路线仅 2 个里程碑，落 Failed。
        val armies = listOf(
            army("a", "长行军甲", days = 8, strength = 100.0),
            army("b", "长行军乙", days = 12, strength = 80.0),
        )
        val outcome = CoalitionMarchContract.Contract.plan(armies, route(size = 2))
        assertTrue("合兵点超路径应编排失败", outcome is CoalitionMarchContract.CoalitionOutcome.Failed)
        assertTrue("理由应点明超出行军路径", (outcome as CoalitionMarchContract.CoalitionOutcome.Failed).reason.contains("超出行军路径"))
    }

    @Test
    fun `plan result deterministic across repeated calls`() {
        // 确定性：同一快照两次编排结论一致，排序兜底到标识。
        val armies = listOf(
            army("c", "丙军", days = 2, strength = 110.0, priority = 2, rank = CoalitionMarchContract.OfficerRank.LIEUTENANT),
            army("a", "甲军", days = 2, strength = 110.0, priority = 1, rank = CoalitionMarchContract.OfficerRank.COLONEL),
            army("b", "乙军", days = 2, strength = 140.0, priority = 1, rank = CoalitionMarchContract.OfficerRank.GENERAL),
        )
        val first = CoalitionMarchContract.Contract.plan(armies, route(size = 3))
        val second = CoalitionMarchContract.Contract.plan(armies, route(size = 3))
        assertEquals("两次编排结论一致", first, second)
        val converged = first as CoalitionMarchContract.CoalitionOutcome.Converged
        assertEquals("队列顺序确定", listOf("b", "a", "c"), converged.order.map { it.armyId })
    }

    @Test
    fun `same rank same arrival commander ambiguity failed`() {
        // 副将两人同日到，主帅不可消歧，落 Failed，不偷偷定先后。
        val armies = listOf(
            army("a", "副将甲", days = 2, strength = 100.0),
            army("b", "副将乙", days = 2, strength = 90.0),
        )
        val outcome = CoalitionMarchContract.Contract.plan(armies, route(size = 3))
        assertTrue("同级同日应编排失败", outcome is CoalitionMarchContract.CoalitionOutcome.Failed)
        assertTrue("理由应点明不可消歧", (outcome as CoalitionMarchContract.CoalitionOutcome.Failed).reason.contains("不可消歧"))
    }

    @Test
    fun `non positive strength rejected insufficient data`() {
        // 零兵 / 负兵不进合兵队列，落 InsufficientData。
        val zeroOutcome = CoalitionMarchContract.Contract.plan(
            listOf(army("a", "零兵军", days = 2, strength = 0.0),
                army("b", "正常军", days = 2, strength = 80.0)), route(size = 3))
        assertTrue("兵力 0 应数据不足",
            zeroOutcome is CoalitionMarchContract.CoalitionOutcome.InsufficientData)
        val negativeOutcome = CoalitionMarchContract.Contract.plan(
            listOf(army("a", "负兵军", days = 2, strength = -10.0),
                army("b", "正常军", days = 2, strength = 80.0)), route(size = 3))
        assertTrue("兵力为负应数据不足",
            negativeOutcome is CoalitionMarchContract.CoalitionOutcome.InsufficientData)
    }

    @Test
    fun `late army admitted slots into queue and converges`() {
        // 迟到方到位补位：乙到位后补进队列；全员会合，队列含乙且主帅已定。
        val armies = listOf(
            army("a", "先到军", days = 2, strength = 100.0, priority = 1),
            army("b", "迟到军", days = 4, strength = 130.0, priority = 2),
        )
        val delayed = CoalitionMarchContract.Contract.plan(armies, route(size = 3))
        val admitted = CoalitionMarchContract.Contract.admitLate(delayed, listOf("b"))
        assertTrue("补位后应会合", admitted is CoalitionMarchContract.CoalitionOutcome.Converged)
        val converged = admitted as CoalitionMarchContract.CoalitionOutcome.Converged
        assertEquals("队列含补位的迟到军", listOf("a", "b"), converged.order.map { it.armyId })
        assertTrue("补位条目均已到位", converged.order.all { it.present })
        assertEquals("合并兵力 = 双方之和", 230.0, converged.command.mergedStrength, 1e-9)
    }

    @Test
    fun `admit late unknown army rejected failed`() {
        // 补位登记未知部队：不静默忽略，落 Failed。
        val armies = listOf(
            army("a", "先到军", days = 2, strength = 100.0),
            army("b", "迟到军", days = 4, strength = 80.0),
        )
        val delayed = CoalitionMarchContract.Contract.plan(armies, route(size = 3))
        val admitted = CoalitionMarchContract.Contract.admitLate(delayed, listOf("ghost"))
        assertTrue("未知部队补位应失败", admitted is CoalitionMarchContract.CoalitionOutcome.Failed)
        assertTrue("理由应点明未知标识", (admitted as CoalitionMarchContract.CoalitionOutcome.Failed).reason.contains("未知部队标识"))
    }

    @Test
    fun `origin not on route rejected failed`() {
        // 出发地未登记进里程碑表，落 Failed。
        val armies = listOf(
            army("a", "迷路军", days = 2, strength = 100.0, origin = "m9"),
            army("b", "正常军", days = 2, strength = 80.0),
        )
        val outcome = CoalitionMarchContract.Contract.plan(armies, route(size = 3))
        assertTrue("出发地不在路径应失败", outcome is CoalitionMarchContract.CoalitionOutcome.Failed)
        assertTrue("理由应点明出发地", (outcome as CoalitionMarchContract.CoalitionOutcome.Failed).reason.contains("出发地"))
    }
}
