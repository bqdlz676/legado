package io.legado.app.ui.map.globe.astro.cosmo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * N-020 国学宇宙观层 · 十二消息卦表单测（切片-27 T3）。
 *
 * 卦序：复 → 临 → 泰 → 大壮 → 夬 → 乾 → 姤 → 遁 → 否 → 观 → 剥 → 坤，
 * 爻变连续复阳至六阳再消至六阴；月建配子月起。纯 JVM，不碰 Android / Compose。
 */
class GuaqiTest {

    @Test
    fun `十二消息卦表齐全 月建 卦名 爻位 节气段非空`() {
        val table = Guaqi.GUAQI_TABLE
        assertEquals(12, table.size)
        table.forEach { gua ->
            assertTrue("月建非空", gua.monthBranch.isNotBlank())
            assertTrue("卦名非空", gua.guaName.isNotBlank())
            assertTrue("节气段非空", gua.jieqiRange.isNotBlank())
            assertEquals("六爻", 6, gua.yaoStatus.size)
        }
    }

    @Test
    fun `卦序阳爻数连续 子复一阳 巳乾六阳 亥坤纯阴`() {
        val expected = listOf(
            "子" to ("复" to 1),
            "丑" to ("临" to 2),
            "寅" to ("泰" to 3),
            "卯" to ("大壮" to 4),
            "辰" to ("夬" to 5),
            "巳" to ("乾" to 6),
            "午" to ("姤" to 5),
            "未" to ("遁" to 4),
            "申" to ("否" to 3),
            "酉" to ("观" to 2),
            "戌" to ("剥" to 1),
            "亥" to ("坤" to 0),
        )
        expected.forEach { (branch, pair) ->
            val gua = Guaqi.guaOf(branch)
            assertEquals(pair.first, gua.guaName)
            assertEquals(pair.second, Guaqi.yangCount(gua))
        }
    }

    @Test
    fun `未知月建兜底纯阴坤卦 不抛异常不假命中复卦`() {
        val fallback = Guaqi.guaOf("")
        assertEquals("坤", fallback.guaName)
        assertEquals(0, Guaqi.yangCount(fallback))
    }
}
