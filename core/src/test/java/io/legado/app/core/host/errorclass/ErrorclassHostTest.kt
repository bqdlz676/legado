package io.legado.app.core.host.errorclass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 错误分类单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ErrorclassHostTest {

    private fun host() = ErrorclassHost()

    @Test
    fun `initial state is empty with placeholder record`() {
        val h = host()
        assertEquals(ErrorclassHostState.Empty, h.hostState)
        assertEquals("", h.state.latest.code)
        assertTrue(h.state.history.isEmpty())
    }

    @Test
    fun `network timeout code maps to network high confidence`() {
        val h = host()
        h.dispatch(ErrorclassEvent.Classify("NET_TIMEOUT", "slow", 100L))
        assertEquals(FaultKind.NETWORK, h.state.latest.kind)
        assertEquals(Confidence.HIGH, h.state.latest.confidence)
        assertEquals("NET_TIMEOUT", h.state.latest.matchedKey)
        assertEquals(ErrorclassHostState.Degraded, h.hostState)
    }

    @Test
    fun `source rule selector code maps to rule high confidence`() {
        val h = host()
        h.dispatch(ErrorclassEvent.Classify("RULE_EMPTY_SELECTOR", "empty pick", 100L))
        assertEquals(FaultKind.SOURCE_RULE, h.state.latest.kind)
        assertEquals(Confidence.HIGH, h.state.latest.confidence)
    }

    @Test
    fun `parse decode code maps to parse high confidence`() {
        val h = host()
        h.dispatch(ErrorclassEvent.Classify("PARSE_DECODE_FAIL", "gbk", 100L))
        assertEquals(FaultKind.PARSE, h.state.latest.kind)
        assertEquals(Confidence.HIGH, h.state.latest.confidence)
    }

    @Test
    fun `file not found code maps to file high confidence`() {
        val h = host()
        h.dispatch(ErrorclassEvent.Classify("FILE_NOT_FOUND", "missing", 100L))
        assertEquals(FaultKind.FILE, h.state.latest.kind)
        assertEquals(Confidence.HIGH, h.state.latest.confidence)
    }

    @Test
    fun `unknown code with network keyword falls to network medium`() {
        val h = host()
        h.dispatch(ErrorclassEvent.Classify("X_9001", "network unreachable", 100L))
        assertEquals(FaultKind.NETWORK, h.state.latest.kind)
        assertEquals(Confidence.MEDIUM, h.state.latest.confidence)
        assertEquals("network", h.state.latest.matchedKey)
        assertEquals(1, h.stats.keywordCount)
    }

    @Test
    fun `unknown code and unknown message falls to unknown low`() {
        val h = host()
        h.dispatch(ErrorclassEvent.Classify("WEREWOLF", "?", 100L))
        assertEquals(FaultKind.UNKNOWN, h.state.latest.kind)
        assertEquals(Confidence.LOW, h.state.latest.confidence)
        assertEquals("none", h.state.latest.matchedKey)
        assertEquals(ErrorclassHostState.Failed, h.hostState)
        assertEquals(1, h.stats.unknownCount)
    }

    @Test
    fun `known code still high confidence when message empty`() {
        val h = host()
        h.dispatch(ErrorclassEvent.Classify("NET_OFFLINE", "", 100L))
        assertEquals(FaultKind.NETWORK, h.state.latest.kind)
        assertEquals(Confidence.HIGH, h.state.latest.confidence)
        assertEquals("", h.state.latest.message)
    }

    @Test
    fun `empty code and empty message falls to unknown low`() {
        val h = host()
        h.dispatch(ErrorclassEvent.Classify("", "", 100L))
        assertEquals(FaultKind.UNKNOWN, h.state.latest.kind)
        assertEquals(Confidence.LOW, h.state.latest.confidence)
    }

    @Test
    fun `consecutive same code counts repeat`() {
        val h = host()
        h.dispatch(ErrorclassEvent.Classify("NET_TIMEOUT", "a", 1L))
        h.dispatch(ErrorclassEvent.Classify("NET_TIMEOUT", "b", 2L))
        assertEquals(1, h.stats.repeatCount)
        assertEquals(2, h.state.history.size)
    }

    @Test
    fun `dismiss moves host to ready but keeps history`() {
        val h = host()
        h.dispatch(ErrorclassEvent.Classify("PARSE_STRUCT_MISMATCH", "x", 100L))
        h.dispatch(ErrorclassEvent.Dismiss)
        assertEquals(ErrorclassHostState.Ready, h.hostState)
        assertEquals(1, h.stats.dismissedCount)
        assertEquals(1, h.state.history.size)
    }

    @Test
    fun `dismiss with empty history is rejected`() {
        val h = host()
        h.dispatch(ErrorclassEvent.Dismiss)
        assertEquals(0, h.stats.dismissedCount)
        assertEquals(ErrorclassHostState.Empty, h.hostState)
    }

    @Test
    fun `reset clears history but keeps accumulated stats`() {
        val h = host()
        h.dispatch(ErrorclassEvent.Classify("NET_TIMEOUT", "a", 1L))
        h.dispatch(ErrorclassEvent.Classify("FILE_CORRUPT", "b", 2L))
        h.dispatch(ErrorclassEvent.Reset)
        assertTrue(h.state.history.isEmpty())
        assertEquals(2, h.stats.total)
        assertEquals(1, h.stats.networkCount)
        assertEquals(1, h.stats.unknownCount)
    }

    @Test
    fun `five kind counts split by verdict`() {
        val h = host()
        h.dispatch(ErrorclassEvent.Classify("NET_5XX", "a", 1L))
        h.dispatch(ErrorclassEvent.Classify("RULE_MISSING", "b", 2L))
        h.dispatch(ErrorclassEvent.Classify("PARSE_EMPTY_BODY", "c", 3L))
        h.dispatch(ErrorclassEvent.Classify("FILE_TRUNCATED", "d", 4L))
        h.dispatch(ErrorclassEvent.Classify("ZZZ", "e", 5L))
        assertEquals(1, h.stats.networkCount)
        assertEquals(1, h.stats.ruleCount)
        assertEquals(1, h.stats.parseCount)
        assertEquals(1, h.stats.fileCount)
        assertEquals(1, h.stats.unknownCount)
    }

    @Test
    fun `network keyword wins over later parse keyword in same message`() {
        val h = host()
        h.dispatch(ErrorclassEvent.Classify("X_1", "parse failed but network down", 100L))
        assertEquals(FaultKind.NETWORK, h.state.latest.kind)
        assertEquals("network", h.state.latest.matchedKey)
    }

    @Test
    fun `rule keyword matches chinese source term`() {
        val h = host()
        h.dispatch(ErrorclassEvent.Classify("X_2", "书源规则失效", 100L))
        assertEquals(FaultKind.SOURCE_RULE, h.state.latest.kind)
        assertEquals(Confidence.MEDIUM, h.state.latest.confidence)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(ErrorclassEvent.Classify("NET_TIMEOUT", "a", 1L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["total"])
        assertEquals(1, snap["networkCount"])
        assertEquals(0, snap["unknownCount"])
        assertEquals(0, snap["keywordCount"])
        assertEquals(0, snap["repeatCount"])
        assertEquals(0, snap["dismissedCount"])
    }

    @Test
    fun `record keeps message and timestamp`() {
        val h = host()
        h.dispatch(ErrorclassEvent.Classify("FILE_PERMISSION", "readonly", 777L))
        assertEquals("readonly", h.state.latest.message)
        assertEquals(777L, h.state.latest.atMs)
    }

    @Test
    fun `中文解析文件关键词归类且非相邻同码不计重复`() {
        val h = host()
        h.dispatch(ErrorclassEvent.Classify("X_P", "正则解析失败", 1L))
        assertEquals(FaultKind.PARSE, h.state.latest.kind)
        assertEquals(Confidence.MEDIUM, h.state.latest.confidence)
        h.dispatch(ErrorclassEvent.Classify("X_F", "磁盘文件截断", 2L))
        assertEquals(FaultKind.FILE, h.state.latest.kind)
        assertEquals(2, h.stats.keywordCount)

        val r = host()
        r.dispatch(ErrorclassEvent.Classify("NET_TIMEOUT", "a", 1L))
        r.dispatch(ErrorclassEvent.Classify("FILE_NOT_FOUND", "b", 2L))
        r.dispatch(ErrorclassEvent.Classify("NET_TIMEOUT", "c", 3L))
        assertEquals(0, r.stats.repeatCount)
        assertEquals(3, r.stats.total)
    }

    @Test
    fun `复位后忽略被拒且快照键集合完整`() {
        val h = host()
        h.dispatch(ErrorclassEvent.Classify("NET_TIMEOUT", "a", 1L))
        h.dispatch(ErrorclassEvent.Reset)
        h.dispatch(ErrorclassEvent.Dismiss)
        assertEquals(0, h.stats.dismissedCount)
        assertEquals(ErrorclassHostState.Empty, h.hostState)
        assertEquals("nothing-to-dismiss", h.lastHint)
        assertEquals(9, h.stats.snapshot().size)
    }
}
