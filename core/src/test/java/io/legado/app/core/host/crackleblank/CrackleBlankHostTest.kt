package io.legado.app.core.host.crackleblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Test

// 兜底包测试：六类触发路径、归一化界内、非空非 null、幂等、合法直通、边界值归属、覆盖统计。
// 断言口径：每条兜底路径返回确定对象；归一化厚度与着色剂都在闭区间内；note 非空。

private val host = CrackleBlankHost()
private val stats = CrackleBlankStats()

@Test
fun `空釉层返回空釉层兜底`() {
    val out = host.resolve(2.0, 10.0, layerSize = 0)
    assertEquals(CrackleBlankKind.EMPTY_GLAZE, out.kind)
}

@Test
fun `零釉厚返回零厚度兜底`() {
    val out = host.resolve(0.0, 10.0, layerSize = 1)
    assertEquals(CrackleBlankKind.ZERO_THICKNESS, out.kind)
}

@Test
fun `负着色量返回负着色兜底`() {
    val out = host.resolve(2.0, -1.0, layerSize = 1)
    assertEquals(CrackleBlankKind.NEGATIVE_COLORANT, out.kind)
}

@Test
fun `全 NaN 返回全 NaN 兜底`() {
    val out = host.resolve(Double.NaN, Double.NaN, layerSize = 1)
    assertEquals(CrackleBlankKind.ALL_NAN, out.kind)
}

@Test
fun `厚度超上限返回极巨兜底`() {
    val out = host.resolve(9.9, 10.0, layerSize = 1)
    assertEquals(CrackleBlankKind.OVERSIZED, out.kind)
}

@Test
fun `厚度低于下限返回极微兜底`() {
    val out = host.resolve(0.01, 10.0, layerSize = 1)
    assertEquals(CrackleBlankKind.UNDER_MIN, out.kind)
}

@Test
fun `六个工厂产物均非 null`() {
    assertNotNull(host.emptyLayer())
    assertNotNull(host.zeroThickness(10.0))
    assertNotNull(host.negativeColorant(2.0))
    assertNotNull(host.allNan())
    assertNotNull(host.oversized(9.9, 30.0))
    assertNotNull(host.underMin(0.01, -1.0))
}

@Test
fun `兜底归一化值落在界内`() {
    val items = listOf(
        host.emptyLayer(),
        host.zeroThickness(10.0),
        host.negativeColorant(2.0),
        host.allNan(),
        host.oversized(9.9, 30.0),
        host.underMin(0.01, -1.0)
    )
    assertTrue(items.all { stats.withinBounds(it) })
}

@Test
fun `各类非法入参批量分拣不抛异常`() {
    val items = listOf(
        host.resolve(2.0, 10.0, 0),
        host.resolve(0.0, 10.0, 1),
        host.resolve(2.0, -1.0, 1),
        host.resolve(Double.NaN, Double.NaN, 1),
        host.resolve(9.9, 10.0, 1),
        host.resolve(0.01, 10.0, 1)
    )
    assertEquals(6, items.size)
    assertTrue(items.all { stats.withinBounds(it) })
}

@Test
fun `同一输入两次分拣结果一致（幂等）`() {
    val first = host.resolve(9.9, 10.0, 1)
    val second = host.resolve(9.9, 10.0, 1)
    assertEquals(first.kind, second.kind)
    assertEquals(first.normalizedThicknessMm, second.normalizedThicknessMm, 0.001)
}

@Test
fun `合法入参直通不归兜底`() {
    val out = host.resolve(2.0, 10.0, layerSize = 1)
    assertEquals(CrackleBlankKind.NONE, out.kind)
}

@Test
fun `着色剂超上限同样归极巨兜底`() {
    val out = host.resolve(2.0, 30.0, layerSize = 1)
    assertEquals(CrackleBlankKind.OVERSIZED, out.kind)
}

@Test
fun `取下限边界值不归兜底`() {
    val out = host.resolve(
        CrackleBlankBounds.THICKNESS_MIN_MM,
        CrackleBlankBounds.COLORANT_MIN_PERCENT,
        layerSize = 1
    )
    assertEquals(CrackleBlankKind.NONE, out.kind)
}

@Test
fun `着色剂 NaN 归全 NaN 兜底`() {
    val out = host.resolve(2.0, Double.NaN, layerSize = 1)
    assertEquals(CrackleBlankKind.ALL_NAN, out.kind)
}

@Test
fun `兜底说明文字非空`() {
    val out = host.resolve(9.9, 10.0, 1)
    assertTrue(out.note.isNotBlank())
}

@Test
fun `六类兜底在批次统计中全覆盖`() {
    val items = listOf(
        host.emptyLayer(),
        host.zeroThickness(10.0),
        host.negativeColorant(2.0),
        host.allNan(),
        host.oversized(9.9, 30.0),
        host.underMin(0.01, -1.0)
    )
    val summary = stats.summarize(items)
    assertTrue(summary.sixKindsCovered)
    assertEquals(0, summary.outOfBoundsCount)
}

@Test
fun `upper bound equality passes through`() {
    val out = host.resolve(
        CrackleBlankBounds.THICKNESS_MAX_MM,
        CrackleBlankBounds.COLORANT_MAX_PERCENT,
        layerSize = 1
    )
    assertEquals(CrackleBlankKind.NONE, out.kind)
}

@Test
fun `severity maps info blocking warn branches`() {
    assertEquals(CrackleSeverity.INFO, host.severityOf(CrackleBlankKind.NONE))
    assertEquals(CrackleSeverity.BLOCKING, host.severityOf(CrackleBlankKind.EMPTY_GLAZE))
    assertEquals(CrackleSeverity.WARN, host.severityOf(CrackleBlankKind.ZERO_THICKNESS))
}

@Test
fun `retry hint and audit three parts align`() {
    assertEquals("无需复测", host.retryHint(CrackleBlankKind.NONE))
    val audit = host.audit(2.0, 10.0, 1)
    assertEquals(CrackleSeverity.INFO, audit.severity)
    assertEquals(host.retryHint(audit.fallback.kind), audit.retryHint)
}

@Test
fun `stats blocking warn counts and fallback ratio`() {
    val items = listOf(
        host.emptyLayer(),
        host.zeroThickness(10.0),
        host.negativeColorant(2.0),
        host.allNan(),
        host.oversized(9.9, 30.0),
        host.underMin(0.01, -1.0)
    )
    assertEquals(3, stats.blockingCount(items))
    assertEquals(3, stats.warnCount(items))
    assertEquals(1.0, stats.fallbackRatio(items), 1e-9)
    assertEquals(1, stats.kindCount(items, CrackleBlankKind.EMPTY_GLAZE))
}
