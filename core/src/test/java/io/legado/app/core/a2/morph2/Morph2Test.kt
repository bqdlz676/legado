package io.legado.app.core.a2.morph2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * morph2 三件（Model / MorphNormalizer2 / MorphStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：叠字折叠、尾部语气词剥离、简繁异体归一、词形键生成；
 * 三态 PLAIN/ASSUMED/CLAMPED/INVALID 分流；统计逐项对账。每条用例标注「改坏哪条
 * 规则会让它红」。
 */
class Morph2Test {

    /** 正例：无叠字、无语气尾、表内字原样保留，标 PLAIN。 */
    @Test
    fun knownPlainWordKept() {
        val outcome = MorphNormalizer2.normalize("山水")
        assertEquals("山水", outcome.lemma)
        assertEquals("山水", outcome.key)
        assertEquals(MorphMark2.PLAIN, outcome.mark)
        assertFalse(outcome.redupCollapsed)
        assertFalse(outcome.suffixStripped)
        assertFalse(outcome.converted)
    }

    /** 正例：AA 叠字折叠为单字，标 redupCollapsed。 */
    @Test
    fun redupAACCollapsed() {
        val outcome = MorphNormalizer2.normalize("看看")
        assertEquals("看", outcome.lemma)
        assertTrue(outcome.redupCollapsed)
    }

    /** 边界：AABB 叠字两组分别折叠，得双字词形。 */
    @Test
    fun redupAABBCollapsed() {
        val outcome = MorphNormalizer2.normalize("高高兴兴")
        assertEquals("高兴", outcome.lemma)
        assertTrue(outcome.redupCollapsed)
    }

    /** 正例：尾部单个语气词剥离。 */
    @Test
    fun trailingParticleStripped() {
        val outcome = MorphNormalizer2.normalize("好吗")
        assertEquals("好", outcome.lemma)
        assertTrue(outcome.suffixStripped)
    }

    /** 边界：尾部连续多个语气词全部剥离。 */
    @Test
    fun multipleTrailingParticlesStripped() {
        val outcome = MorphNormalizer2.normalize("好吧啊")
        assertEquals("好", outcome.lemma)
        assertTrue(outcome.suffixStripped)
    }

    /** 正例：繁体命中简繁表，转为简体。 */
    @Test
    fun traditionalConverted() {
        val outcome = MorphNormalizer2.normalize("說話")
        assertEquals("说话", outcome.lemma)
        assertEquals("说话", outcome.key)
        assertTrue(outcome.converted)
    }

    /** 正例：异体字命中异体表，归到正体。 */
    @Test
    fun variantNormalized() {
        val outcome = MorphNormalizer2.normalize("羣")
        assertEquals("群", outcome.lemma)
    }

    /** 正例：词形键小写化并剔除标点符号。 */
    @Test
    fun keyLowercasesAndDropsPunctuation() {
        val outcome = MorphNormalizer2.normalize("Hello,World!")
        assertEquals("helloworld", outcome.key)
        assertEquals("helloworld", MorphNormalizer2.lemmaKey("Hello,World!"))
    }

    /** 正例：叠字 → 语气尾 → 简繁归一三步串联生效。 */
    @Test
    fun mixedPipeline() {
        val outcome = MorphNormalizer2.normalize("慢慢說吧")
        assertEquals("慢说", outcome.lemma)
        assertTrue(outcome.redupCollapsed)
        assertTrue(outcome.suffixStripped)
        assertTrue(outcome.converted)
    }

    /** 边界：单字不触发任何规则，原样保留。 */
    @Test
    fun singleCharUnchanged() {
        val outcome = MorphNormalizer2.normalize("山")
        assertEquals("山", outcome.lemma)
        assertEquals(MorphMark2.PLAIN, outcome.mark)
    }

    /** 边界：表外符号原样透传并记入 unmapped，结果标 ASSUMED 兜底。 */
    @Test
    fun unmappedSymbolListedAssumed() {
        val outcome = MorphNormalizer2.normalize("說★話")
        assertEquals("说★话", outcome.lemma)
        assertEquals(listOf('★'), outcome.unmapped)
        assertEquals(MorphMark2.ASSUMED, outcome.mark)
        assertEquals("说话", outcome.key)
    }

    /** 边界：键长超上限被截断，标 CLAMPED；词形整串不截。 */
    @Test
    fun longKeyClamped() {
        val outcome = MorphNormalizer2.normalize("一二三四五六七八九十", maxKeyLen = 4)
        assertEquals(4, outcome.key.length)
        assertEquals("一二三四", outcome.key)
        assertEquals(MorphMark2.CLAMPED, outcome.mark)
        assertEquals("一二三四五六七八九十", outcome.lemma)
    }

    /** 非法：空白输入与负长度上限均判 INVALID，不产出键。 */
    @Test
    fun blankAndNegativeLimitInvalid() {
        val blank = MorphNormalizer2.normalize("")
        assertEquals(MorphMark2.INVALID, blank.mark)
        assertEquals("", blank.key)
        val negative = MorphNormalizer2.normalize("山水", maxKeyLen = -1)
        assertEquals(MorphMark2.INVALID, negative.mark)
        assertEquals("", negative.key)
    }

    /** 边界：串中语气词不是句尾，保留不动。 */
    @Test
    fun middleParticlePreserved() {
        val outcome = MorphNormalizer2.normalize("吗好")
        assertEquals("吗好", outcome.lemma)
        assertFalse(outcome.suffixStripped)
    }

    /** 对账：三态分流计数，有效轮次进键长均值；空基线各项归零。 */
    @Test
    fun statsSplitAndEmptyBaseline() {
        val recorder = MorphStats2Recorder()
        recorder.record(MorphNormalizer2.normalize("山水"))
        recorder.record(MorphNormalizer2.normalize(""))
        recorder.record(MorphNormalizer2.normalize("一二三四五六七八九十", maxKeyLen = 4))
        val stats = recorder.snapshot()
        assertEquals(3L, stats.rounds)
        assertEquals(1L, stats.plainCount)
        assertEquals(1L, stats.invalidCount)
        assertEquals(1L, stats.clampedCount)
        assertEquals(MorphStats2.Empty, MorphStats2Recorder().snapshot())
        assertTrue(MorphStats2Recorder().snapshot().avgKeyLen == 0.0)
    }
}
