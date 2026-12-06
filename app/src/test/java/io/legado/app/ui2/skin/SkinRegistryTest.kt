package io.legado.app.ui2.skin

import io.legado.app.ui2.skin.model.SkinId
import io.legado.app.ui2.skin.spec.BuiltinSkins
import io.legado.app.ui2.skin.spec.SkinRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SkinRegistryTest {

    @Before
    fun setUp() {
        SkinRegistry.resetMisses()
    }

    @Test
    fun `byId finds silk ink gold`() {
        assertSame(BuiltinSkins.silkInkGold, SkinRegistry.byId(BuiltinSkins.silkInkGold.id))
    }

    @Test
    fun `byId finds celadon night rain`() {
        assertSame(BuiltinSkins.celadonNightRain, SkinRegistry.byId(BuiltinSkins.celadonNightRain.id))
    }

    @Test
    fun `byId finds rice paper pure`() {
        assertSame(BuiltinSkins.ricePaperPure, SkinRegistry.byId(BuiltinSkins.ricePaperPure.id))
    }

    @Test
    fun `unknown id falls back to default`() {
        assertSame(SkinRegistry.default, SkinRegistry.byId(SkinId("no-such-skin")))
    }

    @Test
    fun `unknown lookup increments miss count`() {
        SkinRegistry.byId(SkinId("missing-one"))
        assertEquals(1, SkinRegistry.misses())
    }

    @Test
    fun `successful lookup does not increment miss count`() {
        SkinRegistry.byId(BuiltinSkins.celadonNightRain.id)
        assertEquals(0, SkinRegistry.misses())
    }

    @Test
    fun `reset misses zeroes the counter`() {
        SkinRegistry.byId(SkinId("missing-a"))
        SkinRegistry.byId(SkinId("missing-b"))
        SkinRegistry.resetMisses()
        assertEquals(0, SkinRegistry.misses())
    }

    @Test
    fun `default skin is registered in all`() {
        assertTrue(SkinRegistry.all.contains(SkinRegistry.default))
    }

    @Test
    fun `three builtin ids are unique`() {
        val ids = SkinRegistry.all.map { it.id.value }
        assertEquals(ids.size, ids.distinct().size)
    }

    @Test
    fun `registry exposes exactly three builtins`() {
        assertEquals(3, SkinRegistry.all.size)
    }

    @Test
    fun `default is silk ink gold`() {
        assertEquals(BuiltinSkins.silkInkGold.id, SkinRegistry.default.id)
    }

    @Test
    fun `after reset a fresh miss counts one`() {
        SkinRegistry.byId(SkinId("stale"))
        SkinRegistry.resetMisses()
        SkinRegistry.byId(SkinId("fresh-miss"))
        assertEquals(1, SkinRegistry.misses())
    }

    @Test
    fun `all builtins carry distinct display names`() {
        val names = SkinRegistry.all.map { it.name }
        assertFalse(names.isEmpty())
        assertEquals(names.size, names.distinct().size)
    }
}
