package io.legado.app.ui2.emptystate

import io.legado.app.core.emptystate.EmptyState
import io.legado.app.core.emptystate.StateSignals
import io.legado.app.core.emptystate.fallback.FallbackAction
import io.legado.app.core.emptystate.fallback.FallbackPlan
import io.legado.app.core.emptystate.text.StateCopy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 宿主态分发 / 兜底回调 / 动效规格纯 JVM 校验（不实例化 Compose，只用 org.junit）。
 * 断言回源生产件口径：就绪直出内容、其余八态挂兜底块、首选动作上抛、无计划不回调、
 * 动效降级归零、非法数值夹取。每条用例标注改坏哪条规则会让它红。
 */
class StateContainerTest {

    private fun host(state: EmptyState, plan: FallbackPlan? = null) = StateHostState(
        state = state,
        fallbackPlan = plan,
        copy = StateCopy("标题", "说明", "动作"),
    )

    private fun fallbackPlan() = FallbackPlan(
        actions = listOf(FallbackAction.GuidePermission),
        canRecoverInPlace = false,
    )

    @Test
    fun `就绪态分发到内容槽`() {
        // 红点：就绪仍挂兜底块，正文被空态盖住，本用例红。
        assertEquals(BlockKind.Content, dispatch(host(EmptyState.Ready)))
    }

    @Test
    fun `权限拒失败态分发到兜底块`() {
        assertEquals(BlockKind.Fallback, dispatch(host(EmptyState.PermissionDenied, fallbackPlan())))
    }

    @Test
    fun `无数据空态分发到兜底块`() {
        assertEquals(BlockKind.Fallback, dispatch(host(EmptyState.NoData)))
    }

    @Test
    fun `就绪宿主不挂兜底计划`() {
        assertNull(host(EmptyState.Ready).fallbackPlan)
    }

    @Test
    fun `失败宿主携带兜底计划`() {
        assertTrue(host(EmptyState.PermissionDenied, fallbackPlan()).fallbackPlan != null)
    }

    @Test
    fun `首选动作取动作组首项`() {
        assertEquals(FallbackAction.GuidePermission, host(EmptyState.PermissionDenied, fallbackPlan()).primaryAction)
    }

    @Test
    fun `无计划时首选动作为空`() {
        assertNull(host(EmptyState.Ready).primaryAction)
    }

    @Test
    fun `动效降级时位移与时长归零`() {
        // 红点：reduced 下仍保留上抬位移或淡入时长，本用例红。
        val spec = BlockMotionSpec.Default.normalized(reduced = true)
        assertEquals(0, spec.riseOffsetPx)
        assertEquals(0, spec.fadeDurationMs)
    }

    @Test
    fun `动效非法刚度阻尼夹到零`() {
        val spec = BlockMotionSpec(-10, -5, -2f, -0.3f).normalized(reduced = false)
        assertEquals(0, spec.riseOffsetPx)
        assertEquals(0f, spec.springStiffness, 0f)
        assertEquals(0f, spec.springDamping, 0f)
    }

    @Test
    fun `就绪信号解析出就绪宿主`() {
        // 红点：有正文却判成边界态，本用例红。
        val ready = StateSignals(
            loading = false,
            hasNetwork = true,
            hitCount = 5,
            candidateCount = 1,
            parsedYear = true,
            hasContent = true,
        )
        val resolved = StateHostState.resolve(ready)
        assertEquals(EmptyState.Ready, resolved.state)
        assertTrue(resolved.showsContent)
        assertNull(resolved.fallbackPlan)
    }

    @Test
    fun `断网信号解析出带计划的兜底宿主`() {
        val offline = StateSignals(hasNetwork = false)
        val resolved = StateHostState.resolve(offline)
        assertEquals(EmptyState.NetworkDown, resolved.state)
        assertFalse(resolved.showsContent)
        assertTrue(resolved.fallbackPlan!!.actions.isNotEmpty())
    }

    @Test
    fun `九态除就绪外全部归兜底分发`() {
        // 红点：任一非就绪态被分到内容槽，本用例红。
        EmptyState.values().forEach { state ->
            val kind = dispatch(host(state))
            if (state == EmptyState.Ready) {
                assertEquals(BlockKind.Content, kind)
            } else {
                assertEquals(BlockKind.Fallback, kind)
            }
        }
    }

    @Test
    fun `宿主文案标题非空`() {
        EmptyState.values().forEach { state ->
            assertTrue(state.name, host(state).copy.title.isNotBlank())
        }
    }
}
