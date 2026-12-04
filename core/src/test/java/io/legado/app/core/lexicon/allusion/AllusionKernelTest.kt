package io.legado.app.core.lexicon.allusion

import io.legado.app.core.data.source.DegradationLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 典故检索内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：典面精确命中、一典多面双向可查、重叠典面合并保留双侧、
 * 畸形行跳过不抛、缺文件空索引留痕、排序按典面长度、同名多义并列不硬选、
 * 未识别典面原串返回。每条用例标注「改坏哪条规则会让它红」。
 */
class AllusionKernelTest {

    /** 正向表夹具：al:1 一典双面；al:3 异体面；al:4 / al:5 同名多义。 */
    private val forwardText = """
        # allusion_id	allusion	lemma	lemma_id	match_type	confidence	source
        al:1	杯弓蛇影	杯弓蛇影	ci:1	exact	high	zh_ci.bin
        al:1	杯弓蛇影	弓影蛇形	ci:2	别称	low	prefix-bucket
        al:2	守株待兔	守株待兔	ci:3	exact	high	zh_ci.bin
        al:3	一丘之貉	一丘之貉	ci:4	exact	high	zh_ci.bin
        al:3	一丘之貉	一邱之貉	ci:5	别称	low	prefix-bucket
        al:4	白头吟	白头吟	ci:6	exact	high	zh_ci.bin
        al:5	白头吟	白头吟	ci:7	exact	high	zh_ci.bin
    """.trimIndent()

    /** 反向表夹具：与正向同口径，lemma → allusion 回指。 */
    private val reverseText = """
        # lemma_id	lemma	allusion_id	allusion	match_type	confidence
        ci:1	杯弓蛇影	al:1	杯弓蛇影	exact	high
        ci:2	弓影蛇形	al:1	杯弓蛇影	别称	low
        ci:3	守株待兔	al:2	守株待兔	exact	high
        ci:4	一丘之貉	al:3	一丘之貉	exact	high
        ci:5	一邱之貉	al:3	一丘之貉	别称	low
        ci:6	白头吟	al:4	白头吟	exact	high
        ci:7	白头吟	al:5	白头吟	exact	high
    """.trimIndent()

    private fun lookup(): AllusionLookup = AllusionLookup.parse(forwardText, reverseText)

    private fun index(): AllusionIndex = AllusionIndex.build(forwardText, reverseText)

    /** ① 典面精确命中：正典面查到条目，id / 正名回源一致；byId 直取同一对象。 */
    @Test
    fun `exact surface hit resolves allusion`() {
        val lookup = lookup()
        val matches = lookup.lookup(listOf(LemmaHit("杯弓蛇影", 0, 4)))
        assertEquals(1, matches.size)
        val match = matches.first()
        assertEquals(0, match.start)
        assertEquals(4, match.end)
        assertEquals("杯弓蛇影", match.surfaces.first())
        assertEquals("al:1", match.allusions.first().id)
        assertEquals("杯弓蛇影", lookup.byId("al:1")?.name)
    }

    /** ② 一典多面双向可查：同一条目挂两个典面；正查 / 反查都能落到同一 id。 */
    @Test
    fun `one allusion multiple surfaces bidirectional`() {
        val index = index()
        assertEquals(setOf("杯弓蛇影", "弓影蛇形"), index.surfacesOf("al:1").toSet())
        val byAlias = index.allusionsOf("弓影蛇形")
        assertEquals(1, byAlias.size)
        assertEquals("al:1", byAlias.first().id)
        val byHead = index.allusionsOf("杯弓蛇影")
        assertTrue(byHead.any { it.id == "al:1" })
    }

    /** ③ 重叠典面合并成一个 match，且两个典面都保留；区间取并集，不互相压制。 */
    @Test
    fun `overlapping surfaces merge into one match keeping both`() {
        val lookup = lookup()
        val hits = listOf(
            LemmaHit("杯弓蛇影", 0, 4),
            LemmaHit("弓影蛇形", 2, 6),
        )
        val matches = lookup.lookup(hits)
        assertEquals(1, matches.size)
        val match = matches.first()
        assertEquals(0, match.start)
        assertEquals(6, match.end)
        assertEquals(setOf("杯弓蛇影", "弓影蛇形"), match.surfaces.toSet())
        assertEquals("al:1", match.allusions.first().id)
    }

    /** ④ 畸形行跳过不抛：列数不足、id 空、典面空三行进 skipped，有效行保留。 */
    @Test
    fun `malformed rows skipped and counted without throwing`() {
        val broken = """
            # allusion_id	allusion	lemma	lemma_id	match_type	confidence	source
            al:1	杯弓蛇影	杯弓蛇影	ci:1	exact	high	zh_ci.bin
            al:	缺id	缺id	ci:2	exact	high	zh_ci.bin
            al:6	列数不足	短行
            al:7	空典面		ci:3	exact	high	zh_ci.bin
        """.trimIndent()
        val index = AllusionIndex.build(broken, null)
        assertEquals(3, index.skipped)
        assertEquals(1, index.entryCount())
        assertEquals("al:1", index.entries().first().id)
    }

    /** ⑤ 缺文件空索引：两张表文本均 null，索引为空、降级清单留两条、日志记两条。 */
    @Test
    fun `missing files yield empty index with degradation log`() {
        val log = DegradationLog()
        val index = AllusionIndex.build(null, null, log)
        assertTrue(index.entries().isEmpty())
        assertTrue(index.surfaces().isEmpty())
        assertEquals(2, index.degraded.size)
        assertEquals(2, log.size())

        val lookup = AllusionLookup.build(index)
        assertTrue(lookup.lookup(listOf(LemmaHit("杯弓蛇影", 0, 4))).isEmpty())
        assertTrue(lookup.byId("al:1") == null)
    }

    /** ⑥ 排序按典面长度：挂长典面的条目排在短典面之前；锚齐全度同级平手。 */
    @Test
    fun `rank orders longer matched surface first`() {
        val short = AllusionRank.Candidate(
            allusion = Allusion(id = "al:a", name = "短典"),
            surfaces = listOf("短典"),
        )
        val long = AllusionRank.Candidate(
            allusion = Allusion(id = "al:b", name = "长典面"),
            surfaces = listOf("长典面"),
        )
        val ranked = AllusionRank.rank(listOf(short, long))
        assertEquals("al:b", ranked.first().allusion.id)
        assertEquals("al:a", ranked.last().allusion.id)
    }

    /** ⑦ 同名多义并列返回：同 name 不同 id 两条都保留，排序层不硬选其一。 */
    @Test
    fun `polysemy same name returned side by side`() {
        val index = index()
        val candidates = index.allusionsOf("白头吟").map {
            AllusionRank.Candidate(it, index.surfacesOf(it.id))
        }
        assertEquals(2, candidates.size)
        val ranked = AllusionRank.rank(candidates)
        assertEquals(2, ranked.size)
        assertEquals(setOf("al:4", "al:5"), ranked.map { it.allusion.id }.toSet())
    }

    /** ⑧ 未识别典面原串返回：查不到的命中进未识别清单，原串原样进未解清单供上层累计。 */
    @Test
    fun `unidentified surface returned as original string`() {
        val index = index()
        val report = AllusionCoverage.evaluate(
            listOf(
                LemmaHit("杯弓蛇影", 0, 4),
                LemmaHit("查无此典", 10, 14),
            ),
            index,
        )
        assertEquals(1, report.identified.size)
        assertEquals(1, report.unidentified.size)
        assertEquals(1, report.unresolvedCount)
        assertEquals("查无此典", report.unresolvedSurfaces.first())
    }

    /** 附：端点相接（end == start）不算重叠，两个命中各成一个 match（半开区间口径）。 */
    @Test
    fun `touching endpoints do not merge`() {
        val lookup = lookup()
        val matches = lookup.lookup(
            listOf(
                LemmaHit("杯弓蛇影", 0, 4),
                LemmaHit("守株待兔", 4, 8),
            ),
        )
        assertEquals(2, matches.size)
        assertEquals(0, matches[0].start)
        assertEquals(4, matches[1].start)
    }

    /** 附：出典锚齐全者优先；锚三项齐全的条目排在锚空缺者之前。 */
    @Test
    fun `rank prefers complete source anchors`() {
        val bare = AllusionRank.Candidate(
            allusion = Allusion(id = "al:x", name = "无锚典", tags = listOf("low")),
            surfaces = listOf("长典面甲"),
        )
        val anchored = AllusionRank.Candidate(
            allusion = Allusion(
                id = "al:y",
                name = "有锚典",
                sourceBook = "史记",
                sourceLine = 37,
                sourceQuote = "原文",
            ),
            surfaces = listOf("短典"),
        )
        val ranked = AllusionRank.rank(listOf(bare, anchored))
        assertEquals("al:y", ranked.first().allusion.id)
        assertNotNull(anchored.allusion.sourceBook)
    }
}
