package io.legado.app.core.host.lifecycle2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * lifecycle2 三包件（Stage2 / Guard2 / LifeStatsRecorder）纯 JVM 单测。
 *
 * 三线口径：正常走查（创建→启动→恢复→暂停→恢复）；边界（同阶往返、终态驻留）；
 * 非法（CREATED 直达 RESUMED、RESUMED 退回 CREATED、DESTROYED 后再迁移）。
 * 断言回源生产件 KDoc：非法迁移保持原阶标 rejected 不抛异常、DESTROYED 不可离开。
 */
class Lifecycle2Test {

    /** 正常：五阶合法走查逐阶通过，回执不拒。 */
    @Test
    fun `legal walk through created to resumed`() {
        val guard = Guard2()
        var stage = Stage2.CREATED
        val path = listOf(Stage2.STARTED, Stage2.RESUMED, Stage2.PAUSED, Stage2.RESUMED)
        for (next in path) {
            val result = guard.transition(stage, next)
            assertFalse(result.rejected)
            assertNull(result.reason)
            assertEquals(next, result.next)
            stage = result.next
        }
    }

    /** 正常：迁移表内的合法双向回退均可通过。 */
    @Test
    fun `table legal pairs are accepted`() {
        assertTrue(Stage2.legal(Stage2.CREATED, Stage2.STARTED))
        assertTrue(Stage2.legal(Stage2.STARTED, Stage2.CREATED))
        assertTrue(Stage2.legal(Stage2.PAUSED, Stage2.STARTED))
        assertTrue(Stage2.legal(Stage2.PAUSED, Stage2.RESUMED))
    }

    /** 非法：CREATED 直达 RESUMED 判拒，状态原样，不抛异常。 */
    @Test
    fun `created straight to resumed is rejected`() {
        val guard = Guard2()
        val result = guard.transition(Stage2.CREATED, Stage2.RESUMED)
        assertTrue(result.rejected)
        assertEquals(Stage2.CREATED, result.next)
        assertNotNull(result.reason)
    }

    /** 非法：RESUMED 退回 CREATED 不在迁移表内，判拒不动状态。 */
    @Test
    fun `resumed back to created is rejected`() {
        val guard = Guard2()
        val result = guard.transition(Stage2.RESUMED, Stage2.CREATED)
        assertTrue(result.rejected)
        assertEquals(Stage2.RESUMED, result.next)
    }

    /** 非法：DESTROYED 终态拦截全部后续事件，不可离开。 */
    @Test
    fun `destroyed terminal blocks every event`() {
        val guard = Guard2()
        val targets = listOf(
            Stage2.CREATED, Stage2.STARTED, Stage2.RESUMED,
            Stage2.PAUSED, Stage2.DESTROYED,
        )
        for (target in targets) {
            val result = guard.transition(Stage2.DESTROYED, target)
            assertTrue("终态 $target 必须拦截", result.rejected)
            assertEquals(Stage2.DESTROYED, result.next)
            assertNotNull(result.reason)
        }
    }

    /** 边界：同阶往返视为空迁移，判拒且状态不动。 */
    @Test
    fun `self transition is rejected`() {
        val guard = Guard2()
        val result = guard.transition(Stage2.STARTED, Stage2.STARTED)
        assertTrue(result.rejected)
        assertEquals(Stage2.STARTED, result.next)
        assertNotNull(result.reason)
    }

    /** 对账：合法迁移回执原因留空，被拒回执原因非空。 */
    @Test
    fun `reason filled only on rejection`() {
        val guard = Guard2()
        val ok = guard.transition(Stage2.CREATED, Stage2.STARTED)
        val bad = guard.transition(Stage2.CREATED, Stage2.PAUSED)
        assertFalse(ok.rejected)
        assertNull(ok.reason)
        assertTrue(bad.rejected)
        assertNotNull(bad.reason)
    }

    /** 边界：非法迁移幂等，两次判定回执一致。 */
    @Test
    fun `rejected transition is idempotent`() {
        val guard = Guard2()
        val first = guard.transition(Stage2.CREATED, Stage2.RESUMED)
        val second = guard.transition(Stage2.CREATED, Stage2.RESUMED)
        assertEquals(first, second)
        assertTrue(first.rejected)
        assertEquals(Stage2.CREATED, first.next)
    }

    /** 正常：迁移表每个非终态阶都至少有一条合法出路。 */
    @Test
    fun `every non terminal stage has allowed exit`() {
        for (stage in Stage2.values()) {
            if (stage == Stage2.DESTROYED) {
                assertTrue(Stage2.allowed(stage).isEmpty())
            } else {
                assertTrue(Stage2.allowed(stage).isNotEmpty())
            }
        }
    }

    /** 对账：统计器登记迁移总量与被拒支路。 */
    @Test
    fun `stats recorder counts transitions and rejections`() {
        val recorder = LifeStatsRecorder()
        recorder.recordTransition(accepted = true, Stage2.CREATED, Stage2.STARTED)
        recorder.recordTransition(accepted = true, Stage2.STARTED, Stage2.RESUMED)
        recorder.recordTransition(accepted = false, Stage2.CREATED, Stage2.RESUMED)
        val stats = recorder.snapshot()
        assertEquals(3L, stats.transitions)
        assertEquals(1L, stats.rejected)
    }

    /** 对账：停留计数按落入阶累计；被拒停留在原阶。 */
    @Test
    fun `dwell counts per entered stage`() {
        val recorder = LifeStatsRecorder()
        recorder.recordTransition(accepted = true, Stage2.CREATED, Stage2.STARTED)
        recorder.recordTransition(accepted = true, Stage2.STARTED, Stage2.PAUSED)
        recorder.recordTransition(accepted = false, Stage2.PAUSED, Stage2.RESUMED)
        val stats = recorder.snapshot()
        assertEquals(1L, stats.dwellByStage[Stage2.STARTED])
        // 被拒迁移停留计入 from（LifeStats.kt L34/L40）：PAUSED 合法进入 1 次 + 被拒离开 1 次，共 2。
        assertEquals(2L, stats.dwellByStage[Stage2.PAUSED])
        assertEquals(null, stats.dwellByStage[Stage2.RESUMED])
    }

    /** 对账：Empty 基线归零、停留表为空，与实测快照不是同一对象。 */
    @Test
    fun `empty stats baseline is zero and distinct`() {
        val recorder = LifeStatsRecorder()
        recorder.recordTransition(accepted = true, Stage2.CREATED, Stage2.STARTED)
        val stats = recorder.snapshot()
        assertFalse(LifeStats.Empty === stats)
        assertEquals(0L, LifeStats.Empty.transitions)
        assertEquals(0L, LifeStats.Empty.rejected)
        assertTrue(LifeStats.Empty.dwellByStage.isEmpty())
    }

    /** 正常：守卫实例无状态，两次新建实例判定口径一致。 */
    @Test
    fun `guard instances agree without shared state`() {
        val first = Guard2()
        val second = Guard2()
        assertEquals(
            first.transition(Stage2.PAUSED, Stage2.DESTROYED).rejected,
            second.transition(Stage2.PAUSED, Stage2.DESTROYED).rejected,
        )
        assertFalse(second.transition(Stage2.PAUSED, Stage2.DESTROYED).rejected)
    }
}
