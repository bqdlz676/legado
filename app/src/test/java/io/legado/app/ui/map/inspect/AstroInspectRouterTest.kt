package io.legado.app.ui.map.inspect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 对照面板路由纯逻辑单测：key 裁决与未知 / 空白 / 缺省兜底。
 */
class AstroInspectRouterTest {

    @Test
    fun `resolves mark loss rank keys`() {
        assertEquals(AstroInspectTarget.MARK, AstroInspectRouter.resolve("mark"))
        assertEquals(AstroInspectTarget.LOSS, AstroInspectRouter.resolve("loss"))
        assertEquals(AstroInspectTarget.RANK, AstroInspectRouter.resolve("rank"))
    }

    @Test
    fun `trims whitespace before matching`() {
        assertEquals(AstroInspectTarget.MARK, AstroInspectRouter.resolve("  mark "))
    }

    @Test
    fun `unknown key returns null`() {
        assertNull(AstroInspectRouter.resolve("globe"))
    }

    @Test
    fun `blank and null key return null`() {
        assertNull(AstroInspectRouter.resolve(""))
        assertNull(AstroInspectRouter.resolve("   "))
        assertNull(AstroInspectRouter.resolve(null))
    }
}
