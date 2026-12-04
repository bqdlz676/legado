package io.legado.app.core.index

import io.legado.app.core.index.TocPositionTracker.NodeState
import io.legado.app.core.index.TocPositionTracker.PositionConflict
import io.legado.app.core.index.TocPositionTracker.ReadState
import io.legado.app.core.index.TocPositionTracker.ReadingCursor
import io.legado.app.core.index.TocPositionTracker.TocPositionItem
import io.legado.app.core.index.TocPositionTracker.TocPositionResult
import io.legado.app.core.index.TocPositionTracker.TocPositionResult.EmptyCatalog
import io.legado.app.core.index.TocPositionTracker.TocPositionResult.Located
import io.legado.app.core.index.TocPositionTracker.TocPositionResult.MalformedStructure
import io.legado.app.core.index.TocPositionTracker.TocPositionResult.OutOfRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TocPositionTracker] 目录当前位置定位与展开路径裁决单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：双口径以章号为准、手动折叠优先、临时展开不留痕、祖先链根→父、
 * 空目录 / 越界 / 负层级 sealed 分支、百分比 0/100/负数/NaN 归一、重复起始位置留痕、大表与十层深链、
 * 稳定序与确定性。每条用例标注「改坏哪条生产规则会让它红」。
 */
class TocPositionTrackerTest {

    /** 夹具快捷构造条目；子项区间默认空（叶子），标题默认取 id。 */
    private fun item(
        id: String,
        level: Int,
        start: Long,
        childRange: IntRange = IntRange.EMPTY,
        title: String = id,
    ): TocPositionItem = TocPositionItem(
        id = id,
        title = title,
        level = level,
        startPosition = start,
        childRange = childRange,
    )

    /** 夹具快捷发起裁决；手动折叠默认空，自动展开默认开。 */
    private fun track(
        items: List<TocPositionItem>,
        chapterIndex: Int,
        percent: Double? = null,
        manual: Set<String> = emptySet(),
        autoExpand: Boolean = true,
    ) = TocPositionTracker.track(
        items = items,
        cursor = ReadingCursor(chapterIndex, percent),
        manualCollapsedIds = manual,
        autoExpand = autoExpand,
    )

    /** 夹具断言结果为 [Located] 并取出；落其他分支时由类型断言红。 */
    private fun located(items: List<TocPositionItem>, chapterIndex: Int, percent: Double? = null): Located =
        track(items, chapterIndex, percent) as Located

    /** 三层夹具：v1(卷,0) → c1(章,1) → s1(节,2)，下标 0/1/2。 */
    private fun threeLayer(): List<TocPositionItem> = listOf(
        item(id = "v1", level = 0, start = 0L, childRange = 1..1, title = "卷一"),
        item(id = "c1", level = 1, start = 100L, childRange = 2..2, title = "第一章"),
        item(id = "s1", level = 2, start = 200L, title = "第一节"),
    )

    @Test
    fun `空目录返回 EmptyCatalog 不猜默认条目`() {
        // 红点：空表被兜底成首条定位，类型断言会红。
        val result = track(emptyList(), chapterIndex = 0)
        assertTrue(result is EmptyCatalog)
    }

    @Test
    fun `单层目录定位当前条并标记 Current 其余按前后分已读未读`() {
        // 红点：当前条标记漂移、已读态前后颠倒，逐条 readState 断言会红。
        val items = listOf(
            item(id = "a", level = 0, start = 0L),
            item(id = "b", level = 0, start = 10L),
            item(id = "c", level = 0, start = 20L),
        )
        val result = located(items, chapterIndex = 1)
        assertEquals(1, result.currentIndex)
        assertEquals("b", result.currentId)
        assertEquals(ReadState.Read, result.displays[0].readState)
        assertEquals(ReadState.Current, result.displays[1].readState)
        assertEquals(ReadState.Unread, result.displays[2].readState)
        assertTrue(result.displays[1].isCurrent)
        assertFalse(result.displays[0].isCurrent)
    }

    @Test
    fun `三层目录祖先路径根到父顺序正确展开集合含当前条`() {
        // 红点：祖先序颠倒、展开集合漏祖先或漏当前条，路径集合断言会红。
        val result = located(threeLayer(), chapterIndex = 2)
        assertEquals(listOf("v1", "c1"), result.ancestorIds)
        assertEquals(listOf("v1", "c1", "s1"), result.expansionIds)
        assertEquals("s1", result.currentId)
    }

    @Test
    fun `当前条落在卷标题上保留层级并留痕 PercentOnHeader`() {
        // 红点：读数被下沉到子项、标题层级被改写，类型与字段断言会红。
        val result = located(threeLayer(), chapterIndex = 0, percent = 50.0)
        assertEquals(0, result.currentIndex)
        assertEquals(0, result.displays[0].level)
        val header = result.conflicts.filterIsInstance<PositionConflict.PercentOnHeader>()
        assertEquals(1, header.size)
        assertEquals(0, header[0].index)
    }

    @Test
    fun `手动折叠祖先优先于自动展开并留痕 ManualOverridesAuto`() {
        // 红点：手动集合被自动展开覆盖、冲突漏记，节点态与留痕断言会红。
        val result = track(threeLayer(), chapterIndex = 2, manual = setOf("v1")) as Located
        val volume = result.displays.first { it.id == "v1" }
        assertEquals(NodeState.Folded, volume.state)
        assertTrue(volume.manuallyCollapsed)
        assertFalse(volume.temporarilyExpanded)
        val override = result.conflicts.filterIsInstance<PositionConflict.ManualOverridesAuto>()
        assertEquals(1, override.size)
        assertEquals("v1", override[0].id)
        val chapter = result.displays.first { it.id == "c1" }
        assertTrue(chapter.temporarilyExpanded)
    }

    @Test
    fun `自动展开祖先标临时展开当前条不标临时态`() {
        // 红点：临时态错标到当前条或漏标祖先，布尔断言会红。
        val result = located(threeLayer(), chapterIndex = 2)
        assertTrue(result.displays[0].temporarilyExpanded)
        assertTrue(result.displays[1].temporarilyExpanded)
        assertFalse(result.displays[2].temporarilyExpanded)
    }

    @Test
    fun `全部手动折叠时祖先保持折叠并逐条留痕`() {
        // 红点：全手动折叠仍出现展开态、冲突条数漏算，断言会红。
        val result = track(
            threeLayer(),
            chapterIndex = 2,
            manual = setOf("v1", "c1"),
        ) as Located
        assertTrue(result.displays[0].state == NodeState.Folded)
        assertTrue(result.displays[1].state == NodeState.Folded)
        val override = result.conflicts.filterIsInstance<PositionConflict.ManualOverridesAuto>()
        assertEquals(2, override.size)
    }

    @Test
    fun `章号大于目录数越界返回 OutOfRange 夹持末条`() {
        // 红点：越界被静默夹成首条或抛异常，分支类型与夹持下标断言会红。
        val items = listOf(item(id = "a", level = 0, start = 0L), item(id = "b", level = 0, start = 1L))
        val result = track(items, chapterIndex = 9)
        assertTrue(result is OutOfRange)
        val out = result as OutOfRange
        assertEquals(9, out.chapterIndex)
        assertEquals(2, out.itemCount)
        assertEquals(1, out.suggestedClampIndex)
    }

    @Test
    fun `负章号越界返回 OutOfRange 夹持首条`() {
        val items = listOf(item(id = "a", level = 0, start = 0L))
        val result = track(items, chapterIndex = -3)
        val out = result as OutOfRange
        assertEquals(-3, out.chapterIndex)
        assertEquals(0, out.suggestedClampIndex)
    }

    @Test
    fun `百分比 0 不触发收尾建议`() {
        // 红点：零读数被误判收尾跳到下一条，冲突列表断言会红。
        val result = located(threeLayer(), chapterIndex = 0, percent = 0.0)
        assertFalse(result.conflicts.any { it is PositionConflict.PercentIndexMismatch })
        assertEquals("v1", result.currentId)
    }

    @Test
    fun `百分比 100 非末条触发双口径冲突以章号为准`() {
        // 红点：冲突时改判到百分比建议条，当前条与留痕下标断言会红。
        val result = located(threeLayer(), chapterIndex = 0, percent = 100.0)
        assertEquals(0, result.currentIndex)
        val mismatch = result.conflicts.filterIsInstance<PositionConflict.PercentIndexMismatch>()
        assertEquals(1, mismatch.size)
        assertEquals(0, mismatch[0].chapterIndex)
        assertEquals(1, mismatch[0].percentSuggestedIndex)
    }

    @Test
    fun `负数百分比归一到 0 不留收尾建议`() {
        // 红点：负值被当成有效读数参与比例或建议跳条，比例与冲突断言会红。
        val result = located(threeLayer(), chapterIndex = 1, percent = -50.0)
        assertFalse(result.conflicts.any { it is PositionConflict.PercentIndexMismatch })
        assertEquals(1.0 / 3.0, result.progressRatio, 1e-9)
    }

    @Test
    fun `NaN 百分比落 PercentMissing 进度按下标口径`() {
        // 红点：NaN 被静默当 0 或抛异常，留痕类型与比例断言会红。
        val result = located(threeLayer(), chapterIndex = 1, percent = Double.NaN)
        val missing = result.conflicts.filterIsInstance<PositionConflict.PercentMissing>()
        assertEquals(1, missing.size)
        assertEquals(1.0 / 3.0, result.progressRatio, 1e-9)
    }

    @Test
    fun `重复起始位置留痕先出现条目为准`() {
        // 红点：重复位置被静默改名或后条覆盖先条，留痕条目断言会红。
        val items = listOf(
            item(id = "a", level = 0, start = 77L),
            item(id = "b", level = 0, start = 77L),
            item(id = "c", level = 0, start = 88L),
        )
        val result = located(items, chapterIndex = 0)
        val dup = result.conflicts.filterIsInstance<PositionConflict.DuplicateStartPosition>()
        assertEquals(1, dup.size)
        assertEquals("b", dup[0].id)
        assertEquals(77L, dup[0].startPosition)
    }

    @Test
    fun `十万条单层目录定位稳定祖先为空比例正确`() {
        // 红点：大表丢条、祖先链误回溯、比例算偏，条数与比例断言会红。
        val items = (0 until 100_000).map { item(id = "n$it", level = 0, start = it.toLong()) }
        val result = located(items, chapterIndex = 50_000)
        assertEquals(100_000, result.displays.size)
        assertEquals(emptyList<String>(), result.ancestorIds)
        assertEquals(50_000.0 / 100_000.0, result.progressRatio, 1e-9)
        assertEquals("n50000", result.currentId)
    }

    @Test
    fun `十层深目录祖先链逐级完整`() {
        // 红点：深链回溯断层、祖先条数少算，路径断言会红。
        val items = (0 until 10).map {
            val range = if (it == 9) IntRange.EMPTY else (it + 1)..(it + 1)
            item(id = "L$it", level = it, start = it.toLong(), childRange = range)
        }
        val result = located(items, chapterIndex = 9)
        assertEquals(9, result.ancestorIds.size)
        assertEquals((0..8).map { "L$it" }, result.ancestorIds)
    }

    @Test
    fun `已读态前序为已读当前为当前后序为未读`() {
        val items = listOf(
            item(id = "a", level = 0, start = 0L),
            item(id = "b", level = 0, start = 10L),
            item(id = "c", level = 0, start = 20L),
            item(id = "d", level = 0, start = 30L),
        )
        val result = located(items, chapterIndex = 2)
        assertEquals(ReadState.Read, result.displays[0].readState)
        assertEquals(ReadState.Read, result.displays[1].readState)
        assertEquals(ReadState.Current, result.displays[2].readState)
        assertEquals(ReadState.Unread, result.displays[3].readState)
    }

    @Test
    fun `带百分比进度比例等于下标加读数占比除以总数`() {
        // 红点：比例漏加读数占比或分母取错，数值断言会红。
        val items = listOf(
            item(id = "a", level = 0, start = 0L),
            item(id = "b", level = 0, start = 10L),
            item(id = "c", level = 0, start = 20L),
            item(id = "d", level = 0, start = 30L),
        )
        val result = located(items, chapterIndex = 1, percent = 50.0)
        assertEquals((1.0 + 0.5) / 4.0, result.progressRatio, 1e-9)
    }

    @Test
    fun `只有卷无章单层条目定位不崩祖先为空`() {
        // 红点：单层结构被当成缺子项报错，分支类型断言会红。
        val items = listOf(
            item(id = "v1", level = 0, start = 0L),
            item(id = "v2", level = 0, start = 100L),
        )
        val result = located(items, chapterIndex = 1)
        assertEquals(emptyList<String>(), result.ancestorIds)
        assertEquals(NodeState.Leaf, result.displays[0].state)
    }

    @Test
    fun `同输入两次裁决逐项一致确定性`() {
        // 红点：裁决依赖迭代序 / 可变状态漂移，两次结果不等断言会红。
        val first = located(threeLayer(), chapterIndex = 2, percent = 60.0)
        val second = located(threeLayer(), chapterIndex = 2, percent = 60.0)
        assertEquals(first.displays, second.displays)
        assertEquals(first.expansionIds, second.expansionIds)
        assertEquals(first.progressRatio, second.progressRatio, 1e-9)
        assertEquals(first.conflicts, second.conflicts)
    }

    @Test
    fun `自动展开关闭时祖先不进临时展开集合节点保持折叠`() {
        // 红点：开关失效仍自动展开祖先，临时态与节点态断言会红。
        val result = track(threeLayer(), chapterIndex = 2, autoExpand = false) as Located
        assertEquals(listOf("s1"), result.expansionIds)
        assertFalse(result.displays[0].temporarilyExpanded)
        assertEquals(NodeState.Folded, result.displays[0].state)
    }

    @Test
    fun `负层级返回 MalformedStructure`() {
        // 红点：负层级被静默按根级处理，分支类型断言会红。
        val items = listOf(item(id = "bad", level = -1, start = 0L))
        val result = track(items, chapterIndex = 0)
        assertTrue(result is MalformedStructure)
        val bad = result as MalformedStructure
        assertEquals(0, bad.index)
        assertEquals(-1, bad.level)
    }
}
