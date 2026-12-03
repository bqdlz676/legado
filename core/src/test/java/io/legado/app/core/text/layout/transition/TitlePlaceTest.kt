package io.legado.app.core.text.layout.transition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 标题竖排落位单测：居中坐标、超高压缩号、触下限截断、非法字号钳底。纯 JVM 夹具。
 */
class TitlePlaceTest {

    // ⑨ 标题居中竖排：列心 = 版心宽一半，字心自上而下等步距，块垂直居中。
    @Test
    fun `title centered vertically with equal pitch`() {
        val p = TitlePlace.place("第一章", pageW = 300f, pageH = 600f, charSizePx = 30f)
        assertFalse(p.clamped)
        assertFalse(p.shrunk)
        assertFalse(p.truncated)
        assertEquals(3, p.chars.size)
        assertEquals(150f, p.blockCenterX, 1e-6f)
        assertEquals(255f, p.blockTopY, 1e-6f)
        p.chars.forEach { assertEquals(150f, it.centerX, 1e-6f) }
        assertEquals(270f, p.chars[0].centerY, 1e-6f)
        assertEquals(300f, p.chars[1].centerY, 1e-6f)
        assertEquals(330f, p.chars[2].centerY, 1e-6f)
    }

    // ⑩ 超可用高：按比例缩号标 shrunk，未触下限不截断。
    @Test
    fun `oversized title shrinks proportionally without truncation`() {
        val p = TitlePlace.place("章".repeat(20), pageW = 300f, pageH = 300f, charSizePx = 30f)
        assertTrue(p.shrunk)
        assertFalse(p.truncated)
        assertEquals(15f, p.charSizePx, 1e-6f)
        assertEquals(20, p.chars.size)
    }

    // ⑪ 缩到下限仍放不下：截断尾部标 truncated，记截去字数。
    @Test
    fun `still over floor after shrink truncates tail`() {
        val p = TitlePlace.place("章".repeat(20), pageW = 300f, pageH = 80f, charSizePx = 30f)
        assertTrue(p.truncated)
        assertEquals(10f, p.charSizePx, 1e-6f)
        assertEquals(8, p.chars.size)
        assertEquals(12, p.truncatedCount)
    }

    // 输入字号 ≤0 钳默认 18 并标 clamped。
    @Test
    fun `nonpositive size clamps to default and flagged`() {
        val p = TitlePlace.place("章", pageW = 300f, pageH = 600f, charSizePx = 0f)
        assertTrue(p.clamped)
        assertEquals(18f, p.charSizePx, 1e-6f)
    }
}
