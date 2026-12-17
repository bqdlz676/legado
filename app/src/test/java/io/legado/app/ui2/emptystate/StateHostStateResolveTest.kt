package io.legado.app.ui2.emptystate

import io.legado.app.core.emptystate.EmptyState
import io.legado.app.core.emptystate.StateSignals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `StateHostState.resolve` 收口不变量纯 JVM 校验（不实例化 Compose）。
 *
 * 不变量回源 [StateHostState.resolve]：就绪态不挂兜底计划（fallbackPlan 为 null）；
 * 其余八态计划必非空，且动作组非空。本文件只验宿主态收口，不重测分类器分支与规划动作映射。
 *
 * 跨模块口径：app 模块实现依赖 :core，测试类路径可见 core 的分类器与信号；
 * [StateHostState] 本身为纯 Kotlin 数据与派生判断，无 Compose 实例化上下文，可在本地单测运行。
 */
class StateHostStateResolveTest {

    /** 与 [StateSignals] 缺省值逐字对齐。 */
    private fun signals(
        loading: Boolean = false,
        hasNetwork: Boolean = true,
        hasCache: Boolean = false,
        hasQuery: Boolean = false,
        hitCount: Int = 0,
        candidateCount: Int = 0,
        parsedYear: Boolean = true,
        frameDurationMs: Int = 0,
        permissionGranted: Boolean = true,
        hasContent: Boolean = false,
    ) = StateSignals(
        loading = loading,
        hasNetwork = hasNetwork,
        hasCache = hasCache,
        hasQuery = hasQuery,
        hitCount = hitCount,
        candidateCount = candidateCount,
        parsedYear = parsedYear,
        frameDurationMs = frameDurationMs,
        permissionGranted = permissionGranted,
        hasContent = hasContent,
    )

    @Test
    fun `就绪态解析不挂兜底计划`() {
        // 红点：就绪态仍挂计划，容器会在直出内容之外多画一块兜底键，本用例红。
        val host = StateHostState.resolve(signals(candidateCount = 1, hitCount = 3, hasContent = true))
        assertEquals(EmptyState.Ready, host.state)
        assertNull(host.fallbackPlan)
        assertTrue(host.showsContent)
        assertTrue(!host.showsBlock)
    }

    @Test
    fun `各非就绪态解析计划必非空`() {
        // 红点：任一非就绪态计划为 null 或动作组为空，兜底块退化成没有出路的空白屏，本用例红。
        val cases = listOf(
            EmptyState.PermissionDenied to signals(permissionGranted = false),
            EmptyState.NetworkDown to signals(hasNetwork = false),
            EmptyState.FrameDropped to signals(frameDurationMs = 60),
            EmptyState.DisambiguationFailed to signals(candidateCount = 2),
            EmptyState.Loading to signals(loading = true),
            EmptyState.YearMissing to signals(parsedYear = false),
            EmptyState.SearchNoResult to signals(hasQuery = true, hitCount = 0),
            EmptyState.NoData to signals(),
        )
        cases.forEach { (expectedState, signals) ->
            val host = StateHostState.resolve(signals)
            assertEquals(expectedState, host.state)
            assertNotNull(host.fallbackPlan)
            assertTrue(host.fallbackPlan!!.actions.isNotEmpty())
            assertTrue(host.showsBlock)
        }
    }
}
