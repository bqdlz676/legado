package io.legado.app.core.host.drumblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底宿主测试：覆盖六类残误分派、安全夹取、有限性、非法入参、幂等与统计计数。
 */
class DrumblankHostTest {

    private val host = DrumblankHost()
    private val stats = DrumblankStats()

    @Test
    fun emptyDrum_kindAndCode() {
        // 空卷筒：直径非正，归 EMPTY_DRUM，错误码 5001
        val result = host.emptyDrum()
        assertEquals(BlankKind.EMPTY_DRUM, result.kind)
        assertEquals(5001, result.errorCode)
        assertFalse(result.isOk)
    }

    @Test
    fun zeroCrank_kindAndCode() {
        // 零摇柄半径：归 ZERO_CRANK，错误码 5002
        val result = host.zeroCrank()
        assertEquals(BlankKind.ZERO_CRANK, result.kind)
        assertEquals(5002, result.errorCode)
    }

    @Test
    fun negativeDepth_kindAndCode() {
        // 负井深：归 NEG_DEPTH，错误码 5003
        val result = host.negativeDepth()
        assertEquals(BlankKind.NEG_DEPTH, result.kind)
        assertEquals(5003, result.errorCode)
    }

    @Test
    fun allNan_kindAndCode() {
        // 全 NaN：归 ALL_NAN，错误码 5004；原始值保留 NaN，安全值必须有限
        val result = host.allNan()
        assertEquals(BlankKind.ALL_NAN, result.kind)
        assertEquals(5004, result.errorCode)
        assertTrue(result.rawDiameter.isNaN())
        assertTrue(host.safeIsFinite(result))
    }

    @Test
    fun hugeInput_kindAndClamp() {
        // 极巨：归 HUGE，错误码 5005；安全三项夹到上限以内
        val result = host.hugeInput()
        assertEquals(BlankKind.HUGE, result.kind)
        assertEquals(5005, result.errorCode)
        assertTrue(result.safeDiameter <= DrumblankHost.MAX_DIAMETER)
        assertTrue(result.safeCrank <= DrumblankHost.MAX_CRANK)
        assertTrue(result.safeDepth <= DrumblankHost.MAX_DEPTH)
    }

    @Test
    fun tinyInput_kindAndClamp() {
        // 极微：归 TINY，错误码 5006；安全三项夹到下限以上
        val result = host.tinyInput()
        assertEquals(BlankKind.TINY, result.kind)
        assertEquals(5006, result.errorCode)
        assertTrue(result.safeDiameter >= DrumblankHost.MIN_DIAMETER)
        assertTrue(result.safeCrank >= DrumblankHost.MIN_CRANK)
        assertTrue(result.safeDepth >= DrumblankHost.MIN_DEPTH)
    }

    @Test
    fun validInput_kindNone() {
        // 落在可行区间的参数归 NONE，错误码 0
        val result = host.resolve(BlankInput(0.4, 0.25, 10.0))
        assertEquals(BlankKind.NONE, result.kind)
        assertEquals(0, result.errorCode)
        assertTrue(result.isOk)
    }

    @Test
    fun allSixSafeFieldsFinite() {
        // 六类兜底的安全字段与示意派生量全部有限，禁止 NaN/无穷流出
        val samples = listOf(
            host.emptyDrum(),
            host.zeroCrank(),
            host.negativeDepth(),
            host.allNan(),
            host.hugeInput(),
            host.tinyInput()
        )
        for (sample in samples) {
            assertTrue(host.safeIsFinite(sample))
            assertTrue(sample.fallbackTurns >= 0.0)
            assertTrue(sample.fallbackVolumeL >= 0.0)
            assertTrue(sample.fallbackTimeSeconds >= 0.0)
        }
    }

    @Test
    fun fallbackDerived_positive() {
        // 兜底示意派生量为非负有限值，供界面取中性参照
        val result = host.hugeInput()
        assertTrue(result.fallbackTurns.isFinite())
        assertTrue(result.fallbackVolumeL.isFinite())
        assertTrue(result.fallbackTimeSeconds.isFinite())
    }

    @Test
    fun stats_countsSixKinds() {
        // 六类样例各计一条，有效数为零
        val results = host.resolveAll(
            listOf(
                BlankInput(0.0, 0.25, 10.0),
                BlankInput(0.4, 0.0, 10.0),
                BlankInput(0.4, 0.25, -6.0),
                BlankInput(Double.NaN, Double.NaN, Double.NaN),
                BlankInput(5.0, 3.0, 300.0),
                BlankInput(1e-9, 1e-9, 1e-9)
            )
        )
        val summary = stats.summarize(results)
        assertEquals(6, summary.total)
        assertEquals(0, summary.validCount)
        assertEquals(1, summary.emptyDrumCount)
        assertEquals(1, summary.zeroCrankCount)
        assertEquals(1, summary.negDepthCount)
        assertEquals(1, summary.allNanCount)
        assertEquals(1, summary.hugeCount)
        assertEquals(1, summary.tinyCount)
    }

    @Test
    fun stats_emptySafe() {
        // 空清单：全零统计，兜底率为 0.0，不抛异常
        val summary = stats.empty()
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.invalidRatio, 1e-9)
    }

    @Test
    fun buildersTwice_idempotent() {
        // 幂等：同一兜底样例两次构造，类别与安全值一致
        val first = host.hugeInput()
        val second = host.hugeInput()
        assertEquals(first.kind, second.kind)
        assertEquals(first.safeDiameter, second.safeDiameter, 1e-9)
        assertEquals(first.errorCode, second.errorCode)
    }

    @Test
    fun kindOf_roundTripAndUnknown() {
        // 类别码反查：已知码取回类别，未知码回落 NONE 而不抛异常
        assertEquals(BlankKind.NEG_DEPTH, host.kindOf("neg_depth"))
        assertEquals(BlankKind.NONE, host.kindOf("no_such_kind"))
    }

    @Test
    fun describe_nonEmptyForFallback() {
        // 人读描述非空，无效条目注明类别与参照值
        val result = host.zeroCrank()
        assertTrue(host.describe(result).isNotEmpty())
        assertTrue(host.describe(result).contains("零摇柄"))
    }

    @Test
    fun mixedBatch_validAndFallback() {
        // 混合批次：一条有效、一条兜底，分别进 valid 与 fallback 计数
        val results = host.resolveAll(
            listOf(
                BlankInput(0.4, 0.25, 10.0),
                BlankInput(0.0, 0.25, 10.0)
            )
        )
        val summary = stats.summarize(results)
        assertEquals(2, summary.total)
        assertEquals(1, summary.validCount)
        assertEquals(1, summary.fallbackCount)
    }

    @Test
    fun singleSummaryAllFallback() {
        val one = stats.summarizeOne(host.emptyDrum())
        assertEquals(1, one.fallbackCount)
        assertEquals(0, stats.validCount(one))
        assertTrue(stats.allFallback(one))
    }

    @Test
    fun dominantKindAndDistributionText() {
        val results = host.resolveAll(
            listOf(
                BlankInput(0.0, 0.25, 10.0),
                BlankInput(0.0, 0.25, 10.0),
                BlankInput(0.4, 0.0, 10.0)
            )
        )
        val summary = stats.summarize(results)
        assertEquals("空卷筒", stats.dominantFallback(summary))
        assertTrue(stats.distributionText(summary).contains("空卷筒 2"))
    }

    @Test
    fun fallbackTextRatioConcrete() {
        val results = host.resolveAll(
            listOf(
                BlankInput(0.4, 0.25, 10.0),
                BlankInput(0.0, 0.25, 10.0)
            )
        )
        val summary = stats.summarize(results)
        assertEquals("兜底 1 条，占比 50.0%", stats.fallbackText(summary))
    }
}
