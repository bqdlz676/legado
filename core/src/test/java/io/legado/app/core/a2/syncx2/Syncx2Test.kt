package io.legado.app.core.a2.syncx2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * syncx2 三包件（SyncItem / Merger / SyncStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：版本回退标 staleVersion 拒绝覆盖；时间戳大者胜，
 * 同戳标 tie 按设备序稳定选择；删除对修改标 deleteWins 留痕；冲突率按分歧条目计。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Syncx2Test {

    private fun local(version: Long = 2L, ts: Long = 1000L, deleted: Boolean = false, payload: String? = "A") =
        SyncItem("k", version, ts, deleted, payload)

    private fun remote(version: Long = 2L, ts: Long = 2000L, deleted: Boolean = false, payload: String? = "B") =
        SyncItem("k", version, ts, deleted, payload)

    /** 正常：远端时间戳更大，远端当选。 */
    @Test
    fun laterTimestampWinsRemote() {
        val result = Merger.merge(local(), remote(), localRank = 1, remoteRank = 2)
        assertEquals(MergeOutcome.REMOTE_WIN, result.outcome)
        assertEquals("B", result.winner.payload)
    }

    /** 正常：本地时间戳更大，本地当选。 */
    @Test
    fun laterTimestampWinsLocal() {
        val result = Merger.merge(local(ts = 2000L), remote(ts = 1000L), 1, 2)
        assertEquals(MergeOutcome.LOCAL_WIN, result.outcome)
        assertEquals("A", result.winner.payload)
    }

    /** 边界：时间戳相同标 tie，本地 rank 更小稳定当选本地。 */
    @Test
    fun tiePicksLowerRankLocal() {
        val result = Merger.merge(local(ts = 1000L), remote(ts = 1000L), localRank = 1, remoteRank = 2)
        assertTrue(result.tie)
        assertEquals(MergeOutcome.TIE, result.outcome)
        assertEquals("A", result.winner.payload)
    }

    /** 边界：时间戳相同标 tie，远端 rank 更小稳定当选远端。 */
    @Test
    fun tiePicksLowerRankRemote() {
        val result = Merger.merge(local(ts = 1000L), remote(ts = 1000L), localRank = 2, remoteRank = 1)
        assertTrue(result.tie)
        assertEquals("B", result.winner.payload)
    }

    /** 非法：远端版本回退判 staleVersion，拒绝覆盖本地，本地条目留任。 */
    @Test
    fun staleVersionRejectsOverwrite() {
        val result = Merger.merge(local(version = 2L), remote(version = 1L), 1, 1)
        assertTrue(result.staleVersion)
        assertEquals(MergeOutcome.STALE_VERSION, result.outcome)
        assertEquals("A", result.winner.payload)
    }

    /** 边界：本地删除对远端修改，删除胜，墓碑留任。 */
    @Test
    fun localDeleteWinsOverModify() {
        val result = Merger.merge(local(deleted = true, payload = null), remote(), 1, 1)
        assertTrue(result.deleteWins)
        assertEquals(MergeOutcome.DELETE_WINS, result.outcome)
        assertTrue(result.winner.deleted)
    }

    /** 边界：远端删除对本地修改，删除胜，远端墓碑留任。 */
    @Test
    fun remoteDeleteWinsOverModify() {
        val result = Merger.merge(local(), remote(deleted = true, payload = null), 1, 1)
        assertTrue(result.deleteWins)
        assertTrue(result.winner.deleted)
    }

    /** 统计：staleVersion 裁决在累加器记一笔。 */
    @Test
    fun recorderCountsStaleVersion() {
        val recorder = SyncStatsRecorder()
        val result = Merger.merge(local(version = 2L), remote(version = 1L), 1, 1)
        recorder.record(local(version = 2L), remote(version = 1L), result)
        assertEquals(1L, recorder.snapshot().staleVersion)
    }

    /** 统计：tie 裁决在累加器记一笔。 */
    @Test
    fun recorderCountsTie() {
        val recorder = SyncStatsRecorder()
        val result = Merger.merge(local(ts = 1000L), remote(ts = 1000L), 1, 2)
        recorder.record(local(ts = 1000L), remote(ts = 1000L), result)
        assertEquals(1L, recorder.snapshot().tie)
    }

    /** 统计：deleteWins 裁决在累加器记一笔。 */
    @Test
    fun recorderCountsDeleteWins() {
        val recorder = SyncStatsRecorder()
        val result = Merger.merge(local(deleted = true, payload = null), remote(), 1, 1)
        recorder.record(local(deleted = true, payload = null), remote(), result)
        assertEquals(1L, recorder.snapshot().deleteWins)
    }

    /** 统计：实质分歧计入冲突，两条全同不计冲突；冲突率 = 分歧 / 条目。 */
    @Test
    fun conflictRatioCountsDivergenceOnly() {
        val recorder = SyncStatsRecorder()
        val clean = Merger.merge(local(), local(), 1, 2)
        recorder.record(local(), local(), clean) // 全同一对，不计冲突
        val diverged = Merger.merge(local(), remote(), 1, 2)
        recorder.record(local(), remote(), diverged)
        val stats = recorder.snapshot()
        assertEquals(2L, stats.items)
        assertEquals(1L, stats.conflicts)
        assertEquals(0.5, stats.conflictRatio, 1e-9)
    }

    /** 统计：空基线归零，冲突率不除零。 */
    @Test
    fun emptyStatsAreZeroed() {
        val stats = SyncStats.Empty
        assertEquals(0L, stats.items)
        assertEquals(0.0, stats.conflictRatio, 1e-9)
    }

    /** 边界：设备序排位相同时本地确定性当选，平局结果可复现。 */
    @Test
    fun equalRankPicksLocalDeterministically() {
        val result = Merger.merge(local(ts = 1000L), remote(ts = 1000L), localRank = 1, remoteRank = 1)
        assertTrue(result.tie)
        assertEquals("A", result.winner.payload)
    }

    /** 判否：全同两条不标 stale、不标删除胜；同戳走 tie 兜底但本地确定性当选。 */
    @Test
    fun identicalItemsAreClean() {
        val a = local()
        val b = local()
        val result = Merger.merge(a, b, 1, 1)
        assertFalse(result.staleVersion)
        assertFalse(result.deleteWins)
        assertEquals("A", result.winner.payload)
    }
}
