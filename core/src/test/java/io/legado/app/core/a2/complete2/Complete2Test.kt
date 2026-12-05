package io.legado.app.core.a2.complete2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 补全候选排序内核单测：锁定三路车道判定、去重、截断留标、子序列推定、
 * 空 / 非法输入兜底与统计快照。纯 JVM，仅 junit 与同包类型。
 */
class Complete2Test {

    private fun entry(id: String, title: String, pinyin: String, initials: String) =
        CompleteEntry(id = id, title = title, pinyin = pinyin, initials = initials)

    // —— 正例 ——

    @Test
    fun `full pinyin prefix scores full weight`() {
        // 断言①：全拼前缀命中车道为 FULL_PINYIN，质量系数 1.0，得分等于默认全拼权重 1.0。
        val result = CompleteScorer.rank(
            query = "zhang",
            entries = listOf(entry("1", "张甲", "zhangjia", "zj")),
        )
        assertEquals(1, result.hits.size)
        assertEquals(MatchKind2.FULL_PINYIN, result.hits[0].lane)
        assertEquals(1.0, result.hits[0].score, 1e-9)
        assertFalse(result.invalid)
    }

    @Test
    fun `initials prefix match lane`() {
        // 断言②：全拼不以前缀起首、首字母前缀命中时车道为 INITIALS，得分 0.8 * 0.9 = 0.72。
        val result = CompleteScorer.rank(
            query = "ls",
            entries = listOf(entry("1", "李四", "lisi", "ls")),
        )
        assertEquals(MatchKind2.INITIALS, result.hits[0].lane)
        assertEquals(0.72, result.hits[0].score, 1e-9)
    }

    @Test
    fun `title substring match lane`() {
        // 断言③：标题子串命中车道为 SUBSTRING，得分 0.6 * 0.7 = 0.42。
        val result = CompleteScorer.rank(
            query = "三",
            entries = listOf(entry("1", "三国志", "sanguozhi", "sgz")),
        )
        assertEquals(MatchKind2.SUBSTRING, result.hits[0].lane)
        assertEquals(0.42, result.hits[0].score, 1e-9)
    }

    @Test
    fun `higher score ranks ahead`() {
        // 断言④：全拼命中得分高于子串命中，排序后全拼条目居首。
        val entries = listOf(
            entry("1", "三国志", "sanguozhi", "sgz"),
            entry("2", "张甲", "zhangjia", "zj"),
        )
        val result = CompleteScorer.rank(query = "zhang", entries = entries)
        assertEquals("2", result.hits[0].id)
        assertTrue(result.hits[0].score > result.hits[1].score)
    }

    @Test
    fun `duplicate normalized title dedup keeps one`() {
        // 断言⑤：归一标题相同的两条候选去重后只出一条。
        val entries = listOf(
            entry("1", "甲", "jia", "j"),
            entry("2", " 甲 ", "jia2", "j2"),
        )
        val result = CompleteScorer.rank(query = "jia", entries = entries)
        assertEquals(1, result.hits.size)
    }

    @Test
    fun `limit truncates and counts dropped with clamped mark`() {
        // 断言⑥：5 条命中上限 2，保留 2、丢弃 3，保留条目标记 CLAMPED；统计快照对账一致。
        val entries = (1..5).map { entry("$it", "甲$it", "jia$it", "j$it") }
        val result = CompleteScorer.rank(query = "jia", entries = entries, limit = 2)
        assertEquals(2, result.hits.size)
        assertEquals(3, result.dropped)
        assertTrue(result.hits.all { it.mark == Mark2.CLAMPED })

        val recorder = CompleteStats2Recorder()
        recorder.record(result)
        val stats = recorder.snapshot()
        assertEquals(1, stats.rounds)
        assertEquals(3, stats.droppedCount)
    }

    @Test
    fun `subsequence fallback marked assumed`() {
        // 断言⑦：查询字符按序散落在标题中、无连续子串时走 SUBSEQUENCE，标记 ASSUMED。
        val result = CompleteScorer.rank(
            query = "abc",
            entries = listOf(entry("1", "a篮b球c", "lanqiu", "lq")),
        )
        assertEquals(MatchKind2.SUBSEQUENCE, result.hits[0].lane)
        assertEquals(Mark2.ASSUMED, result.hits[0].mark)
    }

    // —— 边界 ——

    @Test
    fun `blank query is invalid`() {
        // 断言⑧：空白查询判非法，命中为空，不参与排序。
        val result = CompleteScorer.rank(query = "   ", entries = listOf(entry("1", "甲", "jia", "j")))
        assertTrue(result.invalid)
        assertTrue(result.hits.isEmpty())
    }

    @Test
    fun `empty candidate list is invalid`() {
        // 断言⑨：空候选集判非法，回执不除零；空记录器快照等于 Empty 基线。
        val result = CompleteScorer.rank(query = "jia", entries = emptyList())
        assertTrue(result.invalid)
        assertTrue(result.hits.isEmpty())
        val recorder = CompleteStats2Recorder()
        assertEquals(CompleteStats2.Empty, recorder.snapshot())
    }

    @Test
    fun `negative limit clamps to zero without crash`() {
        // 断言⑩：负上限钳为 0，全部截断，丢弃数等于命中总数。
        val entries = listOf(entry("1", "甲", "jia", "j"), entry("2", "乙", "yi", "y"))
        val result = CompleteScorer.rank(query = "jia", entries = entries, limit = -2)
        assertTrue(result.hits.isEmpty())
        assertEquals(2, result.dropped)
    }

    @Test
    fun `matching is case insensitive`() {
        // 断言⑪：查询与标题全拼统一转小写后比较，大小写不影响命中。
        val result = CompleteScorer.rank(
            query = "SAN",
            entries = listOf(entry("1", "三毛", "sanmao", "sm")),
        )
        assertEquals(1, result.hits.size)
        assertEquals(MatchKind2.FULL_PINYIN, result.hits[0].lane)
    }

    @Test
    fun `equal scores keep original order`() {
        // 断言⑫：同分候选按原始次序稳定并列，先出现者居首。
        val entries = listOf(entry("1", "ab", "ab1", "a1"), entry("2", "ac", "ac2", "a2"))
        val result = CompleteScorer.rank(query = "a", entries = entries)
        assertEquals(2, result.hits.size)
        assertEquals("1", result.hits[0].id)
        assertEquals("2", result.hits[1].id)
        assertEquals(result.hits[0].score, result.hits[1].score, 1e-9)
    }

    @Test
    fun `no match yields empty but valid result`() {
        // 断言⑬：全部未命中时回执为空，但输入本身合法，invalid 为 false。
        val result = CompleteScorer.rank(
            query = "xyzzy",
            entries = listOf(entry("1", "甲", "jia", "j"), entry("2", "乙", "yi", "y")),
        )
        assertTrue(result.hits.isEmpty())
        assertFalse(result.invalid)
    }

    // —— 非法 / 兜底 ——

    @Test
    fun `negative weights clamp to zero`() {
        // 断言⑭：负权重钳为 0，命中条目得分归零，不抛异常。
        val result = CompleteScorer.rank(
            query = "jia",
            entries = listOf(entry("1", "甲", "jia", "j")),
            weights = ScoreWeights(-1.0, -1.0, -1.0, -1.0),
        )
        assertEquals(1, result.hits.size)
        assertEquals(0.0, result.hits[0].score, 1e-9)
    }

    @Test
    fun `blank id entry marked invalid`() {
        // 断言⑮：命中条目 id 为空白时标记 INVALID，不混入正常命中展示。
        val result = CompleteScorer.rank(
            query = "jia",
            entries = listOf(entry("", "甲", "jia", "j")),
        )
        assertEquals(1, result.hits.size)
        assertEquals(Mark2.INVALID, result.hits[0].mark)
    }
}
