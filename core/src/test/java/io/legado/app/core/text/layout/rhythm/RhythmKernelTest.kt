package io.legado.app.core.text.layout.rhythm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 版面节奏内核单测：密度折算、卷首兜底、注图收紧、章末偏松、平滑拉平、三档系数、空输入兜底、统计记账逐类断言。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class RhythmKernelTest {

    private fun density(
        linesPerPage: Double,
        notesPerPage: Double,
        figuresPerPage: Double,
        charsPerLine: Double = 20.0,
    ) = Density(linesPerPage, notesPerPage, figuresPerPage, charsPerLine)

    /** ① 计数与页数折算：每页行数 / 注数 / 图数、每行字数逐项一致。 */
    @Test
    fun `density derives per page and per line ratios`() {
        val d = Density.of(lines = 100, notes = 20, figures = 5, chars = 2000, pages = 10)

        assertNotNull(d)
        assertEquals(10.0, d!!.linesPerPage, 1e-9)
        assertEquals(2.0, d.notesPerPage, 1e-9)
        assertEquals(0.5, d.figuresPerPage, 1e-9)
        assertEquals(20.0, d.charsPerLine, 1e-9)
    }

    /** ② 页数为 0 或负时返回 null，不做除法；行数为 0 时每行字数记 0.0。 */
    @Test
    fun `zero or negative pages return null without divide by zero`() {
        assertNull(Density.of(lines = 10, notes = 1, figures = 1, chars = 100, pages = 0))
        assertNull(Density.of(lines = 10, notes = 1, figures = 1, chars = 100, pages = -3))

        val noLines = Density.of(lines = 0, notes = 0, figures = 0, chars = 0, pages = 4)
        assertNotNull(noLines)
        assertEquals(0.0, noLines!!.charsPerLine, 1e-9)
    }

    /** ③ 卷首强制至少常：行数密度顶到密档，卷首也不落密档。 */
    @Test
    fun `volume open never lands on dense`() {
        val d = density(linesPerPage = 30.0, notesPerPage = 0.0, figuresPerPage = 0.0)

        val decision = RhythmPlanner.plan(d, Position.VOLUME_OPEN)

        assertFalse(decision.breathing == Breathing.DENSE)
        assertEquals("volume-open", decision.reason)
    }

    /** ④ 注密与图密同时达高位：紧一档并标 tightened；单项高不触发。 */
    @Test
    fun `high notes and figures tighten one tier and flag`() {
        val crowded = density(linesPerPage = 18.0, notesPerPage = 4.0, figuresPerPage = 2.0)
        val onlyNotes = density(linesPerPage = 18.0, notesPerPage = 4.0, figuresPerPage = 0.0)

        val crowdedDecision = RhythmPlanner.plan(crowded, Position.CHAPTER_MID)
        val onlyNotesDecision = RhythmPlanner.plan(onlyNotes, Position.CHAPTER_MID)

        assertTrue(crowdedDecision.tightened)
        assertEquals(Breathing.DENSE, crowdedDecision.breathing)
        assertFalse(onlyNotesDecision.tightened)
        assertEquals(Breathing.NORMAL, onlyNotesDecision.breathing)
    }

    /** ⑤ 章末疏于章中：同密度下章末档比章中松一档。 */
    @Test
    fun `chapter end looser than chapter mid`() {
        val d = density(linesPerPage = 18.0, notesPerPage = 0.0, figuresPerPage = 0.0)

        val mid = RhythmPlanner.plan(d, Position.CHAPTER_MID)
        val end = RhythmPlanner.plan(d, Position.CHAPTER_END)

        assertTrue(end.breathing.ordinal < mid.breathing.ordinal)
        assertEquals(Breathing.SPARSE, end.breathing)
        assertEquals(Breathing.NORMAL, mid.breathing)
    }

    /** ⑥ 平滑后相邻段三项倍数跳变均不超注入上限。 */
    @Test
    fun `after smoothing adjacent changes stay within cap`() {
        val raw = listOf(RhythmProfile.SPARSE_PROFILE, RhythmProfile.DENSE_PROFILE)

        val result = Smoothness.smooth(raw, cap = 0.10)

        for (i in 1 until result.profiles.size) {
            val gap = maxJump(result.profiles[i - 1], result.profiles[i])
            assertTrue(gap <= 0.10 + 1e-9)
        }
    }

    /** ⑦ 超限段被插值拉平并标 smoothed；首段不参与比较、不标。 */
    @Test
    fun `over limit segment is interpolated and marked smoothed`() {
        val raw = listOf(RhythmProfile.NORMAL_PROFILE, RhythmProfile.SPARSE_PROFILE)

        val result = Smoothness.smooth(raw, cap = 0.10)

        assertFalse(result.smoothed[0])
        assertTrue(result.smoothed[1])
        assertTrue(result.rawMaxJump > result.smoothedMaxJump)
    }

    /** ⑧ 未超限段原样保留：倍数与输入逐项相等，不标 smoothed。 */
    @Test
    fun `under limit segment keeps profile unchanged`() {
        val raw = listOf(RhythmProfile.NORMAL_PROFILE, RhythmProfile.NORMAL_PROFILE)

        val result = Smoothness.smooth(raw, cap = 0.10)

        assertFalse(result.smoothed[1])
        assertEquals(raw[1].lineGapScale, result.profiles[1].lineGapScale, 1e-9)
        assertEquals(raw[1].spaceBeforeScale, result.profiles[1].spaceBeforeScale, 1e-9)
        assertEquals(raw[1].marginScale, result.profiles[1].marginScale, 1e-9)
        assertEquals(0.0, result.rawMaxJump, 1e-9)
    }

    /** ⑨ 三档默认系数各自生效：疏 > 常 > 密，三项倍数同向递减。 */
    @Test
    fun `three tiers expose their own coefficient sets`() {
        val sparse = RhythmProfile.defaultsFor(Breathing.SPARSE)
        val normal = RhythmProfile.defaultsFor(Breathing.NORMAL)
        val dense = RhythmProfile.defaultsFor(Breathing.DENSE)

        assertTrue(sparse.lineGapScale > normal.lineGapScale && normal.lineGapScale > dense.lineGapScale)
        assertTrue(sparse.spaceBeforeScale > normal.spaceBeforeScale && normal.spaceBeforeScale > dense.spaceBeforeScale)
        assertTrue(sparse.marginScale > normal.marginScale && normal.marginScale > dense.marginScale)
        assertEquals(Breathing.SPARSE, sparse.breathing)
        assertEquals(Breathing.NORMAL, normal.breathing)
        assertEquals(Breathing.DENSE, dense.breathing)
    }

    /** ⑩ 空输入安全：空序列平滑出空结果零跳变；密度缺失落常档兜底；空统计快照归零。 */
    @Test
    fun `empty input stays safe`() {
        val smoothEmpty = Smoothness.smooth(emptyList(), cap = 0.10)
        assertTrue(smoothEmpty.profiles.isEmpty())
        assertTrue(smoothEmpty.smoothed.isEmpty())
        assertEquals(0.0, smoothEmpty.rawMaxJump, 1e-9)
        assertEquals(0.0, smoothEmpty.smoothedMaxJump, 1e-9)

        val fallback = RhythmPlanner.plan(null, Position.CHAPTER_MID)
        assertEquals(Breathing.NORMAL, fallback.breathing)
        assertFalse(fallback.tightened)
        assertEquals("empty", fallback.reason)

        val emptyStats = RhythmStats().snapshot()
        assertEquals(0, emptyStats.tightenedCount)
        assertEquals(0, emptyStats.smoothedCount)
        assertEquals(0.0, emptyStats.maxJump, 1e-9)
    }

    /** ⑪ 统计快照与录入序列逐项一致：各档页数、收紧次数、平滑次数、最大跳变。 */
    @Test
    fun `stats match recorded input`() {
        val stats = RhythmStats()
        val loose = RhythmPlanner.plan(density(10.0, 0.0, 0.0), Position.CHAPTER_MID)
        val crowded = RhythmPlanner.plan(density(18.0, 4.0, 2.0), Position.CHAPTER_MID)

        stats.record(loose)
        stats.record(crowded)
        stats.recordSmooth(smoothed = true, jump = 0.30)
        stats.recordSmooth(smoothed = false, jump = 0.10)

        val snap = stats.snapshot()
        assertEquals(1, snap.pageCount.getValue(Breathing.SPARSE))
        assertEquals(1, snap.pageCount.getValue(Breathing.DENSE))
        assertEquals(0, snap.pageCount.getValue(Breathing.NORMAL))
        assertEquals(1, snap.tightenedCount)
        assertEquals(1, snap.smoothedCount)
        assertEquals(0.30, snap.maxJump, 1e-9)
    }

    /** 附 1：卷首同时被注图收紧命中时，标记保留，档位仍回钳到常档不破底线。 */
    @Test
    fun `volume open tightened flag survives floor clamp`() {
        val d = density(linesPerPage = 30.0, notesPerPage = 5.0, figuresPerPage = 2.0)

        val decision = RhythmPlanner.plan(d, Position.VOLUME_OPEN)

        assertTrue(decision.tightened)
        assertFalse(decision.breathing == Breathing.DENSE)
        assertEquals(Breathing.NORMAL, decision.breathing)
    }

    /** 附 2：未超限段平滑后最大跳变等于原始跳变；超限段平滑后跳变被压到上限以内。 */
    @Test
    fun `smoothed max jump does not exceed cap`() {
        val raw = listOf(RhythmProfile.SPARSE_PROFILE, RhythmProfile.DENSE_PROFILE, RhythmProfile.NORMAL_PROFILE)

        val result = Smoothness.smooth(raw, cap = 0.15)

        assertTrue(result.smoothedMaxJump <= 0.15 + 1e-9)
        assertTrue(result.rawMaxJump >= result.smoothedMaxJump)
    }

    private fun maxJump(a: RhythmProfile, b: RhythmProfile): Double = maxOf(
        abs(a.lineGapScale - b.lineGapScale),
        abs(a.spaceBeforeScale - b.spaceBeforeScale),
        abs(a.marginScale - b.marginScale),
    )
}
