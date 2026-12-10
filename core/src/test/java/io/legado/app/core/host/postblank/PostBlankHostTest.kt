package io.legado.app.core.host.postblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态宿主验收：六类边界输入各一条主用例，另覆盖计数口径、幂等、批量统计与阈值。
 */
class PostBlankHostTest {

    private fun stop(label: String, x: Double = 0.0, y: Double = 0.0, miles: Double = 1.0) =
        BlankStop(label = label, x = x, y = y, miles = miles)

    @Test
    fun `空节点序列判 EMPTY`() {
        val out = PostBlankHost.resolve(emptyList())
        assertEquals(BlankScenario.EMPTY, out.scenario)
        assertEquals(0, out.stopCount)
    }

    @Test
    fun `单站序列判 SINGLE`() {
        val out = PostBlankHost.resolve(listOf(stop("孤驿")))
        assertEquals(BlankScenario.SINGLE, out.scenario)
    }

    @Test
    fun `里程全零判 ZERO_DISTANCE`() {
        val stops = listOf(stop("甲", miles = 0.0), stop("乙", miles = 0.0))
        val out = PostBlankHost.resolve(stops)
        assertEquals(BlankScenario.ZERO_DISTANCE, out.scenario)
    }

    @Test
    fun `坐标全 NaN 判 ALL_NAN`() {
        val stops = listOf(
            stop("甲", x = Double.NaN, y = Double.NaN, miles = 3.0),
            stop("乙", x = Double.NaN, y = Double.NaN, miles = 4.0)
        )
        val out = PostBlankHost.resolve(stops)
        assertEquals(BlankScenario.ALL_NAN, out.scenario)
        assertEquals(0, out.finiteCoordCount)
    }

    @Test
    fun `站点达到阈值判 MANY`() {
        val stops = (1..5000).map { stop("站$it", miles = 1.0) }
        val out = PostBlankHost.resolve(stops)
        assertEquals(BlankScenario.MANY, out.scenario)
        assertEquals(5000, out.stopCount)
    }

    @Test
    fun `里程极短判 TINY`() {
        val stops = listOf(stop("甲", miles = 5e-10), stop("乙", miles = 8e-10))
        val out = PostBlankHost.resolve(stops)
        assertEquals(BlankScenario.TINY, out.scenario)
    }

    @Test
    fun `常规路线判 NORMAL`() {
        val stops = listOf(stop("甲", miles = 12.0), stop("乙", miles = 18.0))
        val out = PostBlankHost.resolve(stops)
        assertEquals(BlankScenario.NORMAL, out.scenario)
    }

    @Test
    fun `任何输入结果对象都非空`() {
        val out = PostBlankHost.resolve(emptyList())
        assertNotNull(out)
        assertNotNull(out.note)
    }

    @Test
    fun `单站总程兜底为零`() {
        val out = PostBlankHost.resolve(listOf(stop("孤驿", miles = 9.0)))
        assertEquals(0.0, out.totalMiles, 1e-9)
    }

    @Test
    fun `混合坐标按双有限计数`() {
        val stops = listOf(
            stop("甲", x = 1.0, y = 2.0, miles = 1.0),
            stop("乙", x = Double.NaN, y = 2.0, miles = 1.0),
            stop("丙", x = 3.0, y = Double.NaN, miles = 1.0)
        )
        val out = PostBlankHost.resolve(stops)
        assertEquals(1, out.finiteCoordCount)
    }

    @Test
    fun `零距序列有限里程计数等于站数`() {
        val stops = listOf(stop("甲", miles = 0.0), stop("乙", miles = 0.0))
        val out = PostBlankHost.resolve(stops)
        assertEquals(2, out.finiteMilesCount)
    }

    @Test
    fun `同一序列两次识别一致即幂等`() {
        val stops = listOf(stop("甲", miles = 12.0), stop("乙", miles = 18.0))
        val first = PostBlankHost.resolve(stops)
        val second = PostBlankHost.resolve(stops)
        assertEquals(first.scenario, second.scenario)
        assertEquals(first.totalMiles, second.totalMiles, 1e-9)
    }

    @Test
    fun `非有限里程不进求和只计反面`() {
        val stops = listOf(
            stop("甲", miles = 10.0),
            stop("乙", miles = Double.NaN),
            stop("丙", miles = Double.POSITIVE_INFINITY)
        )
        val out = PostBlankHost.resolve(stops)
        assertEquals(1, out.finiteMilesCount)
        assertEquals(10.0, out.totalMiles, 1e-9)
    }

    @Test
    fun `批量统计按场景计数`() {
        val outcomes = listOf(
            PostBlankHost.resolve(emptyList()),
            PostBlankHost.resolve(listOf(stop("孤驿"))),
            PostBlankHost.resolve(listOf(stop("甲", miles = 1.0), stop("乙", miles = 2.0)))
        )
        val stats = PostBlankStats.summarize(outcomes)
        assertEquals(3, stats.total)
        assertEquals(1, PostBlankStats.countOf(stats, BlankScenario.EMPTY))
        assertEquals(1, PostBlankStats.countOf(stats, BlankScenario.SINGLE))
        assertEquals(1, stats.normalCount)
    }

    @Test
    fun `含退化路线时标记 hasDegenerate`() {
        val outcomes = listOf(
            PostBlankHost.resolve(listOf(stop("甲", miles = 1.0), stop("乙", miles = 2.0))),
            PostBlankHost.resolve(emptyList())
        )
        val stats = PostBlankStats.summarize(outcomes)
        assertTrue(stats.hasDegenerate)
        assertEquals(1, stats.degenerateCount)
    }

    @Test
    fun `空批量统计不崩且比率为零`() {
        val stats = PostBlankStats.summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0.0, stats.avgFiniteCoordRatio, 1e-9)
        assertEquals(0.0, stats.avgFiniteMilesRatio, 1e-9)
    }

    @Test
    fun `阈值为五千与十的负九次方`() {
        val (many, tiny) = PostBlankHost.thresholds()
        assertEquals(5000, many)
        assertEquals(1e-9, tiny, 1e-12)
    }

    @Test
    fun `零距优先于极多站判定`() {
        val stops = (1..5000).map { stop("站$it", miles = 0.0) }
        val out = PostBlankHost.resolve(stops)
        assertEquals(BlankScenario.ZERO_DISTANCE, out.scenario)
    }

    @Test
    fun `inspect per stop statuses`() {
        val stops = listOf(
            stop("甲", x = Double.NaN, y = 0.0, miles = 1.0),
            stop("乙", x = 0.0, y = 0.0, miles = Double.NaN),
            // 笔误回正：stop 的首参 label 已按位置传入，重复再写 label = 会触发同一实参重复；按主源签名改为位置传参，未新增主源成员。
            stop("同名", miles = 1.0),
            stop("同名", miles = 2.0),
            stop("戊", miles = 3.0)
        )
        val inspection = PostBlankHost.inspect(stops)
        assertEquals(listOf("甲"), inspection.missingCoordLabels)
        assertEquals(listOf("乙"), inspection.missingMilesLabels)
        assertEquals(listOf("同名"), inspection.duplicateLabels)
        assertEquals(StopStatus.MISSING_COORD, inspection.statuses[0])
        assertEquals(StopStatus.MISSING_MILES, inspection.statuses[1])
        assertEquals(StopStatus.DUPLICATE_LABEL, inspection.statuses[2])
        assertEquals(StopStatus.VALID, inspection.statuses[4])
    }

    @Test
    fun `severity median finite helpers`() {
        assertEquals(Severity.NORMAL, PostBlankHost.severityOf(BlankScenario.NORMAL))
        assertEquals(3, PostBlankHost.severityOf(BlankScenario.EMPTY).level)

        val stops = listOf(stop("甲", miles = 1.0), stop("乙", miles = 2.0), stop("丙", miles = 3.0))
        assertEquals(2.0, PostBlankHost.medianMiles(stops), 1e-9)
        val even = listOf(stop("甲", miles = 1.0), stop("乙", miles = 4.0))
        assertEquals(2.5, PostBlankHost.medianMiles(even), 1e-9)
        assertEquals(listOf(1.0, 2.0, 3.0), PostBlankHost.finiteMiles(stops))
        assertEquals(3, PostBlankHost.finiteCoordCount(stops))
    }
}
