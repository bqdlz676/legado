package io.legado.app.core.text.glossary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * [GlossaryCache] 单测：命中返回同一实例、未命中才装配；invalidate 后重新装配。
 */
class GlossaryCacheTest {

    private fun emptyBundle(): GlossaryCatalog.GlossaryBundle =
        GlossaryCatalog.load(reader = { emptySequence() })

    @Test
    fun `cache hit returns same instance without rebuilding`() {
        val cache = GlossaryCache()
        var builds = 0
        val loader = { builds++; emptyBundle() }

        val first = cache.getOrLoad(emptySet(), loader)
        val second = cache.getOrLoad(emptySet(), loader)

        assertSame(first, second)
        assertEquals(1, builds)
    }

    @Test
    fun `invalidate drops entries and next load rebuilds`() {
        val cache = GlossaryCache()
        var builds = 0
        val loader = { builds++; emptyBundle() }

        val before = cache.getOrLoad(setOf(GlossaryKind.PERSON), loader)
        cache.invalidate()
        val after = cache.getOrLoad(setOf(GlossaryKind.PERSON), loader)

        assertNotSame(before, after)
        assertEquals(2, builds)
    }

    @Test
    fun `different signatures keep separate entries`() {
        val cache = GlossaryCache(capacity = 2)
        var builds = 0
        val loader = { builds++; emptyBundle() }

        val all = cache.getOrLoad(emptySet(), loader)
        val person = cache.getOrLoad(setOf(GlossaryKind.PERSON), loader)

        assertNotSame(all, person)
        assertEquals(2, builds)
    }
}
