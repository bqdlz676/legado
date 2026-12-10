package io.legado.app.core.index

import io.legado.app.core.index.PolyphoneState.InitialCandidate
import io.legado.app.core.index.PolyphoneState.PendingReason
import io.legado.app.core.index.PolyphoneState.PolyphoneEvent
import io.legado.app.core.index.PolyphoneState.PolyphoneResult
import io.legado.app.core.index.PolyphoneState.RejectReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PolyphoneDispatcher] 多音字首字母消歧纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：唯一命中定首字母并带依据读音与来源、无表命中待定并列全部候选、
 * 单候选无表不猜、多值命中拒绝、首字母非单字母拒绝、候选集空拒绝、词条空拒绝、候选超上限拒绝、
 * 词条超长拒绝、幂等、待定原因稳定、三候选固定序、大小写归一、排序稳定、大样本抽样确定性、
 * 确定序与输入序无关、无解待定、同读音多首字母待定、恰为上限通过、事件留痕。
 */
class PolyphoneDispatcherTest {

    private fun candidate(initial: String, reading: String, source: String = "逐字首音") =
        InitialCandidate(initial = initial, reading = reading, source = source)

    private fun dispatch(
        entry: String,
        candidates: List<InitialCandidate>,
        readingTable: Map<String, List<String>> = emptyMap(),
    ) = PolyphoneDispatcher.dispatch(entry, candidates, readingTable)

    private fun disambiguatedOf(result: PolyphoneResult) = when (result) {
        is PolyphoneResult.Disambiguated -> result
        else -> error("预期 Disambiguated，实际 $result")
    }

    private fun pendingOf(result: PolyphoneResult) = when (result) {
        is PolyphoneResult.Pending -> result
        else -> error("预期 Pending，实际 $result")
    }

    private fun rejectedOf(result: PolyphoneResult) = when (result) {
        is PolyphoneResult.Rejected -> result
        else -> error("预期 Rejected，实际 $result")
    }

    @Test
    fun `唯一命中_定首字母携带依据读音与来源`() {
        val result = disambiguatedOf(
            dispatch(
                "长",
                listOf(
                    candidate("C", "cháng", "词级读音表"),
                    candidate("Z", "zhǎng"),
                ),
                mapOf("长" to listOf("cháng")),
            ),
        )
        assertEquals("C", result.initial)
        assertEquals("cháng", result.reading)
        assertEquals("词级读音表", result.source)
        assertTrue(result.events.any { it is PolyphoneEvent.Disambiguated })
    }

    @Test
    fun `无表命中_三候选待定并列出全部候选`() {
        val result = pendingOf(
            dispatch(
                "行",
                listOf(
                    candidate("H", "háng"),
                    candidate("X", "xíng"),
                    candidate("H", "hàng"),
                ),
            ),
        )
        assertEquals(PendingReason.TABLE_MISS, result.reason)
        assertEquals(3, result.candidates.size)
    }

    @Test
    fun `单候选_无表命中仍待定不猜`() {
        val result = pendingOf(dispatch("乐", listOf(candidate("Y", "lè"))))
        assertEquals(PendingReason.TABLE_MISS, result.reason)
        assertEquals(1, result.candidates.size)
    }

    @Test
    fun `多值命中_整条拒绝不猜其中之一`() {
        val result = rejectedOf(
            dispatch(
                "行",
                listOf(candidate("H", "háng"), candidate("X", "xíng")),
                mapOf("行" to listOf("xíng", "háng")),
            ),
        )
        assertEquals(RejectReason.MULTI_TABLE_HITS, result.reason)
        assertTrue(result.events.any { it is PolyphoneEvent.MultiTableHit })
    }

    @Test
    fun `候选首字母多字符_拒绝`() {
        val result = rejectedOf(
            dispatch("朝", listOf(candidate("AB", "cháo")), mapOf("朝" to listOf("cháo"))),
        )
        assertEquals(RejectReason.INVALID_LETTER, result.reason)
        assertTrue(result.events.any { it is PolyphoneEvent.InvalidLetter })
    }

    @Test
    fun `候选首字母数字符号_拒绝`() {
        val result = rejectedOf(dispatch("朝", listOf(candidate("1", "cháo"))))
        assertEquals(RejectReason.INVALID_LETTER, result.reason)
    }

    @Test
    fun `候选集空_拒绝`() {
        val result = rejectedOf(dispatch("长", emptyList()))
        assertEquals(RejectReason.EMPTY_CANDIDATES, result.reason)
        assertTrue(result.events.any { it is PolyphoneEvent.CandidatesEmpty })
    }

    @Test
    fun `词条空串与纯空白_拒绝`() {
        val blank = rejectedOf(dispatch("", listOf(candidate("C", "cháng"))))
        assertEquals(RejectReason.EMPTY_ENTRY, blank.reason)
        val whitespace = rejectedOf(dispatch("   ", listOf(candidate("C", "cháng"))))
        assertEquals(RejectReason.EMPTY_ENTRY, whitespace.reason)
    }

    @Test
    fun `候选数超上限_拒绝并列全部候选`() {
        val tooMany = List(PolyphoneState.MAX_CANDIDATES + 1) { index ->
            candidate(('A' + index).toString(), "p$index")
        }
        val result = rejectedOf(dispatch("长", tooMany))
        assertEquals(RejectReason.OVER_CANDIDATE_LIMIT, result.reason)
        assertEquals(PolyphoneState.MAX_CANDIDATES + 1, result.candidates.size)
    }

    @Test
    fun `词条超长_拒绝`() {
        val longEntry = "欧阳修醉翁亭记环滁皆山也其西南诸峰"
        val result = rejectedOf(dispatch(longEntry, listOf(candidate("O", "ōu"))))
        assertEquals(RejectReason.ENTRY_TOO_LONG, result.reason)
        assertTrue(result.events.any { it is PolyphoneEvent.EntryTooLong })
    }

    @Test
    fun `同一候选列表_两次调用幂等逐字段一致`() {
        val candidates = listOf(candidate("Z", "zhǎng"), candidate("C", "cháng"))
        val first = dispatch("长", candidates, mapOf("长" to listOf("zhǎng")))
        val second = dispatch("长", candidates, mapOf("长" to listOf("zhǎng")))
        assertEquals(first.toString(), second.toString())
    }

    @Test
    fun `待定原因稳定_乱序输入结果一致`() {
        val first = dispatch("行", listOf(candidate("H", "háng"), candidate("X", "xíng")))
        val second = dispatch("行", listOf(candidate("X", "xíng"), candidate("H", "háng")))
        assertEquals(first.toString(), second.toString())
        assertEquals(PendingReason.TABLE_MISS, pendingOf(second).reason)
    }

    @Test
    fun `三候选_待定清单按首字母固定序排列`() {
        val result = pendingOf(
            dispatch(
                "重",
                listOf(candidate("Z", "zhòng"), candidate("C", "chóng"), candidate("Z", "zhōng")),
            ),
        )
        assertEquals(listOf("C", "Z", "Z"), result.candidates.map { it.initial })
    }

    @Test
    fun `字母大小写归一_小写首字母归一为大写`() {
        val result = disambiguatedOf(
            dispatch("长", listOf(candidate("c", "cháng")), mapOf("长" to listOf("cháng"))),
        )
        assertEquals("C", result.initial)
    }

    @Test
    fun `排序稳定_同首字母同读音按来源升序`() {
        val result = pendingOf(
            dispatch(
                "长",
                listOf(
                    candidate("C", "cháng", "逐字首音"),
                    candidate("C", "cháng", "词级读音表"),
                ),
            ),
        )
        assertEquals(listOf("词级读音表", "逐字首音"), result.candidates.map { it.source })
    }

    @Test
    fun `大样本抽样_两次调用确定性一致`() {
        val entries = (0 until 50).map { index ->
            val entry = "词条$index"
            val candidates = listOf(candidate("P", "p$index"), candidate("Q", "q$index"))
            entry to candidates
        }
        val first = entries.map { (entry, candidates) -> dispatch(entry, candidates).toString() }
        val second = entries.map { (entry, candidates) -> dispatch(entry, candidates).toString() }
        assertEquals(first, second)
    }

    @Test
    fun `确定序_候选反转输入输出候选顺序一致`() {
        val forward = dispatch("行", listOf(candidate("H", "háng"), candidate("X", "xíng")))
        val reversed = dispatch("行", listOf(candidate("X", "xíng"), candidate("H", "háng")))
        assertEquals(pendingOf(forward).candidates, pendingOf(reversed).candidates)
    }

    @Test
    fun `唯一表读音无候选匹配_无解待定`() {
        val result = pendingOf(
            dispatch("番", listOf(candidate("P", "pān")), mapOf("番" to listOf("bō"))),
        )
        assertEquals(PendingReason.UNRESOLVED, result.reason)
        assertTrue(result.events.any { it is PolyphoneEvent.Unresolved })
    }

    @Test
    fun `同一读音对应多个首字母_无解待定不猜`() {
        val result = pendingOf(
            dispatch(
                "长",
                listOf(candidate("C", "cháng"), candidate("K", "cháng")),
                mapOf("长" to listOf("cháng")),
            ),
        )
        assertEquals(PendingReason.UNRESOLVED, result.reason)
    }

    @Test
    fun `恰为上限候选_通过校验进待定`() {
        val atLimit = List(PolyphoneState.MAX_CANDIDATES) { index ->
            candidate(('A' + index).toString(), "p$index")
        }
        val result = pendingOf(dispatch("长", atLimit))
        assertEquals(PolyphoneState.MAX_CANDIDATES, result.candidates.size)
    }

    @Test
    fun `唯一命中_读音大小写与空白差异可比对`() {
        val result = disambiguatedOf(
            dispatch("长", listOf(candidate("C", " chang ")), mapOf("长" to listOf("CHANG"))),
        )
        assertEquals("C", result.initial)
    }

    @Test
    fun `拒绝态候选清单留痕_不静默丢弃`() {
        val candidates = listOf(candidate("H", "háng"), candidate("X", "xíng"))
        val result = rejectedOf(
            dispatch("行", candidates, mapOf("行" to listOf("xíng", "háng"))),
        )
        assertEquals(2, result.candidates.size)
        assertFalse(result.message.isBlank())
    }
}
