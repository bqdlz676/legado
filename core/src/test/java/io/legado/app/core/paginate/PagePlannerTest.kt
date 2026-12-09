package io.legado.app.core.paginate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PagePlanner] 分页策略单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：空清单、非法容量、空白块显式分流；正常态按容量顺序切页、末尾余量
 * 独立成页；容量为一与容量超量两类极端值逐条覆盖。每条用例标注「改坏哪条规则会让它红」。
 */
class PagePlannerTest {

    /** 夹具快捷发起分页。 */
    private fun paginate(blocks: List<String>, maxPerPage: Int, atMs: Long = 5_000) =
        PagePlanner.paginate(blocks, maxPerPage, atMs)

    @Test
    fun `按容量顺序切页末尾余块独立成页`() {
        // 红点：切页顺序颠倒，或末尾余量被并进上一页。
        val result = paginate(listOf("一", "二", "三", "四", "五"), maxPerPage = 2)
        assertTrue(result is PaginateResult.Paginated)
        val paginated = result as PaginateResult.Paginated
        assertEquals(listOf(listOf("一", "二"), listOf("三", "四"), listOf("五")), paginated.pages)
        assertEquals(3, paginated.totalPages)
        assertEquals(5, paginated.totalItems)
        assertEquals(5_000, paginated.atMs)
    }

    @Test
    fun `空清单分流 ItemsEmpty`() {
        // 红点：空清单造出零页占位，上层拿到空白页计划。
        val result = paginate(emptyList(), maxPerPage = 2)
        assertTrue(result is PaginateResult.ItemsEmpty)
        // 断言不是契约，K2 不做 smart cast，显式取子类再读 reason
        assertTrue((result as PaginateResult.ItemsEmpty).reason.isNotBlank())
    }

    @Test
    fun `容量为零分流 CapacityInvalid`() {
        // 红点：零容量未拦截，chunked 边界异常。
        val result = paginate(listOf("一", "二"), maxPerPage = 0)
        assertTrue(result is PaginateResult.CapacityInvalid)
        assertTrue((result as PaginateResult.CapacityInvalid).reason.isNotBlank())
    }

    @Test
    fun `负容量分流 CapacityInvalid`() {
        // 红点：负容量未拦截，分页步长为负。
        val result = paginate(listOf("一", "二"), maxPerPage = -3)
        assertTrue(result is PaginateResult.CapacityInvalid)
        assertTrue((result as PaginateResult.CapacityInvalid).reason.isNotBlank())
    }

    @Test
    fun `空白块分流 BlockInvalid`() {
        // 红点：空白块被当成正常块入页，页内出现空占位。
        val result = paginate(listOf("一", "  ", "三"), maxPerPage = 2)
        assertTrue(result is PaginateResult.BlockInvalid)
        assertTrue((result as PaginateResult.BlockInvalid).reason.isNotBlank())
    }

    @Test
    fun `极端值容量为一每块独占一页`() {
        // 红点：容量 1 边界把多块并进同一页。
        val result = paginate(listOf("一", "二", "三"), maxPerPage = 1)
        val paginated = result as PaginateResult.Paginated
        assertEquals(3, paginated.totalPages)
        assertEquals(listOf(listOf("一"), listOf("二"), listOf("三")), paginated.pages)
    }

    @Test
    fun `极端值容量大于块数只出一页`() {
        // 红点：容量超量时仍切出多页，或补空页。
        val result = paginate(listOf("一", "二"), maxPerPage = 10)
        val paginated = result as PaginateResult.Paginated
        assertEquals(1, paginated.totalPages)
        assertEquals(listOf(listOf("一", "二")), paginated.pages)
    }

    @Test
    fun `同输入两次调用结果逐字一致`() {
        // 红点：分组遍历含不确定顺序，两次输出不等。
        val first = paginate(listOf("一", "二", "三", "四"), maxPerPage = 2)
        val second = paginate(listOf("一", "二", "三", "四"), maxPerPage = 2)
        assertEquals(first, second)
    }
}
