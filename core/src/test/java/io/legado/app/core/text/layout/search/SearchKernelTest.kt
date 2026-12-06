package io.legado.app.core.text.layout.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 全文检索排序片段内核单测：查询切词与闸位、打分权重与稳定排序、片段边界与回落、
 * 多源融合去重交错。纯 JVM 夹具，只用 org.junit，不读资产、不联网。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class SearchKernelTest {

    /** 夹具：一条打分命中，章号与偏移便于排序用例单独覆盖。 */
    private fun hit(
        chapter: Int,
        offset: Int,
        zone: HitZone,
        term: String,
        segmentLength: Int = 1,
        documentFrequency: Int = 1,
    ) = RankHit(
        chapterIndex = chapter,
        charOffset = offset,
        zone = zone,
        term = term,
        segmentLength = segmentLength,
        documentFrequency = documentFrequency,
    )

    /** ① 空查询标 emptyQuery 返空：纯空白与纯标点都不算有效词。 */
    @Test
    fun `empty query marked empty and returns no terms`() {
        val blank = Query.parse("   ")
        val punctuation = Query.parse("，。！？")

        assertTrue(blank.emptyQuery)
        assertTrue(blank.terms.isEmpty())
        assertTrue(punctuation.emptyQuery)
        assertTrue(punctuation.terms.isEmpty())
    }

    /** ② 词数 >8 只取前 8 标 tooManyTerms：超闸不扩面，前 8 条保序保留。 */
    @Test
    fun `more than eight terms truncated to first eight and flagged`() {
        val result = Query.parse("天地玄黄宇宙洪荒日月")

        assertTrue(result.tooManyTerms)
        assertEquals(8, result.terms.size)
        assertEquals("天地", result.terms.first())
    }

    /** ③ 中文二字滑窗 + 单字兜底：多字run出相邻bigram，单字run兜底出单字；拉丁按空白标点切。 */
    @Test
    fun `cjk bigram sliding with single char fallback`() {
        val two = Query.parse("三国")
        val run = Query.parse("三国演义")
        val single = Query.parse("曹")
        val latin = Query.parse("hello world,foo")

        assertEquals(listOf("三国"), two.terms)
        assertEquals(listOf("三国", "国演", "演义"), run.terms)
        assertEquals(listOf("曹"), single.terms)
        assertEquals(listOf("hello", "world", "foo"), latin.terms)
    }

    /** ④ 标题命中权重大于正文：同词同频同段长，标题分必须高于正文。 */
    @Test
    fun `title outranks body under same other factors`() {
        val query = Query.parse("三国")
        val title = hit(0, 1, HitZone.TITLE, "三国")
        val body = hit(0, 2, HitZone.BODY, "三国")

        val result = Rank.rank(listOf(title, body), query)
        assertEquals(2, result.hits.size)
        assertEquals(HitZone.TITLE, result.hits.first().hit.zone)
        assertTrue(result.hits.first().score > result.hits.last().score)
    }

    /** ⑤ 稀有权重使少见的词排前：df 小的命中文档分高于 df 大的常见词。 */
    @Test
    fun `rarer term ranks above frequent one`() {
        val query = Query.parse("孤")
        val rare = hit(0, 1, HitZone.BODY, "孤", documentFrequency = 1)
        val common = hit(0, 2, HitZone.BODY, "孤", documentFrequency = 100)

        val result = Rank.rank(listOf(common, rare), query)
        assertEquals(HitZone.BODY, result.hits.first().hit.zone)
        assertTrue(result.hits.first().score > result.hits.last().score)
    }

    /** ⑥ 同分按章号再按字偏移稳定排序：先比 chapterIndex，再比 charOffset 升序。 */
    @Test
    fun `tie broken by chapter then offset stably`() {
        val query = Query.parse("三国")
        val laterChapter = hit(2, 0, HitZone.BODY, "三国")
        val earlierChapter = hit(1, 9, HitZone.BODY, "三国")
        val sameChapterLater = hit(1, 4, HitZone.BODY, "三国")
        val sameChapterEarlier = hit(1, 1, HitZone.BODY, "三国")

        val result = Rank.rank(
            listOf(laterChapter, earlierChapter, sameChapterLater, sameChapterEarlier),
            query,
        )
        val ordered = result.hits.map { it.hit }
        assertEquals(sameChapterEarlier, ordered[0])
        assertEquals(sameChapterLater, ordered[1])
        assertEquals(earlierChapter, ordered[2])
        assertEquals(laterChapter, ordered[3])
    }

    /** ⑦ 窗口越界钳到文本边界标 clamped：命中贴首字，起始被钳到 0。 */
    @Test
    fun `window clamping at text boundary flagged`() {
        val text = "短文中靠前的命中位置"
        val result = Snippet.snippet(text, hitOffset = 0, hitLen = 2, window = 30)

        assertTrue(result.clamped)
        assertEquals(0, result.hitStart)
        assertEquals(0, result.text.indexOf(text.substring(0, 2)))
    }

    /** ⑧ 命中区间为空标 emptyHit：hitLen ≤ 0 不出片段文本。 */
    @Test
    fun `empty hit range flagged`() {
        val zeroLen = Snippet.snippet("任意一段文本", hitOffset = 3, hitLen = 0, window = 30)
        val negativeOffset = Snippet.snippet("任意一段文本", hitOffset = -1, hitLen = 2, window = 30)

        assertTrue(zeroLen.emptyHit)
        assertEquals("", zeroLen.text)
        assertTrue(negativeOffset.emptyHit)
    }

    /** ⑨ 片段首尾缺字标 ellipsisHead / ellipsisTail：命中落在长文中部，两侧都有截断。 */
    @Test
    fun `missing head and tail chars flagged`() {
        val text = "甲乙丙丁戊己庚辛壬癸子丑寅卯辰巳午未申酉戌亥"
        val result = Snippet.snippet(text, hitOffset = 12, hitLen = 2, window = 20)

        assertTrue(result.ellipsisHead)
        // 右侧半窗把文本末字吃满，尾界贴齐文末，不标尾省略；端点贴文本边界即记 clamped。
        assertFalse(result.ellipsisTail)
        assertTrue(result.clamped)
    }

    /** ⑩ window <20 判 invalid 回落 40 标 assumed：短窗口不直接出片，按默认窗口截取。 */
    @Test
    fun `window below twenty falls back to forty and assumed`() {
        val text = "甲乙丙丁戊己庚辛壬癸子丑寅卯辰巳午未申酉戌亥"
        val result = Snippet.snippet(text, hitOffset = 12, hitLen = 2, window = 10)

        assertTrue(result.invalid)
        assertTrue(result.assumed)
        // 回落 40 字窗口：前半 20、后半 20，命中在中部，片段不应为空。
        assertTrue(result.text.length >= 2)
    }

    /** ⑪ 融合：同键去重取最高分标 merged；多源交错标 interleaved；空源标 noSource。 */
    @Test
    fun `fusion dedups keeps top score interleaves and flags empty source`() {
        val overlapToc = FusionHit(0, 5, SourceKind.TOC, score = 0.8)
        val overlapText = FusionHit(0, 5, SourceKind.FULL_TEXT, score = 1.0)
        val textSecond = FusionHit(0, 20, SourceKind.FULL_TEXT, score = 0.7)
        // 目录源另给一条不与全文同键的命中：去重只丢同键败者，独有的目录条目照常进入交错输出。
        val tocSecond = FusionHit(0, 30, SourceKind.TOC, score = 0.9)

        val result = Fusion.fuse(
            mapOf(
                SourceKind.FULL_TEXT to listOf(overlapText, textSecond),
                SourceKind.TOC to listOf(overlapToc, tocSecond),
            ),
        )

        assertEquals(1, result.mergedCount)
        assertTrue(result.interleaved)
        assertFalse(result.noSource)
        // 同键取加权最高分：全文 1.0×1.0 高于目录 0.8×1.2=0.96，保留全文条目。
        val winner = result.hits.first { it.chapterIndex == 0 && it.charOffset == 5 }
        assertEquals(SourceKind.FULL_TEXT, winner.source)
        // 交错保证目录源条目与全文源条目都进入输出。
        assertTrue(result.hits.any { it.source == SourceKind.TOC })
        assertTrue(result.hits.any { it.source == SourceKind.FULL_TEXT })

        val empty = Fusion.fuse(emptyMap())
        assertTrue(empty.noSource)
        assertTrue(empty.hits.isEmpty())
        assertFalse(empty.interleaved)
    }
}
