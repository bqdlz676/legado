package io.legado.app.core.a2.port2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * port2 三件（Mapping / Bind / PortStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：源端口可一对多，目标端口被异源占用标 conflict 保留先登记；
 * 重复绑标 dup 留先绑，释放未绑标 notFound 不抛异常；画像收口映射/conflict/dup/notFound
 * 计数与每源平均目标数。每条用例标注「改坏哪条规则会让它红」。
 */
class Port2Test {

    /** 正常：一对一登记写入，前向与反向表都可回查。 */
    @Test
    fun oneToOneRegisterAccepted() {
        val mapping = Mapping()
        val result = mapping.register(1, 10)
        assertTrue(result.accepted)
        assertFalse(result.conflict)
        assertEquals(listOf(10), mapping.targetsOf(1))
        assertEquals(1, mapping.sourceOf(10))
        assertEquals(1, mapping.size)
    }

    /** 正常：同一源端口一对多，第二个目标照常写入。 */
    @Test
    fun oneSourceManyTargetsAccepted() {
        val mapping = Mapping()
        mapping.register(1, 10)
        val second = mapping.register(1, 11)
        assertTrue(second.accepted)
        assertFalse(second.conflict)
        assertEquals(listOf(10, 11), mapping.targetsOf(1))
        assertEquals(2, mapping.size)
    }

    /** 冲突：目标已被异源占用，标 conflict，先登记的归属不被覆盖。 */
    @Test
    fun claimedTargetMarksConflictKeepsFirst() {
        val mapping = Mapping()
        mapping.register(1, 10)
        val result = mapping.register(2, 10)
        assertTrue(result.conflict)
        assertFalse(result.accepted)
        assertEquals(1, mapping.sourceOf(10))
        assertEquals(emptyList<Int>(), mapping.targetsOf(2))
    }

    /** 边界：同一条 (源, 目标) 重复登记不算冲突，回执未写入且不重复入账。 */
    @Test
    fun duplicatePairIsNotConflict() {
        val mapping = Mapping()
        mapping.register(1, 10)
        val again = mapping.register(1, 10)
        assertFalse(again.conflict)
        assertFalse(again.accepted)
        assertEquals(1, mapping.size)
    }

    /** 反例：冲突登记不得改写先登记者的目标清单。 */
    @Test
    fun conflictDoesNotOverwriteExistingTargets() {
        val mapping = Mapping()
        mapping.register(1, 10)
        mapping.register(2, 10)
        assertEquals(listOf(10), mapping.targetsOf(1))
        assertFalse(mapping.targetsOf(2).contains(10))
    }

    /** 正常：新键位绑定成功。 */
    @Test
    fun freshBindAccepted() {
        val binder = Binder()
        val result = binder.bind(1, 100)
        assertTrue(result.bound)
        assertFalse(result.dup)
        assertEquals(100, binder.targetOf(1))
        assertEquals(1, binder.size)
    }

    /** 重复绑：键位已占用标 dup，旧目标原样保留。 */
    @Test
    fun duplicateBindMarksDupKeepsOldTarget() {
        val binder = Binder()
        binder.bind(1, 100)
        val again = binder.bind(1, 200)
        assertFalse(again.bound)
        assertTrue(again.dup)
        assertEquals(100, binder.targetOf(1))
    }

    /** 正常：释放已绑键位成功。 */
    @Test
    fun releaseBoundKeySucceeds() {
        val binder = Binder()
        binder.bind(1, 100)
        val result = binder.release(1)
        assertTrue(result.released)
        assertFalse(result.notFound)
        assertNull(binder.targetOf(1))
    }

    /** 非法边界：释放未绑键位标 notFound，不抛异常。 */
    @Test
    fun releaseUnboundKeyIsNotFoundWithoutThrow() {
        val binder = Binder()
        val result = binder.release(99)
        assertFalse(result.released)
        assertTrue(result.notFound)
    }

    /** 边界：重复释放，第二次仍标 notFound，释放路径幂等。 */
    @Test
    fun secondReleaseIsNotFound() {
        val binder = Binder()
        binder.bind(1, 100)
        binder.release(1)
        val second = binder.release(1)
        assertTrue(second.notFound)
        assertFalse(second.released)
    }

    /** 正常：画像收口映射/conflict/dup/notFound 四路分账。 */
    @Test
    fun statsAggregateFourCounters() {
        val mapping = Mapping()
        val recorder = PortStatsRecorder()
        recorder.record(mapping.register(1, 10), source = 1)
        recorder.record(mapping.register(1, 11), source = 1)
        recorder.record(mapping.register(2, 10), source = 2)

        val binder = Binder()
        recorder.record(binder.bind(1, 100))
        recorder.record(binder.bind(1, 200))
        recorder.record(binder.release(99))

        val stats = recorder.snapshot()
        assertEquals(2, stats.mappings)
        assertEquals(1, stats.conflicts)
        assertEquals(1, stats.dups)
        assertEquals(1, stats.notFound)
    }

    /** 正常：平均映射数按已写入的源端口摊算，一对多源计入多目标。 */
    @Test
    fun averageTargetsPerSourceAveragesAcceptedSources() {
        val mapping = Mapping()
        val recorder = PortStatsRecorder()
        recorder.record(mapping.register(1, 10), source = 1)
        recorder.record(mapping.register(1, 11), source = 1)
        recorder.record(mapping.register(2, 20), source = 2)
        val stats = recorder.snapshot()
        assertEquals(1.5, stats.averageTargetsPerSource, 1e-9)
    }

    /** 边界：空清单画像归零，平均映射数不除零。 */
    @Test
    fun emptyStatsBaselineIsAllZero() {
        val stats = PortStatsRecorder().snapshot()
        assertEquals(PortStats.Empty, stats)
        assertEquals(0.0, stats.averageTargetsPerSource, 1e-9)
    }
}
