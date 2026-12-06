package io.legado.app.core.geo.place

import io.legado.app.core.geo.place.gazetteer.GazAlias
import io.legado.app.core.geo.place.gazetteer.GazEntry
import io.legado.app.core.geo.place.gazetteer.GazKey
import io.legado.app.core.geo.place.gazetteer.GazLookupResult
import io.legado.app.core.geo.place.gazetteer.GazNormalizer
import io.legado.app.core.geo.place.gazetteer.PlaceGazetteer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地名词条层单测（纯 JVM，只用 org.junit）。
 * 覆盖：规范化剥后缀 / 全角折半角 / 空名兜底、直查与别名归并命中、同名异地歧义、
 * 消歧键分组、查无留痕。
 */
class GazetteerTest {

    private val entries = listOf(
        GazEntry("e1", "长安", "长安", "关中", emptyList(), 34.3416, 108.9398, "样本"),
        GazEntry("e2", "长安", "长安", "河北旧县", emptyList(), null, null, "样本"),
        GazEntry("e3", "金陵", "金陵", "南京", listOf("建康"), null, null, "样本"),
        GazEntry("e4", "洛阳", "洛阳", "豫西", emptyList(), 34.6197, 112.4540, "样本"),
    )
    private val aliases = listOf(GazAlias("建康", "e3"))

    // —— 规范化 ——

    @Test
    fun `normalizer trims ascii and fullwidth spaces`() {
        assertEquals("长安", GazNormalizer.normalize("　长安　"))
        assertEquals("长安", GazNormalizer.normalize(" 长安 "))
    }

    @Test
    fun `normalizer strips ancient suffix at tail`() {
        assertEquals("长安", GazNormalizer.normalize("长安古称"))
        assertEquals("长安", GazNormalizer.normalize("长安古名"))
    }

    @Test
    fun `normalizer folds fullwidth latin and case`() {
        assertEquals("abc", GazNormalizer.normalize("ＡＢｃ"))
        assertEquals("suzhou", GazNormalizer.normalize("Suzhou"))
    }

    @Test
    fun `blank raw normalizes to empty`() {
        assertTrue(GazNormalizer.isBlank(GazNormalizer.normalize(null)))
        assertTrue(GazNormalizer.isBlank(GazNormalizer.normalize("")))
        assertTrue(GazNormalizer.isBlank(GazNormalizer.normalize("　　")))
    }

    // —— 门面查询 ——

    @Test
    fun `direct canonical hit returns entry without alias flag`() {
        val result = PlaceGazetteer.query(entries, aliases, "洛阳", nowMs = 0L)
        assertTrue(result is GazLookupResult.Hit)
        val hit = (result as GazLookupResult.Hit).hit
        assertEquals("e4", hit.entry.id)
        assertFalse(hit.viaAlias)
    }

    @Test
    fun `alias lookup resolves to canonical entry`() {
        val result = PlaceGazetteer.query(entries, aliases, "建康", nowMs = 0L)
        assertTrue(result is GazLookupResult.Hit)
        val hit = (result as GazLookupResult.Hit).hit
        assertEquals("e3", hit.entry.id)
        assertTrue(hit.viaAlias)
    }

    @Test
    fun `ambiguous same name different region lists two candidates`() {
        val result = PlaceGazetteer.query(entries, aliases, "长安", nowMs = 0L)
        assertTrue(result is GazLookupResult.Ambiguous)
        val ambiguous = result as GazLookupResult.Ambiguous
        assertEquals(2, ambiguous.candidates.size)
    }

    @Test
    fun `disambiguation key separates same name by region`() {
        val e1 = entries.first()
        val e2 = entries[1]
        val key1 = GazKey.of(e1)
        val key2 = GazKey.of(e2)
        assertFalse(key1 == key2)
        assertEquals("长安", key1.canonical)
        assertEquals("关中", key1.region)
    }

    @Test
    fun `empty name falls back to empty state`() {
        val result = PlaceGazetteer.query(entries, aliases, null, nowMs = 0L)
        assertTrue(result is GazLookupResult.EmptyName)
        assertEquals("", (result as GazLookupResult.EmptyName).raw)
    }

    @Test
    fun `unknown name ends not found with raw trace`() {
        val result = PlaceGazetteer.query(entries, aliases, "幽云", nowMs = 0L)
        assertTrue(result is GazLookupResult.NotFound)
        assertEquals("幽云", (result as GazLookupResult.NotFound).raw)
    }

    @Test
    fun `modern suffix also stripped before lookup`() {
        val result = PlaceGazetteer.query(entries, aliases, "金陵今地", nowMs = 0L)
        assertTrue(result is GazLookupResult.Hit)
        assertEquals("e3", (result as GazLookupResult.Hit).hit.entry.id)
    }

    @Test
    fun `merged alias list attached to canonical entry`() {
        val result = PlaceGazetteer.query(entries, aliases, "建康", nowMs = 0L)
        val entry = (result as GazLookupResult.Hit).hit.entry
        assertTrue(entry.aliases.contains("建康"))
        assertTrue(entry.aliases.contains("建康")) // 归并别名不重复挂两次
        assertEquals(1, entry.aliases.size)
    }
}
