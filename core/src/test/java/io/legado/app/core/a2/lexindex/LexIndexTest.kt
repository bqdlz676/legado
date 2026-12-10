package io.legado.app.core.a2.lexindex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 词典检索索引单测：锁定分桶落位、空词跳过、扩桶迁移、三路命中、跨路合并去重、
 * noHit、无拼音可查、无锚留痕与统计计数十一条口径。纯 JVM，无 android / ui 依赖。
 */
class LexIndexTest {

    /** 春秋：有拼音有锚点，权重最高。 */
    private fun chunQiu() = LexEntry(
        headword = "春秋",
        pinyin = "chun qiu",
        summary = "春与秋",
        sourceLine = 12,
        weight = 1.0,
    )

    /** 春捂：有拼音，书证行号缺失（0），用于无锚留痕断言。 */
    private fun chunWu() = LexEntry(
        headword = "春捂",
        pinyin = "chun wu",
        summary = "春不忙减衣",
        sourceLine = 0,
        weight = 0.8,
    )

    /** 史记：拼音缺失，仍应能被汉字检索。 */
    private fun shiJi() = LexEntry(
        headword = "史记",
        pinyin = null,
        summary = "史书之名",
        sourceLine = 44,
        weight = 0.9,
    )

    /** 楚辞：有拼音有锚点，首字母 cc。 */
    private fun chuCi() = LexEntry(
        headword = "楚辞",
        pinyin = "chu ci",
        summary = "诗歌总集",
        sourceLine = 7,
        weight = 0.7,
    )

    private fun sampleIndex() = LexIndex(listOf(chunQiu(), chunWu(), shiJi(), chuCi()))

    /** 取命中列表；NoHit 直接让断言失败，假绿即被打断。 */
    private fun hitsOf(result: LookupResult): List<LookupHit> =
        (result as LookupResult.Hits).hits

    @Test
    fun `bucket placement stays in range and is stable`() {
        // 断言①：有效词头落桶号在 [0, 16)，同一词头两次落桶一致。
        val first = LexBucket.bucketOf("春秋")
        val second = LexBucket.bucketOf("春秋")
        requireNotNull(first)
        assertEquals(first, second)
        assertTrue(first in 0 until LexBucket.BUCKET_COUNT)
        val shiJiBucket = LexBucket.bucketOf("史记")
        requireNotNull(shiJiBucket)
        assertTrue(shiJiBucket in 0 until LexBucket.BUCKET_COUNT)
    }

    @Test
    fun `blank headword is invalid and skipped`() {
        // 断言②：空串与纯空白判 invalid 跳过，返回 null；装载后不计入词条数。
        assertNull(LexBucket.bucketOf(""))
        assertNull(LexBucket.bucketOf("   "))
        val index = LexIndex(listOf(chunQiu(), LexEntry("", null, "脏数据", -1, 0.1)))
        assertEquals(1, index.entryCount)
    }

    @Test
    fun `bucket expansion splits whole bucket deterministically`() {
        // 断言③：翻倍扩桶后新桶号等于散列对 32 取模；旧桶 0 按次高位分裂为 0 与 16。
        val hash = LexBucket.headwordHash("春秋")
        val oldBucket = requireNotNull(LexBucket.bucketOf("春秋"))
        val newBucket = LexBucket.doubledBucket(oldBucket, hash, oldCount = 16)
        assertEquals(hash % 32, newBucket)
        assertTrue(newBucket in 0 until 32)
        assertEquals(0, LexBucket.doubledBucket(0, hash = 0, oldCount = 16))
        assertEquals(16, LexBucket.doubledBucket(0, hash = 16, oldCount = 16))
    }

    @Test
    fun `exact hit returns matching headword`() {
        // 断言④：精确查词头全等命中，支路记 EXACT。
        val hits = hitsOf(sampleIndex().exact("春秋"))
        assertEquals(1, hits.size)
        assertEquals("春秋", hits.first().entry.headword)
        assertEquals(LookupRoute.EXACT, hits.first().route)
    }

    @Test
    fun `prefix hit matches common first character`() {
        // 断言⑤：前缀查「春」召回春秋与春捂两条。
        val hits = hitsOf(sampleIndex().prefix("春"))
        assertEquals(2, hits.size)
        assertEquals(setOf("春秋", "春捂"), hits.map { it.entry.headword }.toSet())
    }

    @Test
    fun `pinyin initial hit matches initials`() {
        // 断言⑥：拼音首字母 cq 命中春秋（chun qiu → c q）。
        val hits = hitsOf(sampleIndex().pinyinInitial("cq"))
        assertEquals(1, hits.size)
        assertEquals("春秋", hits.first().entry.headword)
        assertEquals(LookupRoute.PINYIN_INITIAL, hits.first().route)
    }

    @Test
    fun `multi route match dedupes and marks merged`() {
        // 断言⑦：春秋同时被精确、前缀、首字母三路命中，去重后只留一条并标 merged。
        val hits = hitsOf(sampleIndex().search("春秋", initials = "cq"))
        val chunQiu = hits.firstOrNull { it.entry.headword == "春秋" }
        requireNotNull(chunQiu)
        assertTrue(chunQiu.merged)
        assertEquals(LookupRoute.EXACT, chunQiu.route)
        assertEquals(1, hits.count { it.entry.headword == "春秋" })
    }

    @Test
    fun `no hit result when nothing matches`() {
        // 断言⑧：查无此词显式 NoHit，不出空壳命中列表。
        val index = sampleIndex()
        assertTrue(index.exact("虚无缥缈") is LookupResult.NoHit)
        assertTrue(index.prefix("zzz") is LookupResult.NoHit)
        assertTrue(index.pinyinInitial("qxz") is LookupResult.NoHit)
    }

    @Test
    fun `entry without pinyin still searchable by chinese headword`() {
        // 断言⑨：史记拼音缺失，精确与前缀支路仍可命中；首字母支路不走此路。
        val index = sampleIndex()
        assertEquals("史记", hitsOf(index.exact("史记")).first().entry.headword)
        assertEquals("史记", hitsOf(index.prefix("史")).first().entry.headword)
        assertTrue(index.pinyinInitial("sj") is LookupResult.NoHit)
        assertFalse(shiJi().hasPinyin)
    }

    @Test
    fun `missing anchor keeps non positive line without fabrication`() {
        // 断言⑩：春捂行号 0 判无锚，原值留痕，禁止回填正行号冒充锚点。
        val entry = chunWu()
        assertFalse(entry.hasAnchor)
        assertTrue(EntryFlag.NO_ANCHOR in entry.flags)
        assertEquals(0, entry.sourceLine)
        assertTrue(entry.sourceLine <= 0)
    }

    @Test
    fun `stats counters match recorded queries`() {
        // 断言⑪：按脚本化查询序列核对装载数、桶数、三路命中、缺拼音/缺锚、合并、全空与平均桶长。
        val index = sampleIndex()
        index.exact("春秋")
        index.prefix("春")
        index.pinyinInitial("cc")
        index.exact("不存在")
        index.search("春秋", initials = "cq")

        val stats = index.stats()
        assertEquals(4, stats.entryCount)
        assertEquals(LexBucket.BUCKET_COUNT, stats.bucketCount)
        assertEquals(2, stats.exactHits)
        // 依生产件 KDoc：前缀支路累计命中词条数；prefix("春")=2，search("春秋") 前缀路=1，合计 3。
        assertEquals(3, stats.prefixHits)
        assertEquals(2, stats.initialHits)
        assertEquals(1, stats.noPinyin)
        assertEquals(1, stats.noAnchor)
        assertEquals(1, stats.merged)
        assertEquals(1, stats.noHit)
        assertEquals(4.0 / LexBucket.BUCKET_COUNT, stats.avgBucketLength, 1e-9)
        assertEquals(LexStats.Empty.entryCount, 0)
    }
}
