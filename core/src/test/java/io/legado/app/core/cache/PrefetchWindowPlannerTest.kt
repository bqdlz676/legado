package io.legado.app.core.cache

import io.legado.app.core.cache.PrefetchWindowPlanner.AbandonReason
import io.legado.app.core.cache.PrefetchWindowPlanner.MemoryTier
import io.legado.app.core.cache.PrefetchWindowPlanner.PrefetchRequest
import io.legado.app.core.cache.PrefetchWindowPlanner.PrefetchVerdict
import io.legado.app.core.cache.PrefetchWindowPlanner.ReadingDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PrefetchWindowPlanner] 预取窗口规划纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：方向优先序、速度放宽与硬顶、水位收窄与触及上限单章、
 * 已缓存 / 越界 / 超预算 / 水位过高四类放弃原因、字节估算留痕、各非法输入走对应
 * sealed 分支、同输入确定性一致、入参集合不被改写。每条用例标注「改坏哪条规则会让它红」。
 */
class PrefetchWindowPlannerTest {

    /** 造请求快照：默认总章 10、当前章 5、前向、中内存、上限 1000B、预取上限 6。 */
    private fun request(
        current: Int = 5,
        total: Int = 10,
        direction: ReadingDirection = ReadingDirection.FORWARD,
        speed: Float = 0f,
        cached: Set<Int> = emptySet(),
        bytes: Map<Int, Long> = emptyMap(),
        occupied: Long = 0L,
        limit: Long = 1000L,
        tier: MemoryTier? = MemoryTier.MID,
        maxPrefetch: Int = 6,
        offset: Int? = null,
    ): PrefetchRequest = PrefetchRequest(
        currentChapter = current,
        chapterOffset = offset,
        direction = direction,
        speedPerSecond = speed,
        cachedChapters = cached,
        chapterBytes = bytes,
        occupiedBytes = occupied,
        cacheLimitBytes = limit,
        memoryTier = tier,
        maxPrefetchChapters = maxPrefetch,
        totalChapters = total,
    )

    /** 取正常结论的规划结果；非 Planned 分支直接断言失败。 */
    private fun planOf(req: PrefetchRequest) = when (val v = PrefetchWindowPlanner.plan(req)) {
        is PrefetchVerdict.Planned -> v.plan
        else -> throw AssertionError("应为 Planned，实际 $v")
    }

    @Test
    fun `前向阅读前向邻居排在后向之前`() {
        // 红点：方向优先级反转，序列会变成后向在前。
        val plan = planOf(request(direction = ReadingDirection.FORWARD))
        assertEquals(listOf(6, 4), plan.ordered.map { it.chapterIndex })
        assertEquals(0, plan.ordered.first().priority)
    }

    @Test
    fun `后向阅读后向邻居优先`() {
        // 红点：后向方向没把上一章排在前面，方向口径错位。
        val plan = planOf(request(direction = ReadingDirection.BACKWARD))
        assertEquals(listOf(4, 6), plan.ordered.map { it.chapterIndex })
    }

    @Test
    fun `静止方向前后对称同距离按章号升序`() {
        // 红点：静止时两侧不对称或 tie-break 不稳定，同距离次序会漂。
        val plan = planOf(request(direction = ReadingDirection.IDLE))
        assertEquals(listOf(4, 6), plan.ordered.map { it.chapterIndex })
    }

    @Test
    fun `已缓存章进放弃列表且不重复预取`() {
        // 红点：已缓存章又进有序清单，等于重复下载只耗流量。
        val plan = planOf(request(cached = setOf(6)))
        assertFalse(6 in plan.ordered.map { it.chapterIndex })
        assertEquals(
            AbandonReason.CACHED,
            plan.abandoned.first { it.chapterIndex == 6 }.reason,
        )
    }

    @Test
    fun `越界章列入放弃原因越界`() {
        // 红点：负章号或超总章数的邻居被纳入预算比较。
        val plan = planOf(request(current = 0, total = 3))
        assertTrue(plan.abandoned.any { it.chapterIndex == -1 && it.reason == AbandonReason.OUT_OF_RANGE })
    }

    @Test
    fun `速度越高窗口越宽`() {
        // 红点：速度奖励没叠加，快读时窗口不会放宽。
        val slow = planOf(request(speed = 0f))
        val fast = planOf(request(speed = 3f))
        assertTrue(fast.ordered.size > slow.ordered.size)
        assertEquals(2, slow.ordered.size)
        assertEquals(4, fast.ordered.size)
    }

    @Test
    fun `速度极大值被硬上限钳制`() {
        // 红点：极大速度绕过硬顶，窗口会随速度无限放宽。
        val plan = planOf(request(speed = 1000f, tier = MemoryTier.HIGH))
        assertTrue(plan.ordered.size <= PrefetchWindowPlanner.HARD_CAP_CHAPTERS)
        assertEquals(PrefetchWindowPlanner.HARD_CAP_CHAPTERS, plan.budget.chapters)
    }

    @Test
    fun `高位水位窗口收窄一半`() {
        // 红点：水位 0.9 时窗口不收窄，高压下还在按底数预取。
        val plan = planOf(request(occupied = 900L))
        assertEquals(1, plan.ordered.size)
    }

    @Test
    fun `占用触及上限只留一章`() {
        // 红点：占用 ≥ 上限仍按多章规划，触及上限单章口径失守。
        val plan = planOf(request(occupied = 1000L, limit = 1000L))
        assertEquals(1, plan.ordered.size)
        assertEquals(true, plan.suggestEarlyEviction)
    }

    @Test
    fun `触及上限其余邻居放弃原因水位过高`() {
        // 红点：上限附近被放弃的章记成超预算，丢失「水位过高」可回源标签。
        val plan = planOf(request(occupied = 1000L, limit = 1000L))
        assertTrue(plan.abandoned.any { it.reason == AbandonReason.WATERMARK_HIGH })
    }

    @Test
    fun `字节余量用尽放弃超预算`() {
        // 红点：字节余量拦不住候选，超余量章节仍进预取清单。
        val plan = planOf(
            request(occupied = 800L, limit = 1000L, bytes = mapOf(6 to 150L, 4 to 150L, 7 to 150L)),
        )
        assertEquals(1, plan.ordered.size)
        assertTrue(plan.abandoned.any { it.reason == AbandonReason.OVER_BUDGET })
    }

    @Test
    fun `用户上限为零预取清单为空`() {
        // 红点：上限 0 被当成非法，或仍放出预取章。
        val plan = planOf(request(maxPrefetch = 0))
        assertEquals(0, plan.ordered.size)
        assertEquals(0, plan.budget.chapters)
    }

    @Test
    fun `用户上限负数不可受理`() {
        // 红点：负上限被静默夹成 0，非法配置流入正常规划。
        val verdict = PrefetchWindowPlanner.plan(request(maxPrefetch = -1))
        assertEquals(true, verdict is PrefetchVerdict.Unacceptable)
    }

    @Test
    fun `缓存上限为零不可受理`() {
        // 红点：上限 0 仍参与水位比较，除零口径失守。
        val verdict = PrefetchWindowPlanner.plan(request(limit = 0L))
        assertEquals(true, verdict is PrefetchVerdict.Unacceptable)
    }

    @Test
    fun `占用已超上限触发提前淘汰建议`() {
        // 红点：超占用时不建议先淘汰，预取会在高压上再叠新章。
        val plan = planOf(request(occupied = 1200L, limit = 1000L))
        assertEquals(true, plan.suggestEarlyEviction)
        assertEquals(0L, plan.budget.bytes)
    }

    @Test
    fun `内存档缺失数据不足`() {
        // 红点：档位 null 被猜成中档，缺失信号被静默补全。
        val verdict = PrefetchWindowPlanner.plan(request(tier = null))
        assertEquals(true, verdict is PrefetchVerdict.InsufficientData)
    }

    @Test
    fun `当前章负数不可受理`() {
        val verdict = PrefetchWindowPlanner.plan(request(current = -1))
        assertEquals(true, verdict is PrefetchVerdict.Unacceptable)
    }

    @Test
    fun `当前章超出总章数不可受理`() {
        val verdict = PrefetchWindowPlanner.plan(request(current = 10, total = 10))
        assertEquals(true, verdict is PrefetchVerdict.Unacceptable)
    }

    @Test
    fun `章内偏移为负不可受理`() {
        val verdict = PrefetchWindowPlanner.plan(request(offset = -1))
        assertEquals(true, verdict is PrefetchVerdict.Unacceptable)
    }

    @Test
    fun `速度为负不可受理`() {
        val verdict = PrefetchWindowPlanner.plan(request(speed = -1f))
        assertEquals(true, verdict is PrefetchVerdict.Unacceptable)
    }

    @Test
    fun `总章数为一候选全越界`() {
        // 红点：单章书仍往邻居方向放出越界候选。
        val plan = planOf(request(current = 0, total = 1))
        assertEquals(0, plan.ordered.size)
        assertTrue(plan.abandoned.all { it.reason == AbandonReason.OUT_OF_RANGE })
    }

    @Test
    fun `缺章字节按已知均值估算并留痕`() {
        // 红点：均值口径丢了，缺数章被估成 0 或兜底常量。
        val plan = planOf(request(bytes = mapOf(6 to 100L, 7 to 300L)))
        val missing = plan.ordered.first { it.chapterIndex == 4 }
        assertEquals(200L, missing.estimatedBytes)
        assertEquals(true, plan.bytesEstimated)
        val estimateNote = requireNotNull(plan.estimateNote) { "估算留痕应在场" }
        assertTrue(estimateNote.contains("均值"))
    }

    @Test
    fun `无均值按兜底常量估算`() {
        // 红点：全无已知字节时不走兜底常量，估算口径无留痕。
        val plan = planOf(request())
        assertEquals(
            PrefetchWindowPlanner.FALLBACK_CHAPTER_BYTES,
            plan.ordered.first().estimatedBytes,
        )
        val estimateNote = requireNotNull(plan.estimateNote) { "估算留痕应在场" }
        assertTrue(estimateNote.contains("兜底"))
    }

    @Test
    fun `章字节为零不阻断规划`() {
        // 红点：单章 0 字节被当成非法项，规划整体落不可受理。
        val verdict = PrefetchWindowPlanner.plan(request(bytes = mapOf(6 to 0L)))
        assertEquals(true, verdict is PrefetchVerdict.Planned)
    }

    @Test
    fun `低内存档窗口窄于高内存档`() {
        // 红点：内存档不影响窗口底数，低内存设备照样宽预取。
        val low = planOf(request(tier = MemoryTier.LOW))
        val high = planOf(request(tier = MemoryTier.HIGH))
        assertTrue(low.ordered.size < high.ordered.size)
        assertEquals(1, low.ordered.size)
        assertEquals(4, high.ordered.size)
    }

    @Test
    fun `预算章数与字节余量输出正确`() {
        // 红点：预算字节不是上限减占用，章数与水位口径脱节。
        val plan = planOf(request(occupied = 300L, limit = 1000L))
        assertEquals(2, plan.budget.chapters)
        assertEquals(700L, plan.budget.bytes)
    }

    @Test
    fun `同输入两次规划逐序一致`() {
        // 红点：结果依赖哈希迭代序，同输入两次有序清单错位。
        val first = planOf(request(cached = setOf(3, 8)))
        val second = planOf(request(cached = setOf(3, 8)))
        assertEquals(first.ordered, second.ordered)
        assertEquals(first.abandoned, second.abandoned)
    }

    @Test
    fun `入参集合不被改写`() {
        // 红点：件内就地改了调用方原集，后续复用快照时状态串味。
        val cached = mutableSetOf(2, 9)
        val bytes = mutableMapOf(6 to 120L)
        planOf(request(cached = cached, bytes = bytes))
        assertEquals(setOf(2, 9), cached)
        assertEquals(mapOf(6 to 120L), bytes)
    }

    @Test
    fun `一万章书只展开扫描半径内候选`() {
        // 红点：候选不按半径收口，万章书把全目录摊进内存。
        val plan = planOf(request(current = 5000, total = 10_000))
        val touched = plan.ordered.map { it.chapterIndex } +
            plan.abandoned.map { it.chapterIndex }
        assertTrue(touched.all { kotlin.math.abs(it - 5000) <= PrefetchWindowPlanner.SCAN_RADIUS })
    }

    @Test
    fun `章字节为负不可受理`() {
        val verdict = PrefetchWindowPlanner.plan(request(bytes = mapOf(6 to -5L)))
        assertEquals(true, verdict is PrefetchVerdict.Unacceptable)
    }

    @Test
    fun `NaN 速度不可受理`() {
        val verdict = PrefetchWindowPlanner.plan(request(speed = Float.NaN))
        assertEquals(true, verdict is PrefetchVerdict.Unacceptable)
    }

    @Test
    fun `宽松水位不收窄窗口`() {
        // 红点：宽松水位被误收窄，慢翻时邻居窗口不够用。
        val plan = planOf(request(occupied = 100L, limit = 1000L))
        assertEquals(2, plan.ordered.size)
        assertEquals(false, plan.suggestEarlyEviction)
    }
}
