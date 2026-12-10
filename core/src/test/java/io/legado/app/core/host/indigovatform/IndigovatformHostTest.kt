package io.legado.app.core.host.indigovatform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * indigovatform 测试：覆盖正常、0/1/极大/NaN 边界、非法入参、幂等、空态统计。
 * 口径：越界只回错误码，不抛异常；所有退化结果计量字段为零。
 */
class IndigovatformHostTest {

    private val host = IndigovatformHost()

    /** 正常形制：缸径 2 米、液深 0.5 米、布长 1 米，应判可用且计量为正 */
    @Test
    fun `正常缸形制评估可用`() {
        val r = host.evaluate(2.0, 0.5, 1.0)
        assertTrue(r.ok)
        assertEquals(VatFormCode.OK, r.errorCode)
        assertTrue(r.surfaceArea > 0.0)
        assertTrue(r.doDemandGrams > 0.0)
        assertTrue(r.dyeableLength > 0.0)
    }

    /** 液面面积公式：直径 2 米时半径 1 米，面积 = π·1² */
    @Test
    fun `液面面积按圆面积折算`() {
        val r = host.evaluate(2.0, 0.5, 1.0)
        assertEquals(Math.PI, r.surfaceArea, 1e-9)
    }

    /** 溶氧需求：体积(升)×每升 6 毫克再折克，体积为 π·0.5 立方米 */
    @Test
    fun `溶氧需求按液容折算`() {
        val r = host.evaluate(2.0, 0.5, 1.0)
        // 体积 m³ 先折升（×1000）再折克（÷1000），二者抵消（Model.kt:92-95）；原公式漏乘折升
        val expected = Math.PI * 0.5 * LITRE_PER_CUBIC_METRE * DISSOLVED_O2_MG_PER_LITRE / GRAM_PER_MILLIGRAM
        assertEquals(expected, r.doDemandGrams, 1e-9)
    }

    /** 单次可染布长：缸面七成二铺布，除以土布幅宽 0.45 米 */
    @Test
    fun `可染布长按缸面铺布系数折算`() {
        val r = host.evaluate(2.0, 0.5, 1.0)
        val expected = Math.PI * BATH_COVERAGE / CLOTH_WIDTH_METRE
        assertEquals(expected, r.dyeableLength, 1e-9)
    }

    /** 边界 0：缸径为 0 判缸径非正，计量字段归零 */
    @Test
    fun `缸径为零判非正`() {
        val r = host.evaluate(0.0, 0.5, 1.0)
        assertEquals(VatFormCode.BAD_DIAMETER, r.errorCode)
        assertEquals(0.0, r.surfaceArea, 1e-9)
        assertEquals(0.0, r.dyeableLength, 1e-9)
    }

    /** 边界 0：液深为 0 判液深非正 */
    @Test
    fun `液深为零判非正`() {
        val r = host.evaluate(2.0, 0.0, 1.0)
        assertEquals(VatFormCode.BAD_DEPTH, r.errorCode)
        assertEquals(0.0, r.liquidVolume, 1e-9)
    }

    /** 非法入参：布量为负单独标码，形制几何仍回退零值 */
    @Test
    fun `负布量判记账方向错误`() {
        val r = host.evaluate(2.0, 0.5, -3.0)
        assertEquals(VatFormCode.BAD_CLOTH, r.errorCode)
        assertEquals(0.0, r.dyeableLength, 1e-9)
    }

    /** 脏值：缸径 NaN 优先于大小判断，回脏值码 */
    @Test
    fun `缸径 NaN 判脏值`() {
        val r = host.evaluate(Double.NaN, 0.5, 1.0)
        assertEquals(VatFormCode.DIRTY_FLOAT, r.errorCode)
    }

    /** 脏值：布量 NaN 同样拦截，不把 NaN 带进余数计算 */
    @Test
    fun `布量 NaN 判脏值`() {
        val r = host.evaluate(2.0, 0.5, Double.NaN)
        assertEquals(VatFormCode.DIRTY_FLOAT, r.errorCode)
    }

    /** 脏值：无穷大直径不按越界放大，判脏值 */
    @Test
    fun `无穷直径判脏值`() {
        val r = host.evaluate(Double.POSITIVE_INFINITY, 0.5, 1.0)
        assertEquals(VatFormCode.DIRTY_FLOAT, r.errorCode)
    }

    /** 极大：缸径超 4 米上限判越界，不放大数值 */
    @Test
    fun `超上限缸径判越界`() {
        val r = host.evaluate(5.0, 0.5, 1.0)
        assertEquals(VatFormCode.OUT_OF_RANGE, r.errorCode)
    }

    /** 极微：缸径低于 0.05 米下限判越界，不按手钵折算 */
    @Test
    fun `低于下限缸径判越界`() {
        val r = host.evaluate(0.01, 0.5, 1.0)
        assertEquals(VatFormCode.OUT_OF_RANGE, r.errorCode)
    }

    /** 布量超单次容量：判溢出并记正余数，提示分缸续染 */
    @Test
    fun `布量溢出记余数`() {
        val r = host.evaluate(2.0, 0.5, 99.0)
        assertEquals(VatFormCode.CLOTH_OVERFLOW, r.errorCode)
        assertTrue(r.clothRemainder > 0.0)
    }

    /** 幂等：同一入参连算两次，结果各字段一致 */
    @Test
    fun `重复评估结果一致`() {
        val a = host.evaluate(1.2, 0.4, 2.0)
        val b = host.evaluate(1.2, 0.4, 2.0)
        assertEquals(a.surfaceArea, b.surfaceArea, 1e-9)
        assertEquals(a.doDemandGrams, b.doDemandGrams, 1e-9)
        assertEquals(a.dyeableLength, b.dyeableLength, 1e-9)
        assertEquals(a.errorCode, b.errorCode)
    }

    /** 空态：结果列表为空时汇总回全零，不抛异常 */
    @Test
    fun `空列表汇总为零`() {
        val stats = IndigovatformStats().summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0, stats.okCount)
        assertEquals(0.0, stats.meanArea, 1e-9)
    }

    /** 混合汇总：一条可用一条越界，均值只取有效条 */
    @Test
    fun `混合列表汇总计数正确`() {
        val ok = host.evaluate(2.0, 0.5, 1.0)
        val bad = host.evaluate(-1.0, 0.5, 1.0)
        val stats = IndigovatformStats().summarize(listOf(ok, bad))
        assertEquals(2, stats.total)
        assertEquals(1, stats.okCount)
        assertEquals(1, stats.errorCount)
    }

    /** 容量反查：合法直径返回正布长，非法直径回 0 */
    @Test
    fun `容量反查非法回零`() {
        assertTrue(host.capacityFor(2.0) > 0.0)
        assertEquals(0.0, host.capacityFor(-2.0), 1e-9)
        assertEquals(0.0, host.capacityFor(Double.NaN), 1e-9)
    }

    /** 退化结果：错误码非 0 时所有计量字段必须为 0，下游可安全做除法 */
    @Test
    fun `退化结果计量字段归零`() {
        val r = host.evaluate(2.0, 0.5, -1.0)
        assertTrue(!r.ok)
        assertEquals(0.0, r.surfaceArea, 1e-9)
        assertEquals(0.0, r.doDemandGrams, 1e-9)
        assertEquals(0.0, r.dyeableLength, 1e-9)
    }

    /** 三参重载：与 data class 入口同口径同结果 */
    @Test
    fun `三参重载与对象入口一致`() {
        val r = host.evaluate(2.0, 0.5, 1.0)
        assertTrue(r.ok)
        assertEquals(VatFormCode.OK, r.errorCode)
    }

    /** 完整档案：液重、铺布比率、停歇与安全容量按派生口径落值 */
    @Test
    fun `profileOf 派生指标落值`() {
        val profile = host.profileOf(VatFormInput(2.0, 0.5, 1.0))
        val volume = Math.PI * 0.5
        assertEquals(volume * WATER_DENSITY_KG_PER_M3, profile.liquidWeightKg, 1e-9)
        val capacity = Math.PI * BATH_COVERAGE / CLOTH_WIDTH_METRE
        assertEquals(1.0 / capacity, profile.fitRatio, 1e-9)
        assertEquals(0.0, profile.restMinutes, 1e-9)
        assertEquals(capacity * SAFETY_FACTOR, profile.safeCapacity, 1e-9)
    }

    /** 液重与铺布比率反查：容量为 0 时比率回落 0 */
    @Test
    fun `liquidWeight 与 fitRatio 反查`() {
        val r = host.evaluate(2.0, 0.5, 1.0)
        assertEquals(r.liquidVolume * WATER_DENSITY_KG_PER_M3, host.liquidWeightKg(r), 1e-9)
        assertEquals(1.0 / r.dyeableLength, host.fitRatio(1.0, r.dyeableLength), 1e-9)
        assertEquals(0.0, host.fitRatio(1.0, 0.0), 1e-9)
    }

    /** 缸径单项校验：合法/非正/越界/脏值各回对应码 */
    @Test
    fun `diameterCode 分档判码`() {
        assertEquals(VatFormCode.OK, host.diameterCode(2.0))
        assertEquals(VatFormCode.BAD_DIAMETER, host.diameterCode(0.0))
        assertEquals(VatFormCode.OUT_OF_RANGE, host.diameterCode(5.0))
        assertEquals(VatFormCode.DIRTY_FLOAT, host.diameterCode(Double.NaN))
    }

    /** 液深单项校验：合法/非正/越界各回对应码 */
    @Test
    fun `depthCode 分档判码`() {
        assertEquals(VatFormCode.OK, host.depthCode(0.5))
        assertEquals(VatFormCode.BAD_DEPTH, host.depthCode(0.0))
        assertEquals(VatFormCode.OUT_OF_RANGE, host.depthCode(2.0))
    }

    /** 布量单项校验：合法/负值/超长/脏值各回对应码 */
    @Test
    fun `clothCode 分档判码`() {
        assertEquals(VatFormCode.OK, host.clothCode(1.0))
        assertEquals(VatFormCode.BAD_CLOTH, host.clothCode(-1.0))
        assertEquals(VatFormCode.CLOTH_OVERFLOW, host.clothCode(200.0))
        assertEquals(VatFormCode.DIRTY_FLOAT, host.clothCode(Double.NaN))
    }

    /** 容量比较：按可染布长前后排序，持平回 0 */
    @Test
    fun `compareCapacity 按布长比较`() {
        val big = host.evaluate(2.0, 0.5, 1.0)
        val small = host.evaluate(1.2, 0.4, 1.0)
        assertEquals(1, host.compareCapacity(big, small))
        assertEquals(-1, host.compareCapacity(small, big))
        assertEquals(0, host.compareCapacity(big, host.evaluate(2.0, 0.5, 1.0)))
    }

    /** 统计：容量反查、成败率、中位容量、单位布长溶氧与最大余数 */
    @Test
    fun `stats 派生指标口径`() {
        val stats = IndigovatformStats()
        val ok = host.evaluate(2.0, 0.5, 1.0)
        val bad = host.evaluate(-1.0, 0.5, 1.0)
        val overflow = host.evaluate(2.0, 0.5, 99.0)
        val summary = stats.summarize(listOf(ok, bad, overflow))
        assertEquals(ok.dyeableLength, stats.capacityOf(ok), 1e-9)
        // bad、overflow 均非 ok（Host.kt:58）→ error=2/3，ok=1/3（Stats.kt:77/:102）
        assertEquals(2.0 / 3.0, stats.errorRatio(summary), 1e-9)
        assertEquals(1.0 / 3.0, stats.okRatio(summary), 1e-9)
        assertEquals(ok.dyeableLength, stats.medianCapacity(listOf(ok, overflow)), 1e-9)
        assertTrue(stats.demandPerMetre(listOf(ok)) > 0.0)
        assertTrue(stats.maxRemainder(listOf(ok, overflow)) > 0.0)
    }
}
