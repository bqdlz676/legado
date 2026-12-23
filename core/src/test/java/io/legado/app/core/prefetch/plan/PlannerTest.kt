package io.legado.app.core.prefetch.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannerTest {

    @Test
    fun `priority is absolute distance to current and sorted ascending`() {
        val budget = Budget(maxBytes = 1000, maxTasks = 10)
        val tasks = Planner.plan(window = listOf(5, 1, 3, 8), current = 3, budget = budget, sizes = emptyMap())
        // 距离：5→2,1→2,3→0,8→5；优先级 0 先，距离 2 并列保持窗口原顺序
        assertEquals(listOf(3, 5, 1, 8), tasks.map { it.chapter })
        assertEquals(0, tasks.first().priority)
        assertEquals(5, tasks.last().priority)
    }

    @Test
    fun `byte budget stops filling when exhausted`() {
        val budget = Budget(maxBytes = 10, maxTasks = 100)
        val sizes = mapOf(1 to 4L, 2 to 4L, 3 to 4L, 4 to 4L)
        val tasks = Planner.plan(window = listOf(1, 2, 3, 4), current = 1, budget = budget, sizes = sizes)
        // 4 + 4 = 8 ≤10，第三个 4 累计到 12 超预算被跳过；条数不限
        assertEquals(2, tasks.size)
        assertEquals(8L, tasks.sumOf { it.estimatedBytes })
        assertTrue(tasks.all { it.estimatedBytes <= 10L })
    }

    @Test
    fun `task count budget caps number of tasks`() {
        val budget = Budget(maxBytes = 1000, maxTasks = 2)
        val tasks = Planner.plan(window = listOf(1, 2, 3, 4), current = 1, budget = budget, sizes = emptyMap())
        assertEquals(2, tasks.size)
        assertTrue(tasks.size <= 2)
    }

    @Test
    fun `zero budget limits mean unlimited`() {
        val unlimited = Budget(maxBytes = 0, maxTasks = 0)
        val tasks = Planner.plan(window = listOf(1, 2, 3, 4), current = 1, budget = unlimited, sizes = emptyMap())
        assertEquals(4, tasks.size)
        // 负上限同样视为不限
        val negative = Budget(maxBytes = -5, maxTasks = -2)
        val tasks2 = Planner.plan(window = listOf(1, 2, 3), current = 1, budget = negative, sizes = emptyMap())
        assertEquals(3, tasks2.size)
    }

    @Test
    fun `oversized first chapter still loaded to avoid starvation`() {
        val budget = Budget(maxBytes = 10, maxTasks = 10)
        // 首章估算 100 远超预算，但尚无任务，仍装入 1 个防饿死
        val tasks = Planner.plan(
            window = listOf(1, 2),
            current = 1,
            budget = budget,
            sizes = mapOf(1 to 100L, 2 to 1L)
        )
        assertEquals(1, tasks.size)
        assertEquals(1, tasks.first().chapter)
        assertEquals(100L, tasks.first().estimatedBytes)
    }

    @Test
    fun `empty task list falls back to current chapter`() {
        val guarded = PlanGuard.ensure(emptyList(), current = 7)
        assertEquals(1, guarded.size)
        assertEquals(7, guarded.first().chapter)
        assertEquals(0, guarded.first().priority)
        assertEquals(0L, guarded.first().estimatedBytes)
    }

    @Test
    fun `non empty tasks pass through unchanged`() {
        val tasks = listOf(PrefetchTask(chapter = 3, priority = 1, estimatedBytes = 5L))
        val guarded = PlanGuard.ensure(tasks, current = 1)
        assertEquals(1, guarded.size)
        assertEquals(3, guarded.first().chapter)
    }
}
