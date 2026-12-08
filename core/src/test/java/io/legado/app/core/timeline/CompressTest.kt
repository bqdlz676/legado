package io.legado.app.core.timeline

import io.legado.app.core.timeline.compress.ClusterBudget
import io.legado.app.core.timeline.compress.Clusterizer
import io.legado.app.core.timeline.compress.CompressPoint
import io.legado.app.core.timeline.compress.CompressResult.Empty
import io.legado.app.core.timeline.compress.CompressResult.Invalid
import io.legado.app.core.timeline.compress.CompressResult.Success
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [Clusterizer] / [ClusterBudget] 密度压缩纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：空输入出空簇、单点自簇、间距门槛分簇、首尾强制保留、万众目强制
 * 保留、普通中间点丢弃、压缩率留痕、同 x 并列确定性、预算超限合并邻近簇、预算不超限原样、
 * 上限非法、重复 id 非法、负门槛非法。浮点比较带容差。
 */
class CompressTest {

    /** 夹具快捷构造点。 */
    private fun pt(id: String, x: Double, weight: Double = 1.0, headline: Boolean = false) =
        CompressPoint(id, x, weight, headline)

    @Test
    fun `空输入出空簇不崩溃`() {
        val result = Clusterizer.cluster(emptyList(), 4.0)
        assertEquals(true, result is Empty)
        assertTrue((result as Empty).reason.isNotBlank())
    }

    @Test
    fun `单点自成一簇且保留`() {
        val result = Clusterizer.cluster(listOf(pt("a", 0.0)), 4.0)
        val success = result as Success
        assertEquals(1, success.clusters.size)
        assertEquals(1, success.clusters[0].keptIds.size)
        assertEquals(1, success.report.inputCount)
    }

    @Test
    fun `间距低于门槛聚合高于门槛分簇`() {
        // 0→3 间距 3 ≤ 4 同簇；3→10 间距 7 > 4 另簇。
        val result = Clusterizer.cluster(listOf(pt("a", 0.0), pt("b", 3.0), pt("c", 10.0)), 4.0)
        val success = result as Success
        assertEquals(2, success.clusters.size)
        assertEquals(2, success.clusters[0].memberCount)
        assertEquals(1, success.clusters[1].memberCount)
    }

    @Test
    fun `簇保留首尾点`() {
        val result = Clusterizer.cluster(listOf(pt("a", 0.0), pt("b", 4.0), pt("c", 9.0)), 10.0)
        val cluster = (result as Success).clusters[0]
        assertEquals("a", cluster.firstId)
        assertEquals("c", cluster.lastId)
        assertTrue(cluster.keptIds.contains("a"))
        assertTrue(cluster.keptIds.contains("c"))
    }

    @Test
    fun `万众目中间点强制保留`() {
        val result = Clusterizer.cluster(
            listOf(pt("a", 0.0), pt("b", 4.0, headline = true), pt("c", 9.0)),
            10.0,
        )
        val cluster = (result as Success).clusters[0]
        assertTrue(cluster.keptIds.contains("b"))
        assertTrue(cluster.headlineIds.contains("b"))
    }

    @Test
    fun `普通中间点被丢弃且丢弃计数留痕`() {
        val result = Clusterizer.cluster(listOf(pt("a", 0.0), pt("b", 4.0), pt("c", 9.0)), 10.0)
        val report = (result as Success).report
        assertEquals(3, report.inputCount)
        assertEquals(2, report.keptCount)
        assertEquals(1, report.droppedCount)
    }

    @Test
    fun `压缩率等于丢弃占比且钳在零一之间`() {
        val result = Clusterizer.cluster(listOf(pt("a", 0.0), pt("b", 4.0), pt("c", 9.0)), 10.0)
        val report = (result as Success).report
        assertEquals(1.0 / 3.0, report.ratio, 1e-9)
        assertTrue(report.ratio in 0.0..1.0)
    }

    @Test
    fun `同x并列按id排序确定性一致`() {
        val input = listOf(pt("b", 0.0), pt("a", 0.0))
        val first = Clusterizer.cluster(input, 1.0) as Success
        val second = Clusterizer.cluster(input, 1.0) as Success
        assertEquals(first.clusters, second.clusters)
    }

    @Test
    fun `预算超限合并邻近簇直到上限内`() {
        val points = listOf(pt("a", 0.0), pt("b", 100.0), pt("c", 200.0))
        val base = Clusterizer.cluster(points, 10.0) as Success
        assertEquals(3, base.clusters.size)
        val capped = ClusterBudget.enforce(base.clusters, 2, points) as Success
        assertEquals(2, capped.report.clusterCount)
        val one = ClusterBudget.enforce(base.clusters, 1, points) as Success
        assertEquals(1, one.report.clusterCount)
        assertEquals(3, one.clusters[0].memberCount)
    }

    @Test
    fun `预算不超限原样保留簇数`() {
        val points = listOf(pt("a", 0.0), pt("b", 100.0))
        val base = Clusterizer.cluster(points, 10.0) as Success
        val kept = ClusterBudget.enforce(base.clusters, 5, points) as Success
        assertEquals(2, kept.clusters.size)
    }

    @Test
    fun `簇数上限非法判非法`() {
        val points = listOf(pt("a", 0.0))
        val base = Clusterizer.cluster(points, 1.0) as Success
        assertEquals(true, ClusterBudget.enforce(base.clusters, 0, points) is Invalid)
    }

    @Test
    fun `重复id判非法`() {
        val result = Clusterizer.cluster(listOf(pt("a", 0.0), pt("a", 5.0)), 1.0)
        assertEquals(true, result is Invalid)
        assertTrue((result as Invalid).badIds.contains("a"))
    }

    @Test
    fun `负间距门槛判非法`() {
        val result = Clusterizer.cluster(listOf(pt("a", 0.0)), -1.0)
        assertEquals(true, result is Invalid)
    }
}
