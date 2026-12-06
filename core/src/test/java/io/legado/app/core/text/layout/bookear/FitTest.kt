package io.legado.app.core.text.layout.bookear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书耳排字单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单④可容字数 = floor(高/字号)；⑤超长先缩字号标 shrunk 且不低于下限；
 * ⑥缩到下限仍放不下截断并保留首字；⑦恰好放下标 fits、空文字标 empty。
 */
class FitTest {

    private fun spec(heightPx: Float, charSizePx: Float, minCharPx: Float) =
        EarSpec.of(widthPx = 24f, heightPx = heightPx, topPx = 0f, mirror = true,
            charSizePx = charSizePx, minCharPx = minCharPx)

    @Test
    fun `可容字数等于栏高除以字号向下取整`() {
        // 改坏：容量取 ceil 或四舍五入，即多出挤不下的字位。
        // 原字号 12px 仅容 4 字、五字放不下，按裁决序缩到下限字号 10px 后重算容量：
        // floor(50 / 10) = 5；capacity 取最终字号下可容字数（与 SHRUNK 用例口径一致）。
        val result = Fit.fit(spec(heightPx = 50f, charSizePx = 12f, minCharPx = 10f), "一二三四五")
        assertEquals(5, result.capacity)
    }

    @Test
    fun `超长先缩到下限字号标 shrunk，字号不低于 minCharPx`() {
        // 改坏：不缩字直接截，或缩到下限以下，即红。
        val result = Fit.fit(spec(heightPx = 30f, charSizePx = 15f, minCharPx = 10f), "一二三")
        assertEquals(FitStatus.SHRUNK, result.status)
        assertEquals(3, result.capacity)
        assertEquals(10f, result.charSizePx, 0.001f)
        assertTrue(result.charSizePx >= 10f)
        assertEquals("一二三", result.output)
    }

    @Test
    fun `缩到下限仍放不下截断并保留首字标 truncated`() {
        // 改坏：截断丢首字，或截断不补省略标记，即红。
        val result = Fit.fit(spec(heightPx = 20f, charSizePx = 15f, minCharPx = 10f), "甲乙丙丁戊")
        assertEquals(FitStatus.TRUNCATED, result.status)
        assertTrue(result.keptHead)
        assertEquals('甲', result.output.first())
        assertTrue(result.output.endsWith(Fit.ELLIPSIS))
        assertEquals(10f, result.charSizePx, 0.001f)
    }

    @Test
    fun `恰好放下标 fits，空文字标 empty`() {
        val fits = Fit.fit(spec(heightPx = 48f, charSizePx = 12f, minCharPx = 10f), "一二三四")
        assertEquals(FitStatus.FITS, fits.status)
        assertEquals(4, fits.capacity)
        assertTrue(fits.keptHead)

        val empty = Fit.fit(spec(heightPx = 36f, charSizePx = 12f, minCharPx = 10f), "")
        assertEquals(FitStatus.EMPTY, empty.status)
        assertEquals("", empty.output)
    }
}
