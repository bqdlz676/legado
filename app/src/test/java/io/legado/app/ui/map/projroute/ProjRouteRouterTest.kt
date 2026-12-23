package io.legado.app.ui.map.projroute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 投影 / 巡游路由纯逻辑单测：key 裁决与未知 / 空白 / 缺省兜底。
 */
class ProjRouteRouterTest {

    @Test
    fun `resolves proj and route keys`() {
        assertEquals(ProjRouteTarget.PROJ, ProjRouteRouter.resolve("proj"))
        assertEquals(ProjRouteTarget.ROUTE, ProjRouteRouter.resolve("route"))
    }

    @Test
    fun `trims whitespace before matching`() {
        assertEquals(ProjRouteTarget.PROJ, ProjRouteRouter.resolve("  proj "))
    }

    @Test
    fun `unknown key returns null`() {
        assertNull(ProjRouteRouter.resolve("globe"))
    }

    @Test
    fun `blank and null key return null`() {
        assertNull(ProjRouteRouter.resolve(""))
        assertNull(ProjRouteRouter.resolve("   "))
        assertNull(ProjRouteRouter.resolve(null))
    }

    @Test
    fun `target keys are unique and host names non blank`() {
        val keys = ProjRouteTarget.entries.map { it.key }
        assertEquals(keys.distinct(), keys)
        ProjRouteTarget.entries.forEach { target ->
            assertEquals(target, ProjRouteTarget.fromKey(target.key))
            assertEquals(target.host, ProjRouteTarget.fromKey(target.key)?.host)
        }
    }
}
