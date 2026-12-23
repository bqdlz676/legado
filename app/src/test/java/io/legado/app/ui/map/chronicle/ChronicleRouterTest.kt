package io.legado.app.ui.map.chronicle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 编年 / 谶兆查阅路由纯逻辑单测：key 裁决与未知 / 空白 / 缺省兜底。
 */
class ChronicleRouterTest {

    @Test
    fun `resolves chronicle and omen keys`() {
        assertEquals(ChronicleTarget.CHRONICLE, ChronicleRouter.resolve("chronicle"))
        assertEquals(ChronicleTarget.OMEN, ChronicleRouter.resolve("omen"))
    }

    @Test
    fun `trims whitespace before matching`() {
        assertEquals(ChronicleTarget.CHRONICLE, ChronicleRouter.resolve("  chronicle "))
    }

    @Test
    fun `unknown key returns null`() {
        assertNull(ChronicleRouter.resolve("globe"))
    }

    @Test
    fun `blank and null key return null`() {
        assertNull(ChronicleRouter.resolve(""))
        assertNull(ChronicleRouter.resolve("   "))
        assertNull(ChronicleRouter.resolve(null))
    }

    @Test
    fun `target keys are unique and host names non blank`() {
        val keys = ChronicleTarget.entries.map { it.key }
        assertEquals(keys.distinct(), keys)
        ChronicleTarget.entries.forEach { target ->
            assertEquals(target, ChronicleTarget.fromKey(target.key))
            assertEquals(target.host, ChronicleTarget.fromKey(target.key)?.host)
        }
    }
}
