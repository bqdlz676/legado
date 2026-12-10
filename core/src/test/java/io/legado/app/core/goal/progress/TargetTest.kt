package io.legado.app.core.goal.progress

import io.legado.app.core.goal.progress.target.GoalMeasure
import io.legado.app.core.goal.progress.target.GoalPeriod
import io.legado.app.core.goal.progress.target.GoalTargetKeeper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GoalTargetKeeper] 目标设定单测（纯 JVM，只用 org.junit；不跑编译、不接渲染层）。
 *
 * 断言回源生产件 KDoc 口径：>0 原值采纳；≤0 回落计量日默认 × 周期倍率并留原因；
 * 周期切换冻结历史归档、新周期保留计量口径。每条用例标注「改坏哪条规则会让它红」。
 */
class TargetTest {

    /** 日键样例（留痕标签，内核不解析）。 */
    private val dayKeyA = 20261206L
    private val dayKeyB = 20261207L

    /** 正例 1：正值目标直接采纳，无兜底原因。 */
    @Test
    fun `正值目标原值采纳`() {
        val spec = GoalTargetKeeper.sanitize(45L, GoalMeasure.MINUTES, GoalPeriod.DAILY)
        assertEquals(true, spec.adopted)
        assertEquals(45L, spec.value)
        assertEquals(null, spec.fallbackReason)
    }

    /** 正例 2：0 值兜底为日默认并留非正原因。 */
    @Test
    fun `零值兜底留原因`() {
        val spec = GoalTargetKeeper.sanitize(0L, GoalMeasure.MINUTES, GoalPeriod.DAILY)
        assertEquals(GoalTargetKeeper.REASON_NON_POSITIVE, spec.fallbackReason)
        assertEquals(false, spec.adopted)
        assertTrue(spec.value > 0L)
        assertEquals(30L, spec.value)
    }

    /** 正例 3：负数同样兜底，不留负目标。 */
    @Test
    fun `负数目标兜底`() {
        val spec = GoalTargetKeeper.sanitize(-8L, GoalMeasure.PAGES, GoalPeriod.DAILY)
        assertEquals(GoalTargetKeeper.REASON_NON_POSITIVE, spec.fallbackReason)
        assertEquals(50L, spec.value)
    }

    /** 正例 4：三计量日默认值各自独立。 */
    @Test
    fun `三计量日默认值`() {
        assertEquals(30L, GoalMeasure.MINUTES.dailyDefault)
        assertEquals(50L, GoalMeasure.PAGES.dailyDefault)
        assertEquals(500L, GoalMeasure.WORDS.dailyDefault)
    }

    /** 正例 5：周期倍率——周 = 日默认 ×7，月 = 日默认 ×30。 */
    @Test
    fun `周期倍率折算兜底目标`() {
        val weekly = GoalTargetKeeper.sanitize(0L, GoalMeasure.MINUTES, GoalPeriod.WEEKLY)
        assertEquals(210L, weekly.value)
        val monthly = GoalTargetKeeper.sanitize(0L, GoalMeasure.WORDS, GoalPeriod.MONTHLY)
        assertEquals(15000L, monthly.value)
    }

    /** 正例 6：周期枚举倍率常量。 */
    @Test
    fun `周期倍率常量`() {
        assertEquals(1, GoalPeriod.DAILY.dayMultiplier)
        assertEquals(7, GoalPeriod.WEEKLY.dayMultiplier)
        assertEquals(30, GoalPeriod.MONTHLY.dayMultiplier)
    }

    /** 正例 7：周期切换冻结旧周期历史，条目原样保留。 */
    @Test
    fun `切换周期保留历史归档`() {
        val current = GoalTargetKeeper.sanitize(45L, GoalMeasure.MINUTES, GoalPeriod.DAILY)
        val history = mapOf(dayKeyA to 120L, dayKeyB to 90L)
        val result = GoalTargetKeeper.switchPeriod(
            current = current,
            newPeriod = GoalPeriod.WEEKLY,
            history = history,
            newRawValue = 300L,
        )
        assertEquals(GoalPeriod.DAILY, result.archived.period)
        assertEquals(2, result.archived.entries.size)
        assertEquals(120L, result.archived.entries[dayKeyA])
        assertEquals(90L, result.archived.entries[dayKeyB])
    }

    /** 正例 8：切换后新周期口径——周期更新、计量不变、正值采纳。 */
    @Test
    fun `切换后新目标口径`() {
        val current = GoalTargetKeeper.sanitize(45L, GoalMeasure.MINUTES, GoalPeriod.DAILY)
        val result = GoalTargetKeeper.switchPeriod(
            current = current,
            newPeriod = GoalPeriod.WEEKLY,
            history = emptyMap(),
            newRawValue = 300L,
        )
        assertEquals(GoalPeriod.WEEKLY, result.next.period)
        assertEquals(GoalMeasure.MINUTES, result.next.measure)
        assertNull(result.next.fallbackReason)
        assertEquals(300L, result.next.value)
    }

    /** 正例 8b：归档是不可变快照，调用侧后续改原实绩表不影响归档。 */
    @Test
    fun `archive snapshot does not drift after caller mutates history`() {
        val current = GoalTargetKeeper.sanitize(45L, GoalMeasure.MINUTES, GoalPeriod.DAILY)
        val history = mutableMapOf(dayKeyA to 120L)
        val result = GoalTargetKeeper.switchPeriod(
            current = current,
            newPeriod = GoalPeriod.WEEKLY,
            history = history,
            newRawValue = 300L,
        )
        history[dayKeyA] = 999L
        history[dayKeyB] = 1L
        assertEquals(120L, result.archived.entries[dayKeyA])
        assertEquals(false, result.archived.entries.containsKey(dayKeyB))
    }

    /** 正例 9：新周期填入非正值，新目标同样走兜底。 */
    @Test
    fun `新周期非正值兜底`() {
        val current = GoalTargetKeeper.sanitize(45L, GoalMeasure.WORDS, GoalPeriod.DAILY)
        val result = GoalTargetKeeper.switchPeriod(
            current = current,
            newPeriod = GoalPeriod.MONTHLY,
            history = mapOf(dayKeyA to 1000L),
            newRawValue = 0L,
        )
        assertEquals(GoalTargetKeeper.REASON_NON_POSITIVE, result.next.fallbackReason)
        assertEquals(15000L, result.next.value)
        assertEquals(1000L, result.archived.entries[dayKeyA])
    }
}
