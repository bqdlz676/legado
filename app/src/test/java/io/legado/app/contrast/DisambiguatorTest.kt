package io.legado.app.contrast

import io.legado.app.contrast.data.ContextAnchor
import io.legado.app.contrast.data.Disambiguator
import io.legado.app.contrast.data.EraEntry
import io.legado.app.contrast.data.Resolution
import io.legado.app.contrast.data.SeedParsers
import io.legado.app.contrast.data.StateEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DisambiguatorTest {

    private val states: List<StateEntity> = SeedParsers.parseStates(
        listOf(
            "晋\t国\t-1046\t-376\t绛、新田\t今山西一带\t《左传》\thigh",
            "晋\t朝代\t266\t420\t洛阳\t河洛\t《晋书》\tmedium",
            "晋\t今简称\t0\t2100\t—\t山西省\t今址参考层\tlow",
            "鲁\t国\t-1043\t-256\t曲阜\t今山东曲阜\t《左传》\thigh",
        ).joinToString("\n"),
    )

    private val eras: List<EraEntry> = SeedParsers.parseEras(
        "鲁隐公元年\t鲁\t隐公\t722\t己未\t羊\t《春秋》\thigh",
    )

    @Test
    fun jin_in_spring_autumn_anchor_resolves_to_jin_state() {
        val r = Disambiguator.resolve("晋", ContextAnchor("zuozhuan", -722), eras, states)
        assertTrue(r is Resolution.Entity)
        val e = r as Resolution.Entity
        assertEquals("国", e.primary.kind)
        assertEquals("high", e.primary.confidence)
        assertEquals("前1046—前376", e.primary.spanLabel())
        assertEquals(2, e.others.size)
        // low 置信的今简称不可能是 primary
        assertTrue(e.primary.confidence != "low")
    }

    @Test
    fun jin_without_anchor_still_prefers_high_confidence() {
        val e = Disambiguator.resolve("晋", ContextAnchor("x", 0), eras, states) as Resolution.Entity
        assertEquals("国", e.primary.kind)
        assertEquals("high", e.primary.confidence)
    }

    @Test
    fun era_label_resolves_to_era_with_ganzhi() {
        val r = Disambiguator.resolve("鲁隐公元年", ContextAnchor("zuozhuan", -722), eras, states)
        assertTrue(r is Resolution.Era)
        val e = (r as Resolution.Era).entry
        assertEquals(722, e.yearBce)
        assertEquals("己未", e.ganzhi)
        assertEquals("羊", e.zodiac)
    }

    @Test
    fun unknown_term_returns_null() {
        assertNull(Disambiguator.resolve("不存在的词", ContextAnchor("x", 0), eras, states))
    }

    @Test
    fun confidence_labels() {
        assertEquals("确证", Disambiguator.confidenceLabel("high"))
        assertEquals("待校", Disambiguator.confidenceLabel("medium"))
        assertEquals("待考", Disambiguator.confidenceLabel("low"))
    }
}