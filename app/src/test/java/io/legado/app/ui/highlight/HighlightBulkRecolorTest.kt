package io.legado.app.ui.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 高亮批量换色纯函数状态机单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：单选换色 / 多选换色 / 同色幂等 / 非法色档拒绝 / 空集拒绝 / 重复标识拒绝 / 超上限拒绝 /
 * 撤销还原 / 撤销两次拒绝 / 部分原色不同 / 稳定排序 / 确定序 / 恰为上限通过 / 大样本抽样 /
 * 事件留痕 / 撤销后再 apply / 空白标识拒绝 / 事件入口与直调一致。断言落到具体原因码、
 * 受影响条数、变更序号、目标档键与还原映射。
 */
class HighlightBulkRecolorTest {

    private val accent = HighlightMark.KEY_POINT.colorToken
    private val gold = HighlightMark.GOLD_MARK.colorToken
    private val copper = HighlightMark.COPPER_TAG.colorToken

    private fun entry(id: String, tier: String): HighlightBulkChangeEntry =
        HighlightBulkChangeEntry(markId = id, originalTierKey = tier)

    // ---------- 主路径：单选 / 多选换色 ----------

    @Test
    fun `single mark recolor applies target tier`() {
        val result = HighlightBulkRecolor.apply(
            state = HighlightBulkRecolor.initial(),
            entries = listOf(entry("h1", accent)),
            targetTierKey = gold,
            changeSeq = 1L,
        )

        assertTrue(result.state is HighlightBulkChangeState.Applied)
        val applied = result.state as HighlightBulkChangeState.Applied
        assertEquals(1L, applied.changeSeq)
        assertEquals(1, applied.affectedCount)
        assertEquals(gold, applied.targetTierKey)
        assertEquals(mapOf("h1" to accent), result.record!!.originalTierByMark)
    }

    @Test
    fun `multiple marks recolor merge into one record`() {
        val result = HighlightBulkRecolor.apply(
            state = HighlightBulkRecolor.initial(),
            entries = listOf(
                entry("b1", accent),
                entry("b2", accent),
                entry("b3", copper),
            ),
            targetTierKey = gold,
            changeSeq = 2L,
        )

        val applied = result.state as HighlightBulkChangeState.Applied
        assertEquals(3, applied.affectedCount)
        assertEquals(2L, applied.changeSeq)
        assertEquals(
            mapOf("b1" to accent, "b2" to accent, "b3" to copper),
            result.record!!.originalTierByMark,
        )
    }

    // ---------- 同色幂等 ----------

    @Test
    fun `same tier apply is idempotent no record`() {
        val first = HighlightBulkRecolor.apply(
            state = HighlightBulkRecolor.initial(),
            entries = listOf(entry("h1", gold), entry("h2", gold)),
            targetTierKey = gold,
            changeSeq = 3L,
        )

        assertTrue(first.state is HighlightBulkChangeState.Rejected)
        assertEquals(
            HighlightBulkChangeRejectReason.SAME_TIER_IDENTICAL,
            (first.state as HighlightBulkChangeState.Rejected).reason,
        )
        assertNull(first.record)

        val second = HighlightBulkRecolor.apply(
            state = first.state,
            entries = listOf(entry("h1", gold), entry("h2", gold)),
            targetTierKey = gold,
            changeSeq = 4L,
        )
        assertTrue(second.state is HighlightBulkChangeState.Rejected)
        assertEquals(
            HighlightBulkChangeRejectReason.SAME_TIER_IDENTICAL,
            (second.state as HighlightBulkChangeState.Rejected).reason,
        )
        assertNull(second.record)
    }

    // ---------- 拒绝分支 ----------

    @Test
    fun `invalid target tier key rejected`() {
        val result = HighlightBulkRecolor.apply(
            state = HighlightBulkRecolor.initial(),
            entries = listOf(entry("h1", accent)),
            targetTierKey = "not-a-token",
            changeSeq = 5L,
        )

        val rejected = result.state as HighlightBulkChangeState.Rejected
        assertEquals(HighlightBulkChangeRejectReason.TARGET_TIER_INVALID, rejected.reason)
        assertNull(result.record)
    }

    @Test
    fun `empty selection rejected`() {
        val result = HighlightBulkRecolor.apply(
            state = HighlightBulkRecolor.initial(),
            entries = emptyList(),
            targetTierKey = gold,
            changeSeq = 6L,
        )

        val rejected = result.state as HighlightBulkChangeState.Rejected
        assertEquals(HighlightBulkChangeRejectReason.SELECTION_EMPTY, rejected.reason)
        assertNull(result.record)
    }

    @Test
    fun `duplicate mark ids rejected`() {
        val result = HighlightBulkRecolor.apply(
            state = HighlightBulkRecolor.initial(),
            entries = listOf(entry("dup", accent), entry("dup", copper)),
            targetTierKey = gold,
            changeSeq = 7L,
        )

        val rejected = result.state as HighlightBulkChangeState.Rejected
        assertEquals(HighlightBulkChangeRejectReason.DUPLICATE_ID, rejected.reason)
        assertNull(result.record)
    }

    @Test
    fun `blank mark id rejected`() {
        val result = HighlightBulkRecolor.apply(
            state = HighlightBulkRecolor.initial(),
            entries = listOf(entry("   ", accent)),
            targetTierKey = gold,
            changeSeq = 8L,
        )

        val rejected = result.state as HighlightBulkChangeState.Rejected
        assertEquals(HighlightBulkChangeRejectReason.MARK_ID_INVALID, rejected.reason)
        assertNull(result.record)
    }

    @Test
    fun `over limit rejected`() {
        val limit = HighlightBulkChangeLimits.MAX_BULK_SIZE
        val entries = (0..limit).map { entry("id-$it", accent) }

        val result = HighlightBulkRecolor.apply(
            state = HighlightBulkRecolor.initial(),
            entries = entries,
            targetTierKey = gold,
            changeSeq = 9L,
        )

        val rejected = result.state as HighlightBulkChangeState.Rejected
        assertEquals(HighlightBulkChangeRejectReason.OVER_LIMIT, rejected.reason)
        assertNull(result.record)
    }

    // ---------- 撤销 ----------

    @Test
    fun `revert restores original tiers from record`() {
        val applied = HighlightBulkRecolor.apply(
            state = HighlightBulkRecolor.initial(),
            entries = listOf(entry("r1", accent), entry("r2", copper)),
            targetTierKey = gold,
            changeSeq = 10L,
        )

        val reverted = HighlightBulkRecolor.revert(applied.state)

        assertTrue(reverted.state is HighlightBulkChangeState.Empty)
        assertEquals(applied.record, reverted.record)
        assertEquals(mapOf("r1" to accent, "r2" to copper), reverted.record!!.originalTierByMark)
    }

    @Test
    fun `revert twice rejected`() {
        val applied = HighlightBulkRecolor.apply(
            state = HighlightBulkRecolor.initial(),
            entries = listOf(entry("r1", accent)),
            targetTierKey = gold,
            changeSeq = 11L,
        )
        HighlightBulkRecolor.revert(applied.state)

        val secondRevert = HighlightBulkRecolor.revert(HighlightBulkChangeState.Empty)
        val rejected = secondRevert.state as HighlightBulkChangeState.Rejected
        assertEquals(HighlightBulkChangeRejectReason.NOTHING_TO_REVERT, rejected.reason)
        assertNull(secondRevert.record)
    }

    // ---------- 部分原色不同 ----------

    @Test
    fun `mixed originals exclude already matching entries from record`() {
        val result = HighlightBulkRecolor.apply(
            state = HighlightBulkRecolor.initial(),
            entries = listOf(
                entry("same", gold),
                entry("diff", accent),
            ),
            targetTierKey = gold,
            changeSeq = 12L,
        )

        val applied = result.state as HighlightBulkChangeState.Applied
        assertEquals(1, applied.affectedCount)
        assertEquals(mapOf("diff" to accent), result.record!!.originalTierByMark)
        assertFalse(result.record!!.originalTierByMark.containsKey("same"))
    }

    // ---------- 排序与确定序 ----------

    @Test
    fun `record outputs mark ids in stable sorted order`() {
        val result = HighlightBulkRecolor.apply(
            state = HighlightBulkRecolor.initial(),
            entries = listOf(entry("z", accent), entry("a", copper), entry("m", accent)),
            targetTierKey = gold,
            changeSeq = 13L,
        )

        assertEquals(listOf("a", "m", "z"), result.record!!.orderedMarkIds)
    }

    @Test
    fun `result order deterministic regardless of input order`() {
        val first = HighlightBulkRecolor.apply(
            state = HighlightBulkRecolor.initial(),
            entries = listOf(entry("c", accent), entry("a", copper), entry("b", accent)),
            targetTierKey = gold,
            changeSeq = 14L,
        )
        val second = HighlightBulkRecolor.apply(
            state = HighlightBulkRecolor.initial(),
            entries = listOf(entry("b", accent), entry("c", accent), entry("a", copper)),
            targetTierKey = gold,
            changeSeq = 14L,
        )

        assertEquals(first.record!!.orderedMarkIds, second.record!!.orderedMarkIds)
        assertEquals(first.record!!.originalTierByMark, second.record!!.originalTierByMark)
    }

    // ---------- 边界条数 ----------

    @Test
    fun `selection at exact limit passes`() {
        val limit = HighlightBulkChangeLimits.MAX_BULK_SIZE
        val entries = (0 until limit).map { entry("lim-$it", accent) }

        val result = HighlightBulkRecolor.apply(
            state = HighlightBulkRecolor.initial(),
            entries = entries,
            targetTierKey = gold,
            changeSeq = 15L,
        )

        assertTrue(result.state is HighlightBulkChangeState.Applied)
        assertEquals(limit, (result.state as HighlightBulkChangeState.Applied).affectedCount)
    }

    @Test
    fun `large sample bulk recolor and revert restores every entry`() {
        val limit = HighlightBulkChangeLimits.MAX_BULK_SIZE
        val originals = buildMap {
            repeat(limit) { index ->
                put("s-$index", if (index % 2 == 0) accent else copper)
            }
        }
        val entries = originals.map { (id, tier) -> entry(id, tier) }

        val applied = HighlightBulkRecolor.apply(
            state = HighlightBulkRecolor.initial(),
            entries = entries,
            targetTierKey = gold,
            changeSeq = 16L,
        )
        val record = applied.record!!

        assertEquals(limit, record.affectedCount)
        assertEquals(originals, record.originalTierByMark)

        val reverted = HighlightBulkRecolor.revert(applied.state)
        assertEquals(originals, reverted.record!!.originalTierByMark)
    }

    // ---------- 事件留痕 ----------

    @Test
    fun `apply event traces change sequence target tier and record`() {
        val event = HighlightBulkChangeEvent.Apply(
            entries = listOf(entry("t1", accent), entry("t2", copper)),
            targetTierKey = gold,
            changeSeq = 17L,
        )

        val result = HighlightBulkRecolor.transition(HighlightBulkRecolor.initial(), event)

        val applied = result.state as HighlightBulkChangeState.Applied
        assertEquals(17L, applied.changeSeq)
        assertEquals(gold, applied.targetTierKey)
        assertEquals(2, applied.affectedCount)
        assertEquals(17L, result.record!!.changeSeq)
        assertEquals(gold, result.record!!.targetTierKey)
    }

    // ---------- 撤销后再 apply ----------

    @Test
    fun `revert then apply again produces a fresh record`() {
        val first = HighlightBulkRecolor.apply(
            state = HighlightBulkRecolor.initial(),
            entries = listOf(entry("x1", accent)),
            targetTierKey = gold,
            changeSeq = 18L,
        )
        HighlightBulkRecolor.revert(first.state)

        val second = HighlightBulkRecolor.apply(
            state = HighlightBulkChangeState.Empty,
            entries = listOf(entry("x1", accent), entry("x2", copper)),
            targetTierKey = gold,
            changeSeq = 19L,
        )

        val applied = second.state as HighlightBulkChangeState.Applied
        assertEquals(19L, applied.changeSeq)
        assertEquals(2, applied.affectedCount)
        assertEquals(listOf("x1", "x2"), second.record!!.orderedMarkIds)
    }

    // ---------- 事件入口与直调一致 ----------

    @Test
    fun `transition apply event matches direct apply`() {
        val entries = listOf(entry("e1", accent), entry("e2", copper))

        val direct = HighlightBulkRecolor.apply(
            state = HighlightBulkRecolor.initial(),
            entries = entries,
            targetTierKey = gold,
            changeSeq = 20L,
        )
        val viaEvent = HighlightBulkRecolor.transition(
            HighlightBulkRecolor.initial(),
            HighlightBulkChangeEvent.Apply(entries, gold, 20L),
        )

        assertEquals(direct.record!!.orderedMarkIds, viaEvent.record!!.orderedMarkIds)
        assertEquals(
            direct.record!!.originalTierByMark,
            viaEvent.record!!.originalTierByMark,
        )
    }

    @Test
    fun `revert event from rejected state passes through`() {
        val rejected = HighlightBulkRecolor.apply(
            state = HighlightBulkRecolor.initial(),
            entries = emptyList(),
            targetTierKey = gold,
            changeSeq = 21L,
        )

        val result = HighlightBulkRecolor.transition(rejected.state, HighlightBulkChangeEvent.Revert)

        assertTrue(result.state is HighlightBulkChangeState.Rejected)
        assertEquals(
            HighlightBulkChangeRejectReason.SELECTION_EMPTY,
            (result.state as HighlightBulkChangeState.Rejected).reason,
        )
        assertNull(result.record)
    }
}
