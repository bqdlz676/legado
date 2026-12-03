package io.legado.app.core.recommend

import io.legado.app.core.recommend.NextReadSuggester.BookCandidate
import io.legado.app.core.recommend.NextReadSuggester.ReasonCode
import io.legado.app.core.recommend.NextReadSuggester.SuggestOutcome
import io.legado.app.core.recommend.NextReadSuggester.TasteProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [NextReadSuggester] 候选打分与去重纯函数单测（纯 JVM，只用 org.junit）。断言落到具体分项
 * 得分 / 名次 / 入选剔除 / 稳定序；覆盖空池、冷启动、全已读完、全已弃、并列、卷序缺失、进度
 * 越界、大规模候选、id 重复、非法 id、近期读完剔除、截断回退、权重夹紧与两次调用确定性。
 */
class NextReadSuggesterTest {

    // 固定现在时刻（毫秒 epoch）；新鲜度衰减全部由它推算，测试内部不读系统时钟。
    private val now: Long = 1_700_000_000_000L

    // 一天毫秒数，与生产件内部换算口径一致。
    private val dayMs: Long = 86_400_000L

    // 构造候选书；未给信号项一律中性默认，避免干扰分项断言。字段顺序与 [BookCandidate] 一致。
    private fun book(
        id: String,
        author: String = "",
        tags: Set<String> = emptySet(),
        seriesName: String? = null,
        seriesVolume: Int? = null,
        progress: Double = 0.0,
        lastOpenedAt: Long = now,
        finished: Boolean = false,
        abandoned: Boolean = false,
        wordCount: Long = 0L,
        hasCover: Boolean = false,
    ): BookCandidate = BookCandidate(
        id, "书-$id", author, tags, seriesName, seriesVolume, wordCount,
        progress, lastOpenedAt, finished, abandoned, hasCover,
    )

    // 构造画像；未给项为空，三项全空即冷启动。
    private fun profile(
        authors: Set<String> = emptySet(),
        tags: Map<String, Double> = emptyMap(),
        recentFinished: List<String> = emptyList(),
    ): TasteProfile = TasteProfile(authors, tags, recentFinished)

    @Test
    fun `空候选池落空池态不抛异常`() {
        // 红点：空表被兜底成空成功态或抛异常，本用例状态断言会红。
        val outcome = NextReadSuggester.suggest(emptyList(), profile(), now)
        assertTrue(outcome is SuggestOutcome.EmptyPool)
        assertTrue((outcome as SuggestOutcome.EmptyPool).reason.isNotEmpty())
    }

    @Test
    fun `画像三项全空判冷启动且作者标签系列信号归零`() {
        // 红点：冷启动仍套用偏好加分，或 coldStart 标记丢失，本用例分项与标记断言会红。
        val outcome = NextReadSuggester.suggest(
            listOf(book("b1", author = "鲁迅", tags = setOf("小说"))),
            profile(),
            now,
        )
        assertTrue(outcome is SuggestOutcome.Success)
        val success = outcome as SuggestOutcome.Success
        assertTrue(success.coldStart)
        val top = success.recommendations.first()
        assertEquals(0.0, top.breakdown.authorScore.toDouble(), 1e-9)
        assertEquals(0.0, top.breakdown.tagScore.toDouble(), 1e-9)
        assertEquals(0.0, top.breakdown.seriesScore.toDouble(), 1e-9)
        assertEquals(ReasonCode.COLD_START, top.reasonCode)
    }

    @Test
    fun `全部已读完落全读完态并带剔除明细`() {
        // 红点：已读完仍进建议序，或全读完被并到空池态，本用例状态与剔除原因断言会红。
        val outcome = NextReadSuggester.suggest(
            listOf(book("f1", finished = true), book("f2", finished = true)),
            profile(),
            now,
        )
        assertTrue(outcome is SuggestOutcome.AllFinished)
        val allFinished = outcome as SuggestOutcome.AllFinished
        assertEquals(2, allFinished.rejected.size)
        assertTrue(allFinished.rejected.all { it.reason is NextReadSuggester.RejectReason.Finished })
    }

    @Test
    fun `全部已弃落全弃态明细带强降权`() {
        // 红点：已弃被直接剔除，或降权分丢失，本用例状态与罚分断言会红。
        val outcome = NextReadSuggester.suggest(
            listOf(book("a1", abandoned = true), book("a2", abandoned = true)),
            profile(),
            now,
        )
        assertTrue(outcome is SuggestOutcome.AllAbandoned)
        val allAbandoned = outcome as SuggestOutcome.AllAbandoned
        assertEquals(2, allAbandoned.suggestions.size)
        assertEquals(NextReadSuggester.ABANDONED_PENALTY,
            allAbandoned.suggestions.first().breakdown.abandonmentPenalty, 1e-9)
    }

    @Test
    fun `同分并列按入参原序号升序保稳定序`() {
        // 红点：并列改成取后到者或按 id 乱序，本用例名次与原序号断言会红。
        val outcome = NextReadSuggester.suggest(
            listOf(book("first"), book("second")),
            profile(),
            now,
        )
        val success = outcome as SuggestOutcome.Success
        assertEquals("first", success.recommendations[0].book.id)
        assertEquals("second", success.recommendations[1].book.id)
        assertEquals(success.recommendations[0].totalScore, success.recommendations[1].totalScore, 1e-9)
        assertEquals(1, success.recommendations[0].rank)
        assertEquals(2, success.recommendations[1].rank)
    }

    @Test
    fun `系列卷序缺失只享归属小额分不判续作`() {
        // 红点：卷序缺失仍按续作给高分，或归属分丢失，本用例分项与理由码断言会红。
        val outcome = NextReadSuggester.suggest(
            listOf(book("s1", seriesName = "长河三部曲", seriesVolume = null)),
            profile(),
            now,
        )
        val top = (outcome as SuggestOutcome.Success).recommendations.first()
        assertEquals(NextReadSuggester.SERIES_NAME_PRESENT_BONUS,
            top.breakdown.seriesScore, 1e-9)
        assertTrue(top.reasonCode != ReasonCode.SERIES_NEXT)
    }

    @Test
    fun `进度越界被夹紧到01并登记夹紧清单`() {
        // 红点：负进度 / 超 1 进度被原样保留，或夹紧清单丢失，本用例回读进度与清单断言会红。
        val outcome = NextReadSuggester.suggest(
            listOf(book("p1", progress = 1.5), book("p2", progress = -0.2)),
            profile(),
            now,
        )
        val success = outcome as SuggestOutcome.Success
        assertEquals(setOf("p1", "p2"), success.clampedProgressIds.toSet())
        val p1 = success.recommendations.first { it.book.id == "p1" }
        val p2 = success.recommendations.first { it.book.id == "p2" }
        assertEquals(1.0, p1.book.progress.toDouble(), 1e-9)
        assertEquals(0.0, p2.book.progress.toDouble(), 1e-9)
    }

    @Test
    fun `十万级候选单遍打分出榜且两次排序一致`() {
        // 红点：打分存在嵌套回溯导致大规模超时，或排序不确定，本用例规模 / 名次一致性断言会红。
        val large = List(100_000) { index ->
            book("b-$index", progress = if (index % 7 == 0) 0.3 else 0.0)
        }
        val first = NextReadSuggester.suggest(large, profile(), now)
        val second = NextReadSuggester.suggest(large, profile(), now)
        val s1 = first as SuggestOutcome.Success
        val s2 = second as SuggestOutcome.Success
        assertEquals(NextReadSuggester.DEFAULT_TOP_N, s1.recommendations.size)
        assertEquals(s1.recommendations.map { it.book.id }, s2.recommendations.map { it.book.id })
        s1.recommendations.map { it.totalScore }
                    .zip(s2.recommendations.map { it.totalScore })
                    .forEach { (a, b) -> assertEquals(a, b, 1e-9) }
    }

    @Test
    fun `重复id保留首次后续副本记入重复清单`() {
        // 红点：重复 id 被第二条覆盖，或重复清单丢失，本用例留榜与清单断言会红。
        val outcome = NextReadSuggester.suggest(
            listOf(book("dup", author = "首位作者"), book("dup", author = "后续作者"), book("uniq")),
            profile(),
            now,
        )
        val success = outcome as SuggestOutcome.Success
        assertEquals(listOf("dup"), success.duplicatedIds)
        val dup = success.recommendations.first { it.book.id == "dup" }
        assertEquals("首位作者", dup.book.author)
        assertEquals(2, success.recommendations.size)
    }

    @Test
    fun `空白id判非法标识剔除其余为空池`() {
        // 红点：空白 id 被当成合法键入库，本用例状态断言会红。
        val outcome = NextReadSuggester.suggest(listOf(book("   ")), profile(), now)
        assertTrue(outcome is SuggestOutcome.EmptyPool)
    }

    @Test
    fun `同作者命中加分并记作者理由码`() {
        // 红点：作者归一化失配 / 加分丢失 / 理由码落错维，本用例分项、名次、理由码断言会红。
        val outcome = NextReadSuggester.suggest(
            listOf(book("matching", author = "鲁迅"), book("other", author = "莫言")),
            profile(authors = setOf("鲁迅")), now,
        )
        val success = outcome as SuggestOutcome.Success
        assertEquals("matching", success.recommendations.first().book.id)
        assertEquals(NextReadSuggester.AUTHOR_MATCH_BONUS, success.recommendations.first().breakdown.authorScore, 1e-9)
        assertEquals(ReasonCode.AUTHOR_MATCH, success.recommendations.first().reasonCode)
    }

    @Test
    fun `同标签命中按画像权重累加`() {
        // 红点：标签交集失配 / 权重未乘入，本用例标签分断言会红。
        val outcome = NextReadSuggester.suggest(
            listOf(book("t1", tags = setOf("小说", "历史"))),
            profile(tags = mapOf("小说" to 1.0, "历史" to 0.5)), now,
        )
        val top = (outcome as SuggestOutcome.Success).recommendations.first()
        val expected = NextReadSuggester.TAG_MATCH_PER_WEIGHT * (1.0 + 0.5)
        assertEquals(expected, top.breakdown.tagScore, 1e-9)
        assertEquals(ReasonCode.TAG_MATCH, top.reasonCode)
    }

    @Test
    fun `标签累加总分按上限封顶`() {
        // 红点：封顶闸丢失，多标签堆分压过主信号，本用例标签分断言会红。
        val outcome = NextReadSuggester.suggest(
            listOf(book("t1", tags = setOf("甲", "乙", "丙"))),
            profile(tags = mapOf("甲" to 1.0, "乙" to 1.0, "丙" to 1.0)), now,
        )
        val top = (outcome as SuggestOutcome.Success).recommendations.first()
        assertEquals(NextReadSuggester.TAG_MATCH_CAP, top.breakdown.tagScore, 1e-9)
    }

    @Test
    fun `同系列下一卷判续作加分`() {
        // 红点：续作关系未识别 / 卷序比较反向，本用例系列分与理由码断言会红。
        val outcome = NextReadSuggester.suggest(
            listOf(
                book("vol1", seriesName = "射雕", seriesVolume = 1, progress = 0.4),
                book("vol2", seriesName = "射雕", seriesVolume = 2, progress = 0.0),
            ),
            profile(),
            now,
        )
        val vol2 = (outcome as SuggestOutcome.Success).recommendations.first { it.book.id == "vol2" }
        assertEquals(NextReadSuggester.SERIES_CONTINUATION_BONUS, vol2.breakdown.seriesScore, 1e-9)
        assertEquals(ReasonCode.SERIES_NEXT, vol2.reasonCode)
    }

    @Test
    fun `未读完在读条目享续读加分优先于未开卷`() {
        // 红点：续读加分丢失 / 进度权重口径改坏，本用例名次与续读分断言会红。
        val outcome = NextReadSuggester.suggest(
            listOf(book("fresh", progress = 0.0), book("reading", progress = 0.5)),
            profile(),
            now,
        )
        val success = outcome as SuggestOutcome.Success
        assertEquals("reading", success.recommendations.first().book.id)
        val reading = success.recommendations.first()
        val expectedContinue = NextReadSuggester.CONTINUE_READING_BONUS *
            (1.0 - NextReadSuggester.CONTINUE_PROGRESS_RATIO + NextReadSuggester.CONTINUE_PROGRESS_RATIO * 0.5)
        assertEquals(expectedContinue, reading.breakdown.continueScore, 1e-9)
        assertEquals(ReasonCode.CONTINUE_READING, reading.reasonCode)
    }

    @Test
    fun `已弃条目强降权但不剔除`() {
        // 红点：弃书被直接剔除，或降权分未计入总分，本用例入选与罚分断言会红。
        val outcome = NextReadSuggester.suggest(
            listOf(book("kept"), book("dropped", abandoned = true)),
            profile(),
            now,
        )
        val success = outcome as SuggestOutcome.Success
        assertEquals(2, success.recommendations.size)
        assertEquals("kept", success.recommendations.first().book.id)
        val dropped = success.recommendations.first { it.book.id == "dropped" }
        assertEquals(NextReadSuggester.ABANDONED_PENALTY, dropped.breakdown.abandonmentPenalty, 1e-9)
        assertTrue(dropped.totalScore < success.recommendations.first().totalScore)
    }

    @Test
    fun `近期读完列表命中按重复推荐剔除`() {
        // 红点：近期读完列表未参与剔除，本用例剔除原因断言会红。
        val outcome = NextReadSuggester.suggest(
            listOf(book("just-finished"), book("still-open")),
            profile(recentFinished = listOf("just-finished")),
            now,
        )
        val success = outcome as SuggestOutcome.Success
        assertEquals(1, success.rejected.size)
        assertTrue(success.rejected.first().reason is NextReadSuggester.RejectReason.RecentlyFinished)
        assertEquals("still-open", success.recommendations.first().book.id)
    }

    @Test
    fun `久未打开新鲜分指数衰减从未打开给中性分`() {
        // 红点：衰减曲线改坏 / 从未打开被罚零分，本用例新鲜度分项断言会红。
        val outcome = NextReadSuggester.suggest(
            listOf(book("recent", lastOpenedAt = now), book("stale", lastOpenedAt = now - 14 * dayMs), book("never", lastOpenedAt = 0L)),
            profile(), now,
        )
        val success = outcome as SuggestOutcome.Success
        val recent = success.recommendations.first { it.book.id == "recent" }
        val stale = success.recommendations.first { it.book.id == "stale" }
        val never = success.recommendations.first { it.book.id == "never" }
        assertEquals(NextReadSuggester.DECAY_MAX_BONUS, recent.breakdown.recencyScore, 1e-9)
        assertEquals(NextReadSuggester.DECAY_MAX_BONUS * 0.5, stale.breakdown.recencyScore, 1e-9)
        assertEquals(NextReadSuggester.NEVER_OPENED_BONUS, never.breakdown.recencyScore, 1e-9)
        assertTrue(recent.breakdown.recencyScore > stale.breakdown.recencyScore)
    }

    @Test
    fun `topN截断名次连续非法topN回退默认值`() {
        // 红点：截断条数算错 / 名次重复 / 非法 topN 抛异常或回退丢失，本用例断言会红。
        val five = List(5) { index -> book("b-$index") }
        val clipped = NextReadSuggester.suggest(five, profile(), now, topN = 2)
        val clippedSuccess = clipped as SuggestOutcome.Success
        assertEquals(2, clippedSuccess.recommendations.size)
        assertEquals(listOf(1, 2), clippedSuccess.recommendations.map { it.rank })

        val fallback = NextReadSuggester.suggest(five, profile(), now, topN = 0)
        val fallbackSuccess = fallback as SuggestOutcome.Success
        assertEquals(5, fallbackSuccess.recommendations.size)
    }

    @Test
    fun `标签权重越界夹紧到01`() {
        // 红点：越界权重原样放大标签分，本用例标签分断言会红。
        val outcome = NextReadSuggester.suggest(
            listOf(book("t1", tags = setOf("小说"))),
            profile(tags = mapOf("小说" to 2.0)), now,
        )
        val top = (outcome as SuggestOutcome.Success).recommendations.first()
        assertEquals(NextReadSuggester.TAG_MATCH_PER_WEIGHT, top.breakdown.tagScore, 1e-9)
    }

    @Test
    fun `同输入两次调用总分与名次序列逐字段一致`() {
        // 红点：打分混入随机序 / 系统时钟 / 哈希序不确定，本用例双侧序列断言会红。
        val pool = listOf(
            book("a", author = "鲁迅", tags = setOf("小说"), progress = 0.3),
            book("b", seriesName = "三部曲", seriesVolume = 2),
            book("c", abandoned = true),
            book("d", lastOpenedAt = now - 20 * dayMs),
        )
        val first = NextReadSuggester.suggest(pool, profile(authors = setOf("鲁迅")), now)
        val second = NextReadSuggester.suggest(pool, profile(authors = setOf("鲁迅")), now)
        val s1 = first as SuggestOutcome.Success
        val s2 = second as SuggestOutcome.Success
        assertEquals(s1.recommendations.map { it.book.id }, s2.recommendations.map { it.book.id })
        s1.recommendations.map { it.totalScore }
                    .zip(s2.recommendations.map { it.totalScore })
                    .forEach { (a, b) -> assertEquals(a, b, 1e-9) }
    }
}
