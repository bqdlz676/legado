package io.legado.app.core.a2.palettex2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * palettex2 三件（Model / Palettex2 / Palettex2Stats2）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：中位切分沿最宽轴对半出箱、质心通道平均；频次裁剪剔低频次再按
 * 频次降序取前 cap；最近色按 RGB 平方距离、平局取先出现；合并稳定去重、重复只留首次。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Palettex2Test {

    private val red = 0xFFFF0000.toInt()
    private val green = 0xFF00FF00.toInt()
    private val blue = 0xFF0000FF.toInt()
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val gray = 0xFF808080.toInt()

    // ── 正例 ──────────────────────────────────────────────

    /** 正例：红 / 蓝两簇各十像素，中位切分出两箱，质心分属两簇，PLAIN。 */
    @Test
    fun medianCutTwoClustersSplitIntoTwo() {
        val pixels = List(10) { red } + List(10) { blue }
        val out = Palettex2.medianCut(pixels, 2)
        assertEquals(2, out.actual)
        assertEquals(0, out.trimmed)
        assertEquals(Palettex2Mark2.PLAIN, out.mark)
        assertTrue(out.colors.contains(red))
        assertTrue(out.colors.contains(blue))
    }

    /** 正例：单色十二像素只出一个质心，即原色。 */
    @Test
    fun medianCutSingleBoxOneColor() {
        val out = Palettex2.medianCut(List(12) { red }, 1)
        assertEquals(1, out.actual)
        assertEquals(red, out.colors[0])
        assertEquals(Palettex2Mark2.PLAIN, out.mark)
    }

    /** 正例：频次裁剪剔掉低于下限的蓝色，前两名红 / 绿保留，裁剪 1 条。 */
    @Test
    fun trimKeepsTopFrequent() {
        val entries = listOf(FreqColor2(red, 100), FreqColor2(green, 50), FreqColor2(blue, 10))
        val out = Palettex2.trim(entries, minCount = 20, cap = 2)
        assertEquals(2, out.kept.size)
        assertEquals(red, out.kept[0].argb)
        assertEquals(green, out.kept[1].argb)
        assertEquals(1, out.trimmed)
        assertEquals(Palettex2Mark2.PLAIN, out.mark)
    }

    /** 正例：目标 0xFF909090 距中灰平方距离 16²×3=768，近于黑 62208、白 36963，命中标号 2。 */
    @Test
    fun nearestFindsClosest() {
        val n = Palettex2.nearest(0xFF909090.toInt(), listOf(black, white, gray))
        assertEquals(gray, n.argb)
        assertEquals(768, n.distance)
        assertEquals(2, n.index)
        assertEquals(Palettex2Mark2.PLAIN, n.mark)
    }

    /** 正例：两板合并稳定去重，绿重复一次被剔除，结果红 / 绿 / 蓝。 */
    @Test
    fun mergeUnionDedup() {
        val out = Palettex2.merge(listOf(red, green), listOf(green, blue))
        assertEquals(listOf(red, green, blue), out.colors)
        assertEquals(1, out.droppedDuplicates)
        assertEquals(Palettex2Mark2.PLAIN, out.mark)
    }

    // ── 边界 ──────────────────────────────────────────────

    /** 边界：像素数少于请求色数，按实有像素截断，标 CLAMPED，不补空色箱。 */
    @Test
    fun medianCutFewerPixelsThanRequested() {
        val out = Palettex2.medianCut(List(3) { red }, 8)
        assertEquals(3, out.actual)
        assertEquals(Palettex2Mark2.CLAMPED, out.mark)
    }

    /** 边界：频次恰等于下限的候选保留，低于下限的剔除；裁剪 1 条。 */
    @Test
    fun trimBoundaryCountEquality() {
        val entries = listOf(FreqColor2(red, 20), FreqColor2(green, 19))
        val out = Palettex2.trim(entries, minCount = 20, cap = 5)
        assertEquals(1, out.kept.size)
        assertEquals(red, out.kept[0].argb)
        assertEquals(1, out.trimmed)
        assertEquals(Palettex2Mark2.PLAIN, out.mark)
    }

    /** 边界：两候选同色平局，取先出现的标号 0，距离 0。 */
    @Test
    fun nearestTiebreakFirstIndex() {
        val n = Palettex2.nearest(gray, listOf(gray, gray))
        assertEquals(gray, n.argb)
        assertEquals(0, n.distance)
        assertEquals(0, n.index)
        assertEquals(Palettex2Mark2.PLAIN, n.mark)
    }

    /** 边界：一侧色板为空时合并即另一侧，无重复剔除。 */
    @Test
    fun mergeOneSideEmpty() {
        val out = Palettex2.merge(listOf(red), emptyList())
        assertEquals(listOf(red), out.colors)
        assertEquals(0, out.droppedDuplicates)
        assertEquals(Palettex2Mark2.PLAIN, out.mark)
    }

    /** 边界：出板 / 查找 / 合并三类回执进统计快照逐项对账；空基线全零。 */
    @Test
    fun statsRecorderSnapshotAccumulates() {
        val recorder = Palettex2Stats2Recorder()
        recorder.recordMedian(Palettex2.medianCut(List(10) { red } + List(10) { blue }, 2))
        recorder.recordNearest(Palettex2.nearest(gray, listOf(black, white, gray)))
        recorder.recordMerge(Palettex2.merge(listOf(red, green), listOf(green, blue)))
        val snap = recorder.snapshot()
        assertEquals(3, snap.rounds)
        assertEquals(1, snap.medianRounds)
        assertEquals(1, snap.nearestRounds)
        assertEquals(1, snap.mergeRounds)
        assertEquals(3, snap.plainCount)
        assertEquals(0, snap.invalidCount)
        // 出板 2 + 命中 1 + 合并 3 = 6。
        assertEquals(6, snap.keptColors)
        assertTrue(Palettex2Stats2.Empty.rounds == 0L && Palettex2Stats2.Empty.keptColors == 0L)
    }

    // ── 非法 ──────────────────────────────────────────────

    /** 非法：请求色数为 0 判 INVALID，回执空列表。 */
    @Test
    fun medianCutRequestedZero() {
        val out = Palettex2.medianCut(List(4) { red }, 0)
        assertTrue(out.colors.isEmpty())
        assertEquals(Palettex2Mark2.INVALID, out.mark)
    }

    /** 非法：请求色数为负同属退化口径，判 INVALID。 */
    @Test
    fun medianCutRequestedNegative() {
        val out = Palettex2.medianCut(List(4) { red }, -3)
        assertTrue(out.colors.isEmpty())
        assertEquals(Palettex2Mark2.INVALID, out.mark)
    }

    /** 非法：候选像素为空判 INVALID。 */
    @Test
    fun medianCutEmptyPixels() {
        val out = Palettex2.medianCut(emptyList(), 4)
        assertTrue(out.colors.isEmpty())
        assertEquals(Palettex2Mark2.INVALID, out.mark)
    }

    /** 非法：频次下限为负判 INVALID，保留为空，裁剪条数等于候选总数。 */
    @Test
    fun trimNegativeMinCount() {
        val entries = listOf(FreqColor2(red, 10), FreqColor2(green, 5))
        val out = Palettex2.trim(entries, minCount = -1, cap = 2)
        assertTrue(out.kept.isEmpty())
        assertEquals(2, out.trimmed)
        assertEquals(Palettex2Mark2.INVALID, out.mark)
    }

    /** 非法：容量 cap 非正判 INVALID。 */
    @Test
    fun trimNonPositiveCap() {
        val entries = listOf(FreqColor2(red, 10))
        val out = Palettex2.trim(entries, minCount = 0, cap = 0)
        assertTrue(out.kept.isEmpty())
        assertEquals(Palettex2Mark2.INVALID, out.mark)
    }
}
