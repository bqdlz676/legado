package io.legado.app.core.host.chopcaseblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底单测。
 * 覆盖：六类坏数据识别、归一化方向、合格件、非空确定对象、幂等、空态、案例计数。
 */
class ChopCaseBlankHostTest {

    @Test
    fun `空筷身识别为 EMPTY_BODY 并填默认筷长`() {
        val r = ChopCaseBlankHost.resolve(0.0, 5.0, 2.5)
        assertEquals(BlankCase.EMPTY_BODY, r.caseKey)
        assertTrue(r.fallbackUsed)
        // 0.0 非 NaN，走低于下限托下限分支，落 LENGTH_MIN=180.0（ChopCaseBlankModel.normalizeField）
        assertEquals(ChopCaseBlankSpec.LENGTH_MIN, r.lengthMm, 1e-9)
    }

    @Test
    fun `零头径识别为 ZERO_HEAD 并填默认头径`() {
        val r = ChopCaseBlankHost.resolve(220.0, 0.0, 2.5)
        assertEquals(BlankCase.ZERO_HEAD, r.caseKey)
        assertEquals(ChopCaseBlankSpec.HEAD_DEFAULT, r.headMm, 1e-9)
    }

    @Test
    fun `负尾径识别为 NEG_TAIL 并托到下限`() {
        val r = ChopCaseBlankHost.resolve(220.0, 5.0, -1.5)
        assertEquals(BlankCase.NEG_TAIL, r.caseKey)
        assertEquals(ChopCaseBlankSpec.TAIL_MIN, r.tailMm, 1e-9)
        assertTrue(r.tailMm >= 0.0)
    }

    @Test
    fun `参数全 NaN 识别为 ALL_NAN 并填整套默认值`() {
        val r = ChopCaseBlankHost.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankCase.ALL_NAN, r.caseKey)
        assertEquals(ChopCaseBlankSpec.LENGTH_DEFAULT, r.lengthMm, 1e-9)
        assertEquals(ChopCaseBlankSpec.HEAD_DEFAULT, r.headMm, 1e-9)
        assertEquals(ChopCaseBlankSpec.TAIL_DEFAULT, r.tailMm, 1e-9)
    }

    @Test
    fun `极巨参数识别为 HUGE 并压到上限`() {
        val r = ChopCaseBlankHost.resolve(999.0, 20.0, 9.0)
        assertEquals(BlankCase.HUGE, r.caseKey)
        assertTrue(r.lengthMm <= ChopCaseBlankSpec.LENGTH_MAX)
        assertTrue(r.headMm <= ChopCaseBlankSpec.HEAD_MAX)
        assertTrue(r.tailMm <= ChopCaseBlankSpec.TAIL_MAX)
    }

    @Test
    fun `极微参数识别为 TINY 并托到下限`() {
        val r = ChopCaseBlankHost.resolve(10.0, 0.2, 0.05)
        assertEquals(BlankCase.TINY, r.caseKey)
        assertTrue(r.lengthMm >= ChopCaseBlankSpec.LENGTH_MIN)
        assertTrue(r.headMm >= ChopCaseBlankSpec.HEAD_MIN)
        assertTrue(r.tailMm >= ChopCaseBlankSpec.TAIL_MIN)
    }

    @Test
    fun `合格参数识别为 NORMAL 不走兜底`() {
        val r = ChopCaseBlankHost.resolve(220.0, 5.0, 2.5)
        assertEquals(BlankCase.NORMAL, r.caseKey)
        assertTrue(!r.fallbackUsed)
    }

    @Test
    fun `兜底结果对象永不为 null`() {
        val r = ChopCaseBlankHost.resolve(Double.NaN, -3.0, 0.0)
        assertNotNull(r)
    }

    @Test
    fun `六类坏输入各返回确定对象不抛异常`() {
        val cases = listOf(
            ChopCaseBlankInput(0.0, 5.0, 2.5),
            ChopCaseBlankInput(220.0, 0.0, 2.5),
            ChopCaseBlankInput(220.0, 5.0, -1.0),
            ChopCaseBlankInput(Double.NaN, Double.NaN, Double.NaN),
            ChopCaseBlankInput(500.0, 9.0, 5.0),
            ChopCaseBlankInput(50.0, 1.0, 0.2)
        )
        for (input in cases) {
            val r = ChopCaseBlankHost.resolve(input)
            assertNotNull(r)
            assertTrue(r.lengthMm > 0.0)
            assertTrue(r.headMm > 0.0)
            assertTrue(r.tailMm > 0.0)
        }
    }

    @Test
    fun `NaN 散值填入默认规格而非保留 NaN`() {
        val r = ChopCaseBlankHost.resolve(Double.NaN, 5.0, 2.5)
        assertTrue(!r.lengthMm.isNaN())
        assertTrue(!r.headMm.isNaN())
        assertTrue(!r.tailMm.isNaN())
    }

    @Test
    fun `同一入参两次结果一致幂等`() {
        val first = ChopCaseBlankHost.resolve(220.0, 0.0, -1.5)
        val second = ChopCaseBlankHost.resolve(220.0, 0.0, -1.5)
        assertEquals(first, second)
    }

    @Test
    fun `空列表汇总返回零值不抛异常`() {
        val s = ChopCaseBlankStats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0, s.fallbackCount)
        assertEquals(0.0, ChopCaseBlankStats.fallbackShare(s), 1e-9)
    }

    @Test
    fun `汇总按六类案例分别计数`() {
        val results = listOf(
            ChopCaseBlankHost.resolve(0.0, 5.0, 2.5),
            ChopCaseBlankHost.resolve(220.0, 0.0, 2.5),
            ChopCaseBlankHost.resolve(220.0, 5.0, -1.0),
            ChopCaseBlankHost.resolve(220.0, 5.0, 2.5)
        )
        val s = ChopCaseBlankStats.summarize(results)
        assertEquals(4, s.total)
        assertEquals(3, s.fallbackCount)
        assertEquals(1, s.normalCount)
        assertEquals(1, ChopCaseBlankStats.countOf(s, BlankCase.EMPTY_BODY))
        assertEquals(1, ChopCaseBlankStats.countOf(s, BlankCase.ZERO_HEAD))
        assertEquals(1, ChopCaseBlankStats.countOf(s, BlankCase.NEG_TAIL))
        assertEquals(1, ChopCaseBlankStats.countOf(s, BlankCase.NORMAL))
    }

    @Test
    fun `零长度混入 NaN 尾径不抛异常`() {
        val r = ChopCaseBlankHost.resolve(0.0, 5.0, Double.NaN)
        assertNotNull(r)
        assertTrue(r.tailMm > 0.0)
    }

    @Test
    fun `兜底占比落在零到一之间`() {
        val results = listOf(
            ChopCaseBlankHost.resolve(220.0, 5.0, 2.5),
            ChopCaseBlankHost.resolve(0.0, 5.0, 2.5)
        )
        val s = ChopCaseBlankStats.summarize(results)
        assertEquals(0.5, ChopCaseBlankStats.fallbackShare(s), 1e-9)
    }
}
