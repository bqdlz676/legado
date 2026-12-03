package io.legado.app.core.text.layout.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 古今地名消歧器单测（纯 JVM，只用 org.junit）。
 *
 * 裁决键序：分值降 → 级别精确优先 → 上下文上级名优先；三键仍并列标歧义并带前三候选。
 */
class PlaceResolverTest {

    private fun mention(
        raw: String = "谯",
        dynasty: String? = null,
        level: PlaceLevel = PlaceLevel.XIAN,
        anchorYear: Int? = null,
        context: String = "青州",
    ) = PlaceMention(raw, dynasty, level, anchorYear, context)

    private fun place(
        name: String = "谯",
        level: PlaceLevel = PlaceLevel.XIAN,
        province: String = "山东",
        district: String = "青州",
        aliases: List<String> = emptyList(),
    ) = ModernPlace(name, 36.0, 118.0, level, province, district, aliases)

    /** ⑥ 同分时级别精确优先：分值持平，级别相合者排首。 */
    @Test
    fun `tie score prefers exact level`() {
        // 改坏：并列裁决不看级别键，或按候选输入顺序取一 → 本用例红。
        val levelWeightOnly = PlaceWeights(nameExact = 1.0, alias = 0.0, level = 0.0, dynasty = 0.0, context = 0.0)
        val resolver = PlaceResolver(PlaceScorer(levelWeightOnly))
        val sameLevel = place(level = PlaceLevel.XIAN)
        val otherLevel = place(level = PlaceLevel.JUN)
        val resolution = resolver.resolve(mention(), listOf(otherLevel, sameLevel))
        assertEquals(ResolutionVerdict.Unique, resolution.verdict)
        assertSame(sameLevel, resolution.best)
        assertSame(sameLevel, resolution.ordered.first().place)
    }

    /** ⑦ 同分同级别时上下文优先：级别键持平，上下文含上级名者排首。 */
    @Test
    fun `tie score and level prefers context parent`() {
        // 改坏：上下文键不参与并列裁决，或省名 / 区县名只认其一 → 本用例红。
        val nameAndContextNeutral = PlaceWeights(nameExact = 1.0, alias = 0.0, level = 0.0, dynasty = 0.0, context = 0.0)
        val resolver = PlaceResolver(PlaceScorer(nameAndContextNeutral))
        val withParent = place(district = "青州")
        val withoutParent = place(district = "兖州")
        val resolution = resolver.resolve(mention(), listOf(withoutParent, withParent))
        assertEquals(ResolutionVerdict.Unique, resolution.verdict)
        assertSame(withParent, resolution.best)
        assertTrue(resolution.ordered.first().contextParent)
    }

    /** ⑧ 仍并列标 ambiguous 且给三候选：三键全等，不硬选，带出前三个。 */
    @Test
    fun `still tied is ambiguous with three candidates`() {
        // 改坏：三键并列时仍取首个为唯一命中，或歧义只带一条 → 本用例红。
        val resolver = PlaceResolver()
        val tiedA = place(name = "谯", district = "青州")
        val tiedB = place(name = "谯", district = "青州")
        val tiedC = place(name = "谯", district = "青州")
        val resolution = resolver.resolve(mention(context = "青州"), listOf(tiedB, tiedA, tiedC))
        assertTrue(resolution.verdict is ResolutionVerdict.Ambiguous)
        assertEquals(3, resolution.ordered.size)
        assertTrue(resolution.best != null)
    }

    /** 附：无候选落 None 态，首选留空不抛。 */
    @Test
    fun `empty candidates resolve to none`() {
        val resolver = PlaceResolver()
        val resolution = resolver.resolve(mention(), emptyList())
        assertEquals(ResolutionVerdict.None, resolution.verdict)
        assertNull(resolution.best)
        assertTrue(resolution.ordered.isEmpty())
    }
}
