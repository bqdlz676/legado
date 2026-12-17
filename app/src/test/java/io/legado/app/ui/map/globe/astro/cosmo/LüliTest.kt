package io.legado.app.ui.map.globe.astro.cosmo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * N-020 国学宇宙观层 · 十二律吕表单测（切片-27 T5）。
 *
 * 口径：十二律名去重 12 条；比数以黄钟 1.0 归一折入 [1,2)；律长 = 81 ÷ 比数，两路互证；
 * 五音按月回查，未知月兜底宫。纯 JVM，不碰 Android / Compose。
 */
class LüliTest {

    @Test
    fun `十二律名去重 12 条 比数折入 1 2 区间 条目字段非空`() {
        val table = Lüli.LÜ_TABLE
        assertEquals(12, table.size)
        assertEquals(12, Lüli.distinctNames().size)

        table.forEach { lü ->
            assertTrue("律名非空", lü.lüName.isNotBlank())
            assertTrue("配对月次非空", lü.pairedMonth.isNotBlank())
            assertTrue("比数折入 [1,2)", lü.relativeRatio >= 1.0 && lü.relativeRatio < 2.0)
        }

        val huangzhong = Lüli.lüByName("黄钟")
        assertEquals(1.0, huangzhong!!.relativeRatio, 1e-12)
        val linzhong = Lüli.lüByName("林钟")
        assertEquals(1.5, linzhong!!.relativeRatio, 1e-12)
    }

    @Test
    fun `律长与比数互为倒数 黄钟律长 81`() {
        assertEquals(Lüli.HUANGZHONG_LENGTH, Lüli.lengthOf("黄钟")!!, 1e-9)
        assertEquals(54.0, Lüli.lengthOf("林钟")!!, 1e-9)
        // 倒数互证：81 ÷ 比数 = 律长。
        Lüli.LÜ_TABLE.forEach { lü ->
            val length = Lüli.lengthOf(lü.lüName)
            assertEquals(Lüli.HUANGZHONG_LENGTH / lü.relativeRatio, length!!, 1e-9)
        }
        assertNull(Lüli.lüByName("不存在的律"))
    }

    @Test
    fun `五音按月回查 季夏征 未知月兜底宫`() {
        assertEquals("角", Lüli.wuYinOf("孟春"))
        assertEquals("征", Lüli.wuYinOf("季夏"))
        assertEquals(Lüli.CENTER_TU_YIN, Lüli.wuYinOf("不存在的月次"))
        assertEquals(12, Lüli.WUYIN_BY_MONTH.size)
    }

    @Test
    fun `十二平均律半音比 12 半音同音 黄钟音分 0`() {
        assertEquals(1.0, Lüli.equalTemperamentRatio(12), 1e-12)
        assertEquals(2.0.pow(1.0 / 12.0), Lüli.equalTemperamentRatio(1), 1e-9)
        assertEquals(0.0, Lüli.centsOf(1.0), 1e-9)
    }

    @Test
    fun `按月次取律 孟春大蔟 未登记回黄钟`() {
        assertEquals("大蔟", Lüli.lüOf("孟春").lüName)
        assertEquals("黄钟", Lüli.lüOf("不存在的月次").lüName)
    }
}
