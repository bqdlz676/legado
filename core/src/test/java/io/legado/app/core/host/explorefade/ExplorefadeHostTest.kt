package io.legado.app.core.host.explorefade

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 错开淡入宿主与统计的单元测试：只覆盖纯逻辑口径，不依赖 Android、不读系统时钟。
 *
 * 覆盖维度：正常三段（未到起点/动画中/收满）、序号越界、时刻脏值、进度边界值、
 * 阶段与标记映射、批量排布、聚合统计与对照排序，另加幂等与空态两条兜底口径。
 */
class ExplorefadeHostTest {

    private val host = ExplorefadeHost()
    private val stats = ExplorefadeStats()

    /** 动画中：起点 0，已播 100ms，进度应为 100×1000/300 = 333。 */
    @Test
    fun runningFrameGivesThirdProgress() {
        val res = host.probe(nowMs = 100L, index = 0, arriveMs = 0L)
        assertEquals(FadeReason.RUNNING, res.reason)
        assertEquals(333, res.progress)
        assertEquals(100L, res.elapsedMs)
        assertTrue(res.stillPlaceholder)
        assertFalse(res.resolved)
        assertEquals(1, res.phaseCode)
    }

    /** 收满：已播满 300ms，进度到顶，骨架可撤。 */
    @Test
    fun doneFrameGivesFullProgress() {
        val res = host.probe(nowMs = 300L, index = 0, arriveMs = 0L)
        assertEquals(FadeReason.DONE, res.reason)
        assertEquals(1000, res.progress)
        assertFalse(res.stillPlaceholder)
        assertTrue(res.resolved)
        assertEquals(2, res.phaseCode)
    }

    /** 未到起点：第 3 卡延迟 120ms，当前时刻尚未到起点，仍占位且给出剩余等待。 */
    @Test
    fun beforeStartKeepsPlaceholder() {
        val res = host.probe(nowMs = 1000L, index = 2, arriveMs = 1000L)
        assertEquals(FadeReason.BEFORE_START, res.reason)
        assertEquals(0, res.progress)
        assertEquals(120L, res.delayMs)
        assertEquals(1120L, res.startMs)
        assertEquals(120L, host.waitMsOf(res))
        assertTrue(res.stillPlaceholder)
    }

    /** 负序号按非法兜底，返回 INVALID 且带说明，不抛异常。 */
    @Test
    fun negativeIndexIsInvalid() {
        val res = host.probe(nowMs = 0L, index = -1, arriveMs = 0L)
        assertEquals(FadeReason.INVALID, res.reason)
        assertEquals(0, res.progress)
        assertTrue(res.note.isNotEmpty())
    }

    /** 第 7 卡（序号 6）超出六卡槽位，按非法兜底而不是溢出标记，避免下标越界。 */
    @Test
    fun indexSixIsInvalidBeforeOverflow() {
        val res = host.probe(nowMs = 0L, index = 6, arriveMs = 0L)
        assertEquals(FadeReason.INVALID, res.reason)
        assertEquals(0L, res.delayMs)
    }

    /** 当前时刻为负属壳层取值失败，按非法兜底。 */
    @Test
    fun negativeNowIsInvalid() {
        val res = host.probe(nowMs = -1L, index = 0, arriveMs = 0L)
        assertEquals(FadeReason.INVALID, res.reason)
        assertTrue(res.stillPlaceholder)
    }

    /** 到达时刻为负无法建立起点，按非法兜底。 */
    @Test
    fun negativeArriveIsInvalid() {
        val res = host.probe(nowMs = 10L, index = 0, arriveMs = -5L)
        assertEquals(FadeReason.INVALID, res.reason)
    }

    /** 时刻超过上限视为脏值，避免后续减法越界。 */
    @Test
    fun overMaxClockIsInvalid() {
        val over = ExplorefadeConstants.MAX_CLOCK_MS + 1L
        val res = host.probe(nowMs = over, index = 0, arriveMs = 0L)
        assertEquals(FadeReason.INVALID, res.reason)
    }

    /** 进度换算是整数千分比：0 起、299 未满、300 满、超出夹紧。 */
    @Test
    fun progressBoundariesAreClamped() {
        assertEquals(0, host.progressOf(0L))
        assertEquals(0, host.progressOf(-10L))
        assertEquals(996, host.progressOf(299L))
        assertEquals(1000, host.progressOf(300L))
        assertEquals(1000, host.progressOf(999L))
    }

    /** 延迟按序号线性增长，越界序号先夹紧再乘，绝不产生负延迟。 */
    @Test
    fun delayIsLinearAndClamped() {
        assertEquals(0L, host.delayOf(0))
        assertEquals(300L, host.delayOf(5))
        assertEquals(300L, host.delayOf(99))
        assertEquals(0L, host.delayOf(-3))
    }

    /** 通用入口：步长与槽位由调用方给，发现页 45ms×8 槽与内核 60ms×6 槽各算各的。 */
    @Test
    fun delayForHonorsCallerStepAndSlot() {
        assertEquals(45L, host.delayFor(1, 45L, 8))
        assertEquals(360L, host.delayFor(8, 45L, 8))
        assertEquals(360L, host.delayFor(20, 45L, 8))
        assertEquals(60L, host.delayFor(1, 60L, 5))
    }

    /** 通用入口的兜底：步长非正、槽位为负、序号为负三种残误各给确定值，不抛异常。 */
    @Test
    fun delayForGuardsInvalidInputs() {
        assertEquals(0L, host.delayFor(3, 0L, 8))
        assertEquals(0L, host.delayFor(3, -5L, 8))
        assertEquals(0L, host.delayFor(3, 45L, -1))
        assertEquals(0L, host.delayFor(-7, 45L, 8))
    }

    /** 四态映射：正常/超槽位/未到起点/非法各落对应态。 */
    @Test
    fun stageMappingCoversFourStates() {
        assertEquals(FadeStage.Ready, host.stageOf(host.probe(300L, 0, 0L)))
        assertEquals(FadeStage.Empty, host.stageOf(host.probe(0L, 1, 0L)))
        assertEquals(FadeStage.Failed, host.stageOf(host.probe(0L, -1, 0L)))
        val overflow = FadeResolution(
            reason = FadeReason.OVERFLOW,
            messageKey = "k",
            adviceKey = "a",
            resolved = false,
            index = 6,
            arriveMs = 0L,
            nowMs = 0L,
            delayMs = 0L,
            startMs = 0L,
            elapsedMs = 0L,
            progress = 0,
            stillPlaceholder = true,
            phaseCode = 0
        )
        assertEquals(FadeStage.Degraded, host.stageOf(overflow))
    }

    /** 六种归因都能映到独立标记，映射不得重复。 */
    @Test
    fun markMappingIsBijective() {
        assertEquals(FadeMark.READY, host.markOf(host.resetFrame()))
        assertEquals(FadeMark.BEFORE, host.markOf(host.probe(0L, 1, 0L)))
        assertEquals(FadeMark.RUNNING, host.markOf(host.probe(100L, 0, 0L)))
        assertEquals(FadeMark.DONE, host.markOf(host.probe(300L, 0, 0L)))
        assertEquals(FadeMark.INVALID, host.markOf(host.probe(0L, -1, 0L)))
        val marks = FadeMark.entries.toSet()
        assertEquals(6, marks.size)
    }

    /** 批量取样：六卡序号逐张递增，最后一卡延迟最大。 */
    @Test
    fun probeAllAssignsSequentialIndex() {
        val arrivals = listOf(0L, 0L, 0L, 0L, 0L, 0L)
        val list = host.probeAll(500L, arrivals)
        assertEquals(6, list.size)
        assertEquals(0, list[0].index)
        assertEquals(5, list[5].index)
        assertEquals(300L, list[5].delayMs)
        assertEquals(5, list.last().index)
    }

    /** 空清单视为已收满，壳层可直接撤骨架，不再等待。 */
    @Test
    fun emptyBatchIsResolved() {
        assertTrue(host.allResolved(emptyList()))
        assertEquals(0, host.failedCount(emptyList()))
    }

    /** 非法帧计数只统计 INVALID，正常帧不计。 */
    @Test
    fun failedCountOnlyCountsInvalid() {
        val list = listOf(
            host.probe(300L, 0, 0L),
            host.probe(0L, -1, 0L),
            host.probe(0L, 9, 0L)
        )
        assertEquals(2, host.failedCount(list))
        assertFalse(host.allResolved(list))
    }

    /** 对照比较：进度高者更大；双方非法返回 0。 */
    @Test
    fun compareOrdersByProgress() {
        val low = host.probe(50L, 0, 0L)
        val high = host.probe(250L, 0, 0L)
        assertTrue(host.compare(high, low) > 0)
        assertTrue(host.compare(low, high) < 0)
        val bad = host.probe(0L, -1, 0L)
        assertEquals(0, host.compare(bad, bad))
    }

    /** 同一入参两次取样结果完全一致，宿主无隐藏状态。 */
    @Test
    fun probeIsIdempotent() {
        val first = host.probe(1234L, 3, 1000L)
        val second = host.probe(1234L, 3, 1000L)
        assertEquals(first, second)
    }

    /** 复位帧为中性有效帧：READY、占位、进度 0，可安全喂给渲染。 */
    @Test
    fun resetFrameIsNeutral() {
        val res = host.probeEvent(FadeEvent.Reset)
        assertEquals(FadeReason.READY, res.reason)
        assertEquals(0, res.progress)
        assertTrue(res.stillPlaceholder)
    }

    /** 空清单聚合给全零统计而不是 null，比率字段也不除零。 */
    @Test
    fun summaryOfEmptyIsZeroed() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0, summary.avgProgress)
        assertEquals(0, summary.resolvedPermille)
        assertEquals(0L, summary.avgDelayMs)
        assertFalse(stats.needsDegrade(summary))
        assertEquals("无卡", stats.paceBand(summary))
    }

    /** 聚合计数与均值：两帧一收满一动画中，平均进度 666，收满比 500‰。 */
    @Test
    fun summaryAggregatesCounts() {
        val list = listOf(host.probe(300L, 0, 0L), host.probe(100L, 0, 0L))
        val summary = stats.summarize(list)
        assertEquals(2, summary.total)
        assertEquals(1, summary.doneCount)
        assertEquals(1, summary.runningCount)
        assertEquals(1333L, summary.progressSum)
        assertEquals(666, summary.avgProgress)
        assertEquals(500, summary.resolvedPermille)
        assertEquals(0L, summary.maxDelayMs)
        assertEquals(1, summary.placeholderCount)
    }

    /** 未收满清单按进度升序，收满帧不进待播表。 */
    @Test
    fun pendingSortedRisesByProgress() {
        val list = listOf(host.probe(250L, 0, 0L), host.probe(50L, 0, 0L), host.probe(300L, 0, 0L))
        val pending = stats.pendingSorted(list)
        assertEquals(2, pending.size)
        assertTrue(pending[0].progress <= pending[1].progress)
    }

    /** 归因过滤只留指定归因，且不改原清单。 */
    @Test
    fun filterByReasonKeepsOriginal() {
        val list = listOf(host.probe(300L, 0, 0L), host.probe(0L, 2, 0L))
        val done = stats.filterByReason(list, FadeReason.DONE)
        assertEquals(1, done.size)
        assertEquals(2, list.size)
    }

    /** 非法帧与溢出帧触发整块降级。 */
    @Test
    fun degradeTriggeredByInvalid() {
        val list = listOf(host.probe(0L, -1, 0L))
        assertTrue(stats.needsDegrade(stats.summarize(list)))
    }

    /** 两屏对照：收满比高者更优；同收满比时看平均进度。 */
    @Test
    fun compareSummaryPriorities() {
        val better = stats.summarize(listOf(host.probe(300L, 0, 0L)))
        val worse = stats.summarize(listOf(host.probe(100L, 0, 0L)))
        assertTrue(stats.compare(better, worse) > 0)
        assertTrue(stats.compare(worse, better) < 0)
    }

    /** 整手卷总时长按五段错开加一段淡入算，恒定不随入参变化。 */
    @Test
    fun totalSpreadIsConstant() {
        assertEquals(600L, host.totalSpreadMs())
        assertEquals(host.totalSpreadMs(), ExplorefadeConstants.BASE_TOTAL_MS)
    }

    /** 文案键与建议键非空且非法态有建议，正常态建议为空串。 */
    @Test
    fun keysAreFilledProperly() {
        val bad = host.probe(0L, -1, 0L)
        assertTrue(bad.messageKey.isNotEmpty())
        assertTrue(bad.adviceKey.isNotEmpty())
        val ok = host.probe(300L, 0, 0L)
        assertEquals("", ok.adviceKey)
    }

    /** 人读描述含序号与进度，非法帧描述含"未通过"。 */
    @Test
    fun describeContainsCoreNumbers() {
        val ok = host.probe(100L, 1, 0L)
        assertTrue(host.describe(ok).contains("第 1 卡"))
        val bad = host.probe(0L, -2, 0L)
        assertTrue(host.describe(bad).contains("未通过"))
    }

    @Test
    fun `序号夹紧负到达时刻归零且收满帧等待为零`() {
        assertEquals(0, host.safeIndex(-3))
        assertEquals(5, host.safeIndex(99))
        assertEquals(2, host.safeIndex(2))
        assertEquals(120L, host.startMsOf(-5L, 2))
        val done = host.probe(300L, 0, 0L)
        assertEquals(0L, host.waitMsOf(done))
    }

    @Test
    fun `节奏档位三档与对照持平`() {
        val fast = stats.summarize(listOf(host.probe(300L, 0, 0L)))
        val standard = stats.summarize(listOf(host.probe(300L, 2, 0L)))
        val slow = stats.summarize(listOf(host.probe(300L, 5, 0L)))
        assertEquals("偏快", stats.paceBand(fast))
        assertEquals("标准", stats.paceBand(standard))
        assertEquals("偏慢", stats.paceBand(slow))
        assertTrue(stats.describe(fast).contains("共 1 卡"))
        assertEquals(0, stats.compare(fast, fast))
    }
}
