package io.legado.app.core.backup.restore.conflict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * conflict 包单测：四类冲突判定、同刻来源优先级、字段级合并清单、说明非空指明胜出侧。
 *
 * 纯 JVM，只用 org.junit；每条用例标注「改坏哪条生产规则会让它红」。
 */
class ConflictMergeTest {

    // —— 四类冲突判定 ——

    @Test
    fun `两侧在场仅本地更新判 LOCAL_UPDATED`() {
        val kind = classifyConflict(
            SideState(present = true, changed = true, atMs = 10),
            SideState(present = true, changed = false, atMs = 5),
        )
        assertEquals(ConflictKind.LOCAL_UPDATED, kind)
    }

    @Test
    fun `两侧在场仅远端更新判 REMOTE_UPDATED`() {
        val kind = classifyConflict(
            SideState(present = true, changed = false, atMs = 5),
            SideState(present = true, changed = true, atMs = 10),
        )
        assertEquals(ConflictKind.REMOTE_UPDATED, kind)
    }

    @Test
    fun `两侧都更新判 BOTH_UPDATED`() {
        val kind = classifyConflict(
            SideState(present = true, changed = true, atMs = 10),
            SideState(present = true, changed = true, atMs = 20),
        )
        assertEquals(ConflictKind.BOTH_UPDATED, kind)
    }

    @Test
    fun `任一侧缺失判 ONE_SIDE_MISSING`() {
        assertEquals(
            ConflictKind.ONE_SIDE_MISSING,
            classifyConflict(SideState.ABSENT, SideState(present = true, changed = true, atMs = 1)),
        )
        assertEquals(
            ConflictKind.ONE_SIDE_MISSING,
            classifyConflict(SideState(present = true, changed = true, atMs = 1), SideState.ABSENT),
        )
    }

    // —— 挑选：时间 / 来源 / 名字三级兜底 ——

    @Test
    fun `较新者胜本地更新`() {
        val winner = ConflictPick.winner(
            PickCandidate("books", PickSource.LOCAL, 20L),
            PickCandidate("books", PickSource.REMOTE, 10L),
        )
        assertEquals(PickSource.LOCAL, winner.source)
    }

    @Test
    fun `较新者胜远端更新`() {
        val winner = ConflictPick.winner(
            PickCandidate("books", PickSource.LOCAL, 10L),
            PickCandidate("books", PickSource.REMOTE, 30L),
        )
        assertEquals(PickSource.REMOTE, winner.source)
    }

    @Test
    fun `同刻按来源优先级本地压远端`() {
        val winner = ConflictPick.winner(
            PickCandidate("books", PickSource.LOCAL, 15L),
            PickCandidate("books", PickSource.REMOTE, 15L),
        )
        assertEquals(PickSource.LOCAL, winner.source)
        assertEquals(PickSource.REMOTE, ConflictPick.loser(
            PickCandidate("books", PickSource.LOCAL, 15L),
            PickCandidate("books", PickSource.REMOTE, 15L),
        ).source)
    }

    // —— 字段级合并 ——

    @Test
    fun `单边在场字段直接取在场侧不计冲突`() {
        val result = ConflictMerge.merge(
            mapOf(
                "localOnly" to FieldValue(local = "l", remote = null, localAtMs = 1, remoteAtMs = 0),
                "remoteOnly" to FieldValue(local = null, remote = "r", localAtMs = 0, remoteAtMs = 2),
            ),
        )
        assertEquals("l", result.merged["localOnly"])
        assertEquals("r", result.merged["remoteOnly"])
        assertTrue(result.conflicts.isEmpty())
        assertEquals(0, result.conflictCount())
    }

    @Test
    fun `两侧等值不构成冲突直接取本地`() {
        val result = ConflictMerge.merge(
            mapOf("same" to FieldValue(local = "v", remote = "v", localAtMs = 1, remoteAtMs = 2)),
        )
        assertEquals("v", result.merged["same"])
        assertTrue(result.conflicts.isEmpty())
    }

    @Test
    fun `双边分歧字段按裁决取值并记入冲突清单`() {
        val result = ConflictMerge.merge(
            mapOf(
                "progress" to FieldValue(local = "offline", remote = "online", localAtMs = 10, remoteAtMs = 20),
            ),
        )
        assertEquals("online", result.merged["progress"])
        assertEquals(listOf("progress"), result.conflicts)
        assertEquals(PickSource.REMOTE, result.winnerByField["progress"])
    }

    // —— 说明短句 ——

    @Test
    fun `说明恒非空并指明胜出侧`() {
        val note = ConflictNote.forField("books", "进度", PickSource.LOCAL, ConflictKind.BOTH_UPDATED)
        assertFalse(note.isBlank())
        assertTrue(note.contains("本地"))
        assertTrue(note.contains("books"))
    }

    @Test
    fun `实体字段空白落兜底词说明仍非空`() {
        val note = ConflictNote.forField("", "", PickSource.REMOTE, ConflictKind.ONE_SIDE_MISSING)
        assertFalse(note.isBlank())
        assertTrue(note.contains("远端"))
    }
}
