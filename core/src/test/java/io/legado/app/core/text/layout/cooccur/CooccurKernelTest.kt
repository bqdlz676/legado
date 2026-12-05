package io.legado.app.core.text.layout.cooccur

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 实体共现关联单测：距离分档 / 权重注入 / 索引去重 / 对数强度 / 钳制取值 /
 * 空索引兜底 / 前三排序 / 统计口径逐类断言。纯 JVM 夹具，不读资产、不联网、不依赖兄弟包。
 */
class CooccurKernelTest {

    private fun mention(
        entityId: String,
        chapter: Int = 0,
        paragraph: Int = 0,
        sentence: Int = 0,
        char: Int = 0,
        kind: EntityKind = EntityKind.PERSON,
    ): MentionSpan = MentionSpan.create(entityId, kind, chapter, paragraph, sentence, char)

    /** ① 同句权重高于同段。 */
    @Test
    fun `same sentence outranks same paragraph`() {
        val weight = DistanceWeight()
        val a = mention("A", 0, 1, 1, 0)
        val sameSentence = mention("B", 0, 1, 1, 5)
        val sameParagraph = mention("C", 0, 1, 2, 0)
        assertTrue(weight.weightOf(a, sameSentence) > weight.weightOf(a, sameParagraph))
    }

    /** ② 相邻段权重介于同段与同页之间。 */
    @Test
    fun `adjacent paragraph sits between same paragraph and same page`() {
        val weight = DistanceWeight()
        val anchor = mention("A", 0, 2, 0, 0)
        val sameParagraph = mention("B", 0, 2, 1, 0)
        val adjacent = mention("C", 0, 3, 0, 0)
        val samePage = mention("D", 0, 4, 0, 0)
        val wPara = weight.weightOf(anchor, sameParagraph)
        val wAdj = weight.weightOf(anchor, adjacent)
        val wPage = weight.weightOf(anchor, samePage)
        assertTrue(wPara > wAdj && wAdj > wPage)
    }

    /** ③ 跨章返回 0，档位为 null。 */
    @Test
    fun `cross chapter weight is zero`() {
        val weight = DistanceWeight()
        val a = mention("A", 0, 0, 0, 0)
        val b = mention("B", 1, 0, 0, 0)
        assertNull(weight.tierOf(a, b))
        assertEquals(0.0, weight.weightOf(a, b), 1e-9)
    }

    /** ④ 无自对：同一实体的两条提及不构成关联对。 */
    @Test
    fun `no self pair`() {
        val index = CooccurIndex(
            listOf(
                mention("A", char = 0),
                mention("A", char = 3),
                mention("B", char = 1),
            ),
        )
        assertTrue(index.allPairs().all { it.entityA != it.entityB })
        assertTrue(index.pairsOf("A").none { it.entityA == it.entityB })
    }

    /** ⑤ 同章同对不重复出现：章内一对一条，跨章才另立。 */
    @Test
    fun `same pair deduplicated within chapter`() {
        val mentions = listOf(
            mention("A", 0, 0, 0, 0), mention("B", 0, 0, 0, 1), mention("B", 0, 0, 0, 2),
            mention("A", 1, 0, 0, 0), mention("B", 1, 0, 0, 1),
        )
        val index = CooccurIndex(mentions)
        val ab = index.pairsOf("A").filter { it.entityB == "B" }
        assertEquals(2, ab.size)

        val chapter0 = Strength().summarize(mentions)
            .filter { it.chapterIndex == 0 && it.entityB == "B" }
        assertEquals(1, chapter0.size)
        assertEquals(2, chapter0.first().count)
    }

    /** ⑥ 次数按对数累积：十次共现强度不足单次十倍。 */
    @Test
    fun `count accumulates logarithmically`() {
        val one = Strength().summarize(
            listOf(mention("A", 0, 0, 0, 0), mention("B", 0, 0, 0, 1)),
        ).first()
        val tenMentions = buildList {
            add(mention("A", 0, 0, 0, 0))
            repeat(10) { add(mention("B", 0, 0, 0, it + 1)) }
        }
        val ten = Strength().summarize(tenMentions)
            .first { it.entityA == "A" && it.entityB == "B" }
        assertEquals(10, ten.count)
        assertTrue(ten.strength > one.strength)
        assertTrue(ten.strength < 10.0 * one.strength)
    }

    /** ⑦ 最近距离决定主权重：远档多次共现不抬高主档位。 */
    @Test
    fun `nearest distance decides primary weight`() {
        val mentions = listOf(
            mention("A", 0, 5, 0, 0),
            mention("B", 0, 9, 0, 0),
            mention("A", 0, 0, 0, 0),
            mention("B", 0, 0, 0, 1),
        )
        val pair = Strength().summarize(mentions).first()
        assertEquals(DistanceTier.SAME_SENTENCE, pair.bestTier)
        assertEquals(100.0, pair.bestWeight, 1e-9)
        assertEquals(4, pair.count)
    }

    /** ⑧ 负值钳制到 0 并标 clamped；全正值不标。 */
    @Test
    fun `negative indices clamped and marked`() {
        val bad = MentionSpan.create("X", EntityKind.PLACE, -1, -2, -3, -4)
        assertTrue(bad.clamped)
        assertEquals(0, bad.chapterIndex)
        assertEquals(0, bad.paragraphIndex)
        assertEquals(0, bad.sentenceIndex)
        assertEquals(0, bad.charOffset)

        val mixed = MentionSpan.create("Y", EntityKind.PLACE, -1, 2, 0, 0)
        assertTrue(mixed.clamped)
        assertEquals(0, mixed.chapterIndex)
        assertEquals(2, mixed.paragraphIndex)

        val good = MentionSpan.create("Z", EntityKind.PLACE, 0, 1, 0, 0)
        assertFalse(good.clamped)
    }

    /** ⑨ 空索引安全返回：空表、零统计、不抛异常。 */
    @Test
    fun `empty index returns safely`() {
        val index = CooccurIndex(emptyList())
        assertTrue(index.pairsOf("X").isEmpty())
        assertTrue(index.allPairs().isEmpty())
        assertTrue(index.entityIds().isEmpty())
        assertTrue(Strength().summarize(emptyList()).isEmpty())

        val stats = CooccurStatsFactory.summarize(emptyList())
        assertEquals(0, stats.mentionCount)
        assertEquals(0, stats.entityCount)
        assertEquals(0, stats.pairCount)
        assertEquals(0, stats.crossChapterPairCount)
        assertTrue(stats.topPairs.isEmpty())
    }

    /** ⑩ 最强三对按强度降序，并列按名字典序。 */
    @Test
    fun `top three sorted by strength descending`() {
        val mentions = buildList {
            add(mention("A", 0, 0, 0, 0))
            repeat(9) { add(mention("D", 0, 0, 0, it + 1)) }
            add(mention("A", 1, 0, 0, 0))
            repeat(4) { add(mention("C", 1, 0, 0, it + 1)) }
            add(mention("A", 2, 0, 0, 0))
            add(mention("B", 2, 0, 0, 1))
        }
        val stats = CooccurStatsFactory.summarize(mentions)
        assertEquals(listOf("AD", "AC", "AB"), stats.topPairs.map { it.entityA + it.entityB })
        val strengths = stats.topPairs.map { it.strength }
        assertEquals(strengths.sortedDescending(), strengths)
    }

    /** ⑪ 统计与输入一致：提及数、实体数、对数、跨章对数逐类对账。 */
    @Test
    fun `stats match input`() {
        val mentions = listOf(
            mention("A", 0, 0, 0, 0),
            mention("A", 0, 1, 0, 0),
            mention("B", 0, 0, 0, 1),
            mention("C", 1, 0, 0, 0),
        )
        val stats = CooccurStatsFactory.summarize(mentions)
        assertEquals(4, stats.mentionCount)
        assertEquals(3, stats.entityCount)
        assertEquals(1, stats.pairCount)
        assertEquals(0, stats.crossChapterPairCount)
    }

    /** 附：注入权重覆盖内置表；未注入档位回退内置口径。 */
    @Test
    fun `injected weights override table`() {
        val custom = DistanceWeight(
            mapOf(
                DistanceTier.SAME_SENTENCE to 12.0,
                DistanceTier.SAME_PARAGRAPH to 7.0,
            ),
        )
        val a = mention("A", 0, 0, 0, 0)
        val sameSentence = mention("B", 0, 0, 0, 1)
        val sameParagraph = mention("C", 0, 0, 1, 0)
        assertEquals(12.0, custom.weightOf(a, sameSentence), 1e-9)
        assertEquals(7.0, custom.weightOf(a, sameParagraph), 1e-9)
        assertEquals(35.0, custom.weightOf(mention("D", 0, 2, 0, 0), mention("E", 0, 3, 0, 0)), 1e-9)
    }
}
