package io.legado.app.core.compute

import io.legado.app.core.compute.DualColumnResult.Detached
import io.legado.app.core.compute.DualColumnResult.InsufficientData
import io.legado.app.core.compute.DualColumnResult.Resynced
import io.legado.app.core.compute.DualColumnResult.Synced
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DualColumnSync] 双栏跨栏连续与对照阅读同步单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：左右栏等高、栏宽相等、左栏末尾落合法断句点、接力顺序为
 * 右栏底 → 下一摊左栏顶、越界停边界并带漂移量、几何 / 断点 / 章节数 / 有限性边界落
 * sealed 分支。每条用例标注「改坏哪条生产规则会让它红」。
 */
class DualColumnSyncTest {

    /** 夹具版心：宽 40 格、高 30 格，栏间分隔 2 格，栏内页边距 2 格，单倍行距。 */
    private val spec = DualColumnSpec(
        pageWidthCells = 40,
        pageHeightCells = 30,
        gutterCells = 2,
        innerMarginCells = 2,
        fontSizePx = 18f,
        lineSpacingRatio = 1f,
    )

    /** 夹具断句点：每 120 字一处句末，末点 1000。 */
    private val breaks = listOf(120, 240, 360, 480, 600, 720, 840, 960, 1000)

    /** 1000 字正文（等宽一字一格口径）。 */
    private val text = "文".repeat(1000)

    private fun syncedOf(result: DualColumnResult): Synced = result as Synced
    private fun resyncedOf(result: DualColumnResult): Resynced = result as Resynced
    private fun detachedOf(result: DualColumnResult): Detached = result as Detached
    private fun insufficientOf(result: DualColumnResult): InsufficientData =
        result as InsufficientData

    @Test
    fun `左右栏栏高一致`() {
        // 红点：栏高按栏分别扣减页边距或栏间分隔，左右 heightCells 不等断言会红。
        val result = syncedOf(DualColumnSync.allocateColumns(text, spec, breaks))
        val left = result.columns[0]
        val right = result.columns[1]
        assertEquals(left.heightCells, right.heightCells)
        assertTrue(left.heightCells > 0)
    }

    @Test
    fun `左右栏栏宽相等`() {
        // 红点：栏宽按内容长短分配或栏间分隔只扣一侧，左右 widthCells 不等断言会红。
        val result = syncedOf(DualColumnSync.allocateColumns(text, spec, breaks))
        val left = result.columns[0]
        val right = result.columns[1]
        assertEquals(left.widthCells, right.widthCells)
        assertTrue(left.widthCells > 0)
    }

    @Test
    fun `跨栏续行不断句`() {
        // 红点：左栏末尾按自然容量硬切到 442 而不落句末断点，left.endOffset 断言会红。
        val result = syncedOf(DualColumnSync.allocateColumns(text, spec, breaks))
        val left = result.columns[0]
        val right = result.columns[1]
        assertEquals(360, left.endOffset)
        assertEquals(360, right.startOffset)
        assertTrue(breaks.contains(left.endOffset))
    }

    @Test
    fun `右栏底接下一页左栏顶`() {
        // 红点：下一摊左栏起点没有接上一摊右栏底光标，接缝下标断言会红。
        val first = syncedOf(DualColumnSync.allocateColumns(text, spec, breaks))
        val second = syncedOf(
            DualColumnSync.allocateColumns(text, spec, breaks, startOffset = first.cursor),
        )
        assertEquals(first.columns[1].endOffset, first.cursor)
        assertEquals(first.cursor, second.columns[0].startOffset)
        // 本摊内接缝：右栏起点接左栏终点（右栏 start == 左栏 end），非左栏起点。
        assertEquals(second.columns[0].endOffset, second.columns[1].startOffset)
    }

    @Test
    fun `翻页接力连续且无重叠无空档`() {
        // 红点：相邻槽位首尾不相接（重叠或漏字），逐段接缝断言会红。
        val first = syncedOf(DualColumnSync.allocateColumns(text, spec, breaks))
        val second = syncedOf(
            DualColumnSync.allocateColumns(text, spec, breaks, startOffset = first.cursor),
        )
        val seam1 = first.columns[0].endOffset
        assertEquals(seam1, first.columns[1].startOffset)
        val seam2 = first.columns[1].endOffset
        assertEquals(seam2, second.columns[0].startOffset)
        val seam3 = second.columns[0].endOffset
        assertEquals(seam3, second.columns[1].startOffset)
        assertTrue(seam1 >= first.columns[0].startOffset)
        assertTrue(seam2 >= seam1)
        assertTrue(seam3 >= seam2)
    }

    @Test
    fun `对照模式两侧同容差内判同步`() {
        // 红点：容差口径按绝对章数而非百分比差，0.30 与 0.31 会被误判重对齐。
        val left = BookProgress(percent = 0.30f, chapterCount = 10, chapterIndex = 2)
        val right = BookProgress(percent = 0.31f, chapterCount = 10, chapterIndex = 3)
        val result = DualColumnSync.alignComparative(left, right)
        val synced = syncedOf(result)
        assertEquals(2, synced.cursor)
        assertEquals(0.30f, synced.columns[0].alignedPercent, 1e-6f)
        assertEquals(0.31f, synced.columns[1].alignedPercent, 1e-6f)
    }

    @Test
    fun `一侧百分比超界停在边界并标不同步量`() {
        // 红点：越界百分比被静默当合法值入账（1.5 直接参与漂移），夹取值与漂移断言会红。
        val left = BookProgress(percent = 1.5f, chapterCount = 10, chapterIndex = 12)
        val right = BookProgress(percent = 0.5f, chapterCount = 10, chapterIndex = 5)
        val result = DualColumnSync.alignComparative(left, right)
        val resynced = resyncedOf(result)
        assertEquals(1.0f, resynced.columns[0].alignedPercent, 1e-6f)
        assertEquals(9, resynced.columns[0].startOffset)
        assertEquals(0.5f, resynced.drift, 1e-6f)
        assertTrue(resynced.reason.contains("边界"))
    }

    @Test
    fun `栏高为 0 拒绝分配`() {
        // 红点：版心高 0 仍算出空栏槽位，结果类型或原因断言会红。
        val badSpec = spec.copy(pageHeightCells = 0)
        val result = DualColumnSync.allocateColumns(text, badSpec, breaks)
        val detached = detachedOf(result)
        assertTrue(detached.columns.isEmpty())
        assertTrue(detached.reason.contains("版心高"))
    }

    @Test
    fun `栏宽为 0 拒绝分配`() {
        // 红点：版心宽扣完页边距与栏间分隔后不足两栏，仍给出正宽栏位，结果类型断言会红。
        val badSpec = spec.copy(pageWidthCells = 6, innerMarginCells = 2, gutterCells = 2)
        val result = DualColumnSync.allocateColumns(text, badSpec, breaks)
        val detached = detachedOf(result)
        assertTrue(detached.columns.isEmpty())
        assertTrue(detached.reason.contains("栏宽"))
    }

    @Test
    fun `两书章节数为 0 判数据不足`() {
        // 红点：章节数 0 被默认成 1 章继续对齐，结果类型断言会红。
        val left = BookProgress(percent = 0.2f, chapterCount = 0, chapterIndex = 0)
        val right = BookProgress(percent = 0.2f, chapterCount = 10, chapterIndex = 2)
        val result = DualColumnSync.alignComparative(left, right)
        val insufficient = insufficientOf(result)
        assertTrue(insufficient.reason.contains("章节数"))
    }

    @Test
    fun `跨栏断句点越界判断裂`() {
        // 红点：断点超过正文长度仍被当作合法句末参与选栏尾，结果类型断言会红。
        val badBreaks = listOf(text.length + 2)
        val result = DualColumnSync.allocateColumns(text, spec, badBreaks)
        val detached = detachedOf(result)
        assertTrue(detached.columns.isEmpty())
        assertTrue(detached.reason.contains("断句点"))
    }

    @Test
    fun `同输入两次分配结果一致确定性`() {
        // 红点：分配引入随机 / 全局状态，两次同输入槽位下标或光标不一致断言会红。
        val first = DualColumnSync.allocateColumns(text, spec, breaks)
        val second = DualColumnSync.allocateColumns(text, spec, breaks)
        val a = syncedOf(first)
        val b = syncedOf(second)
        assertEquals(a.cursor, b.cursor)
        assertEquals(a.columns.size, b.columns.size)
        a.columns.forEachIndexed { index, slot ->
            assertEquals(slot.startOffset, b.columns[index].startOffset)
            assertEquals(slot.endOffset, b.columns[index].endOffset)
        }
    }

    @Test
    fun `接力光标沿翻页顺序单调不减`() {
        // 红点：回排 / 接力把光标回退到更早下标，光标序列单调性断言会红。
        val first = syncedOf(DualColumnSync.allocateColumns(text, spec, breaks))
        val second = syncedOf(
            DualColumnSync.allocateColumns(text, spec, breaks, startOffset = first.cursor),
        )
        assertTrue(second.cursor >= first.cursor)
        assertFalse(first.columns[1].endOffset < first.columns[0].endOffset)
    }

    @Test
    fun `对照漂移超容差判重对齐并记漂移量`() {
        // 红点：超容差两侧被强行拉到同一章，漂移量与结果类型断言会红。
        val left = BookProgress(percent = 0.2f, chapterCount = 10, chapterIndex = 1)
        val right = BookProgress(percent = 0.9f, chapterCount = 10, chapterIndex = 9)
        val result = DualColumnSync.alignComparative(left, right)
        val resynced = resyncedOf(result)
        assertEquals(0.7f, resynced.drift, 1e-6f)
        assertTrue(resynced.reason.contains("容差"))
    }

    @Test
    fun `栏间分隔与页边距先行扣除再平分栏宽`() {
        // 红点：栏宽平分前未扣页边距 / 栏间分隔，几何格数断言会红。
        // 口径：可用宽 = 40 - 2×2 = 36；单栏宽 = (36 - 2) / 2 = 17；栏高 = 30 - 2×2 = 26。
        val result = syncedOf(DualColumnSync.allocateColumns(text, spec, breaks))
        val left = result.columns[0]
        assertEquals(17, left.widthCells)
        assertEquals(26, left.heightCells)
    }
}
