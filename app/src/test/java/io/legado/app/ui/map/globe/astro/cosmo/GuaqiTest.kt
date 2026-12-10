package io.legado.app.ui.map.globe.astro.cosmo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 十二消息卦表单测（纯 JVM）。覆盖 T3（435–441）；正例 / 边界 / 非法三类齐。
 */
class GuaqiTest {

    @Test
    fun `卦表-十二卦齐全`() {
        assertEquals(12, Guaqi.GUAQI_TABLE.size)
    }

    @Test
    fun `卦序-复临泰大壮夬乾姤遁否观剥坤`() {
        val names = Guaqi.GUAQI_TABLE.map { it.guaName }
        assertEquals(
            listOf("复", "临", "泰", "大壮", "夬", "乾", "姤", "遁", "否", "观", "剥", "坤"),
            names,
        )
    }

    @Test
    fun `爻位-乾六阳`() {
        val qian = Guaqi.guaOf("未")
        assertEquals(6, Guaqi.yangCount(qian))
        assertTrue(qian.yaoStatus.all { it })
    }

    @Test
    fun `爻位-坤六阴`() {
        val kun = Guaqi.guaOf("丑")
        assertEquals(0, Guaqi.yangCount(kun))
        assertTrue(kun.yaoStatus.none { it })
    }

    @Test
    fun `爻位-复一阳夬五阳`() {
        assertEquals(1, Guaqi.yangCount(Guaqi.guaOf("寅")))
        assertEquals(5, Guaqi.yangCount(Guaqi.guaOf("午")))
    }

    @Test
    fun `爻变-阳爻数自一阳复阳至六阳再消至六阴连续`() {
        val counts = Guaqi.GUAQI_TABLE.map { Guaqi.yangCount(it) }
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 5, 4, 3, 2, 1, 0), counts)
    }

    @Test
    fun `月建映射-寅复卯辰巳午未申酉戌亥子丑`() {
        assertEquals("复", Guaqi.guaOf("寅").guaName)
        assertEquals("临", Guaqi.guaOf("卯").guaName)
        assertEquals("泰", Guaqi.guaOf("辰").guaName)
        assertEquals("大壮", Guaqi.guaOf("巳").guaName)
        assertEquals("夬", Guaqi.guaOf("午").guaName)
        assertEquals("乾", Guaqi.guaOf("未").guaName)
        assertEquals("姤", Guaqi.guaOf("申").guaName)
        assertEquals("遁", Guaqi.guaOf("酉").guaName)
        assertEquals("否", Guaqi.guaOf("戌").guaName)
        assertEquals("观", Guaqi.guaOf("亥").guaName)
        assertEquals("剥", Guaqi.guaOf("子").guaName)
        assertEquals("坤", Guaqi.guaOf("丑").guaName)
    }

    @Test
    fun `爻位-每卦六爻自下而上`() {
        Guaqi.GUAQI_TABLE.forEach { assertEquals(6, it.yaoStatus.size) }
    }

    @Test
    fun `节气区间-起止节气非空`() {
        assertTrue(Guaqi.GUAQI_TABLE.all { it.jieqiRange.isNotEmpty() })
    }

    @Test
    fun `边界-未知月建回退坤卦`() {
        assertEquals("坤", Guaqi.guaOf("不存在支").guaName)
    }

    @Test
    fun `幂等-同一月建两次取卦相等`() {
        assertEquals(Guaqi.guaOf("辰"), Guaqi.guaOf("辰"))
    }

    @Test
    fun `非法-阳爻计数闭区间零到六`() {
        Guaqi.GUAQI_TABLE.forEach {
            assertTrue(Guaqi.yangCount(it) in 0..6)
        }
    }

    @Test
    fun `出处口径-卦名不与注释体系冲突登记`() {
        // T3 第 4 条：卦名不与 char_shuowen 既有单字冲突表重名登记；本层只断言十二卦名唯一。
        assertEquals(12, Guaqi.GUAQI_TABLE.map { it.guaName }.toSet().size)
    }
}
