package io.legado.app.core.index

import io.legado.app.core.index.BodyIndexPlanner.BodyChapter
import io.legado.app.core.index.BodyIndexPlanner.BodyIndexVerdict
import io.legado.app.core.index.BodyIndexPlanner.ChapterChangeSet
import io.legado.app.core.index.BodyIndexPlanner.IndexPlan
import io.legado.app.core.index.BodyIndexPlanner.IndexSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BodyIndexPlanner] 正文索引分片构建与增量裁决纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：二字组词元、章内绝对偏移、不跨章成片、单章超限多片、
 * 增量失效集、删除章失效、全量重建阈值、各非法输入走对应 sealed 分支、同输入确定性一致。
 */
class BodyIndexPlannerTest {

    private fun chapter(ch: Int, text: String) = BodyChapter(chapter = ch, text = text)

    private fun changes(
        added: Set<Int> = emptySet(),
        modified: Set<Int> = emptySet(),
        deleted: Set<Int> = emptySet(),
    ) = ChapterChangeSet(added = added, modified = modified, deleted = deleted)

    private fun snapshot(vararg shards: Pair<String, Int>, covered: Set<Int>): IndexSnapshot =
        IndexSnapshot(
            shards = shards.map { BodyIndexPlanner.SnapshotShard(it.first, it.second) },
            coveredChapters = covered,
        )

    private fun planOfNormal(v: BodyIndexVerdict): IndexPlan = when (v) {
        is BodyIndexVerdict.Normal -> v.plan
        else -> error("预期 Normal，实际 $v")
    }

    @Test
    fun `首建单章出一片 词元为相邻二字组`() {
        val plan = planOfNormal(
            BodyIndexPlanner.plan(listOf(chapter(0, "春秋左传")), 4096, null, changes()),
        )
        assertEquals(1, plan.newShards.size)
        val entries = plan.newShards[0].entries
        assertEquals(3, entries.size)
        assertEquals("春秋", entries[0].token)
        assertEquals("秋左", entries[1].token)
        assertEquals("左传", entries[2].token)
    }

    @Test
    fun `首建两章各成一片 片归属章号不混`() {
        val plan = planOfNormal(
            BodyIndexPlanner.plan(
                listOf(chapter(0, "春秋"), chapter(1, "史记")), 4096, null, changes(),
            ),
        )
        assertEquals(2, plan.newShards.size)
        assertEquals(0, plan.newShards[0].chapter)
        assertEquals(1, plan.newShards[1].chapter)
        assertTrue(plan.newShards.all { it.id.startsWith("ch${it.chapter}-s") })
    }

    @Test
    fun `标点剔除后偏移回算章内原始绝对位置`() {
        val plan = planOfNormal(
            BodyIndexPlanner.plan(listOf(chapter(0, "春，夏，秋")), 4096, null, changes()),
        )
        val entries = plan.newShards[0].entries
        assertEquals(2, entries.size)
        assertEquals("春夏", entries[0].token)
        assertEquals(0, entries[0].offset)
        assertEquals("夏秋", entries[1].token)
        assertEquals(2, entries[1].offset)
    }

    @Test
    fun `全角字母归半角并折叠小写`() {
        val plan = planOfNormal(
            BodyIndexPlanner.plan(listOf(chapter(0, "ＡＢ")), 4096, null, changes()),
        )
        assertEquals("ab", plan.newShards[0].entries[0].token)
    }

    @Test
    fun `全角空格与 CRLF 一并剔除`() {
        val plan = planOfNormal(
            BodyIndexPlanner.plan(listOf(chapter(0, "春\r\n　秋")), 4096, null, changes()),
        )
        assertEquals(1, plan.newShards[0].entryCount)
        assertEquals("春秋", plan.newShards[0].entries[0].token)
    }

    @Test
    fun `生僻字保留入词`() {
        val plan = planOfNormal(
            BodyIndexPlanner.plan(listOf(chapter(0, "龘春")), 4096, null, changes()),
        )
        assertEquals("龘春", plan.newShards[0].entries[0].token)
    }

    @Test
    fun `含 emoji 正文不崩 照常出片`() {
        val plan = planOfNormal(
            BodyIndexPlanner.plan(listOf(chapter(0, "春😀秋")), 4096, null, changes()),
        )
        assertTrue(plan.newShards.isNotEmpty())
        assertTrue(plan.newShards[0].entries.all { it.offset >= 0 })
    }

    @Test
    fun `单字章退回单字词元`() {
        val plan = planOfNormal(
            BodyIndexPlanner.plan(listOf(chapter(0, "春")), 4096, null, changes()),
        )
        assertEquals(1, plan.newShards[0].entryCount)
        assertEquals("春", plan.newShards[0].entries[0].token)
    }

    @Test
    fun `纯标点空文本章不出空片`() {
        val plan = planOfNormal(
            BodyIndexPlanner.plan(listOf(chapter(0, "，。！？\r\n")), 4096, null, changes()),
        )
        assertTrue(plan.newShards.isEmpty())
    }

    @Test
    fun `单章超片上限切成多片 偏移仍在章内`() {
        val text = "春秋".repeat(20)
        val plan = planOfNormal(
            BodyIndexPlanner.plan(listOf(chapter(0, text)), 4, null, changes()),
        )
        assertTrue(plan.newShards.size >= 2)
        assertTrue(plan.newShards.all { it.chapter == 0 })
        val maxOffset = plan.newShards.flatMap { it.entries }.maxOf { it.offset }
        assertTrue(maxOffset < text.length)
    }

    @Test
    fun `片大小上限为 0 不可受理`() {
        val verdict = BodyIndexPlanner.plan(
            listOf(chapter(0, "春秋")), 0, null, changes(),
        )
        assertTrue(verdict is BodyIndexVerdict.Unacceptable)
    }

    @Test
    fun `空书落数据不足`() {
        val verdict = BodyIndexPlanner.plan(emptyList(), 4096, null, changes())
        assertTrue(verdict is BodyIndexVerdict.InsufficientData)
    }

    @Test
    fun `增量新增章只建新片 旧片全部存活`() {
        val snap = snapshot("ch0-s0" to 0, covered = setOf(0))
        val plan = planOfNormal(
            BodyIndexPlanner.plan(
                listOf(chapter(0, "春秋"), chapter(1, "史记")), 4096, snap,
                changes(added = setOf(1)),
            ),
        )
        assertEquals(1, plan.newShards.size)
        assertEquals(1, plan.newShards[0].chapter)
        assertTrue(plan.invalidatedShardIds.isEmpty())
        assertEquals(setOf("ch0-s0"), plan.survivingShardIds)
        assertEquals(2, plan.totalShardCount)
    }

    @Test
    fun `增量修改章旧片失效 新片重建 其余旧片存活`() {
        // 10 章仅改 1 章，占比 0.10 在 0.30 阈值内，走增量而非全量重建。
        val snap = snapshot(*(0 until 10).map { "ch$it-s0" to it }.toTypedArray(), covered = (0 until 10).toSet())
        val chapters = (0 until 10).map { chapter(it, if (it == 0) "春秋公羊" else "春秋") }
        val plan = planOfNormal(
            BodyIndexPlanner.plan(chapters, 4096, snap, changes(modified = setOf(0))),
        )
        assertEquals(1, plan.newShards.size)
        assertEquals(0, plan.newShards[0].chapter)
        assertEquals(setOf("ch0-s0"), plan.invalidatedShardIds)
        assertEquals((1 until 10).map { "ch$it-s0" }.toSet(), plan.survivingShardIds)
        assertEquals(10, plan.totalShardCount)
    }

    @Test
    fun `删除章相关旧片失效 不为其建新片`() {
        val snap = snapshot("ch0-s0" to 0, "ch1-s0" to 1, covered = setOf(0, 1))
        val plan = planOfNormal(
            BodyIndexPlanner.plan(
                listOf(chapter(0, "春秋")), 4096, snap, changes(deleted = setOf(1)),
            ),
        )
        assertTrue(plan.newShards.isEmpty())
        assertEquals(setOf("ch1-s0"), plan.invalidatedShardIds)
        assertEquals(setOf("ch0-s0"), plan.survivingShardIds)
    }

    @Test
    fun `删除章不在现书内仍可受理`() {
        val snap = snapshot("ch1-s0" to 1, covered = setOf(1))
        val plan = planOfNormal(
            BodyIndexPlanner.plan(
                listOf(chapter(0, "春秋")), 4096, snap, changes(deleted = setOf(1)),
            ),
        )
        assertEquals(setOf("ch1-s0"), plan.invalidatedShardIds)
    }

    @Test
    fun `无变更且快照覆盖现书裁决已最新`() {
        val snap = snapshot("ch0-s0" to 0, "ch1-s0" to 1, covered = setOf(0, 1))
        val verdict = BodyIndexPlanner.plan(
            listOf(chapter(0, "春秋"), chapter(1, "史记")), 4096, snap, changes(),
        )
        assertTrue(verdict is BodyIndexVerdict.UpToDate)
        val plan = (verdict as BodyIndexVerdict.UpToDate).plan
        assertTrue(plan.newShards.isEmpty())
        assertTrue(plan.invalidatedShardIds.isEmpty())
        assertEquals(2, plan.totalShardCount)
    }

    @Test
    fun `快照与现书不一致且无变更集落数据不足`() {
        val snap = snapshot("ch0-s0" to 0, covered = setOf(0))
        val verdict = BodyIndexPlanner.plan(
            listOf(chapter(0, "春秋"), chapter(1, "史记")), 4096, snap, changes(),
        )
        assertTrue(verdict is BodyIndexVerdict.InsufficientData)
    }

    @Test
    fun `修改章百分百裁决需全量重建 旧片全部失效`() {
        val snap = snapshot("ch0-s0" to 0, "ch1-s0" to 1, covered = setOf(0, 1))
        val verdict = BodyIndexPlanner.plan(
            listOf(chapter(0, "春秋公羊"), chapter(1, "史记")), 4096, snap,
            changes(modified = setOf(0, 1)),
        )
        assertTrue(verdict is BodyIndexVerdict.RebuildRequired)
        val plan = (verdict as BodyIndexVerdict.RebuildRequired).plan
        assertTrue(plan.rebuildRecommended)
        assertEquals(2, plan.newShards.size)
        assertEquals(setOf("ch0-s0", "ch1-s0"), plan.invalidatedShardIds)
        assertTrue(plan.survivingShardIds.isEmpty())
        assertEquals(1.0, plan.modifiedRatio, 1e-9)
    }

    @Test
    fun `修改占比恰好三成不触全量重建`() {
        val snap = snapshot(*(0 until 10).map { "ch$it-s0" to it }.toTypedArray(), covered = (0 until 10).toSet())
        val chapters = (0 until 10).map { chapter(it, "春秋") }
        val plan = planOfNormal(
            BodyIndexPlanner.plan(chapters, 4096, snap, changes(modified = setOf(0, 1, 2))),
        )
        assertFalse(plan.rebuildRecommended)
        assertEquals(0.30, plan.modifiedRatio, 1e-9)
    }

    @Test
    fun `修改占比超三成裁决全量重建`() {
        val snap = snapshot(*(0 until 10).map { "ch$it-s0" to it }.toTypedArray(), covered = (0 until 10).toSet())
        val chapters = (0 until 10).map { chapter(it, "春秋") }
        val verdict = BodyIndexPlanner.plan(
            chapters, 4096, snap, changes(modified = setOf(0, 1, 2, 3)),
        )
        assertTrue(verdict is BodyIndexVerdict.RebuildRequired)
    }

    @Test
    fun `修改章号越界不在现书内不可受理`() {
        val verdict = BodyIndexPlanner.plan(
            listOf(chapter(0, "春秋")), 4096, null, changes(modified = setOf(9)),
        )
        assertTrue(verdict is BodyIndexVerdict.Unacceptable)
    }

    @Test
    fun `章号为负不可受理`() {
        val verdict = BodyIndexPlanner.plan(
            listOf(chapter(-1, "春秋")), 4096, null, changes(),
        )
        assertTrue(verdict is BodyIndexVerdict.Unacceptable)
    }

    @Test
    fun `章号重复不可受理`() {
        val verdict = BodyIndexPlanner.plan(
            listOf(chapter(0, "春秋"), chapter(0, "史记")), 4096, null, changes(),
        )
        assertTrue(verdict is BodyIndexVerdict.Unacceptable)
    }

    @Test
    fun `变更集三类相交不可受理`() {
        val verdict = BodyIndexPlanner.plan(
            listOf(chapter(0, "春秋")), 4096, null, changes(added = setOf(0), modified = setOf(0)),
        )
        assertTrue(verdict is BodyIndexVerdict.Unacceptable)
    }

    @Test
    fun `frozen constants match production values`() {
        assertEquals("BIGRAM", BodyIndexPlanner.TOKEN_MODE)
        assertEquals(4096, BodyIndexPlanner.DEFAULT_SHARD_CHAR_LIMIT)
        assertEquals(0.30, BodyIndexPlanner.REBUILD_MODIFIED_RATIO, 1e-12)
        assertEquals(8L, BodyIndexPlanner.BYTES_PER_ENTRY)
        assertEquals(32L, BodyIndexPlanner.BYTES_PER_SHARD)
    }

    @Test
    fun `首建预估体积为正 总片数等于新片数`() {
        val plan = planOfNormal(
            BodyIndexPlanner.plan(listOf(chapter(0, "春秋左传")), 4096, null, changes()),
        )
        assertTrue(plan.estimatedBytes > 0L)
        assertEquals(plan.newShards.size, plan.totalShardCount)
    }

    @Test
    fun `同输入两次裁决结果确定性一致`() {
        val chapters = listOf(chapter(0, "春秋公羊"), chapter(1, "史记"))
        val first = planOfNormal(BodyIndexPlanner.plan(chapters, 4096, null, changes()))
        val second = planOfNormal(BodyIndexPlanner.plan(chapters, 4096, null, changes()))
        assertEquals(first.newShards.map { it.id }, second.newShards.map { it.id })
        assertEquals(first.newShards.flatMap { it.entries }, second.newShards.flatMap { it.entries })
    }

    @Test
    fun `一万章书逐章出片 章号全部归属正确`() {
        val chapters = (0 until 10_000).map { chapter(it, "春秋") }
        val plan = planOfNormal(BodyIndexPlanner.plan(chapters, 4096, null, changes()))
        assertEquals(10_000, plan.newShards.size)
        assertEquals((0 until 10_000).toSet(), plan.newShards.map { it.chapter }.toSet())
    }
}
