package io.legado.app.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ReaderRestorePlanner] 阅读进度恢复夹取与越界回退判定单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：主路径精确恢复；无记录缺省首章首字；章节索引负向夹首章、
 * 上越界夹末章；进度负向夹 0f、超 1 夹 1f；NaN / ±Inf 丢弃；章节总数 0 丢弃；结构
 * 变小致旧索引失效丢弃；六类边界各有封闭分支；纯函数同输入两次一致。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class ReaderRestorePlannerTest {

    private fun restored(verdict: ReaderRestoreVerdict): ReaderRestoreVerdict.Restored {
        assertTrue("应处于恢复落点：$verdict", verdict is ReaderRestoreVerdict.Restored)
        return verdict as ReaderRestoreVerdict.Restored
    }

    private fun discarded(verdict: ReaderRestoreVerdict): ReaderRestoreVerdict.Discarded {
        assertTrue("应处于旧进度丢弃：$verdict", verdict is ReaderRestoreVerdict.Discarded)
        return verdict as ReaderRestoreVerdict.Discarded
    }

    private fun fresh(verdict: ReaderRestoreVerdict): ReaderRestoreVerdict.OpenedFresh {
        assertTrue("应处于缺省开篇：$verdict", verdict is ReaderRestoreVerdict.OpenedFresh)
        return verdict as ReaderRestoreVerdict.OpenedFresh
    }

    private fun chapterClamp(report: RestoreClampReport): RestoreClampReport.Chapter {
        assertTrue("应为章节轴留痕：$report", report is RestoreClampReport.Chapter)
        return report as RestoreClampReport.Chapter
    }

    private fun progressClamp(report: RestoreClampReport): RestoreClampReport.Progress {
        assertTrue("应为进度轴留痕：$report", report is RestoreClampReport.Progress)
        return report as RestoreClampReport.Progress
    }

    // ─────────────────────────── 主路径 ───────────────────────────

    @Test
    fun `主路径精确恢复落点原样保留`() {
        // 红点：合法落点被误夹或改写，章节 / 进度 / 留痕列表断言会红。
        val verdict = ReaderRestorePlanner.planSaved(1, 0.5f, 3)
        val state = restored(verdict)

        assertEquals(1, state.chapterIndex)
        assertEquals(0.5f, state.chapterProgress, 1e-6f)
        assertTrue(state.clamps.isEmpty())
    }

    @Test
    fun `末章索引边界放行不夹章节`() {
        // 红点：末章索引被上界夹取误判越界，章节或留痕断言会红。
        val verdict = ReaderRestorePlanner.planSaved(2, 0.75f, 3)
        val state = restored(verdict)

        assertEquals(2, state.chapterIndex)
        assertTrue(state.clamps.none { it is RestoreClampReport.Chapter })
    }

    // ─────────────────────────── 无记录缺省开篇 ───────────────────────────

    @Test
    fun `无记录缺省恢复首章首字`() {
        // 红点：空记录被拒绝或落到非首章首字，类型 / 字段断言会红。
        val verdict = ReaderRestorePlanner.planMissingRecord(3)
        val state = fresh(verdict)

        assertEquals(0, state.chapterIndex)
        assertEquals(0f, state.chapterProgress, 1e-6f)
    }

    @Test
    fun `章节总数为零空记录丢弃`() {
        // 红点：空记录在空拓扑上被静默开篇，类型 / 边界码会红。
        val verdict = ReaderRestorePlanner.planMissingRecord(0)
        val state = discarded(verdict)

        assertEquals(RestoreBoundary.CHAPTER_COUNT_ZERO, state.boundary)
    }

    // ─────────────────────────── 章节索引夹取 ───────────────────────────

    @Test
    fun `章节索引为负夹到首章并留痕`() {
        // 红点：负索引被拒绝或放行，类型 / 章节落点 / 方向码会红。
        val verdict = ReaderRestorePlanner.planSaved(-2, 0.4f, 3)
        val state = restored(verdict)

        assertEquals(0, state.chapterIndex)
        assertEquals(0.4f, state.chapterProgress, 1e-6f)
        assertEquals(1, state.clamps.size)
        val clamp = chapterClamp(state.clamps[0])
        assertEquals(-2, clamp.rawIndex)
        assertEquals(0, clamp.clampedIndex)
        assertEquals(RestoreClampReason.CHAPTER_BELOW, clamp.reason)
    }

    @Test
    fun `章节索引越上界夹到末章并留痕`() {
        // 红点：上越界索引被拒绝或夹到首章，章节落点 / 方向码会红。
        val verdict = ReaderRestorePlanner.planSaved(5, 0.4f, 3)
        val state = restored(verdict)

        assertEquals(2, state.chapterIndex)
        val clamp = chapterClamp(state.clamps[0])
        assertEquals(5, clamp.rawIndex)
        assertEquals(2, clamp.clampedIndex)
        assertEquals(RestoreClampReason.CHAPTER_ABOVE, clamp.reason)
    }

    // ─────────────────────────── 进度区间夹取 ───────────────────────────

    @Test
    fun `进度为负夹到零并留痕`() {
        // 红点：负进度被拒绝或放行，进度落点 / 方向码会红。
        val verdict = ReaderRestorePlanner.planSaved(1, -0.3f, 3)
        val state = restored(verdict)

        assertEquals(0f, state.chapterProgress, 1e-6f)
        val clamp = progressClamp(state.clamps[0])
        assertEquals(-0.3f, clamp.rawProgress, 1e-6f)
        assertEquals(0f, clamp.clampedProgress, 1e-6f)
        assertEquals(RestoreClampReason.PROGRESS_BELOW, clamp.reason)
    }

    @Test
    fun `进度超一夹到一并留痕`() {
        // 红点：超 1 进度被拒绝或放行，进度落点 / 方向码会红。
        val verdict = ReaderRestorePlanner.planSaved(1, 1.4f, 3)
        val state = restored(verdict)

        assertEquals(1f, state.chapterProgress, 1e-6f)
        val clamp = progressClamp(state.clamps[0])
        assertEquals(1.4f, clamp.rawProgress, 1e-6f)
        assertEquals(1f, clamp.clampedProgress, 1e-6f)
        assertEquals(RestoreClampReason.PROGRESS_ABOVE, clamp.reason)
    }

    @Test
    fun `进度恰为零边界放行不夹`() {
        // 红点：下界临界值被误夹，留痕列表或方向码会红。
        val verdict = ReaderRestorePlanner.planSaved(1, 0f, 3)
        val state = restored(verdict)

        assertEquals(0f, state.chapterProgress, 1e-6f)
        assertTrue(state.clamps.none { it is RestoreClampReport.Progress })
    }

    @Test
    fun `进度恰为一边界放行不夹`() {
        // 红点：上界临界值被误夹，留痕列表或方向码会红。
        val verdict = ReaderRestorePlanner.planSaved(1, 1f, 3)
        val state = restored(verdict)

        assertEquals(1f, state.chapterProgress, 1e-6f)
        assertTrue(state.clamps.none { it is RestoreClampReport.Progress })
    }

    @Test
    fun `负索引与负进度双轴夹取各留一条痕`() {
        // 红点：任一轴夹取被吞掉，留痕条数 / 轴别断言会红。
        val verdict = ReaderRestorePlanner.planSaved(-1, -0.2f, 3)
        val state = restored(verdict)

        assertEquals(0, state.chapterIndex)
        assertEquals(0f, state.chapterProgress, 1e-6f)
        assertEquals(2, state.clamps.size)
        assertTrue(state.clamps[0] is RestoreClampReport.Chapter)
        assertTrue(state.clamps[1] is RestoreClampReport.Progress)
    }

    // ─────────────────────────── 丢弃分支 ───────────────────────────

    @Test
    fun `章节总数为零已存记录丢弃`() {
        // 红点：空拓扑上的记录被静默夹取落点，类型 / 边界码会红。
        val verdict = ReaderRestorePlanner.planSaved(0, 0.5f, 0)
        val state = discarded(verdict)

        assertEquals(RestoreBoundary.CHAPTER_COUNT_ZERO, state.boundary)
    }

    @Test
    fun `进度为非数丢弃`() {
        // 红点：NaN 被当 0 受理，类型 / 边界码会红。
        val verdict = ReaderRestorePlanner.planSaved(0, Float.NaN, 3)
        val state = discarded(verdict)

        assertEquals(RestoreBoundary.PROGRESS_NOT_FINITE, state.boundary)
    }

    @Test
    fun `进度为正无穷丢弃`() {
        // 红点：正无穷被上界夹取受理，类型 / 边界码会红。
        val verdict = ReaderRestorePlanner.planSaved(0, Float.POSITIVE_INFINITY, 3)
        val state = discarded(verdict)

        assertEquals(RestoreBoundary.PROGRESS_NOT_FINITE, state.boundary)
    }

    @Test
    fun `进度为负无穷丢弃`() {
        // 红点：负无穷被下界夹取受理，类型 / 边界码会红。
        val verdict = ReaderRestorePlanner.planSaved(0, Float.NEGATIVE_INFINITY, 3)
        val state = discarded(verdict)

        assertEquals(RestoreBoundary.PROGRESS_NOT_FINITE, state.boundary)
    }

    @Test
    fun `结构变小旧索引失效丢弃旧进度`() {
        // 红点：缩章失效索引被末章兜底受理，类型 / 边界码会红。
        val verdict = ReaderRestorePlanner.planAfterTopologyChange(
            oldChapterIndex = 4,
            oldChapterProgress = 0.6f,
            oldChapterCount = 6,
            newChapterCount = 3,
        )
        val state = discarded(verdict)

        assertEquals(RestoreBoundary.STRUCTURE_SHRUNK, state.boundary)
    }

    @Test
    fun `结构变小但旧索引仍有效转交主路径`() {
        // 红点：未失效旧进度被误丢弃，类型 / 落点断言会红。
        val verdict = ReaderRestorePlanner.planAfterTopologyChange(
            oldChapterIndex = 1,
            oldChapterProgress = 0.6f,
            oldChapterCount = 6,
            newChapterCount = 3,
        )
        val state = restored(verdict)

        assertEquals(1, state.chapterIndex)
        assertEquals(0.6f, state.chapterProgress, 1e-6f)
    }

    @Test
    fun `旧拓扑章节数缺失丢弃`() {
        // 红点：旧拓扑缺失被按主路径受理，类型 / 边界码会红。
        val verdict = ReaderRestorePlanner.planAfterTopologyChange(
            oldChapterIndex = 1,
            oldChapterProgress = 0.5f,
            oldChapterCount = 0,
            newChapterCount = 3,
        )
        val state = discarded(verdict)

        assertEquals(RestoreBoundary.STRUCTURE_SHRUNK, state.boundary)
    }

    @Test
    fun `结构变更新章节数为零丢弃`() {
        // 红点：新空拓扑被开篇兜底，类型 / 边界码会红。
        val verdict = ReaderRestorePlanner.planAfterTopologyChange(
            oldChapterIndex = 1,
            oldChapterProgress = 0.5f,
            oldChapterCount = 6,
            newChapterCount = 0,
        )
        val state = discarded(verdict)

        assertEquals(RestoreBoundary.CHAPTER_COUNT_ZERO, state.boundary)
    }

    @Test
    fun `旧索引越出旧拓扑也按结构失效丢弃`() {
        // 红点：旧记录自身坏索引被转交主路径夹末章，类型 / 边界码会红。
        val verdict = ReaderRestorePlanner.planAfterTopologyChange(
            oldChapterIndex = 7,
            oldChapterProgress = 0.5f,
            oldChapterCount = 6,
            newChapterCount = 3,
        )
        val state = discarded(verdict)

        assertEquals(RestoreBoundary.STRUCTURE_SHRUNK, state.boundary)
    }

    // ─────────────────────────── 留痕与确定性 ───────────────────────────

    @Test
    fun `丢弃态原样回传原始入参`() {
        // 红点：丢弃态改写原始入参，回源核对字段断言会红。
        val verdict = ReaderRestorePlanner.planSaved(-3, Float.NaN, 0)
        val state = discarded(verdict)

        assertEquals(-3, state.rawChapterIndex)
        assertTrue(state.rawProgress.isNaN())
    }

    @Test
    fun `同输入两次裁决逐字段一致`() {
        // 红点：裁决依赖可变态或 hash 序，两次结果不等会红。
        val first = ReaderRestorePlanner.planSaved(-1, 1.4f, 4)
        val second = ReaderRestorePlanner.planSaved(-1, 1.4f, 4)

        assertEquals(first, second)
    }

    @Test
    fun `记录对象入口与三元组入口结果一致`() {
        // 红点：记录对象入口漏字段或口径分叉，两结论不等会红。
        val record = ReaderRestoreRecord(2, 0.35f)
        val viaRecord = ReaderRestorePlanner.planSaved(record, 4)
        val viaTriple = ReaderRestorePlanner.planSaved(2, 0.35f, 4)

        assertEquals(viaRecord, viaTriple)
    }
}
