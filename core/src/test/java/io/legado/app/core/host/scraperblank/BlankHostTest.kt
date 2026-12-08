package io.legado.app.core.host.scraperblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 六种兜底模块测试：逐一覆盖空皮张、零厚度、负含水率、全 NaN、极巨、极微，
// 另测正常态、边界归属、归并区间、幂等、空态与批量分布。

class BlankHostTest {

    private val host = BlankHost()
    private val stats = BlankStats()

    @Test
    fun `空皮张归空皮张类型并以默认面积兜底`() {
        val model = host.resolve(BlankInput(0.0, 2.0, 0.40))
        assertEquals(BlankCase.EMPTY_HIDE, model.case)
        assertEquals(BlankConstants.AREA_DEFAULT, model.areaSafe, 0.0)
        assertTrue(model.defective)
    }

    @Test
    fun `零厚度归零厚度类型并以下限兜底`() {
        val model = host.resolve(BlankInput(2.0, 0.0, 0.40))
        assertEquals(BlankCase.ZERO_THICKNESS, model.case)
        assertEquals(BlankConstants.THICK_MIN, model.thickSafe, 0.0)
    }

    @Test
    fun `负含水率归负含水率类型并截到下限`() {
        val model = host.resolve(BlankInput(2.0, 2.0, -0.10))
        assertEquals(BlankCase.NEG_MOISTURE, model.case)
        assertEquals(BlankConstants.MOIST_MIN, model.moistSafe, 0.0)
    }

    @Test
    fun `三项全 NaN 归全缺类型并取三项默认值`() {
        val model = host.resolve(BlankInput(Double.NaN, Double.NaN, Double.NaN))
        assertEquals(BlankCase.ALL_NAN, model.case)
        assertEquals(BlankConstants.AREA_DEFAULT, model.areaSafe, 0.0)
        assertEquals(BlankConstants.THICK_DEFAULT, model.thickSafe, 0.0)
        assertEquals(BlankConstants.MOIST_DEFAULT, model.moistSafe, 0.0)
    }

    @Test
    fun `极巨面积归超上限类型并截到上限`() {
        val model = host.resolve(BlankInput(20.0, 2.0, 0.40))
        assertEquals(BlankCase.OVERSIZE, model.case)
        assertEquals(BlankConstants.AREA_MAX, model.areaSafe, 0.0)
    }

    @Test
    fun `极微面积归低于下限类型并截到下限`() {
        val model = host.resolve(BlankInput(0.01, 2.0, 0.40))
        assertEquals(BlankCase.UNDERSIZE, model.case)
        assertEquals(BlankConstants.AREA_MIN, model.areaSafe, 0.0)
    }

    @Test
    fun `正常样本归正常态不兜底`() {
        val model = host.resolve(BlankInput(2.0, 2.0, 0.40))
        assertEquals(BlankCase.NORMAL, model.case)
        assertTrue(!model.defective)
    }

    @Test
    fun `六类残缺输入均返回确定对象不抛异常`() {
        val inputs = listOf(
            BlankInput(0.0, 2.0, 0.40),
            BlankInput(2.0, 0.0, 0.40),
            BlankInput(2.0, 2.0, -0.10),
            BlankInput(Double.NaN, Double.NaN, Double.NaN),
            BlankInput(20.0, 2.0, 0.40),
            BlankInput(0.01, 2.0, 0.40)
        )
        val models = host.batchResolve(inputs)
        assertEquals(6, models.size)
        models.forEach { assertTrue(BlankMath.isResolvable(it.areaSafe, it.thickSafe, it.moistSafe)) }
    }

    @Test
    fun `归并值全部落在经验区间内`() {
        val model = host.resolve(BlankInput(20.0, 9.0, 0.99))
        assertTrue(model.areaSafe in BlankConstants.AREA_MIN..BlankConstants.AREA_MAX)
        assertTrue(model.thickSafe in BlankConstants.THICK_MIN..BlankConstants.THICK_MAX)
        assertTrue(model.moistSafe in BlankConstants.MOIST_MIN..BlankConstants.MOIST_MAX)
    }

    @Test
    fun `同一入参重复归并结果一致幂等`() {
        val input = BlankInput(0.01, 0.0, -0.20)
        assertTrue(host.isIdempotent(input))
        val first = host.resolve(input)
        val second = host.resolve(input)
        assertTrue(host.sameResolution(first, second))
    }

    @Test
    fun `批量归并保持入参顺序`() {
        val inputs = listOf(
            BlankInput(20.0, 2.0, 0.40),
            BlankInput(2.0, 2.0, 0.40),
            BlankInput(0.01, 2.0, 0.40)
        )
        val models = host.batchResolve(inputs)
        assertEquals(BlankCase.OVERSIZE, models[0].case)
        assertEquals(BlankCase.NORMAL, models[1].case)
        assertEquals(BlankCase.UNDERSIZE, models[2].case)
    }

    @Test
    fun `空批汇总返回零值对象`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.resolveRatio, 0.0)
        assertTrue(summary.caseTally.isEmpty())
    }

    @Test
    fun `缺陷类型分布可按类型计数`() {
        val inputs = listOf(
            BlankInput(0.0, 2.0, 0.40),
            BlankInput(0.0, 2.0, 0.40),
            BlankInput(2.0, 2.0, 0.40)
        )
        val models = host.batchResolve(inputs)
        val summary = stats.summarize(models)
        assertEquals(3, summary.total)
        assertEquals(2, summary.defectiveCount)
        assertEquals(1, summary.normalCount)
    }

    @Test
    fun `面积恰为下限归入正常态`() {
        val model = host.resolve(BlankInput(BlankConstants.AREA_MIN, 2.0, 0.40))
        assertEquals(BlankCase.NORMAL, model.case)
    }

    @Test
    fun `面积恰为上限归入正常态`() {
        val model = host.resolve(BlankInput(BlankConstants.AREA_MAX, 2.0, 0.40))
        assertEquals(BlankCase.NORMAL, model.case)
    }

    @Test
    fun `幂等审计对整批返回一致结论`() {
        val inputs = listOf(
            BlankInput(0.0, 2.0, 0.40),
            BlankInput(Double.NaN, Double.NaN, Double.NaN),
            BlankInput(2.0, 2.0, 0.40)
        )
        assertTrue(stats.idempotencyAudit(inputs))
    }

    @Test
    fun `审计记录带出分档表与幂等结论`() {
        val inputs = listOf(
            BlankInput(20.0, 2.0, 0.40),
            BlankInput(0.01, 2.0, 0.30)
        )
        val models = host.batchResolve(inputs)
        val audit = stats.auditRecord(models, inputs)
        assertTrue(audit.idempotent)
        assertEquals(2, audit.summary.total)
        assertTrue(audit.areaBand.isNotEmpty())
    }

    // 主路径：正常样本三项在区间内，归并值原样透传不改动。
    @Test
    fun `normal sample keeps three merged values as given`() {
        val model = host.resolve(BlankInput(2.0, 2.0, 0.40))
        assertEquals(2.0, model.areaSafe, 1e-9)
        assertEquals(2.0, model.thickSafe, 1e-9)
        assertEquals(0.40, model.moistSafe, 1e-9)
    }

    // 边界：厚度 9.0 钳到上限 8.0，含水率 0.99 钳到上限 0.85。
    @Test
    fun `over-range thick and moisture clamp to upper bounds`() {
        val model = host.resolve(BlankInput(2.0, 9.0, 0.99))
        assertEquals(BlankConstants.THICK_MAX, model.thickSafe, 0.0)
        assertEquals(BlankConstants.MOIST_MAX, model.moistSafe, 0.0)
    }
}
