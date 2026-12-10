package io.legado.app.core.host.waterdropblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

// waterdropblank 单测：覆盖六种空态工厂、分类入口、幂等、空态恒零、稳定键与统计。
class WaterdropblankHostTest {

    // 空墨锭工厂：类别正确，注记恒零。
    @Test
    fun emptyCakeFactoryReturnsEmptyCake() {
        val outcome = WaterdropblankHost.emptyCake()
        assertEquals(BlankKind.EMPTY_CAKE, outcome.kind)
        assertEquals(BlankKind.EMPTY_CAKE.code, outcome.code)
        assertTrue(WaterdropblankHost.measureIsZero(outcome))
    }

    // 零水量工厂：类别正确。
    @Test
    fun zeroWaterFactoryReturnsZeroWater() {
        val outcome = WaterdropblankHost.zeroWater()
        assertEquals(BlankKind.ZERO_WATER, outcome.kind)
        assertTrue(WaterdropblankHost.measureIsZero(outcome))
    }

    // 负圈数工厂：类别正确，原因携带负圈数值。
    @Test
    fun negativeLapsFactoryReturnsNegativeLaps() {
        val outcome = WaterdropblankHost.negativeLaps(-3.0)
        assertEquals(BlankKind.NEGATIVE_LAPS, outcome.kind)
        assertTrue(outcome.reason.contains("-3.0"))
    }

    // NaN 尺寸工厂：类别正确。
    @Test
    fun nanDimFactoryReturnsNanDim() {
        val outcome = WaterdropblankHost.nanDim()
        assertEquals(BlankKind.NAN_DIM, outcome.kind)
    }

    // 极巨工厂：类别正确。
    @Test
    fun hugeFactoryReturnsHuge() {
        val outcome = WaterdropblankHost.huge()
        assertEquals(BlankKind.HUGE, outcome.kind)
    }

    // 极微工厂：类别正确。
    @Test
    fun tinyFactoryReturnsTiny() {
        val outcome = WaterdropblankHost.tiny()
        assertEquals(BlankKind.TINY, outcome.kind)
    }

    // 分类入口：三边皆零落空墨锭。
    @Test
    fun classifiesEmptyCake() {
        val input = BlankInput(0.0, 0.0, 0.0, 30.0, 2.0)
        assertEquals(BlankKind.EMPTY_CAKE, WaterdropblankHost.classify(input).kind)
    }

    // 分类入口：水量为零落零水量。
    @Test
    fun classifiesZeroWater() {
        val input = BlankInput(10.0, 10.0, 5.0, 30.0, 0.0)
        assertEquals(BlankKind.ZERO_WATER, WaterdropblankHost.classify(input).kind)
    }

    // 分类入口：负圈数落负圈数。
    @Test
    fun classifiesNegativeLaps() {
        val input = BlankInput(10.0, 10.0, 5.0, -2.0, 2.0)
        assertEquals(BlankKind.NEGATIVE_LAPS, WaterdropblankHost.classify(input).kind)
    }

    // 分类入口：尺寸含 NaN 落尺寸全 NaN。
    @Test
    fun classifiesNanDim() {
        val input = BlankInput(Double.NaN, 10.0, 5.0, 30.0, 2.0)
        assertEquals(BlankKind.NAN_DIM, WaterdropblankHost.classify(input).kind)
    }

    // 分类入口：尺寸超上限落极巨。
    @Test
    fun classifiesHuge() {
        val input = BlankInput(600.0, 10.0, 5.0, 30.0, 2.0)
        assertEquals(BlankKind.HUGE, WaterdropblankHost.classify(input).kind)
    }

    // 分类入口：尺寸小于最小可磨值落极微。
    @Test
    fun classifiesTiny() {
        val input = BlankInput(0.05, 10.0, 5.0, 30.0, 2.0)
        assertEquals(BlankKind.TINY, WaterdropblankHost.classify(input).kind)
    }

    // 幂等：同一入参两次分类，类别与稳定键逐字相同。
    @Test
    fun classifyIsIdempotent() {
        val input = BlankInput(10.0, 10.0, 5.0, -2.0, 2.0)
        val first = WaterdropblankHost.classify(input)
        val second = WaterdropblankHost.classify(input)
        assertTrue(WaterdropblankHost.sameKind(first, second))
        assertEquals(first.determinismKey, second.determinismKey)
    }

    // 空态对象非 null：六工厂出口与其注记都非 null。
    @Test
    fun factoriesNeverReturnNull() {
        val outcomes = listOf(
            WaterdropblankHost.emptyCake(),
            WaterdropblankHost.zeroWater(),
            WaterdropblankHost.negativeLaps(-1.0),
            WaterdropblankHost.nanDim(),
            WaterdropblankHost.huge(),
            WaterdropblankHost.tiny()
        )
        for (outcome in outcomes) {
            assertNotNull(outcome)
            assertNotNull(outcome.measure)
            assertNotNull(outcome.determinismKey)
        }
    }

    // 恒零注记：六类出口 measure 都不携带估算值。
    @Test
    fun allFactoriesMeasureZero() {
        val outcomes = listOf(
            WaterdropblankHost.emptyCake(),
            WaterdropblankHost.zeroWater(),
            WaterdropblankHost.negativeLaps(-1.0),
            WaterdropblankHost.nanDim(),
            WaterdropblankHost.huge(),
            WaterdropblankHost.tiny()
        )
        assertTrue(WaterdropblankStats.allMeasuresZero(outcomes))
    }

    // 稳定键：非空且同类相同。
    @Test
    fun determinismKeysAreStable() {
        val first = WaterdropblankHost.huge()
        val second = WaterdropblankHost.huge()
        assertTrue(first.determinismKey.isNotEmpty())
        assertEquals(first.determinismKey, second.determinismKey)
    }

    // 统计：六类全覆盖，标红条数等于总条数。
    @Test
    fun statsCoverAllSixKinds() {
        val outcomes = listOf(
            WaterdropblankHost.emptyCake(),
            WaterdropblankHost.zeroWater(),
            WaterdropblankHost.negativeLaps(-1.0),
            WaterdropblankHost.nanDim(),
            WaterdropblankHost.huge(),
            WaterdropblankHost.tiny()
        )
        val summary = WaterdropblankStats.summarize(outcomes)
        assertEquals(6, summary.total)
        assertEquals(6, summary.flaggedCount)
        assertEquals(6, summary.coveredKinds)
        assertTrue(WaterdropblankStats.keysAreNonEmpty(outcomes))
    }

    // 优先级：NaN 与零水同时出现时，按固定顺序归尺寸全 NaN。
    @Test
    fun nanTakesPrecedenceOverZeroWater() {
        val input = BlankInput(Double.NaN, 0.0, 0.0, 30.0, 0.0)
        assertEquals(BlankKind.NAN_DIM, WaterdropblankHost.classify(input).kind)
    }
}
