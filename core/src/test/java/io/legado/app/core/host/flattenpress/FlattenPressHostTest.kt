package io.legado.app.core.host.flattenpress

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FlattenPressHost] 与 [FlattenPressStats] 单测（纯 JVM，只用 org.junit）。
 * 断言回源：每页受压整除且页数为零判零；页多压小阈值页数大于二百且每页受压小于二；汇总排除 Failed。
 */
class FlattenPressHostTest {

    private val host = FlattenPressHost()

    @Test
    fun `每页受压整除一`() {
        assertEquals(1, host.perPageOf(300, 300))
    }

    @Test
    fun `每页受压二百五十`() {
        assertEquals(250, host.perPageOf(1000, 4))
    }

    @Test
    fun `页数为零每页受压归零`() {
        assertEquals(0, host.perPageOf(500, 0))
    }

    @Test
    fun `页多压小判需加压`() {
        assertTrue(host.needMoreOf(300, 300))
    }

    @Test
    fun `页少压足不需加压`() {
        assertFalse(host.needMoreOf(500, 100))
    }

    @Test
    fun `页数恰好二百不需加压`() {
        assertFalse(host.needMoreOf(200, 200))
    }

    @Test
    fun `每页受压恰好二不需加压`() {
        assertFalse(host.needMoreOf(600, 300))
    }

    @Test
    fun `需加压建议反推六百`() {
        assertEquals(600, host.suggestOf(300, 300))
    }

    @Test
    fun `建议压力封顶一千`() {
        assertEquals(1000, host.suggestOf(300, 600))
    }

    @Test
    fun `页数为零建议压力零`() {
        assertEquals(0, host.suggestOf(500, 0))
    }

    @Test
    fun `匹配时建议保留实测压力`() {
        assertEquals(500, host.suggestOf(500, 100))
    }

    @Test
    fun `压力为零记 Empty`() {
        val m = host.judge(0, 300)
        assertEquals(FlattenPressState.Empty, m.state)
    }

    @Test
    fun `需加压记 Degraded`() {
        val m = host.judge(300, 300)
        assertEquals(FlattenPressState.Degraded, m.state)
        assertTrue(m.needMore)
    }

    @Test
    fun `压力匹配记 Ready`() {
        val m = host.judge(500, 100)
        assertEquals(FlattenPressState.Ready, m.state)
        assertFalse(m.needMore)
    }

    @Test
    fun `压力负一判 Failed`() {
        val m = host.judge(-1, 100)
        assertEquals(FlattenPressState.Failed, m.state)
    }

    @Test
    fun `压力一千零一判 Failed`() {
        val m = host.judge(1001, 100)
        assertEquals(FlattenPressState.Failed, m.state)
    }

    @Test
    fun `页数负一判 Failed`() {
        val m = host.judge(500, -1)
        assertEquals(FlattenPressState.Failed, m.state)
    }

    @Test
    fun `压力一千四页记 Ready`() {
        val m = host.judge(1000, 4)
        assertEquals(FlattenPressState.Ready, m.state)
        assertEquals(250, m.perPage)
    }

    @Test
    fun `汇总分桶与需加压数`() {
        val models = listOf(
            host.judge(300, 300),
            host.judge(500, 100),
            host.judge(0, 300),
            host.judge(-1, 100),
        )
        val s = FlattenPressSummary.summarize(models)
        assertEquals(4, s.total)
        assertEquals(1, s.readyCount)
        assertEquals(1, s.degradedCount)
        assertEquals(1, s.emptyCount)
        assertEquals(1, s.failedCount)
        // needMore 只看页数/每页受压：#1(300,300) 与 #3(0,300) 每页受压均 <2 且页数>200，共 2 条需加压
        assertEquals(2, s.needMoreCount)
    }

    @Test
    fun `汇总总页数与均每页受压`() {
        val models = listOf(
            host.judge(300, 300),
            host.judge(500, 100),
            host.judge(-1, 100),
        )
        val s = FlattenPressSummary.summarize(models)
        assertEquals(400, s.totalPages)
        assertEquals(3, s.averagePerPage)
    }

    @Test
    fun `汇总空集归零`() {
        val s = FlattenPressSummary.summarize(emptyList<FlattenPressModel>())
        assertEquals(0, s.total)
        assertEquals(0, s.needMoreCount)
        assertEquals(0, s.totalPages)
        assertEquals(0, s.averagePerPage)
    }

    @Test
    fun `Failed 不计入均每页受压`() {
        val models = listOf(host.judge(-1, 300))
        val s = FlattenPressSummary.summarize(models)
        assertEquals(0, s.averagePerPage)
        assertEquals(0, s.totalPages)
    }

    @Test
    fun `Empty 模型每页受压与建议压力归零`() {
        val m = host.judge(0, 300)
        // perPage 按 pressure/pages=0；suggested 为建议目标压力：需加压时按页数×起步受压=300×2=600（与当前压力是否 0 无关）
        assertEquals(0, m.perPage)
        assertEquals(600, m.suggested)
    }

    @Test
    fun `匹配大压力建议保留实测`() {
        val m = host.judge(1000, 4)
        assertEquals(1000, m.suggested)
        assertFalse(m.needMore)
    }

    @Test
    fun `边界二百零一页每面受压一判加压判定回带原值`() {
        val edge = host.judge(201, 201)
        assertEquals(FlattenPressState.Degraded, edge.state)
        assertTrue(edge.needMore)
        assertEquals(1, edge.perPage)
        assertEquals(402, edge.suggested)
        val ready = host.judge(500, 100)
        assertEquals(500, ready.pressure)
        assertEquals(100, ready.pages)
    }

    @Test
    fun `四态批页数合计含空态均值排除失败`() {
        val models = listOf(
            host.judge(300, 300),
            host.judge(500, 100),
            host.judge(0, 300),
            host.judge(-1, 100),
        )
        val s = FlattenPressSummary.summarize(models)
        assertEquals(700, s.totalPages)
        assertEquals(2, s.averagePerPage)
        assertEquals(1, s.emptyCount)
        assertEquals(1, s.failedCount)
    }
}
