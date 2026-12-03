package io.legado.app.core.text.layout.bookear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书耳镜像单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑧奇数页外侧、偶数页内侧互换标 mirrored，mirror=false 恒外侧标 fixed；
 * ⑨pageIndex <0 钳 0 标 clamped。
 */
class MirrorTest {

    private fun spec(mirror: Boolean) =
        EarSpec.of(widthPx = 24f, heightPx = 120f, topPx = 0f, mirror = mirror,
            charSizePx = 14f, minCharPx = 10f)

    @Test
    fun `奇数叶贴外侧，偶数叶互换贴内侧标 mirrored`() {
        // 改坏：奇偶同侧，或互换不标 mirrored，即红。
        val odd = Mirror.mirror(spec(mirror = true), pageIndex = 0)
        assertEquals(EarSide.OUTER, odd.side)
        assertFalse(odd.mirrored)
        assertFalse(odd.fixed)

        val even = Mirror.mirror(spec(mirror = true), pageIndex = 1)
        assertEquals(EarSide.INNER, even.side)
        assertTrue(even.mirrored)
        assertFalse(even.fixed)

        val oddAgain = Mirror.mirror(spec(mirror = true), pageIndex = 2)
        assertEquals(EarSide.OUTER, oddAgain.side)
        assertFalse(oddAgain.mirrored)
    }

    @Test
    fun `mirror 关闭时恒贴外侧标 fixed`() {
        val evenFixed = Mirror.mirror(spec(mirror = false), pageIndex = 1)
        assertEquals(EarSide.OUTER, evenFixed.side)
        assertTrue(evenFixed.fixed)
        assertFalse(evenFixed.mirrored)
    }

    @Test
    fun `pageIndex 小于 0 钳到 0 标 clamped`() {
        val clamped = Mirror.mirror(spec(mirror = true), pageIndex = -3)
        assertTrue(clamped.clamped)
        assertEquals(0, clamped.pageIndex)
        assertEquals(EarSide.OUTER, clamped.side)
    }
}
