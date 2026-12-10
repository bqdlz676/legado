package io.legado.app.ui.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB250 · 卡片层级叠算归约器单测（纯 JVM，不拉起 Compose / 平台视图运行时）。
 *
 * 覆盖：单层取基础值、两层圆角内缩与阴影衰减、多层圆角单调递减、阴影单调衰减、
 * 层数为零拒绝、超上限拒绝、贴上限接受、基础圆角零 / 负 / NaN 拒绝、阴影强度零 / 负 / NaN
 * 拒绝、顺序重复拒绝、衰减后圆角为负拒绝、输出按 order 升序定序、拒绝态回带原请求、
 * level 0 取基础值、阴影强度不为负、三条目两重复判重、同输入幂等、阴影贴基准衰减比。
 * 样例全部为合成数值，无系统时钟、无网络、无真实视图句柄。
 */
class CardElevationStackerTest {

    private fun request(
        orders: List<Int>,
        baseRadius: Float = CardElevationBudget.DEFAULT_BASE_CORNER_RADIUS,
        baseStrength: Float = CardElevationBudget.DEFAULT_BASE_SHADOW_STRENGTH,
    ) = CardElevationRequest(
        layers = orders.map { CardLayerRequest(it) },
        baseCornerRadius = baseRadius,
        baseShadowStrength = baseStrength,
    )

    private fun stack(orders: List<Int>, baseRadius: Float = 16f, baseStrength: Float = 12f) =
        CardElevationStacker.stack(request(orders, baseRadius, baseStrength))

    // ─────────────────────────── 主路径：叠放成立 ───────────────────────────

    @Test
    fun `single layer keeps base radius and base strength`() {
        val state = stack(listOf(1)) as CardElevationState.Stacked
        assertEquals(1, state.layers.size)
        val layer = state.layers[0]
        assertEquals(0, layer.level)
        assertEquals(16f, layer.cornerRadius, 1e-4f)
        assertEquals(12f, layer.shadowStrength, 1e-4f)
    }

    @Test
    fun `two layers shrink radius and decay shadow`() {
        val state = stack(listOf(1, 2)) as CardElevationState.Stacked
        val bottom = state.layers[0]
        val top = state.layers[1]
        assertEquals(16f, bottom.cornerRadius, 1e-4f)
        assertEquals(14f, top.cornerRadius, 1e-4f)
        assertEquals(12f, bottom.shadowStrength, 1e-4f)
        assertEquals(10.2f, top.shadowStrength, 1e-4f)
    }

    @Test
    fun `radius strictly decreases across levels`() {
        val state = stack(listOf(1, 2, 3, 4)) as CardElevationState.Stacked
        for (index in 1 until state.layers.size) {
            assertTrue(state.layers[index].cornerRadius < state.layers[index - 1].cornerRadius)
        }
    }

    @Test
    fun `shadow strength strictly decays across levels`() {
        val state = stack(listOf(1, 2, 3, 4)) as CardElevationState.Stacked
        for (index in 1 until state.layers.size) {
            assertTrue(state.layers[index].shadowStrength < state.layers[index - 1].shadowStrength)
        }
    }

    @Test
    fun `shadow decay matches fraction factor at level two`() {
        val state = stack(listOf(1, 2, 3)) as CardElevationState.Stacked
        assertEquals(8.67f, state.layers[2].shadowStrength, 1e-3f)
    }

    @Test
    fun `output sorted ascending by order regardless of input order`() {
        val state = stack(listOf(3, 1, 2)) as CardElevationState.Stacked
        assertEquals(listOf(1, 2, 3), state.layers.map { it.order })
        assertEquals(listOf(0, 1, 2), state.layers.map { it.level })
    }

    @Test
    fun `exactly max layers accepted`() {
        val orders = (1..CardElevationBudget.MAX_STACK_LAYERS).toList()
        val state = stack(orders) as CardElevationState.Stacked
        assertEquals(CardElevationBudget.MAX_STACK_LAYERS, state.layers.size)
    }

    @Test
    fun `shadow strength never negative after decay`() {
        val orders = (1..CardElevationBudget.MAX_STACK_LAYERS).toList()
        val state = stack(orders) as CardElevationState.Stacked
        assertTrue(state.layers.all { it.shadowStrength >= 0f })
    }

    @Test
    fun `same input stacks idempotently`() {
        val first = stack(listOf(5, 1, 3)) as CardElevationState.Stacked
        val second = stack(listOf(5, 1, 3)) as CardElevationState.Stacked
        assertEquals(first.layers, second.layers)
    }

    // ─────────────────────────── 边界：六类拒绝态 ───────────────────────────

    @Test
    fun `empty stack rejected with EMPTY_STACK`() {
        val state = CardElevationStacker.stack(request(emptyList()))
        val rejected = state as CardElevationState.Rejected
        assertEquals(ElevationRejectReason.EMPTY_STACK, rejected.reason)
    }

    @Test
    fun `over capacity rejected with EXCEEDS_CAPACITY`() {
        val orders = (1..CardElevationBudget.MAX_STACK_LAYERS + 1).toList()
        val state = stack(orders)
        val rejected = state as CardElevationState.Rejected
        assertEquals(ElevationRejectReason.EXCEEDS_CAPACITY, rejected.reason)
    }

    @Test
    fun `zero base radius rejected NON_POSITIVE_RADIUS`() {
        val state = stack(listOf(1), baseRadius = 0f)
        val rejected = state as CardElevationState.Rejected
        assertEquals(ElevationRejectReason.NON_POSITIVE_RADIUS, rejected.reason)
    }

    @Test
    fun `negative base radius rejected NON_POSITIVE_RADIUS`() {
        val state = stack(listOf(1), baseRadius = -4f)
        val rejected = state as CardElevationState.Rejected
        assertEquals(ElevationRejectReason.NON_POSITIVE_RADIUS, rejected.reason)
    }

    @Test
    fun `NaN base radius rejected NON_POSITIVE_RADIUS`() {
        val state = stack(listOf(1), baseRadius = Float.NaN)
        val rejected = state as CardElevationState.Rejected
        assertEquals(ElevationRejectReason.NON_POSITIVE_RADIUS, rejected.reason)
    }

    @Test
    fun `zero shadow strength rejected NON_POSITIVE_SHADOW`() {
        val state = stack(listOf(1), baseStrength = 0f)
        val rejected = state as CardElevationState.Rejected
        assertEquals(ElevationRejectReason.NON_POSITIVE_SHADOW, rejected.reason)
    }

    @Test
    fun `negative shadow strength rejected NON_POSITIVE_SHADOW`() {
        val state = stack(listOf(1), baseStrength = -1f)
        val rejected = state as CardElevationState.Rejected
        assertEquals(ElevationRejectReason.NON_POSITIVE_SHADOW, rejected.reason)
    }

    @Test
    fun `NaN shadow strength rejected NON_POSITIVE_SHADOW`() {
        val state = stack(listOf(1), baseStrength = Float.NaN)
        val rejected = state as CardElevationState.Rejected
        assertEquals(ElevationRejectReason.NON_POSITIVE_SHADOW, rejected.reason)
    }

    @Test
    fun `duplicate order rejected DUPLICATE_ORDER`() {
        val state = stack(listOf(1, 2, 1))
        val rejected = state as CardElevationState.Rejected
        assertEquals(ElevationRejectReason.DUPLICATE_ORDER, rejected.reason)
    }

    @Test
    fun `two repeated among three flagged duplicate`() {
        val state = stack(listOf(7, 7, 3))
        val rejected = state as CardElevationState.Rejected
        assertEquals(ElevationRejectReason.DUPLICATE_ORDER, rejected.reason)
    }

    @Test
    fun `radius underflow rejected RADIUS_UNDERFLOW`() {
        val state = stack(listOf(1, 2, 3), baseRadius = 3f)
        val rejected = state as CardElevationState.Rejected
        assertEquals(ElevationRejectReason.RADIUS_UNDERFLOW, rejected.reason)
    }

    @Test
    fun `rejected state carries original request`() {
        val req = request(listOf(1, 2, 1))
        val state = CardElevationStacker.stack(req) as CardElevationState.Rejected
        assertEquals(req, state.request)
        assertEquals(3, state.request.layers.size)
    }

    @Test
    fun `rejected produces no resolved layers`() {
        val state = stack(listOf(1, 2, 1))
        assertFalse(state is CardElevationState.Stacked)
    }
}
