package io.legado.app.help.artifact

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 异体字 / 繁体字 / 通假字归一纯 JVM 验收（只用 org.junit + JDK，不依赖 Android / Compose / 资源）。
 *
 * 覆盖四态：Normalized（繁转简、异体归正、通假归正、整词归一、整词优先、混合片段）；
 * AmbiguousNormalized（一字多正体并列、词表与字表冲突并列）；PartialNormalized（未收录字标
 * unknown）；InsufficientData（空文本、表全缺、候选超上限、非法长度）。另含确定性与幂等。
 * W58 [ArtifactSuggestContract]、W57 [PersonProfileMerge] 既有归一只读参考，本测试不改既有文件。
 */
class GlyphVariantsNormalizerTest {

    /**
     * JUnit 4.13.2 的 [org.junit.Assert] 未提供 assertInstanceOf；本私有封装保持「类型断言 + 回传实例」
     * 语义，等价 JUnit5 `Assertions.assertInstanceOf`；调用点签名与原写法一致。
     */
    private fun <T> assertInstanceOf(expected: Class<T>, actual: Any?): T {
        org.junit.Assert.assertTrue(expected.isInstance(actual))
        @Suppress("UNCHECKED_CAST")
        return actual as T
    }

    /** 构造注入表快照；未挂的表默认空，便于单场景隔离内置表干扰。 */
    private fun tables(
        variant: Map<Char, Char> = emptyMap(),
        traditional: Map<Char, Char> = emptyMap(),
        interchangeable: Map<String, List<String>> = emptyMap(),
        words: Map<String, List<String>> = emptyMap(),
    ) = GlyphVariantsNormalizer.GlyphVariantTables(
        variant = variant,
        traditional = traditional,
        interchangeable = interchangeable,
        words = words,
    )

    private fun normalized(r: GlyphVariantsNormalizer.GlyphNormalizeResult) =
        r as GlyphVariantsNormalizer.GlyphNormalizeResult.Normalized

    private fun ambiguous(r: GlyphVariantsNormalizer.GlyphNormalizeResult) =
        r as GlyphVariantsNormalizer.GlyphNormalizeResult.AmbiguousNormalized

    private fun partial(r: GlyphVariantsNormalizer.GlyphNormalizeResult) =
        r as GlyphVariantsNormalizer.GlyphNormalizeResult.PartialNormalized

    private fun insufficient(r: GlyphVariantsNormalizer.GlyphNormalizeResult) =
        r as GlyphVariantsNormalizer.GlyphNormalizeResult.InsufficientData

    @Test
    fun `繁体归简逐字命中且映射表为繁简`() {
        val result = GlyphVariantsNormalizer.normalize("龍馬劍樓")

        assertInstanceOf(GlyphVariantsNormalizer.GlyphNormalizeResult.Normalized::class.java, result)
        val ok = normalized(result)
        assertEquals("龙马剑楼", ok.text)
        assertEquals(4, ok.mapping.size)
        assertTrue(ok.mapping.all { it.table == GlyphVariantsNormalizer.GlyphTableKind.TRADITIONAL_SIMPLIFIED })
        assertTrue(ok.mapping.all { it.lengthDelta == 0 })
    }

    @Test
    fun `异体字归正逐字命中且映射表为异体`() {
        val result = GlyphVariantsNormalizer.normalize("峯羣菴")

        val ok = normalized(result)
        assertEquals("峰群庵", ok.text)
        assertEquals(3, ok.mapping.size)
        assertTrue(ok.mapping.all { it.table == GlyphVariantsNormalizer.GlyphTableKind.VARIANT })
    }

    @Test
    fun `通假字归正命中且记录通假表类型`() {
        val result = GlyphVariantsNormalizer.normalize("蚤")

        val ok = normalized(result)
        assertEquals("早", ok.text)
        assertEquals(GlyphVariantsNormalizer.GlyphTableKind.INTERCHANGEABLE, ok.mapping.single().table)
        assertEquals(0, ok.mapping.single().lengthDelta)
    }

    @Test
    fun `整词归一命中词表且整段替换`() {
        val result = GlyphVariantsNormalizer.normalize("鳳凰")

        val ok = normalized(result)
        assertEquals("凤凰", ok.text)
        assertEquals(GlyphVariantsNormalizer.GlyphTableKind.WORD, ok.mapping.single().table)
        assertEquals("鳳凰", ok.mapping.single().from)
    }

    @Test
    fun `整词优先于逐字路径不拆出怪词`() {
        // 词表把「蒲陶」整段归「葡萄」；逐字表两字皆不中，证明走的是词表而非逐字兜底。
        val injected = tables(words = mapOf("蒲陶" to listOf("葡萄")))

        val result = GlyphVariantsNormalizer.normalize("蒲陶", injected)

        val ok = normalized(result)
        assertEquals("葡萄", ok.text)
        assertEquals(GlyphVariantsNormalizer.GlyphTableKind.WORD, ok.mapping.single().table)
    }

    @Test
    fun `一字多正体并列全部候选且结果为歧义态`() {
        val injected = tables(interchangeable = mapOf("說" to listOf("悦", "脱")))

        val result = GlyphVariantsNormalizer.normalize("說", injected)

        assertInstanceOf(GlyphVariantsNormalizer.GlyphNormalizeResult.AmbiguousNormalized::class.java, result)
        val amb = ambiguous(result)
        assertEquals(listOf("悦", "脱").sorted(), amb.candidates)
        assertTrue(amb.mapping.any { it.table == GlyphVariantsNormalizer.GlyphTableKind.INTERCHANGEABLE })
    }

    @Test
    fun `表中未收录字原样保留并标unknown`() {
        val result = GlyphVariantsNormalizer.normalize("麒麟")

        assertInstanceOf(GlyphVariantsNormalizer.GlyphNormalizeResult.PartialNormalized::class.java, result)
        val part = partial(result)
        assertEquals("麒麟", part.text)
        assertEquals(listOf('麒', '麟'), part.unknown)
        assertEquals(emptyList<GlyphVariantsNormalizer.GlyphMapping>(), part.mapping)
    }

    @Test
    fun `通假两字对一字记录负长度变化`() {
        val injected = tables(interchangeable = mapOf("爾女" to listOf("你")))

        val result = GlyphVariantsNormalizer.normalize("爾女", injected)

        val ok = normalized(result)
        assertEquals("你", ok.text)
        val mapping = ok.mapping.single()
        assertEquals("爾女", mapping.from)
        assertEquals("你", mapping.to)
        assertEquals(-1, mapping.lengthDelta)
    }

    @Test
    fun `空文本与纯空白均拒绝为数据不足`() {
        val blank = GlyphVariantsNormalizer.normalize("   ")
        val empty = GlyphVariantsNormalizer.normalize("")

        assertInstanceOf(GlyphVariantsNormalizer.GlyphNormalizeResult.InsufficientData::class.java, blank)
        assertInstanceOf(GlyphVariantsNormalizer.GlyphNormalizeResult.InsufficientData::class.java, empty)
        assertTrue(insufficient(blank).reason.isNotEmpty())
        assertTrue(insufficient(empty).reason.isNotEmpty())
    }

    @Test
    fun `四张表全部缺失拒绝归一`() {
        val emptyTables = tables()

        val result = GlyphVariantsNormalizer.normalize("龍", emptyTables)

        val bad = insufficient(result)
        assertTrue(bad.reason.contains("表"))
    }

    @Test
    fun `词表与字表冲突并列两套候选`() {
        // 词表把「峯」归「庵」；异体表把「峯」归「峰」；两套结果不一致，并列不擅定其一。
        val injected = tables(
            variant = mapOf('峯' to '峰'),
            words = mapOf("峯" to listOf("庵")),
        )

        val result = GlyphVariantsNormalizer.normalize("峯", injected)

        val amb = ambiguous(result)
        // 候选按命中途径 / 首次出现次序稳定并列：词表采纳「庵」先入，字表归正「峰」后入。
        assertEquals(listOf("庵", "峰"), amb.candidates)
        assertTrue(amb.mapping.any { it.table == GlyphVariantsNormalizer.GlyphTableKind.WORD })
    }

    @Test
    fun `同一输入两次归一结果确定一致`() {
        val first = GlyphVariantsNormalizer.normalize("鶴峯麟")
        val second = GlyphVariantsNormalizer.normalize("鶴峯麟")

        assertEquals(first.toString(), second.toString())
    }

    @Test
    fun `归一二次调用文本保持不变即幂等`() {
        val first = GlyphVariantsNormalizer.normalize("龍峯")
        val firstText = normalized(first).text

        val second = GlyphVariantsNormalizer.normalize(firstText)

        assertEquals(firstText, when (second) {
            is GlyphVariantsNormalizer.GlyphNormalizeResult.Normalized -> second.text
            is GlyphVariantsNormalizer.GlyphNormalizeResult.AmbiguousNormalized -> second.text
            is GlyphVariantsNormalizer.GlyphNormalizeResult.PartialNormalized -> second.text
            is GlyphVariantsNormalizer.GlyphNormalizeResult.InsufficientData -> ""
        })
    }

    @Test
    fun `歧义候选超过上限拒绝为数据不足`() {
        val many = (1..GlyphVariantsNormalizer.MAX_CANDIDATES + 1).map { "候$it" }
        val injected = tables(words = mapOf("某词" to many))

        val result = GlyphVariantsNormalizer.normalize("某词", injected)

        assertInstanceOf(GlyphVariantsNormalizer.GlyphNormalizeResult.InsufficientData::class.java, result)
        assertTrue(insufficient(result).reason.contains("候选"))
    }

    @Test
    fun `混合繁体异体与未收录字部分归一`() {
        val result = GlyphVariantsNormalizer.normalize("鶴峯麟")

        val part = partial(result)
        assertEquals("鹤峰麟", part.text)
        assertEquals(listOf('麟'), part.unknown)
        assertEquals(2, part.mapping.size)
    }

    @Test
    fun `通假多候选与未收录字并存时歧义优先`() {
        val injected = tables(interchangeable = mapOf("畔" to listOf("叛", "畔")))

        val result = GlyphVariantsNormalizer.normalize("畔麟", injected)

        val amb = ambiguous(result)
        assertEquals(listOf("叛", "畔").sorted(), amb.candidates)
        assertEquals("畔麟", amb.text)
    }
}
