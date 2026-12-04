package io.legado.app.core.text.layout.dropcap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 首字落位单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑧首行被挤出字数；⑨首行放不下字标 void。
 * 夹具字号 20、行高 20、下沉 3 行、占 1 列，满行宽 100，盒宽 20、剩余 80。
 */
class DropPlaceTest {

    private val spec = DropSpec.of(bodySizePx = 20f, sinkLines = 3, columns = 1, lineHeightPx = 20f)

    @Test
    fun `首行放不下的整字挤出到次行`() {
        // 全宽字各 20px，剩余 80 排 4 字，第 5 字起挤出。
        val cjk = listOf('春', '风', '送', '暖', '入', '罗', '帏')
        val placement = DropPlace.place('春', cjk, spec, lineWidthPx = 100f)

        assertFalse(placement.void)
        assertEquals(20f, placement.boxWidthPx, 0.001f)
        assertEquals(60f, placement.boxHeightPx, 0.001f)
        assertEquals(3, placement.squeezedChars)
    }

    @Test
    fun `半宽字按半字宽计挤出数`() {
        // ASCII 各 10px，剩余 80 排满 6 字，不挤出。
        val half = listOf('a', 'b', 'c', 'd', 'e', 'f')
        val placement = DropPlace.place('A', half, spec, lineWidthPx = 100f)

        assertFalse(placement.void)
        assertEquals(0, placement.squeezedChars)
    }

    @Test
    fun `首行剩余宽放不下一个整字标 void`() {
        // 满行宽 30，盒宽 20，剩余 10 不足一个全宽字 20。
        val cjk = listOf('春', '风', '送', '暖', '入', '罗', '帏')
        val placement = DropPlace.place('春', cjk, spec, lineWidthPx = 30f)

        assertTrue(placement.void)
        assertEquals(7, placement.squeezedChars)
    }

    @Test
    fun `首行无正文不悬空不挤出`() {
        val placement = DropPlace.place('春', emptyList(), spec, lineWidthPx = 100f)

        assertFalse(placement.void)
        assertEquals(0, placement.squeezedChars)
    }
}
