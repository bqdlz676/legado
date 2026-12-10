package io.legado.app.core.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [VocabReviewScheduler] 间隔重复复习调度单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 断言回源生产件口径：首间隔 / 二间隔、EF 涨跌与触底、间隔封顶、重学清零、毕业阈值、
 * 质量分越界、时刻倒流、空本、id 重复、权重排序与并列 tiebreak、单日上限留痕、
 * 逾期标记、通知阈值、确定性、10 万条稳定排序；每条用例标注「改坏哪条规则会红」。
 * 浮点断言带 1e-9 容差，不断言裸相等。
 */
class VocabReviewSchedulerTest {

    private companion object {
        /** 固定当前时刻（epoch 毫秒）；本件不读系统时钟，测试侧写死。 */
        const val NOW: Long = 1_700_000_000_000L
        const val DAY: Long = 24L * 60L * 60L * 1000L
    }

    /** 构造一条默认合法条目；各用例按需覆盖字段。 */
    private fun entry(
        id: String = "v1",
        createdAt: Long = NOW - 10 * DAY,
        lastReviewedAt: Long? = NOW - 2 * DAY,
        intervalDays: Int = 1,
        easeFactor: Double = 2.5,
        reviewCount: Int = 1,
        overdue: Boolean = false,
    ) = VocabEntry(id, createdAt, lastReviewedAt, intervalDays, easeFactor, reviewCount, overdue)

    /** 取 Scheduled 分支；非该态直接红，避免空断言。 */
    private fun scheduled(plan: ReviewPlan): ReviewPlan.Scheduled {
        assertEquals(true, plan is ReviewPlan.Scheduled)
        return plan as ReviewPlan.Scheduled
    }

    /** 取 Ready 分支；非该态直接红。 */
    private fun ready(queue: ReviewQueue): ReviewQueue.Ready {
        assertEquals(true, queue is ReviewQueue.Ready)
        return queue as ReviewQueue.Ready
    }

    // ---- 单条结算：间隔成长 ----

    /** 新词首次通过（q4）：首间隔 1 天、次数 1、阶段 LEARNING、到期 = now + 1 天；改坏首间隔会红。 */
    @Test
    fun newEntryPassesFirstReview() {
        val plan = scheduled(
            VocabReviewScheduler.planReview(
                entry(lastReviewedAt = null, createdAt = NOW, intervalDays = 0, reviewCount = 0),
                quality = 4,
                now = NOW,
            ),
        )
        assertEquals(1, plan.newIntervalDays)
        assertEquals(2.5, plan.newEaseFactor, 1e-9)
        assertEquals(NOW + DAY, plan.dueAt)
        assertEquals(1, plan.newReviewCount)
        assertEquals(false, plan.graduated)
        assertEquals(false, plan.relapsed)
        assertEquals(ReviewStatus.LEARNING, plan.status)
    }

    /** 二次复习：间隔 1 天 → 二间隔 6 天；改坏二间隔会红。 */
    @Test
    fun secondReviewGetsSixDayInterval() {
        val plan = scheduled(
            VocabReviewScheduler.planReview(entry(intervalDays = 1, reviewCount = 1), quality = 4, now = NOW),
        )
        assertEquals(6, plan.newIntervalDays)
        assertEquals(2, plan.newReviewCount)
        assertEquals(ReviewStatus.REVIEWING, plan.status)
    }

    /** 完美评分（q5）：EF 上浮到上限 2.6，间隔按 EF 复利成长 6×2.6=15.6→16 天；改坏成长公式会红。 */
    @Test
    fun perfectReviewRaisesEaseAndInterval() {
        val plan = scheduled(
            VocabReviewScheduler.planReview(entry(intervalDays = 6, reviewCount = 2), quality = 5, now = NOW),
        )
        assertEquals(2.6, plan.newEaseFactor, 1e-9)
        assertEquals(16, plan.newIntervalDays)
        assertEquals(false, plan.relapsed)
    }

    /** 勉强通过（q3）：间隔不成长（保底当前值），EF 下调 0.14 至 2.36；改坏勉强口径会红。 */
    @Test
    fun marginalReviewDoesNotGrowInterval() {
        val plan = scheduled(
            VocabReviewScheduler.planReview(entry(intervalDays = 6, reviewCount = 2), quality = 3, now = NOW),
        )
        assertEquals(6, plan.newIntervalDays)
        assertEquals(2.36, plan.newEaseFactor, 1e-9)
        assertEquals(3, plan.newReviewCount)
        assertEquals(ReviewStatus.REVIEWING, plan.status)
    }

    // ---- 单条结算：降级重学 ----

    /** 答得差（q2）：降级重学，间隔回首间隔 1 天、次数清零、状态 RELAPSED；改坏重学口径会红。 */
    @Test
    fun relapseResetsIntervalAndCount() {
        val plan = scheduled(
            VocabReviewScheduler.planReview(entry(intervalDays = 6, reviewCount = 3), quality = 2, now = NOW),
        )
        assertEquals(1, plan.newIntervalDays)
        assertEquals(0, plan.newReviewCount)
        assertEquals(true, plan.relapsed)
        assertEquals(false, plan.graduated)
        assertEquals(ReviewStatus.RELAPSED, plan.status)
    }

    /** 最差评分（q0）同样重学，EF 明显下调；改坏 q0 分支会红。 */
    @Test
    fun zeroQualityAlsoRelapses() {
        val plan = scheduled(
            VocabReviewScheduler.planReview(entry(intervalDays = 6, reviewCount = 3), quality = 0, now = NOW),
        )
        assertEquals(1, plan.newIntervalDays)
        assertEquals(0, plan.newReviewCount)
        assertEquals(true, plan.relapsed)
        assertEquals(1.7, plan.newEaseFactor, 1e-9)
    }

    // ---- 单条结算：边界态 ----

    /** 质量分越界（6 与 -1）落 InvalidQuality，不截断到边界；改坏越界闸会红。 */
    @Test
    fun qualityOutOfRangeRejected() {
        val high = VocabReviewScheduler.planReview(entry(), quality = 6, now = NOW)
        assertEquals(true, high is ReviewPlan.InvalidQuality)
        assertEquals(6, (high as ReviewPlan.InvalidQuality).quality)
        val low = VocabReviewScheduler.planReview(entry(), quality = -1, now = NOW)
        assertEquals(true, low is ReviewPlan.InvalidQuality)
        assertEquals(-1, (low as ReviewPlan.InvalidQuality).quality)
    }

    /** 时刻倒流（上次复习晚于当前）落 ClockBackward；改坏倒流闸会红。 */
    @Test
    fun clockBackwardRejected() {
        val plan = VocabReviewScheduler.planReview(
            entry(lastReviewedAt = NOW + 1_000L),
            quality = 4,
            now = NOW,
        )
        assertEquals(true, plan is ReviewPlan.ClockBackward)
        assertEquals(NOW + 1_000L, (plan as ReviewPlan.ClockBackward).lastReviewedAt)
        assertEquals(NOW, plan.now)
    }

    /** 负间隔落 InvalidEntry；改坏字段合法性闸会红。 */
    @Test
    fun negativeIntervalRejected() {
        val plan = VocabReviewScheduler.planReview(entry(intervalDays = -1), quality = 4, now = NOW)
        assertEquals(true, plan is ReviewPlan.InvalidEntry)
        assertTrue((plan as ReviewPlan.InvalidEntry).reason.contains("间隔"))
    }

    /** 空 id 落 InvalidEntry，且 entryId 记 null 供回查；改坏空 id 判定会红。 */
    @Test
    fun blankIdRejected() {
        val plan = VocabReviewScheduler.planReview(entry(id = "   "), quality = 4, now = NOW)
        assertEquals(true, plan is ReviewPlan.InvalidEntry)
        assertEquals(null, (plan as ReviewPlan.InvalidEntry).entryId)
    }

    // ---- 单条结算：封顶 / 触底 / 毕业 ----

    /** 间隔已封顶 365 天，完美评分后仍封顶 365，不继续拉长；改坏封顶闸会红。 */
    @Test
    fun intervalStaysAtCeiling() {
        val plan = scheduled(
            VocabReviewScheduler.planReview(
                entry(intervalDays = VocabReviewScheduler.MAX_INTERVAL_DAYS, reviewCount = 4),
                quality = 5,
                now = NOW,
            ),
        )
        assertEquals(VocabReviewScheduler.MAX_INTERVAL_DAYS, plan.newIntervalDays)
    }

    /** EF 已触底 1.3，最差评分后仍保持 1.3，不跌破下限；改坏触底闸会红。 */
    @Test
    fun easeFactorHitsFloor() {
        val plan = scheduled(
            VocabReviewScheduler.planReview(entry(easeFactor = VocabReviewScheduler.MIN_EASE), quality = 0, now = NOW),
        )
        assertEquals(VocabReviewScheduler.MIN_EASE, plan.newEaseFactor, 1e-9)
    }

    /** 第 5 次通过后毕业：newReviewCount=5、graduated=true、状态 GRADUATED（切片 L31）；改坏毕业阈值会红。 */
    @Test
    fun graduationAtFifthReview() {
        val plan = scheduled(
            VocabReviewScheduler.planReview(entry(reviewCount = 4), quality = 4, now = NOW),
        )
        assertEquals(5, plan.newReviewCount)
        assertEquals(true, plan.graduated)
        assertEquals(ReviewStatus.GRADUATED, plan.status)
    }

    // ---- 逾期合并 ----

    /** 长期逾期（30 天）一次补完答对：间隔按当前节奏 6×2.5=15 天成长，逾期天数不并入新间隔；改坏逾期合并会红。 */
    @Test
    fun overdueEntryAnsweredWellGrowsFromSchedule() {
        val plan = scheduled(
            VocabReviewScheduler.planReview(
                entry(lastReviewedAt = NOW - 30 * DAY, intervalDays = 6, reviewCount = 2),
                quality = 4,
                now = NOW,
            ),
        )
        assertEquals(15, plan.newIntervalDays)
        val weight = VocabReviewScheduler.reviewWeight(
            entry(lastReviewedAt = NOW - 30 * DAY, reviewCount = 2),
            now = NOW,
        )
        assertEquals(30.0 * (5 - 2), weight, 1e-9)
    }

    // ---- 队列：空本 / 重复冲突 ----

    /** 空生词本落 Empty 态，带原因不返空 list；改坏空态会红。 */
    @Test
    fun emptyQueueIsEmptyState() {
        val queue = VocabReviewScheduler.dueQueue(emptyList(), now = NOW)
        assertEquals(true, queue is ReviewQueue.Empty)
        assertTrue((queue as ReviewQueue.Empty).reason.isNotEmpty())
    }

    /** id 重复冲突落 DuplicateIds，逐条列出重复 id，不替选保留哪条；改坏重复闸会红。 */
    @Test
    fun duplicateIdsReported() {
        val queue = VocabReviewScheduler.dueQueue(
            listOf(entry(id = "dup"), entry(id = "dup", createdAt = NOW - 5 * DAY)),
            now = NOW,
        )
        assertEquals(true, queue is ReviewQueue.DuplicateIds)
        assertEquals(listOf("dup"), (queue as ReviewQueue.DuplicateIds).ids)
    }

    // ---- 队列：排序 ----

    /** 权重降序：10 天前 ×(5-1)=40 排在 5 天前 ×(5-0)=25 之前；改坏权重序会红。 */
    @Test
    fun queueOrdersByWeightDescending() {
        val a = entry(id = "older", lastReviewedAt = NOW - 10 * DAY, reviewCount = 1)
        val b = entry(id = "fresh", lastReviewedAt = NOW - 5 * DAY, reviewCount = 0)
        val queue = ready(VocabReviewScheduler.dueQueue(listOf(b, a), now = NOW))
        assertEquals(listOf("older", "fresh"), queue.items.map { it.entry.id })
        assertEquals(40.0, queue.items.first().weight, 1e-9)
    }

    /** 权重与锚点时刻并列时按 id 字典序稳排；改坏 tiebreak 会红。 */
    @Test
    fun tieBreaksByAnchorThenId() {
        val b = entry(id = "b", lastReviewedAt = NOW - 3 * DAY)
        val a = entry(id = "a", lastReviewedAt = NOW - 3 * DAY)
        val queue = ready(VocabReviewScheduler.dueQueue(listOf(b, a), now = NOW))
        assertEquals(listOf("a", "b"), queue.items.map { it.entry.id })
    }

    /** 次数满 5 已掌握：权重因子触底为 0，沉到队尾；改坏毕业沉底会红。 */
    @Test
    fun masteredEntryWeightSinksToZero() {
        val weight = VocabReviewScheduler.reviewWeight(
            entry(lastReviewedAt = NOW - 100 * DAY, reviewCount = 5),
            now = NOW,
        )
        assertEquals(0.0, weight, 1e-9)
    }

    /** 逾期标记：超过 7 天标逾期，3 天不标（切片 L26 窗口）；改坏逾期判定会红。 */
    @Test
    fun overdueFlagAfterSevenDays() {
        val late = ready(
            VocabReviewScheduler.dueQueue(listOf(entry(lastReviewedAt = NOW - 8 * DAY)), now = NOW),
        )
        assertEquals(true, late.items.first().overdue)
        val recent = ready(
            VocabReviewScheduler.dueQueue(listOf(entry(lastReviewedAt = NOW - 3 * DAY)), now = NOW),
        )
        assertEquals(false, recent.items.first().overdue)
    }

    // ---- 队列：上限留痕 / 通知阈值 ----

    /** 25 条按单日上限 20 切片：今日 20 条，溢出 5 条 id 留痕；改坏上限闸会红。 */
    @Test
    fun dailyCapOverflowTraced() {
        val items = (0 until 25).map { i ->
            entry(id = "v$i", lastReviewedAt = NOW - i * DAY, reviewCount = i % 5)
        }
        val queue = ready(VocabReviewScheduler.dueQueue(items, now = NOW))
        assertEquals(20, queue.items.size)
        assertEquals(5, queue.trace.overflowedIds.size)
        assertEquals(20, queue.trace.dailyCap)
    }

    /** 通知阈值：2 条不通知，3 条触发（切片 L26「≥3 条」）；改坏阈值会红。 */
    @Test
    fun notifyThresholdBoundary() {
        assertFalse(VocabReviewScheduler.shouldNotify(2))
        assertTrue(VocabReviewScheduler.shouldNotify(3))
    }

    // ---- 确定性 / 大规模 ----

    /** 同输入两次调用，队列与单条结算逐项相等；引入随机或可变状态会红。 */
    @Test
    fun repeatedCallIsDeterministic() {
        val items = listOf(
            entry(id = "x", lastReviewedAt = NOW - 4 * DAY, reviewCount = 1),
            entry(id = "y", lastReviewedAt = NOW - 2 * DAY, reviewCount = 0),
        )
        assertEquals(VocabReviewScheduler.dueQueue(items, now = NOW), VocabReviewScheduler.dueQueue(items, now = NOW))
        val first = VocabReviewScheduler.planReview(entry(), quality = 4, now = NOW)
        val second = VocabReviewScheduler.planReview(entry(), quality = 4, now = NOW)
        assertEquals(first, second)
    }

    /** 10 万条超大集合：稳定排序不崩溃，队列按上限出队，两次排序结果一致；改坏大规模复杂度会红。 */
    @Test
    fun hundredThousandEntriesStableSort() {
        val items = (0 until 100_000).map { i ->
            entry(
                id = "w$i",
                lastReviewedAt = NOW - (i % 30) * DAY,
                reviewCount = i % 5,
            )
        }
        val first = VocabReviewScheduler.dueQueue(items, now = NOW)
        val second = VocabReviewScheduler.dueQueue(items, now = NOW)
        assertEquals(first, second)
        val readyFirst = ready(first)
        assertEquals(VocabReviewScheduler.DAILY_REVIEW_CAP, readyFirst.items.size)
        assertEquals(100_000 - VocabReviewScheduler.DAILY_REVIEW_CAP, readyFirst.trace.overflowedIds.size)
    }
}
