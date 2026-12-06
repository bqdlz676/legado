package io.legado.app.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * D27 三态枚举单测（纯 JVM）。
 *
 * 把守口径（切片-23:36/:40；路线-D27 §2.1/§2.3）：
 * 循环序 ALL → SFX_ONLY → MUTED → ALL；默认 ALL；未知 / 越界码回落 ALL；
 * 三态 toast 文案逐字为「全响」/「仅音效」/「已静音」。
 */
class SfxModeTest {

    @Test
    fun `默认态为全响`() {
        assertSame(SfxMode.ALL, SfxMode.DEFAULT)
    }

    @Test
    fun `循环序为全响到仅音效到全静再回到全响`() {
        assertEquals(SfxMode.SFX_ONLY, SfxMode.nextOf(SfxMode.ALL))
        assertEquals(SfxMode.MUTED, SfxMode.nextOf(SfxMode.SFX_ONLY))
        assertEquals(SfxMode.ALL, SfxMode.nextOf(SfxMode.MUTED))
    }

    @Test
    fun `toast 文案逐字对齐规格三态`() {
        assertEquals("全响", SfxMode.ALL.toastLabel)
        assertEquals("仅音效", SfxMode.SFX_ONLY.toastLabel)
        assertEquals("已静音", SfxMode.MUTED.toastLabel)
    }

    @Test
    fun `fromCode 命中码返回对应枚举，越界未知码回落默认全响`() {
        assertEquals(SfxMode.ALL, SfxMode.fromCode(0))
        assertEquals(SfxMode.SFX_ONLY, SfxMode.fromCode(1))
        assertEquals(SfxMode.MUTED, SfxMode.fromCode(2))
        assertSame(SfxMode.DEFAULT, SfxMode.fromCode(-1))
        assertSame(SfxMode.DEFAULT, SfxMode.fromCode(99))
    }
}
