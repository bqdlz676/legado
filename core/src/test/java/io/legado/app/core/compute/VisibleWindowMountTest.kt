package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [VisibleWindowMount] 长列表可见窗口挂载与回收决策单测（纯 JVM，只用 org.junit，
 * 不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：定高单屏全挂载、跨屏视口命中、预挂边距按屏高比例外扩、快速
 * 滚动放大预挂、停下回落到基准、可变行高累计定位、锚行保持重算偏移、跳转目标偏移、越界
 * 夹取降级、总条目 0 拒绝、行高 0 / 负拒绝、预挂比例越界拒绝、视口高非正拒绝、数组长度
 * 不符拒绝、上次区间回收差集、同输入确定性；每条用例标注「改坏哪条规则会让它红」。
 */
class VisibleWindowMountTest {

    /** 夹具：20 行定高 20，视口高 100（一屏 5 行），内容总高 400，尾屏偏移上限 300。 */
    private val uniformRows: Int = 20
    private val uniformHeights: List<Float> = List(uniformRows) { 20f }
    private val viewport: Float = 100f

    /** 取 Mounted 分支；非 Mounted 态直接红，避免空断言。 */
    private fun asMounted(result: WindowMountResult): WindowMountResult.Mounted {
        assertTrue(result is WindowMountResult.Mounted)
        return result as WindowMountResult.Mounted
    }

    /** 取 Degraded 分支；非 Degraded 态直接红。 */
    private fun asDegraded(result: WindowMountResult): WindowMountResult.Degraded {
        assertTrue(result is WindowMountResult.Degraded)
        return result as WindowMountResult.Degraded
    }

    /** 取 Rebased 分支；非 Rebased 态直接红。 */
    private fun asRebased(result: WindowMountResult): WindowMountResult.Rebased {
        assertTrue(result is WindowMountResult.Rebased)
        return result as WindowMountResult.Rebased
    }

    /** 取 InsufficientData 分支；非该态直接红。 */
    private fun asInsufficient(result: WindowMountResult): WindowMountResult.InsufficientData {
        assertTrue(result is WindowMountResult.InsufficientData)
        return result as WindowMountResult.InsufficientData
    }

    @Test
    fun `定高单屏全部行进入挂载区间`() {
        // 红点：内容不足一屏时被误裁成部分行，或预挂逻辑把空区间算出来，区间行数断言红。
        val result = VisibleWindowMount.mount(
            rows = 5,
            heights = List(5) { 20f },
            offset = 0f,
            viewportHeight = 120f,
        )
        val mounted = asMounted(result)
        assertEquals(0, mounted.interval.start)
        assertEquals(5, mounted.interval.endExclusive)
        assertEquals(0, mounted.window.visible.start)
        assertEquals(5, mounted.window.visible.endExclusive)
        assertEquals(100f, mounted.window.contentHeight, 1e-6f)
    }

    @Test
    fun `跨屏滚动视口命中中间行且区间上下预挂`() {
        // 红点：可见行边界按行高累计算错（跨边行漏挂 / 多挂），或预挂边距未外扩，区间端点断言红。
        val result = VisibleWindowMount.mount(
            rows = uniformRows,
            heights = uniformHeights,
            offset = 200f,
            viewportHeight = viewport,
            prefetchRatio = VisibleWindowMount.DEFAULT_PREFETCH_RATIO,
        )
        val mounted = asMounted(result)
        // 视口 [200, 300)：行 10..14 命中，行 15 顶 300 不计入。
        assertEquals(10, mounted.window.visible.start)
        assertEquals(15, mounted.window.visible.endExclusive)
        // 基准预挂 25：上挂到行 8（顶 160、底 180 > 175），下挂到行 17（顶 340 ≥ 325）。
        assertEquals(8, mounted.interval.start)
        assertEquals(17, mounted.interval.endExclusive)
        assertTrue(mounted.interval.start < mounted.window.visible.start)
        assertTrue(mounted.interval.endExclusive > mounted.window.visible.endExclusive)
    }

    @Test
    fun `预挂边距随屏高比例加大挂载区间外扩`() {
        // 红点：比例系数没进边距折算，两套比例算出同一区间，外扩宽度断言红。
        val narrow = asMounted(
            VisibleWindowMount.mount(uniformRows, uniformHeights, 200f, viewport, prefetchRatio = 0.25f),
        )
        val wide = asMounted(
            VisibleWindowMount.mount(uniformRows, uniformHeights, 200f, viewport, prefetchRatio = 0.5f),
        )
        assertTrue(wide.interval.start <= narrow.interval.start)
        assertTrue(wide.interval.endExclusive >= narrow.interval.endExclusive)
        assertTrue(wide.interval.size > narrow.interval.size)
        assertEquals(viewport * 0.5f, wide.window.prefetchTopCells, 1e-6f)
    }

    @Test
    fun `快速滚动时预挂边距按倍率加大`() {
        // 红点：速度阈值判定失效，快速滚动与静止同边距，区间宽度断言红。
        val fast = asMounted(
            VisibleWindowMount.mount(
                rows = uniformRows,
                heights = uniformHeights,
                offset = 200f,
                viewportHeight = viewport,
                prefetchRatio = 0.25f,
                velocity = 2.0f,
            ),
        )
        val idle = asMounted(
            VisibleWindowMount.mount(
                rows = uniformRows,
                heights = uniformHeights,
                offset = 200f,
                viewportHeight = viewport,
                prefetchRatio = 0.25f,
                velocity = 0f,
            ),
        )
        assertTrue(fast.window.velocityActive)
        assertTrue(!idle.window.velocityActive)
        // 快速边距 = 基准 25 × 倍率 2 = 50，外扩应宽于静止。
        assertEquals(viewport * 0.25f * VisibleWindowMount.FAST_SCROLL_MULTIPLIER,
            fast.window.prefetchTopCells, 1e-6f)
        assertTrue(fast.interval.start <= idle.interval.start)
        assertTrue(fast.interval.endExclusive >= idle.interval.endExclusive)
        assertTrue(fast.interval.size > idle.interval.size)
    }

    @Test
    fun `速度回落后预挂边距回落到基准值`() {
        // 红点：回落逻辑残留快速倍率，静止下边距仍被放大，边距或区间断言红。
        val result = VisibleWindowMount.mount(
            rows = uniformRows,
            heights = uniformHeights,
            offset = 200f,
            viewportHeight = viewport,
            prefetchRatio = 0.25f,
            velocity = 0f,
        )
        val mounted = asMounted(result)
        assertTrue(!mounted.window.velocityActive)
        assertEquals(viewport * 0.25f, mounted.window.prefetchTopCells, 1e-6f)
        assertEquals(viewport * 0.25f, mounted.window.prefetchBottomCells, 1e-6f)
        assertEquals(8, mounted.interval.start)
        assertEquals(17, mounted.interval.endExclusive)
    }

    @Test
    fun `可变行高按累计偏移定位可见行`() {
        // 红点：累计前缀和算错，跨边行归属错位，可见区间端点断言红。
        val heights = listOf(10f, 30f, 20f, 40f, 15f, 25f, 10f, 30f, 20f, 40f)
        // 前缀：0,10,40,60,100,115,140,150,180,200,240；视口 [40, 100)。
        val result = VisibleWindowMount.mount(
            rows = heights.size,
            heights = heights,
            offset = 40f,
            viewportHeight = 60f,
            prefetchRatio = 0f,
        )
        val mounted = asMounted(result)
        // 行 1 底 40 贴边不计入；行 2（40..60）、行 3（60..100）命中；行 4 顶 100 不计入。
        assertEquals(2, mounted.window.visible.start)
        assertEquals(4, mounted.window.visible.endExclusive)
        assertEquals(240f, mounted.window.contentHeight, 1e-6f)
    }

    @Test
    fun `行高变动重算时锚行屏幕位置保持不动`() {
        // 红点：重算偏移未按锚行反推，锚行漂出原屏幕位置，偏移或锚行归属断言红。
        val newHeights = listOf(20f, 20f, 30f, 20f, 20f, 20f, 20f, 20f)
        // 新前缀：0,20,40,70,90,110,130,150,170；锚行 4 顶 90，屏幕偏移 10 → 新偏移 80。
        val result = VisibleWindowMount.rebase(
            rows = newHeights.size,
            heights = newHeights,
            anchorRow = 4,
            anchorScreenOffset = 10f,
            viewportHeight = 60f,
        )
        val rebased = asRebased(result)
        assertEquals(4, rebased.anchorRow)
        assertEquals(80f, rebased.window.offset, 1e-6f)
        assertTrue(rebased.interval.contains(4))
        assertTrue(rebased.reason.contains("锚行"))
    }

    @Test
    fun `跳转指定行给出目标偏移与立即挂载区间`() {
        // 红点：目标偏移未取行顶累计值，或立即挂载区间漏掉目标行，偏移 / 归属断言红。
        val result = VisibleWindowMount.jumpTo(
            targetRow = 7,
            rows = uniformRows,
            heights = uniformHeights,
            viewportHeight = viewport,
        )
        val mounted = asMounted(result)
        assertEquals(140f, mounted.window.targetOffset ?: -1f, 1e-6f)
        assertEquals(140f, mounted.window.offset, 1e-6f)
        assertTrue(mounted.interval.contains(7))
    }

    @Test
    fun `滚动偏移越界夹取到合法区间并落降级态`() {
        // 红点：越界未夹取（负偏移 / 超尾屏直接进窗口），或夹取后仍报正常挂载，偏移 / 态断言红。
        val beyondTail = asDegraded(
            VisibleWindowMount.mount(uniformRows, uniformHeights, 500f, viewport),
        )
        assertEquals(300f, beyondTail.window.offset, 1e-6f)
        assertTrue(beyondTail.reason.contains("尾屏"))

        val beforeHead = asDegraded(
            VisibleWindowMount.mount(uniformRows, uniformHeights, -50f, viewport),
        )
        assertEquals(0f, beforeHead.window.offset, 1e-6f)
        assertTrue(beforeHead.reason.contains("内容顶"))
    }

    @Test
    fun `总条目为零拒绝挂载`() {
        // 红点：空表被静默兜底成空窗口，未落数据不足分支，态断言红。
        val result = VisibleWindowMount.mount(rows = 0, heights = emptyList(), offset = 0f, viewportHeight = viewport)
        val insufficient = asInsufficient(result)
        assertTrue(insufficient.reason.contains("条目数"))
    }

    @Test
    fun `行高为零或为负拒绝挂载`() {
        // 红点：0 / 负行高被当成合法高度参与累计，区间算穿，态断言红。
        val zero = asInsufficient(
            VisibleWindowMount.mount(3, listOf(20f, 0f, 20f), 0f, viewport),
        )
        assertTrue(zero.reason.contains("行高"))
        val negative = asInsufficient(
            VisibleWindowMount.mount(3, listOf(20f, -10f, 20f), 0f, viewport),
        )
        assertTrue(negative.reason.contains("行高"))
    }

    @Test
    fun `预挂比例越界拒绝挂载`() {
        // 红点：比例 ≥ 1 或负值被折算成边距，未入口闸拒绝，态断言红。
        val tooLarge = asInsufficient(
            VisibleWindowMount.mount(uniformRows, uniformHeights, 0f, viewport, prefetchRatio = 1.2f),
        )
        assertTrue(tooLarge.reason.contains("预挂比例"))
        val negative = asInsufficient(
            VisibleWindowMount.mount(uniformRows, uniformHeights, 0f, viewport, prefetchRatio = -0.2f),
        )
        assertTrue(negative.reason.contains("预挂比例"))
    }

    @Test
    fun `同输入两次决策结果确定一致`() {
        // 红点：内核混入时钟 / 随机 / 就地改入参，两次调用区间或边距漂移，逐字段断言红。
        val first = asMounted(
            VisibleWindowMount.mount(uniformRows, uniformHeights, 200f, viewport, prefetchRatio = 0.25f),
        )
        val second = asMounted(
            VisibleWindowMount.mount(uniformRows, uniformHeights, 200f, viewport, prefetchRatio = 0.25f),
        )
        assertEquals(first.window.interval, second.window.interval)
        assertEquals(first.window.visible, second.window.visible)
        assertEquals(first.window.offset, second.window.offset, 1e-6f)
        assertEquals(first.window.prefetchTopCells, second.window.prefetchTopCells, 1e-6f)
        assertEquals(first.window.resident, second.window.resident)
    }

    @Test
    fun `视口高度非正拒绝挂载`() {
        // 红点：视口 0 / 负值被兜底成任意高度，态断言红。
        val zero = asInsufficient(
            VisibleWindowMount.mount(uniformRows, uniformHeights, 0f, viewportHeight = 0f),
        )
        assertTrue(zero.reason.contains("视口高度"))
        val negative = asInsufficient(
            VisibleWindowMount.mount(uniformRows, uniformHeights, 0f, viewportHeight = -1f),
        )
        assertTrue(negative.reason.contains("视口高度"))
    }

    @Test
    fun `行高数组长度与条目数不符拒绝挂载`() {
        // 红点：长度错位后按短数组累计，偏移对齐到错行，态断言红。
        val result = VisibleWindowMount.mount(
            rows = 5,
            heights = listOf(20f, 20f, 20f),
            offset = 0f,
            viewportHeight = viewport,
        )
        val insufficient = asInsufficient(result)
        assertTrue(insufficient.reason.contains("长度"))
    }

    @Test
    fun `上次区间外的行进入回收集合交集内保留`() {
        // 红点：回收差集算反（把新挂行列入回收）或存活交集漏行，行号表断言红。
        val previous = RowInterval(start = 0, endExclusive = 5)
        val result = VisibleWindowMount.mount(
            rows = uniformRows,
            heights = uniformHeights,
            offset = 200f,
            viewportHeight = viewport,
            previousInterval = previous,
        )
        val mounted = asMounted(result)
        assertEquals(emptyList<Int>(), mounted.resident)
        assertEquals(listOf(0, 1, 2, 3, 4), mounted.window.recycled)
    }

    @Test
    fun `跳转目标行越界拒绝落点`() {
        // 红点：越界目标行被静默夹取或兜底，未落数据不足分支，态断言红。
        val result = VisibleWindowMount.jumpTo(
            targetRow = uniformRows,
            rows = uniformRows,
            heights = uniformHeights,
            viewportHeight = viewport,
        )
        val insufficient = asInsufficient(result)
        assertTrue(insufficient.reason.contains("目标行"))
    }

    @Test
    fun `重算锚行越界拒绝锚行保持`() {
        // 红点：锚行下标越界被猜成首行 / 末行，未入口闸拒绝，态断言红。
        val result = VisibleWindowMount.rebase(
            rows = 6,
            heights = List(6) { 20f },
            anchorRow = 9,
            anchorScreenOffset = 0f,
            viewportHeight = viewport,
        )
        val insufficient = asInsufficient(result)
        assertTrue(insufficient.reason.contains("锚行"))
    }
}
