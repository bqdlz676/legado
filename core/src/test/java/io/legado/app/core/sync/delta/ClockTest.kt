package io.legado.app.core.sync.delta

import io.legado.app.core.sync.delta.clock.ClockNote
import io.legado.app.core.sync.delta.clock.ClockResult
import io.legado.app.core.sync.delta.clock.ClockSide
import io.legado.app.core.sync.delta.clock.ConflictClock
import io.legado.app.core.sync.delta.clock.VersionRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ConflictClock] 冲突时钟裁决单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件口径：版本号高者胜、同号来源优先本地、落后侧标记需重拉、缺版本号兜底冲突、
 * 非法标识拒绝；每条用例标注「改坏哪条规则会让它红」。
 */
class ClockTest {

    /** 造一条双侧版本快照；默认同实体同版本，用例只覆盖需要区分的版本字段。 */
    private fun rec(
        local: Long? = 1L,
        remote: Long? = 1L,
        entityId: String = "b1",
    ) = VersionRecord(entityId, local, remote, 1000L, 1000L)

    /** 本地版本领先：本地胜，远端落后需重拉，记远端落后留痕。 */
    @Test
    fun localVersionHigher_localWins() {
        val r = ConflictClock.adjudicate(rec(2, 1))
        assertTrue(r is ClockResult.LocalWins)
        val w = r as ClockResult.LocalWins
        assertEquals(ClockSide.Local, w.winner)
        assertEquals(ClockSide.Remote, w.loser)
        assertTrue(w.loserNeedsPull)
        assertTrue(w.notes.contains(ClockNote.RemoteBehindNeedsPull))
        assertTrue(w.reason.isNotBlank())
        assertTrue(w.reason.contains("需重拉"))
    }

    /** 远端版本领先：远端胜，本地落后需重拉。 */
    @Test
    fun remoteVersionHigher_remoteWins() {
        val r = ConflictClock.adjudicate(rec(1, 2))
        assertTrue(r is ClockResult.RemoteWins)
        val w = r as ClockResult.RemoteWins
        assertEquals(ClockSide.Remote, w.winner)
        assertEquals(ClockSide.Local, w.loser)
        assertTrue(w.loserNeedsPull)
        assertTrue(w.notes.contains(ClockNote.LocalBehindNeedsPull))
    }

    /** 同号：来源优先本地胜，同号互不为落后，记同号兜底留痕。 */
    @Test
    fun sameVersion_localPriority() {
        val r = ConflictClock.adjudicate(rec(3, 3))
        assertTrue(r is ClockResult.SameVersionWins)
        val w = r as ClockResult.SameVersionWins
        assertEquals(ClockSide.Local, w.winner)
        assertTrue(w.notes.contains(ClockNote.SameVersionSourceTiebreak))
        assertTrue(w.reason.contains("不判落后"))
        assertFalse(r is ClockResult.MissingVersionConflict)
    }

    /** 本地版本号缺失：兜底冲突，原因与留痕均指向本地。 */
    @Test
    fun missingLocalVersion_conflict() {
        val r = ConflictClock.adjudicate(rec(null, 1))
        assertTrue(r is ClockResult.MissingVersionConflict)
        val c = r as ClockResult.MissingVersionConflict
        assertEquals(1, c.reasons.size)
        assertTrue(c.notes.contains(ClockNote.MissingLocalVersion))
        assertTrue(c.reasons[0].contains("本地"))
    }

    /** 远端版本号缺失：兜底冲突，留痕指向远端。 */
    @Test
    fun missingRemoteVersion_conflict() {
        val r = ConflictClock.adjudicate(rec(1, null))
        assertTrue(r is ClockResult.MissingVersionConflict)
        val c = r as ClockResult.MissingVersionConflict
        assertEquals(1, c.reasons.size)
        assertTrue(c.notes.contains(ClockNote.MissingRemoteVersion))
    }

    /** 双侧版本号均缺失：两条原因、两条留痕并存，不静默补 0。 */
    @Test
    fun bothMissingVersion_conflict() {
        val r = ConflictClock.adjudicate(rec(null, null))
        assertTrue(r is ClockResult.MissingVersionConflict)
        val c = r as ClockResult.MissingVersionConflict
        assertEquals(2, c.reasons.size)
        assertEquals(2, c.notes.size)
    }

    /** 实体标识空白：非法快照，拒绝裁决，理由非空。 */
    @Test
    fun blankEntity_invalid() {
        val r = ConflictClock.adjudicate(rec(entityId = " "))
        assertTrue(r is ClockResult.InvalidEntity)
        assertTrue((r as ClockResult.InvalidEntity).reason.isNotBlank())
    }
}
