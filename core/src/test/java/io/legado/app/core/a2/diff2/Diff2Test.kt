package io.legado.app.core.a2.diff2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * diff2 三件（Diff2 差异内核 / Lcs2 前后缀与 LCS + DiffStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：先裁公共前缀 / 后缀，中段 LCS 回溯，相邻同操作块合并；
 * 超预算降级整段替换标 CLAMPED；预算阈值非正标 INVALID；双空标 ASSUMED。
 * 重建口径：KEEP 与 INSERT 块文本顺拼即新串。
 */
class Diff2Test {

    /** 把差异块顺拼成新串：KEEP / INSERT 入文，DELETE 弃文。 */
    private fun reconstruct(blocks: List<DiffBlock2>): String {
        val sb = StringBuilder()
        blocks.forEach { block ->
            if (block.op != DiffOp2.DELETE) sb.append(block.text)
        }
        return sb.toString()
    }

    // —— 正例：差异片段 ——

    /** 正例：同串整段保留，前缀 = 全长，LCS 等于全长，无增删块。 */
    @Test
    fun identicalStringsKeepAll() {
        val result = Diff2.diff("红楼梦开篇", "红楼梦开篇")
        assertEquals(DiffMark2.PLAIN, result.mark)
        assertEquals(5, result.commonPrefix)
        assertEquals(0, result.commonSuffix)
        assertEquals(5, result.lcsLength)
        assertFalse(result.degraded)
        assertTrue(result.blocks.isEmpty())
    }

    /** 正例：纯插入 "X"，前后缀各留 "ab" / "c"，中段只出 INSERT 块。 */
    @Test
    fun pureInsertBlock() {
        val result = Diff2.diff("abc", "abXc")
        assertEquals(DiffMark2.PLAIN, result.mark)
        assertEquals(2, result.commonPrefix)
        assertEquals(1, result.commonSuffix)
        val ops = result.blocks.map { it.op }
        assertEquals(listOf(DiffOp2.INSERT, DiffOp2.KEEP), ops)
        assertEquals("X", result.blocks[0].text)
        assertEquals("c", result.blocks[1].text)
        assertEquals("abXc", reconstruct(result.blocks))
    }

    /** 正例：纯删除 "b"，中段只出 DELETE 块。 */
    @Test
    fun pureDeleteBlock() {
        val result = Diff2.diff("abc", "ac")
        assertEquals(DiffMark2.PLAIN, result.mark)
        assertEquals(1, result.commonPrefix)
        assertEquals(1, result.commonSuffix)
        assertEquals(listOf(DiffOp2.DELETE), result.blocks.map { it.op })
        assertEquals("b", result.blocks[0].text)
        assertEquals("ac", reconstruct(result.blocks))
    }

    /** 正例：kitten → sitting，LCS 长度 4；块序列重建结果等于新串。 */
    @Test
    fun replaceMiddleLcsAndReconstruct() {
        val result = Diff2.diff("kitten", "sitting")
        assertEquals(DiffMark2.PLAIN, result.mark)
        assertEquals(4, result.lcsLength)
        assertEquals("sitting", reconstruct(result.blocks))
    }

    /** 正例：公共前缀 "前缀相同" 裁出，中段删甲插乙。 */
    @Test
    fun commonPrefixTrimmed() {
        val result = Diff2.diff("前缀相同中段甲", "前缀相同中段乙")
        assertEquals(4, result.commonPrefix)
        assertEquals(0, result.commonSuffix)
        assertEquals(DiffOp2.DELETE, result.blocks[0].op)
        assertEquals("甲", result.blocks[0].text)
        assertEquals(DiffOp2.INSERT, result.blocks[1].op)
        assertEquals("乙", result.blocks[1].text)
    }

    /** 正例：公共后缀 "尾注" 裁出，中段删甲插乙。 */
    @Test
    fun commonSuffixTrimmed() {
        val result = Diff2.diff("甲尾注", "乙尾注")
        assertEquals(0, result.commonPrefix)
        assertEquals(2, result.commonSuffix)
        assertEquals("甲", result.blocks[0].text)
        assertEquals("乙", result.blocks[1].text)
    }

    /** 正例：经典用例 ABCBDAB / BDCAB 的 LCS 长度固定为 4。 */
    @Test
    fun lcsLengthKnown() {
        assertEquals(4, Lcs2.lcsLength("ABCBDAB", "BDCAB"))
        assertEquals(0, Lcs2.lcsLength("", "BDCAB"))
        assertEquals(0, Lcs2.lcsLength("ABC", ""))
    }

    /** 正例：两段相邻 INSERT 合并为一块，文本拼接、区间外延。 */
    @Test
    fun adjacentBlocksMerged() {
        val blocks = listOf(
            DiffBlock2(DiffOp2.INSERT, 0, 0, 0, 1, "a"),
            DiffBlock2(DiffOp2.INSERT, 0, 0, 1, 2, "b"),
        )
        val merged = Diff2.mergeBlocks(blocks)
        assertEquals(1, merged.size)
        assertEquals(DiffOp2.INSERT, merged[0].op)
        assertEquals("ab", merged[0].text)
        assertEquals(0, merged[0].oldStart)
        assertEquals(2, merged[0].newEnd)
    }

    /** 正例：多段增删并存，块序列顺拼重建等于新串。 */
    @Test
    fun reconstructFromBlocks() {
        val result = Diff2.diff("花间一壶酒", "花间两杯茶")
        assertEquals("花间两杯茶", reconstruct(result.blocks))
        assertEquals(2, result.commonPrefix)
    }

    /** 边界：前后缀不重叠，prefix + suffix 不超过较短串长。 */
    @Test
    fun suffixPrefixNoOverlap() {
        val result = Diff2.diff("ab", "xab")
        assertEquals(0, result.commonPrefix)
        assertEquals(2, result.commonSuffix)
        assertTrue(result.commonPrefix + result.commonSuffix <= minOf("ab".length, "xab".length))
    }

    // —— 边界：降级与累加器 ——

    /** 边界：单字节串比对，前缀即全长，无差异块。 */
    @Test
    fun singleCharPlain() {
        val result = Diff2.diff("甲", "甲")
        assertEquals(1, result.commonPrefix)
        assertEquals(1, result.lcsLength)
        assertTrue(result.blocks.isEmpty())
    }

    /** 边界：累加器对账轮次 / 各类块数 / 降级次数 / 三态分桶；Empty 基线全零。 */
    @Test
    fun recorderSnapshotCounters() {
        val recorder = DiffStats2Recorder()
        recorder.recordDiff(Diff2.diff("abc", "abXc"))
        recorder.recordDiff(Diff2.diff("kitten", "sitting", maxLcs = 4))
        recorder.recordDiff(Diff2.diff("old", "new", maxLcs = 0))
        val snap = recorder.snapshot()
        assertEquals(3, snap.rounds)
        assertEquals(3, snap.compareCount)
        assertEquals(1, snap.degradedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(0, snap.assumedCount)
        assertEquals(DiffStats2.Empty, DiffStats2Recorder().snapshot())
    }

    // —— 非法：降级、坏阈值与空输入 ——

    /** 非法：任一串超 LCS 预算，降级整段替换，标 CLAMPED，块为 DELETE 旧 + INSERT 新。 */
    @Test
    fun thresholdDegradeWholeReplace() {
        val result = Diff2.diff("kitten", "sitting", maxLcs = 4)
        assertTrue(result.degraded)
        assertEquals(DiffMark2.CLAMPED, result.mark)
        assertEquals(0, result.lcsLength)
        assertEquals(DiffOp2.DELETE, result.blocks[0].op)
        assertEquals("kitten", result.blocks[0].text)
        assertEquals(DiffOp2.INSERT, result.blocks[1].op)
        assertEquals("sitting", result.blocks[1].text)
    }

    /** 非法：LCS 预算阈值非正，兜底整段替换并标 INVALID，降级位为真。 */
    @Test
    fun invalidThresholdFallbackWholeReplace() {
        val result = Diff2.diff("旧文", "新文", maxLcs = 0)
        assertTrue(result.degraded)
        assertEquals(DiffMark2.INVALID, result.mark)
        assertEquals(2, result.blocks.size)
        assertEquals("旧文", result.blocks[0].text)
        assertEquals("新文", result.blocks[1].text)
    }

    /** 非法：一侧为空，只出 INSERT（或 DELETE）块；双空标 ASSUMED。 */
    @Test
    fun oneSideEmptyAndBothEmpty() {
        val insert = Diff2.diff("", "abc")
        assertEquals(listOf(DiffOp2.INSERT), insert.blocks.map { it.op })
        assertEquals("abc", reconstruct(insert.blocks))

        val delete = Diff2.diff("abc", "")
        assertEquals(listOf(DiffOp2.DELETE), delete.blocks.map { it.op })

        val both = Diff2.diff("", "")
        assertEquals(DiffMark2.ASSUMED, both.mark)
        assertTrue(both.blocks.isEmpty())
        assertEquals(0, both.lcsLength)
        assertEquals(0, both.commonPrefix)
        assertEquals(0, both.commonSuffix)
    }
}
