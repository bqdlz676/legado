package io.legado.app.core.host.flambeform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 形制包测试：正常样、三类越界、NaN、边界量纲、单调性、幂等、空批聚合。
// 断言口径：合法样三项指标落在 0–100；非法样错误码与越界项一一对应；不抛异常。

/** 待测 Host 每次新建即可：Host 为纯函数，无内部状态，新建与复用结果一致。 */
private val host = FlambeFormHost()
private val stats = FlambeFormStats()

@Test
fun `正常样错误码为 OK`() {
    val out = host.evaluate(FlambeFormInput(2.0, 10.0, 30.0))
    assertEquals(FlambeFormError.OK, out.errorCode)
}

@Test
fun `正常样呈色深度落在 0 到 100`() {
    val out = host.evaluate(FlambeFormInput(2.0, 10.0, 30.0))
    assertTrue(out.colorDepth >= 0.0 && out.colorDepth <= 100.0)
}

@Test
fun `釉厚超上限返回厚度非法`() {
    val out = host.evaluate(FlambeFormInput(9.9, 10.0, 30.0))
    assertEquals(FlambeFormError.THICKNESS_INVALID, out.errorCode)
}

@Test
fun `釉厚低于下限返回厚度非法`() {
    val out = host.evaluate(FlambeFormInput(0.01, 10.0, 30.0))
    assertEquals(FlambeFormError.THICKNESS_INVALID, out.errorCode)
}

@Test
fun `着色剂为负返回着色剂非法`() {
    val out = host.evaluate(FlambeFormInput(2.0, -1.0, 30.0))
    assertEquals(FlambeFormError.COLORANT_INVALID, out.errorCode)
}

@Test
fun `着色剂超上限返回着色剂非法`() {
    val out = host.evaluate(FlambeFormInput(2.0, 30.0, 30.0))
    assertEquals(FlambeFormError.COLORANT_INVALID, out.errorCode)
}

@Test
fun `温差为负返回温差非法`() {
    val out = host.evaluate(FlambeFormInput(2.0, 10.0, -5.0))
    assertEquals(FlambeFormError.SPREAD_INVALID, out.errorCode)
}

@Test
fun `温差超上限返回温差非法`() {
    val out = host.evaluate(FlambeFormInput(2.0, 10.0, 150.0))
    assertEquals(FlambeFormError.SPREAD_INVALID, out.errorCode)
}

@Test
fun `厚度为 NaN 返回全 NaN 错误码`() {
    val out = host.evaluate(FlambeFormInput(Double.NaN, 10.0, 30.0))
    assertEquals(FlambeFormError.ALL_NAN, out.errorCode)
}

@Test
fun `三项全 NaN 返回全 NaN 错误码`() {
    val out = host.evaluate(FlambeFormInput(Double.NaN, Double.NaN, Double.NaN))
    assertEquals(FlambeFormError.ALL_NAN, out.errorCode)
}

@Test
fun `流釉风险随釉厚增大不减小`() {
    val thin = host.evaluate(FlambeFormInput(0.2, 10.0, 30.0))
    val thick = host.evaluate(FlambeFormInput(4.8, 10.0, 30.0))
    assertTrue(thick.dripRisk >= thin.dripRisk)
}

@Test
fun `色差范围随温差增大而增大`() {
    val cool = host.evaluate(FlambeFormInput(2.0, 10.0, 5.0))
    val hot = host.evaluate(FlambeFormInput(2.0, 10.0, 90.0))
    assertTrue(hot.colorDiffRange > cool.colorDiffRange)
}

@Test
fun `同一输入两次求值结果相等（幂等）`() {
    val first = host.evaluate(FlambeFormInput(2.0, 10.0, 30.0))
    val second = host.evaluate(FlambeFormInput(2.0, 10.0, 30.0))
    assertEquals(first.colorDepth, second.colorDepth, 0.001)
    assertEquals(first.dripRisk, second.dripRisk, 0.001)
    assertEquals(first.colorDiffRange, second.colorDiffRange, 0.001)
}

@Test
fun `零温差不触发除零`() {
    // JUnit4 无 assertDoesNotThrow：用 reached 计数回传是否全程未抛异常（与 RicehullerFormHostTest 同款）。
    var reached = 0
    try {
        host.evaluate(FlambeFormInput(2.0, 10.0, 0.0))
        reached += 1
    } catch (t: Throwable) {
        reached -= 1
    }
    assertEquals(1, reached)
}

@Test
fun `非法入参批量求值不抛异常`() {
    var reached = 0
    try {
        host.evaluateAll(
            listOf(
                FlambeFormInput(99.0, 99.0, 99.0),
                FlambeFormInput(Double.NaN, -1.0, -2.0),
                FlambeFormInput(0.0, 0.0, 0.0)
            )
        )
        reached += 1
    } catch (t: Throwable) {
        reached -= 1
    }
    assertEquals(1, reached)
}

@Test
fun `空批聚合返回全零摘要`() {
    val summary = stats.summarize(emptyList())
    assertEquals(0, summary.validCount)
    assertEquals(0.0, summary.avgDepth, 0.001)
}

@Test
fun `合法样计入均值非法样单独计数`() {
    val outputs = host.evaluateAll(
        listOf(
            FlambeFormInput(2.0, 10.0, 30.0),
            FlambeFormInput(99.0, 10.0, 30.0)
        )
    )
    val summary = stats.summarize(outputs)
    assertEquals(1, summary.validCount)
    assertEquals(1, summary.invalidCount)
}
