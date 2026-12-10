package io.legado.app.ui.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 批量换色状态机现状契约 pin2（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：补钉既有 HighlightBulkRecolorTest 未覆盖的
 * 分支——原色档键非法拒绝、合法档封闭集判定、拒绝原因枚举顺序、密封状态三分支构成、
 * 撤销事件落空白态、拒绝态后重新落档。断言逐条回源
 * app/src/main/java/io/legado/app/ui/highlight/HighlightBulkRecolor.kt 与
 * HighlightBulkChangeState.kt 行号。
 *
 * 与既有件分工：HighlightBulkRecolorTest 已覆盖单选 / 多选换色、同色幂等、各拒绝主路径、
 * 撤销还原、重复撤销、部分同档排除、稳定排序、恰达上限与事件入口；本件只钉上述
 * 既有件漏测的边界与结构分支。
 */
class HighlightPin2BulkContractTest {

    private val accent = HighlightMark.KEY_POINT.colorToken
    private val gold = HighlightMark.GOLD_MARK.colorToken

    private fun entry(id: String, tier: String): HighlightBulkChangeEntry =
        HighlightBulkChangeEntry(markId = id, originalTierKey = tier)

    // ---------- 原色档键非法 ----------

    @Test
    fun `invalid original tier key rejects target tier invalid`() {
        // 被 pin：HighlightBulkRecolor.kt:112-120 条目原色档键不在封闭合法集内时，
        // 同样落 TARGET_TIER_INVALID；:115 invalidOriginal 携带被拒条目标识进明细
        val result = HighlightBulkRecolor.apply(
            state = HighlightBulkRecolor.initial(),
            entries = listOf(entry("o1", "ghost-tier")),
            targetTierKey = gold,
            changeSeq = 30L,
        )

        assertTrue(result.state is HighlightBulkChangeState.Rejected)
        val rejected = result.state as HighlightBulkChangeState.Rejected
        assertEquals(HighlightBulkChangeRejectReason.TARGET_TIER_INVALID, rejected.reason)
        assertTrue(rejected.message.contains("o1"))
        assertNull(result.record)
    }

    // ---------- 合法档封闭集 ----------

    @Test
    fun `valid tier key seals five tokens and rejects blank unknown`() {
        // 被 pin：HighlightBulkChangeState.kt:43 VALID_TIER_KEYS 由 HighlightMark.entries 的 colorToken 冻结；
        // :47 isValidTierKey 空白键按非法处理，不就近取相邻档兜底
        HighlightMark.entries.forEach { mark ->
            assertTrue(HighlightBulkChangeLimits.isValidTierKey(mark.colorToken))
        }
        assertFalse(HighlightBulkChangeLimits.isValidTierKey(""))
        assertFalse(HighlightBulkChangeLimits.isValidTierKey("   "))
        assertFalse(HighlightBulkChangeLimits.isValidTierKey("not-a-token"))
    }

    // ---------- 拒绝原因枚举 ----------

    @Test
    fun `bulk reject reason enum pins seven reasons in declaration order`() {
        // 被 pin：HighlightBulkChangeState.kt:97 SELECTION_EMPTY；:100 TARGET_TIER_INVALID；
        // :103 MARK_ID_INVALID；:106 DUPLICATE_ID；:109 OVER_LIMIT；:112 SAME_TIER_IDENTICAL；
        // :115 NOTHING_TO_REVERT
        assertEquals(
            listOf(
                HighlightBulkChangeRejectReason.SELECTION_EMPTY,
                HighlightBulkChangeRejectReason.TARGET_TIER_INVALID,
                HighlightBulkChangeRejectReason.MARK_ID_INVALID,
                HighlightBulkChangeRejectReason.DUPLICATE_ID,
                HighlightBulkChangeRejectReason.OVER_LIMIT,
                HighlightBulkChangeRejectReason.SAME_TIER_IDENTICAL,
                HighlightBulkChangeRejectReason.NOTHING_TO_REVERT,
            ),
            HighlightBulkChangeRejectReason.entries.toList(),
        )
    }

    // ---------- 密封状态结构 ----------

    @Test
    fun `bulk sealed state exhaustively covers three variants`() {
        // 被 pin：HighlightBulkChangeState.kt:131 Empty；:138 Applied；:153 Rejected
        val record = HighlightBulkChangeRecord(
            changeSeq = 31L,
            targetTierKey = gold,
            originalTierByMark = mapOf("a" to accent),
        )
        val states: List<HighlightBulkChangeState> = listOf(
            HighlightBulkChangeState.Empty,
            HighlightBulkChangeState.Applied(record),
            HighlightBulkChangeState.Rejected(
                HighlightBulkChangeRejectReason.SELECTION_EMPTY,
                "待换色标记集为空",
            ),
        )

        val labels = states.map { state ->
            when (state) {
                is HighlightBulkChangeState.Empty -> "Empty"
                is HighlightBulkChangeState.Applied -> "Applied"
                is HighlightBulkChangeState.Rejected -> "Rejected"
            }
        }
        assertEquals(listOf("Empty", "Applied", "Rejected"), labels)
    }

    // ---------- 常量现状 ----------

    @Test
    fun `limits pin bulk size one hundred and valid tier key count five`() {
        // 被 pin：HighlightBulkChangeState.kt:33 MAX_BULK_SIZE = 100（沿用同包撤销批量上限先例
        // HighlightUndoState.kt:23，兜底口径，不新增口径）；:43-44 合法档键集与五档枚举一一对应
        assertEquals(100, HighlightBulkChangeLimits.MAX_BULK_SIZE)
        assertEquals(HighlightMark.MARK_COUNT, HighlightBulkChangeLimits.VALID_TIER_KEYS.size)
    }

    // ---------- 撤销事件落空白态 ----------

    @Test
    fun `revert event on empty state rejects nothing to revert`() {
        // 被 pin：HighlightBulkRecolor.kt:62 Revert 事件分发到 revert；:151-154 空白态无可撤销记录
        // 落 NOTHING_TO_REVERT，拒绝信封记录为 null
        val result = HighlightBulkRecolor.transition(
            HighlightBulkChangeState.Empty,
            HighlightBulkChangeEvent.Revert,
        )

        assertTrue(result.state is HighlightBulkChangeState.Rejected)
        assertEquals(
            HighlightBulkChangeRejectReason.NOTHING_TO_REVERT,
            (result.state as HighlightBulkChangeState.Rejected).reason,
        )
        assertNull(result.record)
    }

    // ---------- 拒绝态后重新落档 ----------

    @Test
    fun `apply after rejected state produces a fresh applied record`() {
        // 被 pin：HighlightBulkRecolor.kt:68 拒绝态视为无既有记录，本次换色可重新落档；
        // :137 校验通过后落 Applied 并携带新记录
        val rejected = HighlightBulkRecolor.apply(
            state = HighlightBulkRecolor.initial(),
            entries = emptyList(),
            targetTierKey = gold,
            changeSeq = 32L,
        )

        val result = HighlightBulkRecolor.apply(
            state = rejected.state,
            entries = listOf(entry("r1", accent), entry("r2", accent)),
            targetTierKey = gold,
            changeSeq = 33L,
        )

        assertTrue(result.state is HighlightBulkChangeState.Applied)
        val applied = result.state as HighlightBulkChangeState.Applied
        assertEquals(33L, applied.changeSeq)
        assertEquals(2, applied.affectedCount)
        assertEquals(gold, applied.targetTierKey)
    }
}
