package io.legado.app.core.host.drumheadweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * DrumheadWeightHost 单元测试：降序排序、两套权重切换、TopK 截断、
 * 非法入参剔除、平分兜底、幂等、空态统计、方案对照。JUnit4。
 */
class DrumheadWeightHostTest {

    private val host = DrumheadWeightHost()
    private val stats = DrumheadWeightStats()

    /** 降序：总分高的成员名次靠前。 */
    @Test
    fun rankDescendingByTotal() {
        val members = listOf(
            DrumheadWeightMember("a", 20, 0.2),
            DrumheadWeightMember("b", 90, 0.9),
            DrumheadWeightMember("c", 50, 0.5)
        )
        val r = host.rank(members, DrumheadWeightScheme.BEAT)
        assertTrue(r.ok)
        assertEquals("b", r.all.first().id)
        assertEquals(1, r.all.first().rank)
        assertEquals(3, r.all.size)
    }

    /** 拍数优先方案：高拍数低整齐的 A 压过高整齐低拍数的 B。 */
    @Test
    fun beatSchemeFavorsVolume() {
        val members = listOf(
            DrumheadWeightMember("A", 100, 0.2),
            DrumheadWeightMember("B", 20, 0.95)
        )
        val r = host.rank(members, DrumheadWeightScheme.BEAT)
        assertEquals("A", r.all.first().id)
    }

    /** 整齐优先方案：同一批人，B 反超 A。 */
    @Test
    fun syncSchemeFavorsPrecision() {
        val members = listOf(
            DrumheadWeightMember("A", 100, 0.2),
            DrumheadWeightMember("B", 20, 0.95)
        )
        val r = host.rank(members, DrumheadWeightScheme.SYNC)
        assertEquals("B", r.all.first().id)
    }

    /** TopK 截断：k=2 时 topK 两人，全量仍为三人。 */
    @Test
    fun topKTruncates() {
        val members = listOf(
            DrumheadWeightMember("a", 10, 0.2),
            DrumheadWeightMember("b", 20, 0.4),
            DrumheadWeightMember("c", 30, 0.6)
        )
        val r = host.rank(members, DrumheadWeightScheme.BEAT, 2)
        assertEquals(2, r.topK.size)
        assertEquals(3, r.all.size)
        assertEquals("c", r.topK.first().id)
    }

    /** 非法成员剔出排名并单列：负拍数、整齐度越界、空编号、NaN 整齐度。 */
    @Test
    fun invalidMembersExcludedAndRecorded() {
        val members = listOf(
            DrumheadWeightMember("ok", 30, 0.6),
            DrumheadWeightMember("neg", -5, 0.6),
            DrumheadWeightMember("over", 30, 1.5),
            DrumheadWeightMember("", 30, 0.6),
            DrumheadWeightMember("nan", 30, Double.NaN)
        )
        val r = host.rank(members, DrumheadWeightScheme.BEAT)
        assertEquals(1, r.all.size)
        assertEquals(4, r.invalidIds.size)
        assertTrue(r.invalidIds.contains("neg"))
    }

    /** 空队列：返回空结果对象，ok=false，不抛、不 null。 */
    @Test
    fun emptyCohortIsDetermined() {
        val r = host.rank(emptyList(), DrumheadWeightScheme.BEAT)
        assertFalse(r.ok)
        assertTrue(r.isEmpty)
        assertTrue(r.topK.isEmpty())
        assertTrue(r.invalidIds.isEmpty())
    }

    /** 全非法：无有效成员，ok=false，非法编号全部入账。 */
    @Test
    fun allInvalidReported() {
        val members = listOf(
            DrumheadWeightMember("x", -1, 0.0),
            DrumheadWeightMember("y", 10, 2.0)
        )
        val r = host.rank(members, DrumheadWeightScheme.SYNC)
        assertFalse(r.ok)
        assertTrue(r.all.isEmpty())
        assertEquals(2, r.invalidIds.size)
    }

    /** 平分兜底：总分相同时拍数高者靠前；拍数再同则编号升序。 */
    @Test
    fun tieBreakByBeatsThenId() {
        val members = listOf(
            DrumheadWeightMember("b", 10, 0.5),
            DrumheadWeightMember("a", 10, 0.5)
        )
        val r = host.rank(members, DrumheadWeightScheme.BEAT)
        assertEquals("a", r.all[0].id)
        assertEquals("b", r.all[1].id)
    }

    /** 幂等：同一名单同一方案连排两次，名次与总分逐项一致。 */
    @Test
    fun rankIdempotent() {
        val members = listOf(
            DrumheadWeightMember("a", 40, 0.7),
            DrumheadWeightMember("b", 60, 0.3)
        )
        val x = host.rank(members, DrumheadWeightScheme.BEAT)
        val y = host.rank(members, DrumheadWeightScheme.BEAT)
        assertEquals(x.all.map { it.id }, y.all.map { it.id })
        assertEquals(x.all.first().total, y.all.first().total, 1.0E-12)
    }

    /** 归一化：队内最高拍数的成员拍数部分等于方案拍数权重。 */
    @Test
    fun maxBeatsNormalizedToOne() {
        val members = listOf(
            DrumheadWeightMember("top", 80, 0.4),
            DrumheadWeightMember("low", 20, 0.4)
        )
        val r = host.rank(members, DrumheadWeightScheme.BEAT)
        val top = r.all.first { it.id == "top" }
        assertEquals(0.7, top.beatPart, 1.0E-12)
    }

    /** 贡献分解：拍数部分加整齐部分等于总分。 */
    @Test
    fun decompositionSumsToTotal() {
        val members = listOf(DrumheadWeightMember("m", 50, 0.8))
        val r = host.rank(members, DrumheadWeightScheme.SYNC)
        val row = r.all.first()
        assertEquals(row.total, row.beatPart + row.syncPart, 1.0E-12)
    }

    /** k 为负：TopK 清空，全量保留；k 超人数：截断到全量。 */
    @Test
    fun kClampedBothSides() {
        val members = listOf(
            DrumheadWeightMember("a", 10, 0.3),
            DrumheadWeightMember("b", 20, 0.5)
        )
        val neg = host.rank(members, DrumheadWeightScheme.BEAT, -3)
        assertTrue(neg.topK.isEmpty())
        val big = host.rank(members, DrumheadWeightScheme.BEAT, 99)
        assertEquals(2, big.topK.size)
    }

    /** 统计：领头人、分差、均分与拍数占比口径一致。 */
    @Test
    fun summarizeLeaderSpreadAverage() {
        val members = listOf(
            DrumheadWeightMember("a", 10, 0.2),
            DrumheadWeightMember("b", 40, 0.8)
        )
        val r = host.rank(members, DrumheadWeightScheme.BEAT)
        val s = stats.summarize(r)
        assertEquals(2, s.rankedCount)
        assertEquals("b", s.leaderId)
        assertTrue(s.spread >= 0.0)
        assertTrue(s.averageTotal in 0.0..1.0)
        assertTrue(s.beatShare in 0.0..1.0)
    }

    /** 空结果统计：全零确定对象。 */
    @Test
    fun emptySummaryZeroed() {
        val r = host.rank(emptyList(), DrumheadWeightScheme.BEAT)
        val s = stats.summarize(r)
        assertTrue(s.isEmpty)
        assertNull(s.leaderId)
        assertEquals(0.0, s.averageTotal, 1.0E-12)
    }

    /** 方案互切：返回两套结果，领头人可不同。 */
    @Test
    fun switchSchemeProducesBoth() {
        val members = listOf(
            DrumheadWeightMember("A", 100, 0.2),
            DrumheadWeightMember("B", 20, 0.95)
        )
        val both = host.switchScheme(members, DrumheadWeightScheme.BEAT, 2)
        assertEquals(2, both.size)
        assertEquals("A", both[DrumheadWeightScheme.BEAT]?.all?.first()?.id)
        assertEquals("B", both[DrumheadWeightScheme.SYNC]?.all?.first()?.id)
    }

    /** 方案对照：编号映射两套名次；上升人数可统计。 */
    @Test
    fun compareSchemesAndClimbers() {
        val members = listOf(
            DrumheadWeightMember("A", 100, 0.2),
            DrumheadWeightMember("B", 20, 0.95)
        )
        val beat = host.rank(members, DrumheadWeightScheme.BEAT)
        val sync = host.rank(members, DrumheadWeightScheme.SYNC)
        val table = stats.compareSchemes(beat, sync)
        assertEquals(2, table.size)
        assertTrue(stats.climbers(beat, sync) >= 1)
    }

    /** 按编号取回名次行；查无返回 null。 */
    @Test
    fun byIdLookup() {
        val members = listOf(DrumheadWeightMember("m", 30, 0.5))
        val r = host.rank(members, DrumheadWeightScheme.BEAT)
        assertEquals("m", host.byId(r, "m")?.id)
        assertNull(host.byId(r, "ghost"))
    }

    /** 方案名反查：未知名回落拍数优先，不返回 null。 */
    @Test
    fun schemeByNameFallback() {
        assertEquals(DrumheadWeightScheme.BEAT, DrumheadWeightScheme.byName(null))
        assertEquals(DrumheadWeightScheme.SYNC, DrumheadWeightScheme.byName("SYNC"))
        assertEquals(DrumheadWeightScheme.BEAT, DrumheadWeightScheme.byName("???"))
    }

    /** 贡献档位：拍数占比高低分别落档。 */
    @Test
    fun shareLabelBands() {
        assertEquals("整齐见长", stats.shareLabel(0.3))
        assertEquals("双项均衡", stats.shareLabel(0.5))
        assertEquals("拍数见长", stats.shareLabel(0.8))
    }

    @Test
    fun rankMapTopNamesAndRejectCodes() {
        val members = listOf(
            DrumheadWeightMember("a", 10, 0.2),
            DrumheadWeightMember("b", 40, 0.8)
        )
        val r = host.rank(members, DrumheadWeightScheme.BEAT)
        assertEquals(1, host.rankMap(r)["b"])
        assertEquals(listOf("b", "a"), host.topNames(r))
        assertEquals(DrumheadWeightInvalidReason.BLANK_ID, host.rejectReason(DrumheadWeightMember("", 30, 0.6)))
        assertEquals(DrumheadWeightInvalidReason.NEGATIVE_BEATS, host.rejectReason(DrumheadWeightMember("x", -1, 0.6)))
        assertEquals(DrumheadWeightInvalidReason.SYNC_NAN, host.rejectReason(DrumheadWeightMember("x", 30, Double.NaN)))
        assertEquals(DrumheadWeightInvalidReason.SYNC_OUT_OF_RANGE, host.rejectReason(DrumheadWeightMember("x", 30, 1.5)))
        assertNull(host.rejectReason(DrumheadWeightMember("ok", 30, 0.6)))
    }

    @Test
    fun weightsBalancedAndSliceTop() {
        assertTrue(host.weightsBalanced(DrumheadWeightScheme.BEAT))
        assertTrue(host.weightsBalanced(DrumheadWeightScheme.SYNC))
        val members = listOf(
            DrumheadWeightMember("a", 10, 0.2),
            DrumheadWeightMember("b", 40, 0.8)
        )
        val r = host.rank(members, DrumheadWeightScheme.BEAT)
        assertEquals(listOf("b"), stats.sliceTop(r, 1).map { it.id })
        assertTrue(stats.sliceTop(r, -2).isEmpty())
    }

    @Test
    fun averageSpreadPartsAndScoreBands() {
        val members = listOf(
            DrumheadWeightMember("a", 10, 0.2),
            DrumheadWeightMember("b", 40, 0.8)
        )
        val r = host.rank(members, DrumheadWeightScheme.BEAT)
        assertEquals(0.5875, stats.averageOf(r), 1e-9)
        assertEquals(0.705, stats.spreadOf(r), 1e-9)
        assertEquals(0.4375, stats.averageBeatPart(r), 1e-9)
        assertEquals(0.15, stats.averageSyncPart(r), 1e-9)
        assertEquals("跟随档", stats.scoreBand(0.1))
        assertEquals("中坚档", stats.scoreBand(0.5))
        assertEquals("领头档", stats.scoreBand(0.9))
    }
}
