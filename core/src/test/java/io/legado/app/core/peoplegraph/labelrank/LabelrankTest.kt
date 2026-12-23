package io.legado.app.core.peoplegraph.labelrank

import io.legado.app.core.peoplegraph.labelrank.LabelEntry
import io.legado.app.core.peoplegraph.labelrank.LeaderTrace
import io.legado.app.core.peoplegraph.labelrank.LabelProcessor
import io.legado.app.core.peoplegraph.labelrank.LabelRule
import io.legado.app.core.peoplegraph.labelrank.LabelVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * labelrank 包单测：优先级避让／槽位试位／重叠必降级引线／降级留痕。
 * 纯 JVM，只用 org.junit；浮点断言带容差；不引 Android、协程、随机、系统钟。
 */
class LabelrankTest {

    /** 夹具快捷构造标签；缺省宽高与优先级合法，各用例只覆盖本条关心的维度。 */
    private fun label(
        id: String,
        x: Float,
        y: Float,
        priority: Int = 1,
        owner: String = "owner",
        text: String = "标签",
        width: Float = 10f,
        height: Float = 10f,
    ) = LabelEntry(id, owner, text, x, y, width, height, priority)

    /** 从 Placed 取避让结论；其余结论直接断类型。 */
    private fun placedOf(verdict: LabelVerdict): LabelVerdict.Placed = when (verdict) {
        is LabelVerdict.Placed -> verdict
        else -> throw AssertionError("期望避让成功，实际：${verdict::class.simpleName}")
    }

    @Test
    fun `空标签落空态并带原因码`() {
        // 红点：空表走除空分支或崩，回执断言红。
        val verdict = LabelProcessor.place(emptyList(), nowMs = 1000L)
        assertTrue(verdict is LabelVerdict.Empty)
        assertTrue((verdict as LabelVerdict.Empty).reason.contains(LabelProcessor.EMPTY_NO_LABEL))
    }

    @Test
    fun `空白文案落 Unacceptable 并列坏标识`() {
        // 红点：空文案未拦，避让层混入空标签断言红。
        val verdict = LabelProcessor.place(listOf(label("l-1", 0f, 0f, text = "  ")), 1000L)
        assertTrue(verdict is LabelVerdict.Unacceptable)
        assertEquals(listOf("l-1"), (verdict as LabelVerdict.Unacceptable).badLabelIds)
    }

    @Test
    fun `非正宽高落 Unacceptable`() {
        // 红点：零宽矩形参与重叠判定会全图误撞，必须拦在入口。
        val verdict = LabelProcessor.place(listOf(label("l-1", 0f, 0f, width = 0f)), 1000L)
        assertTrue(verdict is LabelVerdict.Unacceptable)
    }

    @Test
    fun `NaN 坐标落 Unacceptable`() {
        // 红点：NaN 坐标进矩形比较会污染全图判定，必须拦在入口。
        val verdict = LabelProcessor.place(listOf(label("l-1", Float.NaN, 0f)), 1000L)
        assertTrue(verdict is LabelVerdict.Unacceptable)
    }

    @Test
    fun `单标签原位落定不降级`() {
        // 红点：无碰撞却被挪位或误降级，落定回执断言红。
        val verdict = placedOf(LabelProcessor.place(listOf(label("a", 3f, 4f)), 1000L))
        assertEquals(1, verdict.placements.size)
        val placement = verdict.placements.first()
        assertFalse(placement.degraded)
        assertEquals(3f, placement.placedX, 1e-5f)
        assertEquals(4f, placement.placedY, 1e-5f)
    }

    @Test
    fun `高优先级原位保留低优先级避让到上方槽位`() {
        // 红点：优先级排序反了，高优先级被挤走断言红。
        val verdict = placedOf(
            LabelProcessor.place(
                listOf(
                    label("low", 0f, 0f, priority = 1),
                    label("high", 0f, 0f, priority = 100),
                ),
                1000L,
            ),
        )
        val high = verdict.placements.first { it.labelId == "high" }
        val low = verdict.placements.first { it.labelId == "low" }
        assertFalse(high.degraded)
        assertEquals(0f, high.placedY, 1e-5f)
        assertFalse(low.degraded)
        // 原位与下方／左右均被占，避让到上方：y = -(高度 + 槽间距)。
        assertEquals(-12f, low.placedY, 1e-5f)
    }

    @Test
    fun `全部槽位重叠必降级引线并留痕`() {
        // 红点：避让未果仍硬占原位，或降级未留痕，回执断言红。
        val blockers = listOf(
            label("b1", 0f, 0f, priority = 10),
            label("b2", 0f, -12f, priority = 10),
            label("b3", 0f, 12f, priority = 10),
            label("b4", -12f, 0f, priority = 10),
            label("b5", 12f, 0f, priority = 10),
        )
        val verdict = placedOf(LabelProcessor.place(blockers + label("lonely", 0f, 0f, priority = 1), 1000L))
        val lonely = verdict.placements.first { it.labelId == "lonely" }
        assertTrue(lonely.degraded)
        val trace = verdict.leaders.first { it.labelId == "lonely" }
        assertTrue(trace.degraded)
        assertEquals(0f, trace.anchorX, 1e-5f)
        assertEquals(0f, trace.anchorY, 1e-5f)
    }

    @Test
    fun `优先级降序同优先级按标识字典序兜底`() {
        // 红点：并列时次序不稳，排序键断言红。
        val a = label("a", 0f, 0f, priority = 5)
        val b = label("b", 0f, 0f, priority = 5)
        val high = label("h", 0f, 0f, priority = 9)
        assertTrue(LabelRule.rankOrder(high, a) < 0)
        assertTrue(LabelRule.rankOrder(a, b) < 0)
        assertTrue(LabelRule.rankOrder(b, a) > 0)
    }

    @Test
    fun `矩形重叠两向夹逼判定`() {
        // 红点：重叠判定单边比较或方向反了，两分支断言红。
        val a = label("a", 0f, 0f)
        val overlap = label("b", 5f, 5f)
        val away = label("c", 20f, 20f)
        assertTrue(LabelRule.overlaps(a, overlap))
        assertFalse(LabelRule.overlaps(a, away))
    }

    @Test
    fun `引线留痕回写调用方时刻`() {
        // 红点：时刻未透传或读了系统钟，回执 nowMs 断言红。
        val verdict = placedOf(LabelProcessor.place(listOf(label("a", 0f, 0f)), 2000L))
        val trace = verdict.leaders.first()
        assertEquals(2000L, trace.nowMs)
    }

    @Test
    fun `落定清单按标识排序确定性出参`() {
        // 红点：回执顺序依赖处理次序，两次出参漂移断言红。
        val verdict = placedOf(
            LabelProcessor.place(
                listOf(label("z", 0f, 0f), label("m", 30f, 30f), label("a", 60f, 60f)),
                1000L,
            ),
        )
        assertEquals(listOf("a", "m", "z"), verdict.placements.map { it.labelId })
    }

    @Test
    fun `未降级标签引线锚点指向避让落点`() {
        // 红点：非降级引线锚点错记成原位，上层画引线会指错位。
        val verdict = placedOf(
            LabelProcessor.place(
                listOf(label("high", 0f, 0f, priority = 100), label("low", 0f, 0f, priority = 1)),
                1000L,
            ),
        )
        val lowTrace = verdict.leaders.first { it.labelId == "low" }
        assertFalse(lowTrace.degraded)
        assertEquals(-12f, lowTrace.anchorY, 1e-5f)
    }

    @Test
    fun `同输入两次避让逐字段一致`() {
        // 红点：内部顺序依赖哈希随机，两次出参漂移断言红。
        val entries = listOf(
            label("a", 0f, 0f, priority = 3),
            label("b", 30f, 30f, priority = 1),
            label("c", 60f, 60f, priority = 2),
        )
        val first = placedOf(LabelProcessor.place(entries, 1000L))
        val second = placedOf(LabelProcessor.place(entries, 1000L))
        assertEquals(first.placements.map { it.placedX }, second.placements.map { it.placedX })
        assertEquals(first.leaders.map { it.degraded }, second.leaders.map { it.degraded })
        assertEquals(first.placements.size, second.placements.size)
    }

    @Test
    fun `引线留痕逐条与标签一一对应`() {
        // 红点：留痕漏条或多条，leaders 与 placements 数量断言红。
        val verdict = placedOf(
            LabelProcessor.place(listOf(label("a", 0f, 0f), label("b", 30f, 30f)), 1000L),
        )
        assertEquals(verdict.placements.size, verdict.leaders.size)
        assertEquals(setOf("a", "b"), verdict.leaders.map(LeaderTrace::labelId).toSet())
    }
}
