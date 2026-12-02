package io.legado.app.ui.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 高亮规则导入导出校验状态机单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：全合法 / 部分非法带行号 / 全非法 / 正则编译失败 / 档位越界 / 空名 / 重名合并 /
 * 超量拒绝 / 导出令牌摘要一致 / 条目数不一致拒绝 / 令牌摘要不一致拒绝 / 重复导入幂等 /
 * 空输入，以及过渡态、启用位回传、档位边界等边界分支；断言落到具体计数、行号、原因与令牌。
 */
class HighlightRuleTransferMachineTest {

    // ---------- 导入主路径 ----------

    @Test
    fun `all valid import reaches ExportReady with matching count and token`() {
        val raw = listOf(
            entry("甲", "foo"),
            entry("乙", "bar"),
        )

        val state = HighlightRuleTransferMachine.validateImport(raw)

        assertTrue(state is HighlightRuleTransferState.ExportReady)
        val ready = state as HighlightRuleTransferState.ExportReady
        assertEquals(2, ready.entryCount)
        assertEquals(2, ready.entries.size)
        assertEquals(HighlightRuleTransferMachine.TOKEN_LENGTH, ready.token.length)
    }

    @Test
    fun `partial invalid import carries line numbers and splits counts`() {
        val raw = listOf(
            entry("甲", "foo"),
            entry("乙", "([a-z"),
            entry("丙", "baz"),
            entry("   ", "qux"),
        )

        val state = HighlightRuleTransferMachine.validateImport(raw)

        assertTrue(state is HighlightRuleTransferState.PartialValid)
        val partial = state as HighlightRuleTransferState.PartialValid
        assertEquals(2, partial.validCount)
        assertEquals(2, partial.invalidCount)
        assertEquals(2, partial.valid.size)
        assertEquals(2, partial.invalid.size)

        val firstInvalid = partial.invalid[0]
        val secondInvalid = partial.invalid[1]
        assertEquals(2, firstInvalid.lineNumber)
        assertEquals(TransferInvalidReason.REGEX_SYNTAX, firstInvalid.reason)
        assertEquals(4, secondInvalid.lineNumber)
        assertEquals(TransferInvalidReason.EMPTY_NAME, secondInvalid.reason)
    }

    @Test
    fun `all invalid import reports every entry with reason`() {
        val raw = listOf(
            entry("   ", "foo"),
            entry("", "bar"),
        )

        val state = HighlightRuleTransferMachine.validateImport(raw)

        assertTrue(state is HighlightRuleTransferState.AllInvalid)
        val allInvalid = state as HighlightRuleTransferState.AllInvalid
        assertEquals(2, allInvalid.invalidCount)
        assertEquals(2, allInvalid.invalid.size)
        assertTrue(allInvalid.invalid.all { it.reason == TransferInvalidReason.EMPTY_NAME })
    }

    // ---------- 逐条非法归类 ----------

    @Test
    fun `uncompilable regex is reported as syntax invalid`() {
        val raw = listOf(entry("甲", "([a-z"))

        val state = HighlightRuleTransferMachine.validateImport(raw)

        assertTrue(state is HighlightRuleTransferState.AllInvalid)
        val invalid = (state as HighlightRuleTransferState.AllInvalid).invalid
        assertEquals(1, invalid.size)
        assertEquals(TransferInvalidReason.REGEX_SYNTAX, invalid[0].reason)
        assertEquals(1, invalid[0].lineNumber)
    }

    @Test
    fun `tier below zero or above max is rejected out of range`() {
        val raw = listOf(
            entry("甲", "foo", tier = -1),
            entry("乙", "bar", tier = HighlightMark.MARK_COUNT),
        )

        val state = HighlightRuleTransferMachine.validateImport(raw)

        assertTrue(state is HighlightRuleTransferState.AllInvalid)
        val invalid = (state as HighlightRuleTransferState.AllInvalid).invalid
        assertEquals(2, invalid.size)
        assertTrue(invalid.all { it.reason == TransferInvalidReason.TIER_OUT_OF_RANGE })
        assertEquals(1, invalid[0].lineNumber)
        assertEquals(2, invalid[1].lineNumber)
    }

    @Test
    fun `blank rule name is reported as empty name`() {
        val raw = listOf(entry(name = "   ", pattern = "foo"))

        val state = HighlightRuleTransferMachine.validateImport(raw)

        assertTrue(state is HighlightRuleTransferState.AllInvalid)
        val invalid = (state as HighlightRuleTransferState.AllInvalid).invalid
        assertEquals(TransferInvalidReason.EMPTY_NAME, invalid[0].reason)
    }

    @Test
    fun `duplicate name merges keeping first occurrence and marks later`() {
        val raw = listOf(
            entry("甲", "first"),
            entry("甲", "second"),
            entry("乙", "third"),
        )

        val state = HighlightRuleTransferMachine.validateImport(raw)

        assertTrue(state is HighlightRuleTransferState.PartialValid)
        val partial = state as HighlightRuleTransferState.PartialValid
        assertEquals(2, partial.validCount)
        assertEquals(1, partial.invalidCount)
        assertEquals("first", partial.valid[0].pattern)
        assertEquals("third", partial.valid[1].pattern)
        val duplicate = partial.invalid[0]
        assertEquals(2, duplicate.lineNumber)
        assertEquals(TransferInvalidReason.DUPLICATE_NAME, duplicate.reason)
    }

    // ---------- 超量与空输入 ----------

    @Test
    fun `import over entry limit is rejected before per-entry validation`() {
        val raw = (0..HighlightRuleTransferMachine.MAX_ENTRIES)
            .map { entry("规则$it", "foo$it") }

        val state = HighlightRuleTransferMachine.validateImport(raw)

        assertTrue(state is HighlightRuleTransferState.RejectedOverLimit)
        val rejected = state as HighlightRuleTransferState.RejectedOverLimit
        assertEquals(HighlightRuleTransferMachine.MAX_ENTRIES + 1, rejected.receivedCount)
        assertEquals(HighlightRuleTransferMachine.MAX_ENTRIES, rejected.limit)
    }

    @Test
    fun `empty import input fails with empty input reason`() {
        val importState = HighlightRuleTransferMachine.validateImport(emptyList())
        val exportState = HighlightRuleTransferMachine.issueExport(emptyList())
        val verifyState = HighlightRuleTransferMachine.verifyExport("x", 0, emptyList())

        assertTrue(importState is HighlightRuleTransferState.Failed)
        assertTrue(exportState is HighlightRuleTransferState.Failed)
        assertTrue(verifyState is HighlightRuleTransferState.Failed)
        assertEquals(
            TransferFailureReason.EMPTY_INPUT,
            (importState as HighlightRuleTransferState.Failed).reason
        )
        assertEquals(
            TransferFailureReason.EMPTY_INPUT,
            (exportState as HighlightRuleTransferState.Failed).reason
        )
        assertEquals(
            TransferFailureReason.EMPTY_INPUT,
            (verifyState as HighlightRuleTransferState.Failed).reason
        )
    }

    // ---------- 导出令牌与复核 ----------

    @Test
    fun `issued token survives re-verification with matching digest`() {
        val entries = listOf(entry("甲", "foo"), entry("乙", "bar", tier = 3, enabled = false))
        val issued = HighlightRuleTransferMachine.issueExport(entries)

        assertTrue(issued is HighlightRuleTransferState.ExportReady)
        val ready = issued as HighlightRuleTransferState.ExportReady
        val verified = HighlightRuleTransferMachine.verifyExport(
            token = ready.token,
            expectedCount = ready.entryCount,
            entries = ready.entries,
        )

        assertTrue(verified is HighlightRuleTransferState.ExportReady)
        assertEquals(ready.token, (verified as HighlightRuleTransferState.ExportReady).token)
        assertEquals(2, verified.entryCount)
    }

    @Test
    fun `declared count mismatch is rejected`() {
        val entries = listOf(entry("甲", "foo"), entry("乙", "bar"))
        val issued = HighlightRuleTransferMachine.issueExport(entries)
        val token = (issued as HighlightRuleTransferState.ExportReady).token

        val state = HighlightRuleTransferMachine.verifyExport(token, 3, entries)

        assertTrue(state is HighlightRuleTransferState.Failed)
        assertEquals(
            TransferFailureReason.COUNT_MISMATCH,
            (state as HighlightRuleTransferState.Failed).reason
        )
    }

    @Test
    fun `tampered token digest mismatch is rejected`() {
        val entries = listOf(entry("甲", "foo"), entry("乙", "bar"))

        val state = HighlightRuleTransferMachine.verifyExport(
            token = "0000000000000000",
            expectedCount = entries.size,
            entries = entries,
        )

        assertTrue(state is HighlightRuleTransferState.Failed)
        assertEquals(
            TransferFailureReason.TOKEN_MISMATCH,
            (state as HighlightRuleTransferState.Failed).reason
        )
    }

    @Test
    fun `export over entry limit is rejected`() {
        val entries = (0..HighlightRuleTransferMachine.MAX_ENTRIES)
            .map { entry("规则$it", "foo$it") }

        val state = HighlightRuleTransferMachine.issueExport(entries)

        assertTrue(state is HighlightRuleTransferState.RejectedOverLimit)
        assertEquals(
            HighlightRuleTransferMachine.MAX_ENTRIES + 1,
            (state as HighlightRuleTransferState.RejectedOverLimit).receivedCount
        )
    }

    // ---------- 幂等与过渡态 ----------

    @Test
    fun `repeated import of same input yields identical token and entries`() {
        val raw = listOf(entry("甲", "foo"), entry("乙", "bar", tier = 2))

        val first = HighlightRuleTransferMachine.validateImport(raw)
        val second = HighlightRuleTransferMachine.validateImport(raw)

        assertTrue(first is HighlightRuleTransferState.ExportReady)
        assertTrue(second is HighlightRuleTransferState.ExportReady)
        val firstReady = first as HighlightRuleTransferState.ExportReady
        val secondReady = second as HighlightRuleTransferState.ExportReady
        assertEquals(firstReady.token, secondReady.token)
        assertEquals(firstReady.entryCount, secondReady.entryCount)
        assertEquals(firstReady.entries, secondReady.entries)
    }

    @Test
    fun `pending and validating states carry received totals`() {
        val raw = listOf(entry("甲", "foo"), entry("乙", "bar"), entry("丙", "baz"))

        val idle = HighlightRuleTransferMachine.idle()
        val pending = HighlightRuleTransferMachine.receiveRaw(raw)
        val validating = HighlightRuleTransferMachine.startValidation(raw)

        assertTrue(idle is HighlightRuleTransferState.Idle)
        assertTrue(pending is HighlightRuleTransferState.PendingImport)
        assertEquals(3, (pending as HighlightRuleTransferState.PendingImport).receivedCount)
        assertTrue(validating is HighlightRuleTransferState.Validating)
        assertEquals(3, (validating as HighlightRuleTransferState.Validating).totalCount)
    }

    // ---------- 条目字段回传 ----------

    @Test
    fun `disabled flag survives round trip in valid entry`() {
        val raw = listOf(entry("甲", "foo", enabled = false))

        val state = HighlightRuleTransferMachine.validateImport(raw)

        assertTrue(state is HighlightRuleTransferState.ExportReady)
        val ready = state as HighlightRuleTransferState.ExportReady
        assertEquals(1, ready.entries.size)
        assertEquals(false, ready.entries[0].enabled)
    }

    @Test
    fun `boundary tiers zero and max are both valid`() {
        val raw = listOf(
            entry("甲", "foo", tier = 0),
            entry("乙", "bar", tier = HighlightMark.MARK_COUNT - 1),
        )

        val state = HighlightRuleTransferMachine.validateImport(raw)

        assertTrue(state is HighlightRuleTransferState.ExportReady)
        assertEquals(2, (state as HighlightRuleTransferState.ExportReady).entryCount)
    }

    @Test
    fun `invalid entry keeps original raw payload`() {
        val broken = entry("甲", "([a-z", tier = 4)
        val state = HighlightRuleTransferMachine.validateImport(listOf(broken))

        assertTrue(state is HighlightRuleTransferState.AllInvalid)
        val rawBack = (state as HighlightRuleTransferState.AllInvalid).invalid[0].raw
        assertEquals(broken.name, rawBack?.name)
        assertEquals(broken.pattern, rawBack?.pattern)
        assertEquals(broken.markTier, rawBack?.markTier)
        assertEquals(broken.enabled, rawBack?.enabled)
    }

    private fun entry(
        name: String,
        pattern: String,
        tier: Int = 0,
        enabled: Boolean = true,
    ): HighlightRuleTransferEntry = HighlightRuleTransferEntry(name, pattern, tier, enabled)
}
