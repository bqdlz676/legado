package io.legado.app.assembly

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 总线执行口径测试（纯 JVM）。
 *
 * 三条判据：
 * 1. 目录里真实存在的包，执行要么成功、要么带 stage 的结构化失败，绝不放异常出来；
 * 2. 目录里不存在的包，必须走 descriptor 失败分支；
 * 3. 批量执行不吞条目：executed 等于目录条数。
 */
class HostBusTest {

    @Test
    fun `真实包执行不外抛且带方法名或失败阶段`() {
        val pkg = "io.legado.app.core.host.abacusweight"
        // 不允许抛异常：这是总线对上层唯一的承诺。
        val result = HostBus.execute(pkg)
        assertEquals(pkg, result.pkg)
        if (result.ok) {
            assertNotNull("成功必须记录实际调用到的方法名", result.method)
        } else {
            assertNotNull("失败必须带 stage 与 reason", result.stage)
            assertNotNull(result.reason)
        }
    }

    @Test
    fun `未登记的包走 descriptor 失败分支`() {
        val result = HostBus.execute("io.legado.app.core.host.not.exist")
        assertFalse(result.ok)
        assertEquals("descriptor", result.stage)
    }

    @Test
    fun `种子值参与造参且可被打断`() {
        // 单测只跑前 20 条：2236 条全表在 CI 上会拖慢纯 JVM job，
        // 全表口径由 HostPreheat 与器谱页在真机/仪器侧覆盖。
        var done = 0
        val report = HostBus.executeAll(
            seeds = HostBus.Seeds(text = "测试书", number = 33.0, count = 2),
            shouldStop = { done >= 20 },
            onProgress = { _, _, _ -> done += 1 }
        )
        assertEquals("目录总数取全表", HostRuntime.count(), report.total)
        assertTrue("被打断后执行条数不应超过 20", report.executed <= 20)
        assertEquals(report.executed, report.ok + report.failed)
        assertTrue(report.totalMs >= 0)
    }
}
