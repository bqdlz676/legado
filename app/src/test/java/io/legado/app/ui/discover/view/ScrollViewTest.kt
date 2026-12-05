package io.legado.app.ui.discover.view

import io.legado.app.ui.discover.ScrollCardSlot
import io.legado.app.ui.discover.ScrollHostState
import io.legado.app.ui.discover.ScrollPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-249 [ScrollVisualPlan] 单测：手卷三态（无内容 / 加载 / 失败 / 就绪）渲染落点、
 * 骨架占位、重试入口与确定性。断言均给具体期望值。
 */
class ScrollViewTest {

    private fun state(
        phase: ScrollPhase,
        slots: List<ScrollCardSlot> = emptyList(),
        error: String? = null,
    ): ScrollHostState = ScrollHostState(slots = slots, phase = phase, error = error)

    @Test
    fun `无内容态渲染空骨架并给暂无内容文案`() {
        val plan = ScrollVisualPlan.plan(state(ScrollPhase.EMPTY))
        assertEquals(ScrollVisualPlan.ScrollRender.EMPTY, plan.render)
        assertEquals(ScrollVisualPlan.EMPTY_MESSAGE, plan.emptyMessage)
        assertTrue(plan.rows.all { it.skeleton })
    }

    @Test
    fun `无内容态不显示重试入口`() {
        val plan = ScrollVisualPlan.plan(state(ScrollPhase.EMPTY))
        assertFalse(plan.retryVisible)
        assertNull(plan.errorMessage)
    }

    @Test
    fun `加载态渲染骨架卡占位`() {
        val plan = ScrollVisualPlan.plan(state(ScrollPhase.LOADING))
        assertEquals(ScrollVisualPlan.ScrollRender.LOADING, plan.render)
        assertTrue(plan.rows.isNotEmpty())
        assertTrue(plan.rows.all { it.skeleton })
    }

    @Test
    fun `加载态不显示空态文案与重试`() {
        val plan = ScrollVisualPlan.plan(state(ScrollPhase.LOADING))
        assertNull(plan.emptyMessage)
        assertFalse(plan.retryVisible)
    }

    @Test
    fun `失败态保留骨架并显示重试入口`() {
        val plan = ScrollVisualPlan.plan(state(ScrollPhase.ERROR, error = "网络超时"))
        assertEquals(ScrollVisualPlan.ScrollRender.ERROR, plan.render)
        assertTrue(plan.retryVisible)
        assertTrue(plan.rows.all { it.skeleton })
    }

    @Test
    fun `失败原因原样带入方案`() {
        val plan = ScrollVisualPlan.plan(state(ScrollPhase.ERROR, error = "手卷数据缺失"))
        assertEquals("手卷数据缺失", plan.errorMessage)
    }

    @Test
    fun `失败原因空白兜底为装载失败文案`() {
        val plan = ScrollVisualPlan.plan(state(ScrollPhase.ERROR, error = "   "))
        assertEquals(ScrollVisualPlan.FALLBACK_ERROR, plan.errorMessage)
    }

    @Test
    fun `就绪态槽位按顺序回读`() {
        val slots = listOf(
            ScrollCardSlot("a", "今日", false),
            ScrollCardSlot("b", "人物", false),
            ScrollCardSlot("c", "地点", false),
        )
        val plan = ScrollVisualPlan.plan(state(ScrollPhase.READY, slots))
        assertEquals(ScrollVisualPlan.ScrollRender.READY, plan.render)
        assertEquals(listOf("a", "b", "c"), plan.rows.map { it.id })
        assertEquals(listOf("今日", "人物", "地点"), plan.rows.map { it.title })
    }

    @Test
    fun `就绪态行非骨架 空态标记透传`() {
        val slots = listOf(ScrollCardSlot("k", "典故", empty = true))
        val plan = ScrollVisualPlan.plan(state(ScrollPhase.READY, slots))
        assertFalse(plan.rows.first().skeleton)
        assertTrue(plan.rows.first().empty)
    }

    @Test
    fun `就绪态隐藏空态文案`() {
        val plan = ScrollVisualPlan.plan(
            state(ScrollPhase.READY, listOf(ScrollCardSlot("x", "书", false))),
        )
        assertNull(plan.emptyMessage)
        assertNull(plan.errorMessage)
    }

    @Test
    fun `非就绪态骨架槽位下限为六`() {
        val loading = ScrollVisualPlan.plan(state(ScrollPhase.LOADING))
        assertEquals(ScrollVisualPlan.SKELETON_SLOTS, loading.rows.size)
        val empty = ScrollVisualPlan.plan(state(ScrollPhase.EMPTY))
        assertEquals(ScrollVisualPlan.SKELETON_SLOTS, empty.rows.size)
    }

    @Test
    fun `失败后保留槽位长度 不退化到零`() {
        val slots = listOf(
            ScrollCardSlot("a", "一", false),
            ScrollCardSlot("b", "二", false),
            ScrollCardSlot("c", "三", false),
        )
        val plan = ScrollVisualPlan.plan(state(ScrollPhase.ERROR, slots, "二次失败"))
        assertTrue(plan.rows.size >= slots.size)
        assertEquals(ScrollVisualPlan.skeletonCount(state(ScrollPhase.ERROR, slots)), plan.rows.size)
    }

    @Test
    fun `重试入口仅失败态可见`() {
        assertFalse(ScrollVisualPlan.retryVisible(state(ScrollPhase.EMPTY)))
        assertFalse(ScrollVisualPlan.retryVisible(state(ScrollPhase.LOADING)))
        assertFalse(ScrollVisualPlan.retryVisible(state(ScrollPhase.READY)))
        assertTrue(ScrollVisualPlan.retryVisible(state(ScrollPhase.ERROR, error = "x")))
    }

    @Test
    fun `同状态两次方案逐字段相等 纯函数确定性`() {
        val host = state(ScrollPhase.READY, listOf(ScrollCardSlot("a", "专题", false)))
        assertEquals(ScrollVisualPlan.plan(host), ScrollVisualPlan.plan(host))
    }

    @Test
    fun `骨架行占位标识稳定 标题为空`() {
        val rows = ScrollVisualPlan.skeletonRows(3)
        assertEquals(listOf("skeleton-0", "skeleton-1", "skeleton-2"), rows.map { it.id })
        assertTrue(rows.all { it.title.isEmpty() && it.empty && it.skeleton })
    }
}
