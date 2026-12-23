package io.legado.app.core.sync.delta

import io.legado.app.core.sync.delta.changeset.ChangeKind
import io.legado.app.core.sync.delta.changeset.ChangeNote
import io.legado.app.core.sync.delta.changeset.ChangeSetMerger
import io.legado.app.core.sync.delta.changeset.ChangeSetMergeResult
import io.legado.app.core.sync.delta.changeset.ChangeSide
import io.legado.app.core.sync.delta.changeset.EntityChange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ChangeSetMerger] 变更集归并单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件口径：按实体聚合、同侧多变更折叠最终态、删除优先于修改、版本号高者胜、
 * 同号本地优先、单边采纳、非法标识拒绝、计数留痕；每条用例标注「改坏哪条规则会让它红」。
 */
class ChangeSetTest {

    /** 造一条变更：默认 Upsert / 本地 / 版本 1 / 时间戳 1000，用例只覆盖需要区分的字段。 */
    private fun chg(
        entityId: String,
        kind: ChangeKind = ChangeKind.Upsert,
        payload: String? = "v1",
        version: Long = 1L,
        side: ChangeSide = ChangeSide.Local,
        updatedAt: Long = 1000L,
    ) = EntityChange(entityId, kind, payload, version, side, updatedAt)

    /** 取 Merged 分支；非该态直接红，避免空断言。 */
    private fun merged(result: ChangeSetMergeResult): ChangeSetMergeResult.Merged {
        assertTrue(result is ChangeSetMergeResult.Merged)
        return result as ChangeSetMergeResult.Merged
    }

    /** 两侧均空：走 NoData，理由非空（改坏空数据分支会红）。 */
    @Test
    fun bothEmpty_noData() {
        val r = ChangeSetMerger.merge(emptyList(), emptyList())
        assertTrue(r is ChangeSetMergeResult.NoData)
        assertTrue((r as ChangeSetMergeResult.NoData).reason.isNotBlank())
    }

    /** 仅本地一条：单边采纳，侧别本地，记单边留痕。 */
    @Test
    fun singleLocal_adopted() {
        val r = merged(ChangeSetMerger.merge(listOf(chg("b1")), emptyList()))
        assertEquals(1, r.final.size)
        assertEquals(ChangeSide.Local, r.final[0].side)
        assertTrue(r.notes.contains(ChangeNote.SingleSideAdopted))
    }

    /** 仅远端一条：单边采纳，侧别远端。 */
    @Test
    fun singleRemote_adopted() {
        val r = merged(ChangeSetMerger.merge(emptyList(), listOf(chg("b1", side = ChangeSide.Remote))))
        assertEquals(1, r.final.size)
        assertEquals(ChangeSide.Remote, r.final[0].side)
        assertTrue(r.notes.contains(ChangeNote.SingleSideAdopted))
    }

    /** 同侧同实体两条：折叠为最终态一条，晚时间戳胜，折叠计数 1。 */
    @Test
    fun sameEntity_localMulti_folded() {
        val old = chg("b1", version = 1, updatedAt = 1000L)
        val new = chg("b1", version = 2, updatedAt = 2000L)
        val r = merged(ChangeSetMerger.merge(listOf(old, new), emptyList()))
        assertEquals(1, r.final.size)
        assertEquals(2L, r.final[0].version)
        assertEquals(1, r.stats.collapsedCount)
    }

    /** 本地删除优先于远端修改：最终态 Delete，载荷清空，删除计数 1。 */
    @Test
    fun localDelete_beatsRemoteUpsert() {
        val r = merged(
            ChangeSetMerger.merge(
                listOf(chg("b1", ChangeKind.Delete, null)),
                listOf(chg("b1", ChangeKind.Upsert, "x", side = ChangeSide.Remote)),
            ),
        )
        assertEquals(ChangeKind.Delete, r.final[0].kind)
        assertNull(r.final[0].payload)
        assertEquals(1, r.stats.deleteWinCount)
        assertTrue(r.notes.contains(ChangeNote.DeleteWinsOverUpsert))
    }

    /** 远端删除优先于本地修改：最终态 Delete。 */
    @Test
    fun remoteDelete_beatsLocalUpsert() {
        val r = merged(
            ChangeSetMerger.merge(
                listOf(chg("b1")),
                listOf(chg("b1", ChangeKind.Delete, null, side = ChangeSide.Remote)),
            ),
        )
        assertEquals(ChangeKind.Delete, r.final[0].kind)
        assertEquals(1, r.stats.deleteWinCount)
    }

    /** 双侧修改：版本号高者胜，本地版本 2 对远端 1。 */
    @Test
    fun higherVersion_wins() {
        val r = merged(
            ChangeSetMerger.merge(
                listOf(chg("b1", version = 2)),
                listOf(chg("b1", version = 1, side = ChangeSide.Remote)),
            ),
        )
        assertEquals(2L, r.final[0].version)
        assertEquals(ChangeSide.Local, r.final[0].side)
    }

    /** 双侧同版本：来源优先本地胜，记同号兜底留痕。 */
    @Test
    fun sameVersion_localPriority() {
        val r = merged(
            ChangeSetMerger.merge(
                listOf(chg("b1", version = 3)),
                listOf(chg("b1", version = 3, side = ChangeSide.Remote)),
            ),
        )
        assertEquals(ChangeSide.Local, r.final[0].side)
        assertTrue(r.notes.contains(ChangeNote.SameVersionTiebreak))
    }

    /** 计数口径：入并条数、最终实体数与输入一致。 */
    @Test
    fun stats_counts() {
        val local = listOf(chg("b1"), chg("b2"))
        val remote = listOf(chg("b1", side = ChangeSide.Remote))
        val r = merged(ChangeSetMerger.merge(local, remote))
        assertEquals(2, r.stats.localInputCount)
        assertEquals(1, r.stats.remoteInputCount)
        assertEquals(2, r.stats.finalEntityCount)
    }

    /** 空白实体标识：拒绝入并计入 rejectedCount，不产生空实体。 */
    @Test
    fun blankId_rejected() {
        val r = merged(
            ChangeSetMerger.merge(
                listOf(chg("  ")),
                listOf(chg("b1", side = ChangeSide.Remote)),
            ),
        )
        assertEquals(1, r.stats.rejectedCount)
        assertEquals(1, r.final.size)
    }

    /** 两个不同实体：全部保留，按 entityId 字典序排列。 */
    @Test
    fun twoDistinctEntities_bothKept() {
        val r = merged(ChangeSetMerger.merge(listOf(chg("b1"), chg("b2")), emptyList()))
        assertEquals(2, r.final.size)
        assertEquals("b1", r.final[0].entityId)
        assertEquals("b2", r.final[1].entityId)
    }

    /** 双侧均删除：最终态仍为删除，删除计数 1。 */
    @Test
    fun bothDelete_finalDelete() {
        val r = merged(
            ChangeSetMerger.merge(
                listOf(chg("b1", ChangeKind.Delete, null)),
                listOf(chg("b1", ChangeKind.Delete, null, side = ChangeSide.Remote)),
            ),
        )
        assertEquals(ChangeKind.Delete, r.final[0].kind)
        assertEquals(1, r.stats.deleteWinCount)
    }
}
