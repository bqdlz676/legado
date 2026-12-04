package io.legado.app.core.lexicon.gloss2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 义项登记 / 义项排序 / 义项统计单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：同义项去重标 dup、频次降序、同频首见序、零频沉末位、
 * 统计快照对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Gloss2Test {

    /** ① 义项按首见序保留，后加的排在后面。 */
    @Test
    fun `senses keep first seen order`() {
        val registry = SenseRegistry()
        registry.add("诗", "诗歌")
        registry.add("诗", "诗经")
        assertEquals(listOf("诗歌", "诗经"), registry.sensesOf("诗"))
    }

    /** ② 同词同义项重复：标 DUP，不二次入库，dup 计数 +1。 */
    @Test
    fun `duplicate sense marked dup and not stored twice`() {
        val registry = SenseRegistry()
        assertEquals(DupResult.ADDED, registry.add("道", "道路"))
        assertEquals(DupResult.DUP, registry.add("道", "道路"))
        assertEquals(1, registry.dupCount)
        assertEquals(1, registry.sensesOf("道").size)
    }

    /** ③ 空词、空义项判 REJECTED，不入索引、不计 dup。 */
    @Test
    fun `blank word or sense rejected`() {
        val registry = SenseRegistry()
        assertEquals(DupResult.REJECTED, registry.add("", "义"))
        assertEquals(DupResult.REJECTED, registry.add("词", ""))
        assertTrue(registry.words().isEmpty())
    }

    /** ④ 排序按频次降序：高频在前。 */
    @Test
    fun `rank orders by frequency descending`() {
        val entries = listOf(
            RankEntry("低", 1, 0),
            RankEntry("高", 9, 1),
            RankEntry("中", 5, 2),
        )
        assertEquals(listOf("高", "中", "低"), Rank2.rank(entries).map { it.sense })
    }

    /** ⑤ 同频按首见序：firstSeen 小者在前。 */
    @Test
    fun `tie frequency breaks by first seen`() {
        val entries = listOf(
            RankEntry("乙", 5, 1),
            RankEntry("甲", 5, 0),
        )
        assertEquals(listOf("甲", "乙"), Rank2.rank(entries).map { it.sense })
    }

    /** ⑥ 频次全 0：整体沉末位，内部仍按首见序。 */
    @Test
    fun `zero frequency entries sink to bottom in seen order`() {
        val entries = listOf(
            RankEntry("零乙", 0, 1),
            RankEntry("零甲", 0, 0),
            RankEntry("有频", 3, 2),
        )
        val ranked = Rank2.rank(entries).map { it.sense }
        assertEquals("有频", ranked.first())
        assertEquals(listOf("零甲", "零乙"), ranked.drop(1))
    }

    /** ⑦ 混合排序：非零频降序在前，零频按首见序沉底。 */
    @Test
    fun `mixed active and idle ranking`() {
        val entries = listOf(
            RankEntry("零", 0, 0),
            RankEntry("三", 3, 1),
            RankEntry("五", 5, 2),
            RankEntry("零二", 0, 3),
        )
        assertEquals(
            listOf("五", "三", "零", "零二"),
            Rank2.rank(entries).map { it.sense },
        )
    }

    /** ⑧ 空输入排序不崩，返空表。 */
    @Test
    fun `ranking empty input yields empty`() {
        assertTrue(Rank2.rank(emptyList()).isEmpty())
    }

    /** ⑨ 统计对账：义项总数、dup 数、词数、平均每词义项数。 */
    @Test
    fun `gloss stats tally senses dup and average`() {
        val registry = SenseRegistry()
        registry.add("a", "义一")
        registry.add("a", "义二")
        registry.add("a", "义二")
        registry.add("b", "义三")
        val stats = GlossStats2.build(registry)
        assertEquals(3, stats.senseCount)
        assertEquals(1, stats.dupCount)
        assertEquals(2, stats.wordCount)
        assertEquals(1.5, stats.avgSensesPerWord, 1e-9)
    }

    /** ⑩ Empty 基线全零、均值 0.0。 */
    @Test
    fun `empty gloss stats baseline zero`() {
        assertEquals(0, GlossStats2.Empty.senseCount)
        assertEquals(0, GlossStats2.Empty.dupCount)
        assertEquals(0.0, GlossStats2.Empty.avgSensesPerWord, 1e-9)
    }

    /** ⑪ 不同词义项互不串表。 */
    @Test
    fun `senses do not leak across words`() {
        val registry = SenseRegistry()
        registry.add("甲", "甲义")
        registry.add("乙", "乙义")
        assertEquals(listOf("甲义"), registry.sensesOf("甲"))
        assertEquals(listOf("乙义"), registry.sensesOf("乙"))
    }

    /** ⑫ dup 计数与入库数对账：三次重复只入库一条。 */
    @Test
    fun `dup count reconciles with stored senses`() {
        val registry = SenseRegistry()
        repeat(3) { registry.add("词", "重复义") }
        assertEquals(1, registry.senseCount())
        assertEquals(2, registry.dupCount)
    }
}
