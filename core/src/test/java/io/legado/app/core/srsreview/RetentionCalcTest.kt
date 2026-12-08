package io.legado.app.core.srsreview

import io.legado.app.core.srsreview.item.ReviewItem
import io.legado.app.core.srsreview.stats.RetentionCalc
import io.legado.app.core.srsreview.stats.StatsBuilder
import io.legado.app.core.srsreview.stats.StreakCalc
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 统计测试：覆盖留存率正常/除零/夹紧、空表默认、均值聚合、
 * streak 连续计数、断档停数、今日缺记录回退与空时间线兜底。
 */
class RetentionCalcTest {

    private val dayMs = 86_400_000L
    private val nowMs = 1_700_000_000_000L

    private fun item(ease: Float) =
        ReviewItem(id = "x", term = "t", ease = ease, intervalDays = 5, dueAtMs = 0L, lapses = 0)

    // 留存率正常比值
    @Test
    fun `retention normal ratio`() {
        assertEquals(0.8f, RetentionCalc.retention(8, 10), 0.0001f)
    }

    // total=0 除零兜底回 0f
    @Test
    fun `retention zero total returns zero`() {
        assertEquals(0f, RetentionCalc.retention(5, 0), 0.0001f)
    }

    // total 为负同样兜底回 0f
    @Test
    fun `retention negative total returns zero`() {
        assertEquals(0f, RetentionCalc.retention(5, -3), 0.0001f)
    }

    // 留存率夹紧到 1f 上限
    @Test
    fun `retention clamps above one`() {
        assertEquals(1f, RetentionCalc.retention(12, 10), 0.0001f)
    }

    // 留存率夹紧到 0f 下限（负答对）
    @Test
    fun `retention clamps below zero`() {
        assertEquals(0f, RetentionCalc.retention(-4, 10), 0.0001f)
    }

    // 全对留存率为 1f
    @Test
    fun `retention full marks`() {
        assertEquals(1f, RetentionCalc.retention(7, 7), 0.0001f)
    }

    // 空表：reviewed=0，avgEase 回默认 2.5f
    @Test
    fun `stats builder empty list defaults reviewed zero`() {
        val stats = StatsBuilder.build(emptyList(), 0)
        assertEquals(0, stats.reviewed)
        assertEquals(2.5f, stats.avgEase, 0.0001f)
    }

    // 构建器保留答对数与已复习数
    @Test
    fun `stats builder keeps correct count`() {
        val stats = StatsBuilder.build(listOf(item(2.0f), item(3.0f)), 3)
        assertEquals(2, stats.reviewed)
        assertEquals(3, stats.correct)
    }

    // 非空表按 ease 求均值
    @Test
    fun `stats builder averages ease`() {
        val stats = StatsBuilder.build(listOf(item(2.0f), item(3.0f)), 1)
        assertEquals(2.5f, stats.avgEase, 0.0001f)
    }

    // streak：今天与前两日连续有记录
    @Test
    fun `streak consecutive days counted`() {
        val timestamps = listOf(nowMs, nowMs - dayMs, nowMs - 2 * dayMs)
        assertEquals(3, StreakCalc.streak(timestamps, nowMs))
    }

    // streak：中间断档即停，只数到断档前
    @Test
    fun `streak broken day stops count`() {
        val timestamps = listOf(nowMs, nowMs - dayMs, nowMs - 3 * dayMs)
        assertEquals(2, StreakCalc.streak(timestamps, nowMs))
    }

    // streak：今天缺记录，从昨天起算
    @Test
    fun `streak today missing starts from yesterday`() {
        val timestamps = listOf(nowMs - dayMs, nowMs - 2 * dayMs)
        assertEquals(2, StreakCalc.streak(timestamps, nowMs))
    }

    // streak：空时间线回 0
    @Test
    fun `streak empty list zero`() {
        assertEquals(0, StreakCalc.streak(emptyList(), nowMs))
    }

    // streak：未来时间戳不参与回推
    @Test
    fun `streak future timestamps ignored`() {
        val timestamps = listOf(nowMs + dayMs)
        assertEquals(0, StreakCalc.streak(timestamps, nowMs))
    }
}
