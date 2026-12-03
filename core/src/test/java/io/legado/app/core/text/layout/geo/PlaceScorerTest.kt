package io.legado.app.core.text.layout.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 古今地名对照打分器单测（纯 JVM，只用 org.junit）。
 *
 * 默认权重和为 1：名称完全 0.40 / 别名 0.20 / 级别 0.15 / 朝代 0.15 / 上下文 0.10。
 * 每条用例标注改坏哪条生产规则会让它红。
 */
class PlaceScorerTest {

    private val scorer = PlaceScorer()

    /** 提及夹具：汉、县、锚年 100、上下文含上级名「青州」。 */
    private fun mention(
        raw: String = "临淄",
        dynasty: String? = "汉",
        level: PlaceLevel = PlaceLevel.XIAN,
        anchorYear: Int? = 100,
        context: String = "青州临淄",
    ) = PlaceMention(raw, dynasty, level, anchorYear, context)

    /** 今地名夹具：与提及完全相合，坐标非空。 */
    private fun place(
        name: String = "临淄",
        level: PlaceLevel = PlaceLevel.XIAN,
        province: String = "山东",
        district: String = "青州",
        aliases: List<String> = emptyList(),
        dynastyLabel: String? = "汉",
        eraStart: Int? = -100,
        eraEnd: Int? = 300,
        lat: Double? = 36.0,
        lon: Double? = 118.0,
    ) = ModernPlace(name, lat, lon, level, province, district, aliases, dynastyLabel, eraStart, eraEnd)

    private fun hitOf(result: ScoreResult, feature: PlaceFeature): Boolean =
        result.reasons.first { it.feature == feature }.hit

    /** ① 名称完全匹配得高分：完全 + 级别 + 朝代 + 上下文全中，总分 0.80。 */
    @Test
    fun `exact name match scores high`() {
        // 改坏：名称归一未去空白、或完全匹配重复计别名 → 本用例红。
        val result = scorer.score(mention(), place())
        assertEquals(0.80, result.score, 1e-9)
        assertTrue(hitOf(result, PlaceFeature.NAME_EXACT))
        assertFalse(hitOf(result, PlaceFeature.ALIAS))
    }

    /** ② 仅别名匹配分低于完全匹配：别名顶替名称位，总分 0.60 < 0.80。 */
    @Test
    fun `alias only scores below exact match`() {
        // 改坏：别名权重抬到与完全持平，或别名与完全重复计分 → 本用例红。
        val exact = scorer.score(mention(), place())
        val alias = scorer.score(mention(), place(name = "淄博", aliases = listOf("临淄")))
        assertEquals(0.60, alias.score, 1e-9)
        assertTrue(hitOf(alias, PlaceFeature.ALIAS))
        assertFalse(hitOf(alias, PlaceFeature.NAME_EXACT))
        assertTrue(alias.score < exact.score)
    }

    /** ③ 级别一致加分：同级比异级多拿级别分 0.15。 */
    @Test
    fun `matching level adds score`() {
        // 改坏：级别相合不计分，或 UNKNOWN 也攀附确定级别 → 本用例红。
        val plain = mention(dynasty = null, anchorYear = null, context = "")
        val sameLevel = scorer.score(plain, place(level = PlaceLevel.XIAN, province = "", district = "", dynastyLabel = null, eraStart = null, eraEnd = null))
        val otherLevel = scorer.score(plain, place(level = PlaceLevel.JUN, province = "", district = "", dynastyLabel = null, eraStart = null, eraEnd = null))
        assertEquals(0.55, sameLevel.score, 1e-9)
        assertEquals(0.40, otherLevel.score, 1e-9)
        assertTrue(hitOf(sameLevel, PlaceFeature.LEVEL))
        assertFalse(hitOf(otherLevel, PlaceFeature.LEVEL))
        assertTrue(sameLevel.score > otherLevel.score)
    }

    /** ④ 朝代不覆盖时降分：锚年落在区间外，朝代分归零。 */
    @Test
    fun `dynasty outside interval loses score`() {
        // 改坏：区间外仍计朝代相合，或缺区间退回标签时口径颠倒 → 本用例红。
        val hanMention = mention(dynasty = "唐", anchorYear = 900)
        val covered = place(dynastyLabel = "唐", eraStart = 600, eraEnd = 907)
        val outside = place(dynastyLabel = "汉", eraStart = -100, eraEnd = 300)
        val coveredScore = scorer.score(hanMention, covered)
        val outsideScore = scorer.score(hanMention, outside)
        assertTrue(hitOf(coveredScore, PlaceFeature.DYNASTY))
        assertFalse(hitOf(outsideScore, PlaceFeature.DYNASTY))
        assertTrue(coveredScore.score > outsideScore.score)
    }

    /** ⑤ 上下文含上级名提分：上下文带出省 / 区县名，多拿上下文分 0.10。 */
    @Test
    fun `context mentioning parent raises score`() {
        // 改坏：上下文不含上级名也计分，或上级名匹配口径只认省不认区县 → 本用例红。
        val withContext = scorer.score(mention(), place())
        val noContext = scorer.score(mention(context = ""), place())
        assertEquals(0.80, withContext.score, 1e-9)
        assertEquals(0.70, noContext.score, 1e-9)
        assertTrue(hitOf(withContext, PlaceFeature.CONTEXT_PARENT))
        assertFalse(hitOf(noContext, PlaceFeature.CONTEXT_PARENT))
        assertTrue(withContext.score > noContext.score)
    }

    /** ⑨ 坐标为空不参与打分不抛：null / 混合 null 照常出分，理由齐全。 */
    @Test
    fun `null coordinates score without throwing`() {
        // 改坏：打分侧触碰经纬度做距离折算，null 时抛 NPE → 本用例红。
        val bothNull = place(lat = null, lon = null)
        val oneNull = place(lat = 36.0, lon = null)
        val resultBoth = scorer.score(mention(), bothNull)
        val resultOne = scorer.score(mention(), oneNull)
        assertEquals(5, resultBoth.reasons.size)
        assertEquals(5, resultOne.reasons.size)
        assertTrue(resultBoth.score in 0.0..1.0)
        assertTrue(resultOne.score in 0.0..1.0)
    }

    /** ⑩ 权重全 0 时全为 0 分：除零保护，理由命中标记仍留痕。 */
    @Test
    fun `all zero weights yield zero score`() {
        // 改坏：权重和为 0 时仍做归一除法，或把命中标记一并抹掉 → 本用例红。
        val zeroScorer = PlaceScorer(PlaceWeights(0.0, 0.0, 0.0, 0.0, 0.0))
        val result = zeroScorer.score(mention(), place())
        assertEquals(0.0, result.score, 1e-9)
        result.reasons.forEach { assertEquals(0.0, it.contribution, 1e-9) }
        assertTrue(hitOf(result, PlaceFeature.NAME_EXACT))
    }
}
