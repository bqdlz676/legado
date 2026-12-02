package io.legado.app.core.perf

import io.legado.app.core.perf.FrameBudgetAllocator.FrameRequest
import io.legado.app.core.perf.FrameBudgetAllocator.FrameTask
import io.legado.app.core.perf.FrameBudgetAllocator.FrameBudgetVerdict
import io.legado.app.core.perf.FrameBudgetAllocator.TaskKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FrameBudgetAllocator] 帧预算分配纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：权重比例、单任务上限、余量回流最高权重、低优先饿死跳过、
 * 欠账半额回收、下限钳位、连续掉帧降级建议、五类非法输入 sealed 分支、分配总和不超
 * 可用预算、同输入两次一致。每条用例标注「改坏哪条生产规则会让它红」。
 */
class FrameBudgetAllocatorTest {

    /** 数值断言容差：毫秒级双精度浮点尾差。 */
    private val delta = 1e-6

    /** 造一条任务：标识 / 类别 / 权重。 */
    private fun task(id: String, kind: TaskKind, weight: Double): FrameTask =
        FrameTask(id = id, kind = kind, weight = weight)

    /** 造请求快照：默认目标 16ms、上帧 16ms、零掉帧。 */
    private fun request(
        target: Double = 16.0,
        elapsed: Double = 16.0,
        streak: Int = 0,
        tasks: List<FrameTask>,
    ): FrameRequest = FrameRequest(
        targetFrameDurationMs = target,
        previousFrameElapsedMs = elapsed,
        consecutiveDroppedFrames = streak,
        tasks = tasks,
    )

    /** 取正常结论；红点：结论落进降级或非法分支时此处直接 ClassCastException。 */
    private fun allocated(verdict: FrameBudgetVerdict): FrameBudgetVerdict.Allocated =
        verdict as FrameBudgetVerdict.Allocated

    @Test
    fun `按权重比例切分主任务预算`() {
        // 红点：比例键换成权重升序或均分，两笔预算立刻错位。
        val tasks = listOf(
            task("stroke", TaskKind.STROKE, 2.0),
            task("particle", TaskKind.PARTICLE, 1.0),
        )
        val result = allocated(FrameBudgetAllocator.allocate(request(tasks = tasks)))
        val byId = result.allocations.associateBy { it.taskId }
        assertEquals(16.0 * 2.0 / 3.0, byId.getValue("stroke").budgetMs, delta)
        assertEquals(16.0 * 1.0 / 3.0, byId.getValue("particle").budgetMs, delta)
    }

    @Test
    fun `单任务直接份额压在可用预算半额上限内`() {
        // 红点：上限系数失效，次高权重任务会越过半额吃掉整帧。
        val tasks = listOf(
            task("a", TaskKind.STROKE, 8.0),
            task("b", TaskKind.PARTICLE, 1.0),
            task("c", TaskKind.TYPESET, 1.0),
        )
        val result = allocated(FrameBudgetAllocator.allocate(request(tasks = tasks)))
        val cap = 16.0 * FrameBudgetAllocator.SINGLE_TASK_CAP_RATIO
        // 非回流对象（后两项）任何一笔都不得越过半额上限。
        result.allocations.filter { it.taskId != "a" }.forEach {
            assertTrue("${it.taskId} 越过上额", it.budgetMs <= cap + delta)
        }
        assertTrue("首项不得超过整帧预算", result.allocations.first().budgetMs <= 16.0 + delta)
    }

    @Test
    fun `分不完的余量回流给最高权重任务`() {
        // 红点：余量按均分给其余任务，最高权重首项拿不到回流尾差。
        val tasks = listOf(
            task("heavy", TaskKind.STROKE, 9.0),
            task("light", TaskKind.PARTICLE, 1.0),
        )
        val result = allocated(FrameBudgetAllocator.allocate(request(tasks = tasks)))
        val byId = result.allocations.associateBy { it.taskId }
        // 轻任务只拿比例份额 1.6ms；余量 6.4ms 全部回流 heavy。
        assertEquals(1.6, byId.getValue("light").budgetMs, delta)
        assertEquals(14.4, byId.getValue("heavy").budgetMs, delta)
    }

    @Test
    fun `低优先任务残量不足门槛整只跳过`() {
        // 红点：跳过判定失效，预取任务会从主任务嘴里抠出碎片预算。
        val tasks = listOf(
            task("stroke", TaskKind.STROKE, 1.0),
            task("particle", TaskKind.PARTICLE, 1.0),
            task("prefetch", TaskKind.PREFETCH, 1.0),
        )
        val result = allocated(FrameBudgetAllocator.allocate(request(tasks = tasks)))
        assertEquals(1, result.skipped.size)
        assertEquals("prefetch", result.skipped.first().id)
        assertTrue(result.allocations.none { it.kind == TaskKind.PREFETCH })
    }

    @Test
    fun `上帧超支按半额回收扣减本帧预算`() {
        // 红点：回收系数失效或全额扣回，可用预算会分别变成 16 或 8。
        val tasks = listOf(task("stroke", TaskKind.STROKE, 1.0))
        // 超支 8ms：半额回收 4ms，16 − 4 = 12ms。
        val result = allocated(FrameBudgetAllocator.allocate(request(elapsed = 24.0, tasks = tasks)))
        assertEquals(4.0, result.debtRecoveredMs, delta)
        assertEquals(12.0, result.availableBudgetMs, delta)
    }

    @Test
    fun `预算跌破下限钳在四毫秒`() {
        // 红点：下限钳位失效，超长欠账会把本帧预算压成负数。
        val tasks = listOf(task("stroke", TaskKind.STROKE, 1.0))
        val result = allocated(
            FrameBudgetAllocator.allocate(request(elapsed = 100.0, tasks = tasks)),
        )
        assertEquals(FrameBudgetAllocator.BUDGET_FLOOR_MS, result.availableBudgetMs, delta)
        assertTrue(result.availableBudgetMs >= FrameBudgetAllocator.BUDGET_FLOOR_MS - delta)
    }

    @Test
    fun `连续三帧掉帧返回一档降级建议`() {
        // 红点：阈值判定失效，三帧掉帧仍落正常分配态。
        val tasks = listOf(task("stroke", TaskKind.STROKE, 1.0))
        val verdict = FrameBudgetAllocator.allocate(request(streak = 3, tasks = tasks))
        val degraded = verdict as FrameBudgetVerdict.DegradationSuggestion
        assertEquals(3, degraded.droppedStreak)
        assertEquals("PERF_DROP_TIER_1", degraded.suggestedTierCode)
        assertTrue(degraded.allocations.isNotEmpty())
    }

    @Test
    fun `掉帧六帧建议三档且降级态仍带跳过清单`() {
        // 红点：档位阶梯失效，长掉帧仍报一档文案码。
        val tasks = listOf(
            task("stroke", TaskKind.STROKE, 1.0),
            task("particle", TaskKind.PARTICLE, 1.0),
            task("prefetch", TaskKind.PREFETCH, 1.0),
        )
        val verdict = FrameBudgetAllocator.allocate(request(streak = 6, tasks = tasks))
        val degraded = verdict as FrameBudgetVerdict.DegradationSuggestion
        assertEquals("PERF_DROP_TIER_3", degraded.suggestedTierCode)
        assertEquals("prefetch", degraded.skipped.first().id)
    }

    @Test
    fun `帧时长为零负数或NaN返回帧时长非法`() {
        // 红点：非法时长被默认值兜底，会继续往下做比例切分。
        val tasks = listOf(task("stroke", TaskKind.STROKE, 1.0))
        listOf(0.0, -1.0, Double.NaN).forEach { bad ->
            val verdict = FrameBudgetAllocator.allocate(request(target = bad, tasks = tasks))
            assertTrue(verdict is FrameBudgetVerdict.InvalidFrameDuration)
        }
    }

    @Test
    fun `上帧耗时为负NaN或无穷返回耗时非法`() {
        // 红点：非有限耗时混入欠账回收，会产生 NaN 预算。
        val tasks = listOf(task("stroke", TaskKind.STROKE, 1.0))
        listOf(-1.0, Double.NaN, Double.POSITIVE_INFINITY).forEach { bad ->
            val verdict = FrameBudgetAllocator.allocate(request(elapsed = bad, tasks = tasks))
            assertTrue(verdict is FrameBudgetVerdict.InvalidElapsed)
        }
    }

    @Test
    fun `任务清单为空返回无任务态`() {
        // 红点：空清单被静默当成零预算正常分配。
        val verdict = FrameBudgetAllocator.allocate(request(tasks = emptyList()))
        assertTrue(verdict is FrameBudgetVerdict.NoTasks)
    }

    @Test
    fun `全部权重为零返回权重非法`() {
        // 红点：全零权重被兜底成均分，比例分母为零照样出预算。
        val tasks = listOf(
            task("a", TaskKind.STROKE, 0.0),
            task("b", TaskKind.PARTICLE, 0.0),
        )
        val verdict = FrameBudgetAllocator.allocate(request(tasks = tasks))
        assertTrue(verdict is FrameBudgetVerdict.InvalidWeights)
    }

    @Test
    fun `负权重返回权重非法`() {
        // 红点：负权重参与比例，会把其它任务预算冲成负数。
        val tasks = listOf(
            task("a", TaskKind.STROKE, 1.0),
            task("b", TaskKind.PARTICLE, -0.5),
        )
        val verdict = FrameBudgetAllocator.allocate(request(tasks = tasks))
        assertTrue(verdict is FrameBudgetVerdict.InvalidWeights)
    }

    @Test
    fun `任务数超六十四整帧拒绝`() {
        // 红点：超量不拒，几十个任务把比例切分磨成噪声。
        val tasks = List(FrameBudgetAllocator.MAX_TASKS + 1) { index ->
            task("t$index", TaskKind.STROKE, 1.0)
        }
        val verdict = FrameBudgetAllocator.allocate(request(tasks = tasks))
        val rejected = verdict as FrameBudgetVerdict.TooManyTasks
        assertEquals(FrameBudgetAllocator.MAX_TASKS + 1, rejected.taskCount)
    }

    @Test
    fun `已分配预算总和不超过可用预算`() {
        // 红点：尾差回流或浮点尾差让分配合计越过整帧可用预算。
        val tasks = listOf(
            task("stroke", TaskKind.STROKE, 3.0),
            task("particle", TaskKind.PARTICLE, 2.0),
            task("prefetch", TaskKind.PREFETCH, 1.0),
            task("bg", TaskKind.BACKGROUND_PARTICLE, 1.0),
        )
        val result = allocated(FrameBudgetAllocator.allocate(request(tasks = tasks)))
        val sum = result.allocations.sumOf { it.budgetMs }
        assertTrue(sum <= result.availableBudgetMs + delta)
    }

    @Test
    fun `同输入两次分配结果逐序一致`() {
        // 红点：排序依赖哈希迭代序，同输入两次顺序或金额漂移。
        val tasks = listOf(
            task("b", TaskKind.PARTICLE, 2.0),
            task("a", TaskKind.STROKE, 3.0),
            task("c", TaskKind.PREFETCH, 1.0),
        )
        val first = FrameBudgetAllocator.allocate(request(tasks = tasks))
        val second = FrameBudgetAllocator.allocate(request(tasks = tasks))
        assertEquals(first, second)
    }

    @Test
    fun `低优先残量达标时按权重分到预算`() {
        // 红点：低优先一刀切全跳过，残量充足时也拿不到预取份额。
        val tasks = listOf(
            task("stroke", TaskKind.STROKE, 3.0),
            task("particle", TaskKind.PARTICLE, 1.0),
            task("prefetch", TaskKind.PREFETCH, 1.0),
        )
        val result = allocated(FrameBudgetAllocator.allocate(request(tasks = tasks)))
        val byId = result.allocations.associateBy { it.taskId }
        assertTrue(byId.containsKey("prefetch"))
        assertTrue(byId.getValue("prefetch").budgetMs > 0.0)
        assertTrue(result.skipped.isEmpty())
    }

    @Test
    fun `入参任务清单不被件内改写`() {
        // 红点：件内就地排序 / 删项，调用方原清单顺序与长度被破坏。
        val tasks = mutableListOf(
            task("z", TaskKind.PREFETCH, 1.0),
            task("a", TaskKind.STROKE, 2.0),
        )
        val snapshot = tasks.map { it.copy() }
        FrameBudgetAllocator.allocate(request(tasks = tasks))
        assertEquals(snapshot, tasks)
    }

    @Test
    fun `无主任务时低优先之间按权重分配`() {
        // 红点：主任务为空时低优先被整批跳过，背景粒子场拿不到任何预算。
        val tasks = listOf(
            task("bg1", TaskKind.BACKGROUND_PARTICLE, 3.0),
            task("bg2", TaskKind.BACKGROUND_PARTICLE, 1.0),
        )
        val result = allocated(FrameBudgetAllocator.allocate(request(tasks = tasks)))
        val byId = result.allocations.associateBy { it.taskId }
        assertEquals(16.0 * 3.0 / 4.0, byId.getValue("bg1").budgetMs, delta)
        assertEquals(16.0 * 1.0 / 4.0, byId.getValue("bg2").budgetMs, delta)
        assertTrue(result.skipped.isEmpty())
    }

    @Test
    fun `未超支时欠账回收为零`() {
        // 红点：未超支也扣回收额，健康帧被无谓压缩。
        val tasks = listOf(task("stroke", TaskKind.STROKE, 1.0))
        val result = allocated(
            FrameBudgetAllocator.allocate(request(elapsed = 10.0, tasks = tasks)),
        )
        assertEquals(0.0, result.debtRecoveredMs, delta)
        assertEquals(16.0, result.availableBudgetMs, delta)
    }
}
