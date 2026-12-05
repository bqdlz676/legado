package io.legado.app.ui.webdav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SyncConflictJudger] 判定单测：每个 sealed 分支 ≥1 测，每类边界（零 / 负时刻、同时刻、
 * 容忍带内、三方缺失、删除-改动对峙、双方皆删）≥1 测。本类只断言判定结论与方向；不落盘、不触网络。
 */
class SyncConflictJudgerTest {

    private fun entry(exists: Boolean, at: Long) = SyncEndpoint(exists, at)

    private fun baseline(at: Long = 1_000L) = entry(true, at)

    @Test
    fun `both unchanged resolves up to date with no direction`() {
        val state = SyncConflictJudger.judge(
            local = entry(true, 1_000L),
            remote = entry(true, 1_000L),
            baseline = baseline(),
        )
        assertTrue(state is SyncConflictState.UpToDate)
        assertEquals(SyncMergeDirection.NONE, state.direction)
    }

    @Test
    fun `local newer than baseline pushes local to remote`() {
        // 相对基线时刻差须 > 容忍带 2000ms 才判分叉；等值 / 带内属同时刻（见边界用例）。
        val state = SyncConflictJudger.judge(
            local = entry(true, 4_000L),
            remote = entry(true, 1_000L),
            baseline = baseline(),
        )
        assertTrue(state is SyncConflictState.LocalModified)
        val out = state as SyncConflictState.LocalModified
        assertEquals(SyncMergeDirection.LOCAL_TO_REMOTE, out.direction)
        assertEquals(4_000L, out.localAt)
        assertEquals(1_000L, out.remoteAt)
    }

    @Test
    fun `remote newer than baseline pulls remote to local`() {
        val state = SyncConflictJudger.judge(
            local = entry(true, 1_000L),
            remote = entry(true, 4_000L),
            baseline = baseline(),
        )
        assertTrue(state is SyncConflictState.RemoteModified)
        val out = state as SyncConflictState.RemoteModified
        assertEquals(SyncMergeDirection.REMOTE_TO_LOCAL, out.direction)
        assertEquals(1_000L, out.localAt)
        assertEquals(4_000L, out.remoteAt)
    }

    @Test
    fun `both modified outside band enters manual both modified`() {
        val state = SyncConflictJudger.judge(
            local = entry(true, 5_000L),
            remote = entry(true, 9_000L),
            baseline = baseline(),
        )
        assertTrue(state is SyncConflictState.BothModified)
        val out = state as SyncConflictState.BothModified
        assertEquals(SyncMergeDirection.MANUAL, out.direction)
        assertEquals(4_000L, out.localRemoteGapMs)
        assertEquals(false, out.withinBand)
    }

    @Test
    fun `both modified within skew band stays manual without time tie break`() {
        val state = SyncConflictJudger.judge(
            local = entry(true, 5_000L),
            remote = entry(true, 5_500L),
            baseline = baseline(),
        )
        assertTrue(state is SyncConflictState.BothModified)
        val out = state as SyncConflictState.BothModified
        assertEquals(SyncMergeDirection.MANUAL, out.direction)
        assertEquals(500L, out.localRemoteGapMs)
        assertEquals(true, out.withinBand)
    }

    @Test
    fun `remote deleted while local kept pulls deletion to local`() {
        val state = SyncConflictJudger.judge(
            local = entry(true, 1_000L),
            remote = entry(false, 0L),
            baseline = baseline(),
        )
        assertTrue(state is SyncConflictState.RemoteDeletedLocalKept)
        val out = state as SyncConflictState.RemoteDeletedLocalKept
        assertEquals(SyncMergeDirection.REMOTE_TO_LOCAL, out.direction)
        assertEquals(1_000L, out.localAt)
    }

    @Test
    fun `local deleted while remote kept pushes deletion to remote`() {
        val state = SyncConflictJudger.judge(
            local = entry(false, 0L),
            remote = entry(true, 1_000L),
            baseline = baseline(),
        )
        assertTrue(state is SyncConflictState.LocalDeletedRemoteKept)
        val out = state as SyncConflictState.LocalDeletedRemoteKept
        assertEquals(SyncMergeDirection.LOCAL_TO_REMOTE, out.direction)
        assertEquals(1_000L, out.remoteAt)
    }

    @Test
    fun `remote deleted and local modified enters edit delete conflict`() {
        val state = SyncConflictJudger.judge(
            local = entry(true, 5_000L),
            remote = entry(false, 0L),
            baseline = baseline(),
        )
        assertTrue(state is SyncConflictState.EditDeleteConflict)
        val out = state as SyncConflictState.EditDeleteConflict
        assertEquals(SyncMergeDirection.MANUAL, out.direction)
        assertEquals(SyncRejectSide.REMOTE, out.deletedSide)
        assertEquals(SyncRejectSide.LOCAL, out.modifiedSide)
        assertEquals(5_000L, out.modifiedAt)
    }

    @Test
    fun `local deleted and remote modified enters edit delete conflict`() {
        val state = SyncConflictJudger.judge(
            local = entry(false, 0L),
            remote = entry(true, 5_000L),
            baseline = baseline(),
        )
        assertTrue(state is SyncConflictState.EditDeleteConflict)
        val out = state as SyncConflictState.EditDeleteConflict
        assertEquals(SyncRejectSide.LOCAL, out.deletedSide)
        assertEquals(SyncRejectSide.REMOTE, out.modifiedSide)
        assertEquals(5_000L, out.modifiedAt)
    }

    @Test
    fun `both deleted resolves no action`() {
        val state = SyncConflictJudger.judge(
            local = entry(false, 0L),
            remote = entry(false, 0L),
            baseline = baseline(),
        )
        assertTrue(state is SyncConflictState.BothDeleted)
        assertEquals(SyncMergeDirection.NONE, state.direction)
    }

    @Test
    fun `local zero timestamp rejected as invalid`() {
        val state = SyncConflictJudger.judge(
            local = entry(true, 0L),
            remote = entry(true, 1_000L),
            baseline = baseline(),
        )
        assertTrue(state is SyncConflictState.InvalidTimestamp)
        val out = state as SyncConflictState.InvalidTimestamp
        assertEquals(SyncRejectSide.LOCAL, out.side)
        assertEquals(0L, out.actual)
        assertEquals(SyncMergeDirection.NONE, out.direction)
    }

    @Test
    fun `remote negative timestamp rejected as invalid`() {
        val state = SyncConflictJudger.judge(
            local = entry(true, 1_000L),
            remote = entry(true, -5L),
            baseline = baseline(),
        )
        assertTrue(state is SyncConflictState.InvalidTimestamp)
        val out = state as SyncConflictState.InvalidTimestamp
        assertEquals(SyncRejectSide.REMOTE, out.side)
        assertEquals(-5L, out.actual)
    }

    @Test
    fun `baseline zero timestamp rejected as invalid`() {
        val state = SyncConflictJudger.judge(
            local = entry(true, 1_000L),
            remote = entry(true, 1_000L),
            baseline = entry(true, 0L),
        )
        assertTrue(state is SyncConflictState.InvalidTimestamp)
        val out = state as SyncConflictState.InvalidTimestamp
        assertEquals(SyncRejectSide.BASELINE, out.side)
        assertEquals(0L, out.actual)
    }

    @Test
    fun `missing baseline rejected without one way fallback`() {
        val state = SyncConflictJudger.judge(
            local = entry(true, 5_000L),
            remote = entry(false, 0L),
            baseline = entry(false, 0L),
        )
        assertTrue(state is SyncConflictState.MissingBaseline)
        assertEquals(SyncMergeDirection.NONE, state.direction)
    }

    @Test
    fun `timestamps within skew band count as unchanged`() {
        val state = SyncConflictJudger.judge(
            local = entry(true, 1_500L),
            remote = entry(true, 1_000L),
            baseline = baseline(),
        )
        assertTrue(state is SyncConflictState.UpToDate)
    }

    @Test
    fun `gap exactly at tolerance boundary counts as unchanged`() {
        val state = SyncConflictJudger.judge(
            local = entry(true, 3_000L),
            remote = entry(true, 1_000L),
            baseline = baseline(),
        )
        assertTrue(state is SyncConflictState.UpToDate)
    }

    @Test
    fun `gap one millisecond beyond band counts as diverged`() {
        val state = SyncConflictJudger.judge(
            local = entry(true, 3_001L),
            remote = entry(true, 1_000L),
            baseline = baseline(),
        )
        assertTrue(state is SyncConflictState.LocalModified)
    }

    @Test
    fun `identical timestamps on unchanged sides stay up to date`() {
        val state = SyncConflictJudger.judge(
            local = entry(true, 777L),
            remote = entry(true, 777L),
            baseline = entry(true, 777L),
        )
        assertTrue(state is SyncConflictState.UpToDate)
        val out = state as SyncConflictState.UpToDate
        assertEquals(777L, out.localAt)
        assertEquals(777L, out.remoteAt)
    }

    @Test
    fun `both modified records signed gap and outside band flag`() {
        val state = SyncConflictJudger.judge(
            local = entry(true, 4_000L),
            remote = entry(true, 7_000L),
            baseline = baseline(),
        )
        assertTrue(state is SyncConflictState.BothModified)
        val out = state as SyncConflictState.BothModified
        assertEquals(3_000L, out.localRemoteGapMs)
        assertEquals(false, out.withinBand)
    }

    @Test
    fun `injected tolerance narrows unchanged band`() {
        val state = SyncConflictJudger.judge(
            local = entry(true, 1_400L),
            remote = entry(true, 1_000L),
            baseline = baseline(),
            toleranceMs = 500L,
        )
        assertTrue(state is SyncConflictState.UpToDate)
    }

    @Test
    fun `absent side zero timestamp accepted as deletion mirror`() {
        val state = SyncConflictJudger.judge(
            local = entry(false, 0L),
            remote = entry(true, 1_000L),
            baseline = baseline(),
        )
        assertTrue(state is SyncConflictState.LocalDeletedRemoteKept)
    }

    @Test
    fun `remote rolled back beyond band pulls remote to local`() {
        val state = SyncConflictJudger.judge(
            local = entry(true, 3_000L),
            remote = entry(true, 999L),
            baseline = baseline(3_000L),
        )
        assertTrue(state is SyncConflictState.RemoteModified)
        assertEquals(SyncMergeDirection.REMOTE_TO_LOCAL, state.direction)
    }
}
