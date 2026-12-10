package io.legado.app.core.index

import io.legado.app.core.index.AlphaJumpReachState.LetterProbe
import io.legado.app.core.index.AlphaJumpReachState.ReachEvent
import io.legado.app.core.index.AlphaJumpReachState.ReachResult
import io.legado.app.core.index.AlphaJumpReachState.RejectReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AlphaJumpReachJudger] 字母 / 数字首字可达性判定纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：空集拒绝、条目超上限拒绝、首字非字母数字拒绝、非单字符探针拒绝、
 * 域外字母探针拒绝、域内命中回首条位置、空桶不可达不兜底、可达 / 不可达清单固定序、同字母多条目
 * 保首现序、末条位置、恰上限放行、拒绝事件留痕、同输入幂等。
 */
class AlphaJumpReachJudgerTest {

    private fun reachedOf(result: ReachResult) = when (result) {
        is ReachResult.Reached -> result
        else -> error("预期 Reached，实际 $result")
    }

    private fun rejectedOf(result: ReachResult) = when (result) {
        is ReachResult.Rejected -> result
        else -> error("预期 Rejected，实际 $result")
    }

    private fun bucketOf(snapshot: AlphaJumpReachState.ReachSnapshot, key: String) =
        snapshot.buckets.firstOrNull { it.key == key } ?: error("预期存在桶 $key")

    @Test
    fun `空集合_拒绝_EMPTY_ENTRIES`() {
        val rejected = rejectedOf(AlphaJumpReachJudger.judge(emptyList()))
        assertEquals(RejectReason.EMPTY_ENTRIES, rejected.reason)
        assertTrue(rejected.events.any { it is ReachEvent.ReachRejected })
    }

    @Test
    fun `条目数超上限_拒绝_ENTRY_OVER_LIMIT`() {
        val entries = List(AlphaJumpReachState.MAX_ENTRIES + 1) { "Apple" }
        val rejected = rejectedOf(AlphaJumpReachJudger.judge(entries))
        assertEquals(RejectReason.ENTRY_OVER_LIMIT, rejected.reason)
    }

    @Test
    fun `条目首字为汉字_拒绝_NON_ALNUM_ENTRY`() {
        val rejected = rejectedOf(AlphaJumpReachJudger.judge(listOf("阿房宫")))
        assertEquals(RejectReason.NON_ALNUM_ENTRY, rejected.reason)
    }

    @Test
    fun `条目首字为符号_拒绝_NON_ALNUM_ENTRY`() {
        val rejected = rejectedOf(AlphaJumpReachJudger.judge(listOf("!标记")))
        assertEquals(RejectReason.NON_ALNUM_ENTRY, rejected.reason)
    }

    @Test
    fun `条目首字为纯空白_拒绝_NON_ALNUM_ENTRY`() {
        val rejected = rejectedOf(AlphaJumpReachJudger.judge(listOf("   ")))
        assertEquals(RejectReason.NON_ALNUM_ENTRY, rejected.reason)
    }

    @Test
    fun `条目首字非字母数字_事件记录EntryRejected`() {
        val rejected = rejectedOf(AlphaJumpReachJudger.judge(listOf("阿房宫")))
        val entryRejected = rejected.events.filterIsInstance<ReachEvent.EntryRejected>()
        assertEquals(1, entryRejected.size)
        assertEquals(0, entryRejected[0].index)
    }

    @Test
    fun `正常批次_桶首条位置与条数正确`() {
        val reached = reachedOf(
            AlphaJumpReachJudger.judge(listOf("Apple", "Banana", "Cherry", "Delta")),
        )
        val a = bucketOf(reached.snapshot, "A")
        assertEquals(0, a.startIndex)
        assertEquals(1, a.endIndex)
        assertEquals(1, a.count)
        val b = bucketOf(reached.snapshot, "B")
        assertEquals(1, b.startIndex)
        assertEquals(2, b.endIndex)
        val c = bucketOf(reached.snapshot, "C")
        assertEquals(2, c.startIndex)
        assertEquals(3, c.endIndex)
        val d = bucketOf(reached.snapshot, "D")
        assertEquals(3, d.startIndex)
        assertEquals(4, d.endIndex)
    }

    @Test
    fun `同字母多条目_保首现序_首条为最早下标`() {
        val reached = reachedOf(AlphaJumpReachJudger.judge(listOf("ant", "Apple", "apricot")))
        val a = bucketOf(reached.snapshot, "A")
        assertEquals(0, a.startIndex)
        assertEquals(3, a.endIndex)
        assertEquals(3, a.count)
        assertEquals(0, a.firstIndex)
    }

    @Test
    fun `桶末条位置_为endIndex减一`() {
        val reached = reachedOf(AlphaJumpReachJudger.judge(listOf("ant", "Apple")))
        val a = bucketOf(reached.snapshot, "A")
        assertEquals(1, a.lastIndex)
    }

    @Test
    fun `探针可达字母_返回首条位置`() {
        val reached = reachedOf(
            AlphaJumpReachJudger.judge(listOf("Apple", "Banana", "Cherry")),
        )
        val probe = AlphaJumpReachJudger.probe(reached.snapshot, "B")
        assertTrue(probe is LetterProbe.Reachable)
        probe as LetterProbe.Reachable
        assertEquals("B", probe.key)
        assertEquals(1, probe.firstIndex)
        assertEquals(1, probe.count)
    }

    @Test
    fun `探针小写字母_折叠大写命中`() {
        val reached = reachedOf(
            AlphaJumpReachJudger.judge(listOf("Apple", "Banana")),
        )
        val probe = AlphaJumpReachJudger.probe(reached.snapshot, "b")
        assertTrue(probe is LetterProbe.Reachable)
        probe as LetterProbe.Reachable
        assertEquals("B", probe.key)
        assertEquals(1, probe.firstIndex)
    }

    @Test
    fun `探针数字桶_可达`() {
        val reached = reachedOf(AlphaJumpReachJudger.judge(listOf("1号路", "2号街")))
        val one = bucketOf(reached.snapshot, "1")
        assertEquals(0, one.startIndex)
        assertEquals(1, one.count)
        val probe = AlphaJumpReachJudger.probe(reached.snapshot, "1")
        assertTrue(probe is LetterProbe.Reachable)
        probe as LetterProbe.Reachable
        assertEquals(0, probe.firstIndex)
    }

    @Test
    fun `探针不可达字母_返回Unreachable不兜底`() {
        val reached = reachedOf(
            AlphaJumpReachJudger.judge(listOf("Apple", "Banana", "Cherry")),
        )
        val probe = AlphaJumpReachJudger.probe(reached.snapshot, "Z")
        assertTrue(probe is LetterProbe.Unreachable)
        assertEquals("Z", (probe as LetterProbe.Unreachable).letter)
    }

    @Test
    fun `数字不可达_探针Unreachable`() {
        val reached = reachedOf(AlphaJumpReachJudger.judge(listOf("Apple", "Banana")))
        val probe = AlphaJumpReachJudger.probe(reached.snapshot, "9")
        assertTrue(probe is LetterProbe.Unreachable)
    }

    @Test
    fun `可达与不可达清单_固定序A到Z再接0到9`() {
        val reached = reachedOf(
            AlphaJumpReachJudger.judge(listOf("Apple", "Banana")),
        )
        assertEquals(listOf("A", "B"), reached.snapshot.reachableKeys)
        val unreachable = reached.snapshot.unreachableKeys
        assertEquals("C", unreachable.first())
        val zPos = unreachable.indexOf("Z")
        val zeroPos = unreachable.indexOf("0")
        assertTrue(zPos >= 0)
        assertTrue(zeroPos >= 0)
        assertTrue(zPos < zeroPos)
    }

    @Test
    fun `探针多字符_拒绝_MULTI_CHAR_LETTER`() {
        val reached = reachedOf(AlphaJumpReachJudger.judge(listOf("Apple")))
        val probe = AlphaJumpReachJudger.probe(reached.snapshot, "AB")
        assertTrue(probe is LetterProbe.Rejected)
        probe as LetterProbe.Rejected
        assertEquals(RejectReason.MULTI_CHAR_LETTER, probe.reason)
    }

    @Test
    fun `探针空串_拒绝_MULTI_CHAR_LETTER`() {
        val reached = reachedOf(AlphaJumpReachJudger.judge(listOf("Apple")))
        val probe = AlphaJumpReachJudger.probe(reached.snapshot, "")
        assertTrue(probe is LetterProbe.Rejected)
        probe as LetterProbe.Rejected
        assertEquals(RejectReason.MULTI_CHAR_LETTER, probe.reason)
    }

    @Test
    fun `探针纯空白_拒绝_MULTI_CHAR_LETTER`() {
        val reached = reachedOf(AlphaJumpReachJudger.judge(listOf("Apple")))
        val probe = AlphaJumpReachJudger.probe(reached.snapshot, "   ")
        assertTrue(probe is LetterProbe.Rejected)
        probe as LetterProbe.Rejected
        assertEquals(RejectReason.MULTI_CHAR_LETTER, probe.reason)
    }

    @Test
    fun `探针符号_拒绝_OUT_OF_DOMAIN_LETTER`() {
        val reached = reachedOf(AlphaJumpReachJudger.judge(listOf("Apple")))
        val probe = AlphaJumpReachJudger.probe(reached.snapshot, "!")
        assertTrue(probe is LetterProbe.Rejected)
        probe as LetterProbe.Rejected
        assertEquals(RejectReason.OUT_OF_DOMAIN_LETTER, probe.reason)
    }

    @Test
    fun `探针汉字_拒绝_OUT_OF_DOMAIN_LETTER`() {
        val reached = reachedOf(AlphaJumpReachJudger.judge(listOf("Apple")))
        val probe = AlphaJumpReachJudger.probe(reached.snapshot, "阿")
        assertTrue(probe is LetterProbe.Rejected)
        probe as LetterProbe.Rejected
        assertEquals(RejectReason.OUT_OF_DOMAIN_LETTER, probe.reason)
    }

    @Test
    fun `探针域外希腊字母_拒绝且不抛异常`() {
        val reached = reachedOf(AlphaJumpReachJudger.judge(listOf("Apple")))
        val probe = AlphaJumpReachJudger.probe(reached.snapshot, "Ω")
        assertTrue(probe is LetterProbe.Rejected)
        probe as LetterProbe.Rejected
        assertEquals(RejectReason.OUT_OF_DOMAIN_LETTER, probe.reason)
    }

    @Test
    fun `条目数恰为上限_放行`() {
        val entries = List(AlphaJumpReachState.MAX_ENTRIES) { "Apple" }
        val reached = reachedOf(AlphaJumpReachJudger.judge(entries))
        val a = bucketOf(reached.snapshot, "A")
        assertEquals(AlphaJumpReachState.MAX_ENTRIES, a.count)
    }

    @Test
    fun `同输入两次判定_快照与事件逐字段一致`() {
        val entries = listOf("ant", "Apple", "Banana", "Cherry")
        val first = AlphaJumpReachJudger.judge(entries)
        val second = AlphaJumpReachJudger.judge(entries)
        assertEquals(first, second)
    }

    @Test
    fun `拒绝态事件留痕_原因码与请求串一致`() {
        val rejected = rejectedOf(AlphaJumpReachJudger.judge(listOf("!标记")))
        val recorded = rejected.events.filterIsInstance<ReachEvent.ReachRejected>()
        assertEquals(1, recorded.size)
        assertEquals(RejectReason.NON_ALNUM_ENTRY, recorded[0].reason)
        assertEquals("!标记", recorded[0].rawRequest)
    }
}
