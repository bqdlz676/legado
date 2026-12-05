package io.legado.app.ui.book.read.view

import io.legado.app.ui.book.read.host.ThemeHost2State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-259 [ThemeVisualPlan] 纯 JVM 单测：三态落点、四主题 chip 顺序与稳定 key 决策。
 * 断言全部给具体期望值；不依赖 View / Compose 运行时。
 */
class ThemeVisualPlanTest {

    private fun noData() = ThemeHost2State("", 0L, 0L, 0L, "")

    private fun ready(id: String = "paper-white", name: String = "纸白") =
        ThemeHost2State(id, 1L, 2L, 3L, name)

    @Test
    fun `无数据态落点为 DISABLED 面板禁用`() {
        val plan = ThemeVisualPlan.plan(noData(), resolving = false)

        assertEquals(ThemeRender.DISABLED, plan.render)
        assertFalse(plan.enabled)
        assertEquals("", plan.activeId)
    }

    @Test
    fun `无数据态仍渲染全量四主题 chip 占位`() {
        val plan = ThemeVisualPlan.plan(noData(), resolving = false)

        assertEquals(4, plan.chips.size)
    }

    @Test
    fun `无数据态稳定 key 回退固定占位键`() {
        val plan = ThemeVisualPlan.plan(noData(), resolving = false)

        assertEquals(ThemeVisualPlan.FALLBACK_KEY, plan.stableKey)
        assertEquals("theme-default", plan.stableKey)
    }

    @Test
    fun `已载态落点为 READY 面板可用`() {
        val plan = ThemeVisualPlan.plan(ready(), resolving = false)

        assertEquals(ThemeRender.READY, plan.render)
        assertTrue(plan.enabled)
    }

    @Test
    fun `READY chip 数量固定为四主题`() {
        val plan = ThemeVisualPlan.plan(ready(), resolving = false)

        assertEquals(4, plan.chips.size)
    }

    @Test
    fun `active chip 按主题 id 全等匹配`() {
        val plan = ThemeVisualPlan.plan(ready("night-cyan", "夜青"), resolving = false)

        val active = plan.chips.filter { it.active }
        assertEquals(1, active.size)
        assertEquals("night-cyan", active.first().id)
        assertEquals("夜青", active.first().name)
    }

    @Test
    fun `非当前主题 chip 均未选中`() {
        val plan = ThemeVisualPlan.plan(ready("night-cyan", "夜青"), resolving = false)

        assertEquals(3, plan.chips.count { !it.active })
    }

    @Test
    fun `chip 顺序固定为纸白墨玉暖金夜青`() {
        val plan = ThemeVisualPlan.plan(ready(), resolving = false)

        assertEquals(listOf("纸白", "墨玉", "暖金", "夜青"), plan.chips.map { it.name })
    }

    @Test
    fun `chip id 与宿主枚举口径一致`() {
        val plan = ThemeVisualPlan.plan(ready(), resolving = false)

        assertEquals(
            listOf("paper-white", "ink-jade", "warm-gold", "night-cyan"),
            plan.chips.map { it.id }
        )
    }

    @Test
    fun `解析中落点为 SKELETON 面板禁用`() {
        val plan = ThemeVisualPlan.plan(ready(), resolving = true)

        assertEquals(ThemeRender.SKELETON, plan.render)
        assertFalse(plan.enabled)
    }

    @Test
    fun `失败态落点为 FAILURE 登记原因`() {
        val failure = ready().copy(error = "未知主题：x")
        val plan = ThemeVisualPlan.plan(failure, resolving = false)

        assertEquals(ThemeRender.FAILURE, plan.render)
        assertEquals("未知主题：x", plan.errorText)
    }

    @Test
    fun `失败态保留上一主题 activeId`() {
        val failure = ready("ink-jade", "墨玉").copy(error = "主题色解析失败")
        val plan = ThemeVisualPlan.plan(failure, resolving = false)

        assertEquals("ink-jade", plan.activeId)
    }

    @Test
    fun `失败原因空白兜底为主题色解析失败`() {
        val failure = ready().copy(error = "  ")
        val plan = ThemeVisualPlan.plan(failure, resolving = false)

        assertEquals(ThemeVisualPlan.FALLBACK_ERROR, plan.errorText)
        assertEquals("主题色解析失败", plan.errorText)
    }

    @Test
    fun `稳定 key 取当前主题 id 非空`() {
        val plan = ThemeVisualPlan.plan(ready("warm-gold", "暖金"), resolving = false)

        assertEquals("warm-gold", plan.stableKey)
    }

    @Test
    fun `失败态 chips 仍为全量四主题`() {
        val failure = ready().copy(error = "未知主题：x")
        val plan = ThemeVisualPlan.plan(failure, resolving = false)

        assertEquals(4, plan.chips.size)
        assertNull(plan.errorText?.takeIf { it.isBlank() })
    }
}
