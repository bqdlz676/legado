package io.legado.app.ui.discover.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * FU-107 [EraTablePort] 单测：闭区间命中、BCE 负年口径、越界 / 未登记返回 null 不抛。
 */
class EraTablePortTest {

    private val port: EraTablePort = InMemoryEraTablePort(
        mapOf(
            "西周" to (-1045..-771),
            "西汉" to (-205..8),
            "唐" to (618..907),
            "宋" to (960..1279),
        ),
    )

    @Test
    fun `dynastyOf 唐初 618 命中唐`() {
        assertEquals("唐", port.dynastyOf(618))
    }

    @Test
    fun `dynastyOf 唐末 907 命中唐 闭区间右端`() {
        assertEquals("唐", port.dynastyOf(907))
    }

    @Test
    fun `dynastyOf 唐中年 755 命中唐`() {
        assertEquals("唐", port.dynastyOf(755))
    }

    @Test
    fun `dynastyOf BCE 西周首年 -1045 命中西周`() {
        assertEquals("西周", port.dynastyOf(-1045))
    }

    @Test
    fun `dynastyOf BCE 西周末年 -771 命中西周 负年闭区间右端`() {
        assertEquals("西周", port.dynastyOf(-771))
    }

    @Test
    fun `dynastyOf 西汉跨公元 -205 命中西汉`() {
        assertEquals("西汉", port.dynastyOf(-205))
    }

    @Test
    fun `dynastyOf 西汉公元侧 8 命中西汉`() {
        assertEquals("西汉", port.dynastyOf(8))
    }

    @Test
    fun `dynastyOf 唐前一年 617 越界返回 null`() {
        assertNull(port.dynastyOf(617))
    }

    @Test
    fun `dynastyOf 唐后一年 908 越界返回 null`() {
        assertNull(port.dynastyOf(908))
    }

    @Test
    fun `dynastyOf 公元前更早 -2000 无表返回 null`() {
        assertNull(port.dynastyOf(-2000))
    }

    @Test
    fun `yearRange 唐回传具体闭区间`() {
        assertEquals(IntRange(618, 907), port.yearRange("唐"))
    }

    @Test
    fun `yearRange 西周回传负年区间`() {
        assertEquals(IntRange(-1045, -771), port.yearRange("西周"))
    }

    @Test
    fun `yearRange 未登记朝代返回 null`() {
        assertNull(port.yearRange("元朝"))
    }

    @Test
    fun `yearRange 空串返回 null`() {
        assertNull(port.yearRange(""))
    }

    @Test
    fun `区间缝隙年 -500 不落邻近朝代 返回 null`() {
        assertNull(port.dynastyOf(-500))
    }
}
