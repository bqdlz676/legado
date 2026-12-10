package io.legado.app.ui.replace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ReplaceOrderPlanner] 与 [ReplaceOrderState] 纯排序 / 捞环状态机单测。
 *
 * 覆盖：空集 / 纯优先级降序 / 同优先级键名稳定序 / 单条依赖生效 / 依赖压过优先级 / 多链依赖 /
 * 菱形依赖 / 自环拒绝 / 两节点环拒绝 / 三节点环回传序列 / 悬空依赖拒绝 / 键重复拒绝 / 超上限拒绝 /
 * 优先级上下界非法拒绝 / 幂等 / 输入乱序下确定序 / 因由回挂 / 恰为上限不截断 / 事件迁移与重置基线；
 * 每个 sealed 分支与每条拒绝原因码至少一条断言。本件不跑编译，红绿只认云端 CI；断言均为可失败断言，
 * 禁 `assertTrue(true)` 式空转。
 */
class ReplaceOrderPlannerTest {

    private fun rule(
        key: String,
        priority: Int,
        predecessors: Set<String> = emptySet(),
    ) = ReplaceOrderRule(key = key, priority = priority, predecessors = predecessors)

    private fun keysOf(state: ReplaceOrderState): List<String> =
        (state as ReplaceOrderState.Sorted).steps.map { it.key }

    @Test
    fun `empty rule set returns empty sorted order`() {
        val state = ReplaceOrderPlanner.plan(emptyList())

        val sorted = state as ReplaceOrderState.Sorted
        assertTrue(sorted.steps.isEmpty())
    }

    @Test
    fun `rules sort by priority descending without dependencies`() {
        val rules = listOf(rule("low", 10), rule("high", 30), rule("mid", 20))

        val state = ReplaceOrderPlanner.plan(rules)

        assertEquals(listOf("high", "mid", "low"), keysOf(state))
    }

    @Test
    fun `same priority breaks tie by key name ascending stably`() {
        val rules = listOf(rule("b", 50), rule("a", 50), rule("c", 50))

        val state = ReplaceOrderPlanner.plan(rules)

        assertEquals(listOf("a", "b", "c"), keysOf(state))
    }

    @Test
    fun `single dependency places predecessor before dependent`() {
        val rules = listOf(
            rule("a", 10),
            rule("b", 90, predecessors = setOf("a")),
        )

        val state = ReplaceOrderPlanner.plan(rules)

        assertEquals(listOf("a", "b"), keysOf(state))
    }

    @Test
    fun `dependency wins over priority when they conflict`() {
        // b 优先级最高（90），但依赖 a；a 优先级最低（10）。依赖强制 a 先于 b，b 不得凭高优先级越前。
        val rules = listOf(
            rule("a", 10),
            rule("b", 90, predecessors = setOf("a")),
            rule("c", 50),
        )

        val state = ReplaceOrderPlanner.plan(rules)

        assertEquals(listOf("c", "a", "b"), keysOf(state))
    }

    @Test
    fun `multi link dependency chains rules in predecessor order`() {
        val rules = listOf(
            rule("c", 10, predecessors = setOf("b")),
            rule("b", 20, predecessors = setOf("a")),
            rule("a", 30),
        )

        val state = ReplaceOrderPlanner.plan(rules)

        assertEquals(listOf("a", "b", "c"), keysOf(state))
    }

    @Test
    fun `diamond dependency keeps root first and leaf last`() {
        val rules = listOf(
            rule("d", 10, predecessors = setOf("b", "c")),
            rule("b", 60, predecessors = setOf("a")),
            rule("c", 40, predecessors = setOf("a")),
            rule("a", 50),
        )

        val state = ReplaceOrderPlanner.plan(rules)
        val order = keysOf(state)

        assertEquals("a", order.first())
        assertEquals("d", order.last())
        assertTrue(order.indexOf("b") in 1..2)
        assertTrue(order.indexOf("c") in 1..2)
        assertTrue(order.indexOf("b") < order.indexOf("d"))
        assertTrue(order.indexOf("c") < order.indexOf("d"))
    }

    @Test
    fun `self loop rejected with self loop reason and offending key`() {
        val rules = listOf(rule("a", 10, predecessors = setOf("a")))

        val state = ReplaceOrderPlanner.plan(rules)

        val rejected = state as ReplaceOrderState.Rejected
        assertEquals(ReplaceOrderRejectReason.SELF_LOOP, rejected.reason)
        assertEquals("a", rejected.offendingKey)
        assertEquals(null, rejected.cycle)
    }

    @Test
    fun `two node cycle rejected and carries cycle sequence`() {
        val rules = listOf(
            rule("a", 10, predecessors = setOf("b")),
            rule("b", 20, predecessors = setOf("a")),
        )

        val state = ReplaceOrderPlanner.plan(rules)

        val rejected = state as ReplaceOrderState.Rejected
        assertEquals(ReplaceOrderRejectReason.DEPENDENCY_CYCLE, rejected.reason)
        val cycle = rejected.cycle!!
        assertEquals(2, cycle.size)
        assertEquals(setOf("a", "b"), cycle.toSet())
    }

    @Test
    fun `three node cycle rejected and carries three key sequence`() {
        val rules = listOf(
            rule("a", 10, predecessors = setOf("c")),
            rule("b", 20, predecessors = setOf("a")),
            rule("c", 30, predecessors = setOf("b")),
        )

        val state = ReplaceOrderPlanner.plan(rules)

        val rejected = state as ReplaceOrderState.Rejected
        assertEquals(ReplaceOrderRejectReason.DEPENDENCY_CYCLE, rejected.reason)
        val cycle = rejected.cycle!!
        assertEquals(3, cycle.size)
        assertEquals(setOf("a", "b", "c"), cycle.toSet())
    }

    @Test
    fun `dependency pointing to missing key rejected`() {
        val rules = listOf(rule("a", 10, predecessors = setOf("ghost")))

        val state = ReplaceOrderPlanner.plan(rules)

        val rejected = state as ReplaceOrderState.Rejected
        assertEquals(ReplaceOrderRejectReason.MISSING_PREDECESSOR, rejected.reason)
        assertEquals("a", rejected.offendingKey)
        assertTrue(rejected.detail.contains("ghost"))
    }

    @Test
    fun `duplicate key rejected`() {
        val rules = listOf(rule("x", 10), rule("x", 20))

        val state = ReplaceOrderPlanner.plan(rules)

        val rejected = state as ReplaceOrderState.Rejected
        assertEquals(ReplaceOrderRejectReason.DUPLICATE_KEY, rejected.reason)
        assertEquals("x", rejected.offendingKey)
    }

    @Test
    fun `rule count over limit rejected without partial release`() {
        val rules = (0..ReplaceOrderLimits.MAX_RULE_COUNT).map { rule("r$it", it) }

        val state = ReplaceOrderPlanner.plan(rules)

        val rejected = state as ReplaceOrderState.Rejected
        assertEquals(ReplaceOrderRejectReason.RULE_COUNT_EXCEEDED, rejected.reason)
    }

    @Test
    fun `priority below lower bound rejected`() {
        val rules = listOf(rule("a", ReplaceOrderLimits.MIN_PRIORITY - 1))

        val state = ReplaceOrderPlanner.plan(rules)

        val rejected = state as ReplaceOrderState.Rejected
        assertEquals(ReplaceOrderRejectReason.ILLEGAL_PRIORITY, rejected.reason)
        assertEquals("a", rejected.offendingKey)
    }

    @Test
    fun `priority above upper bound rejected`() {
        val rules = listOf(rule("a", ReplaceOrderLimits.MAX_PRIORITY + 1))

        val state = ReplaceOrderPlanner.plan(rules)

        val rejected = state as ReplaceOrderState.Rejected
        assertEquals(ReplaceOrderRejectReason.ILLEGAL_PRIORITY, rejected.reason)
        assertEquals("a", rejected.offendingKey)
    }

    @Test
    fun `plan is idempotent across repeated calls`() {
        val rules = listOf(
            rule("a", 30),
            rule("b", 10, predecessors = setOf("a")),
            rule("c", 20),
        )

        assertEquals(ReplaceOrderPlanner.plan(rules), ReplaceOrderPlanner.plan(rules))
    }

    @Test
    fun `order stays deterministic under input permutation`() {
        val original = listOf(
            rule("a", 30),
            rule("b", 20),
            rule("c", 10, predecessors = setOf("a")),
        )
        val shuffled = listOf(
            rule("c", 10, predecessors = setOf("a")),
            rule("b", 20),
            rule("a", 30),
        )

        assertEquals(keysOf(ReplaceOrderPlanner.plan(original)), keysOf(ReplaceOrderPlanner.plan(shuffled)))
    }

    @Test
    fun `sorted steps carry priority reason for standalone and predecessor reason for dependent`() {
        val rules = listOf(
            rule("a", 30),
            rule("b", 20, predecessors = setOf("a")),
        )

        val sorted = ReplaceOrderPlanner.plan(rules) as ReplaceOrderState.Sorted

        val firstReason = sorted.steps.first().reason
        assertTrue(firstReason is ReplaceOrderReason.DecidedByPriority)
        assertEquals(30, (firstReason as ReplaceOrderReason.DecidedByPriority).priority)

        val secondReason = sorted.steps[1].reason
        assertTrue(secondReason is ReplaceOrderReason.PromotedByPredecessor)
        assertEquals(listOf("a"), (secondReason as ReplaceOrderReason.PromotedByPredecessor).predecessorKeys)
    }

    @Test
    fun `rule count exactly at limit does not reject`() {
        val rules = (0 until ReplaceOrderLimits.MAX_RULE_COUNT).map { rule("r$it", it) }

        val state = ReplaceOrderPlanner.plan(rules)

        assertTrue(state is ReplaceOrderState.Sorted)
        assertEquals(ReplaceOrderLimits.MAX_RULE_COUNT, keysOf(state).size)
    }

    @Test
    fun `reset event returns empty baseline state`() {
        val busy = ReplaceOrderState.Sorted(
            steps = listOf(ReplaceOrderStep("a", ReplaceOrderReason.DecidedByPriority(10))),
        )

        val state = ReplaceOrderPlanner.reduce(busy, ReplaceOrderEvent.Reset)

        assertTrue(state is ReplaceOrderState.Sorted)
        assertTrue((state as ReplaceOrderState.Sorted).steps.isEmpty())
    }

    @Test
    fun `rules submitted event plans through reducer`() {
        val rules = listOf(rule("a", 10), rule("b", 20))

        val state = ReplaceOrderPlanner.reduce(
            ReplaceOrderState.Sorted(emptyList()),
            ReplaceOrderEvent.RulesSubmitted(rules),
        )

        assertEquals(listOf("b", "a"), keysOf(state))
    }
}
