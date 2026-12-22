package io.legado.app.core.component

import io.legado.app.core.component.ComponentInteractionContract.ComponentInteractionState
import io.legado.app.core.component.ComponentInteractionContract.InteractionInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * U1 组件交互契约单测（纯 JVM，只用 org.junit + java.*，不引 Compose / Android 类型）。
 *
 * 对账口径：归并优先级 禁用 > 离线 > 空 > 加载 > 选中 > 点击 > 悬浮 > 默认；事件许可
 * 逐态对照 app 侧 `ComponentVisualState.eventsAllowed`（源头
 * `app/src/main/java/io/legado/app/ui/components/contract/ComponentSystemContract.kt:27-49`）：
 * DEFAULT / HOVERED / PRESSED / SELECTED / EMPTY 放行；DISABLED / LOADING / OFFLINE 禁行。
 * 断言全部针对真实状态值与许可布尔，不写恒真断言。
 */
class ComponentInteractionContractTest {

    // ── 一、优先级争用：八档归并 ──────────────────────────────────────────

    @Test
    fun `全部标志同时为真 归并为禁用态`() {
        val input = InteractionInput(
            hovered = true,
            pressed = true,
            disabled = true,
            loading = true,
            empty = true,
            offline = true,
            selected = true,
        )

        assertEquals(ComponentInteractionState.DISABLED, ComponentInteractionContract.resolve(input))
    }

    @Test
    fun `离线优先于空数据 空数据优先于加载 加载优先于选中与按下`() {
        assertEquals(
            ComponentInteractionState.OFFLINE,
            ComponentInteractionContract.resolve(
                InteractionInput(offline = true, empty = true, loading = true, selected = true, pressed = true),
            ),
        )
        assertEquals(
            ComponentInteractionState.ERROR,
            ComponentInteractionContract.resolve(
                InteractionInput(error = true, empty = true, loading = true, selected = true, pressed = true),
            ),
        )
        assertEquals(
            ComponentInteractionState.EMPTY,
            ComponentInteractionContract.resolve(
                InteractionInput(empty = true, loading = true, selected = true, pressed = true),
            ),
        )
        assertEquals(
            ComponentInteractionState.LOADING,
            ComponentInteractionContract.resolve(
                InteractionInput(loading = true, selected = true, pressed = true),
            ),
        )
    }

    // ── 一·补、相邻两档争用隔离补锁（两字段同真，逐对锁住优先级胜负）─────────

    @Test
    fun `禁用优先于离线 两标志同真归并禁用态`() {
        assertEquals(
            ComponentInteractionState.DISABLED,
            ComponentInteractionContract.resolve(InteractionInput(disabled = true, offline = true)),
        )
    }

    @Test
    fun `离线优先于空数据 两标志同真归并离线态`() {
        assertEquals(
            ComponentInteractionState.OFFLINE,
            ComponentInteractionContract.resolve(InteractionInput(offline = true, empty = true)),
        )
    }

    @Test
    fun `空数据优先于加载 两标志同真归并空数据态`() {
        assertEquals(
            ComponentInteractionState.EMPTY,
            ComponentInteractionContract.resolve(InteractionInput(empty = true, loading = true)),
        )
    }

    @Test
    fun `加载优先于选中 两标志同真归并加载态`() {
        assertEquals(
            ComponentInteractionState.LOADING,
            ComponentInteractionContract.resolve(InteractionInput(loading = true, selected = true)),
        )
    }

    @Test
    fun `选中优先于按下 按下优先于悬浮`() {
        assertEquals(
            ComponentInteractionState.SELECTED,
            ComponentInteractionContract.resolve(InteractionInput(selected = true, pressed = true)),
        )
        assertEquals(
            ComponentInteractionState.PRESSED,
            ComponentInteractionContract.resolve(InteractionInput(pressed = true, hovered = true)),
        )
    }

    @Test
    fun `选中单独为真 归并为选中态`() {
        assertEquals(
            ComponentInteractionState.SELECTED,
            ComponentInteractionContract.resolve(InteractionInput(selected = true)),
        )
    }

    @Test
    fun `悬浮单独为真 归并为悬停态`() {
        assertEquals(
            ComponentInteractionState.HOVERED,
            ComponentInteractionContract.resolve(InteractionInput(hovered = true)),
        )
    }

    @Test
    fun `全部标志为假 归并为默认态`() {
        assertEquals(
            ComponentInteractionState.DEFAULT,
            ComponentInteractionContract.resolve(InteractionInput()),
        )
    }

    // ── 二、事件许可：逐态对照 app 侧取值 ────────────────────────────────

    @Test
    fun `可交互三态与选中态与空数据放行事件`() {
        assertTrue(ComponentInteractionContract.eventsAllowed(ComponentInteractionState.DEFAULT))
        assertTrue(ComponentInteractionContract.eventsAllowed(ComponentInteractionState.HOVERED))
        assertTrue(ComponentInteractionContract.eventsAllowed(ComponentInteractionState.PRESSED))
        assertTrue(ComponentInteractionContract.eventsAllowed(ComponentInteractionState.SELECTED))
        assertTrue(ComponentInteractionContract.eventsAllowed(ComponentInteractionState.EMPTY))
    }

    @Test
    fun `禁用 加载 离线三态禁止事件`() {
        assertFalse(ComponentInteractionContract.eventsAllowed(ComponentInteractionState.DISABLED))
        assertFalse(ComponentInteractionContract.eventsAllowed(ComponentInteractionState.LOADING))
        assertFalse(ComponentInteractionContract.eventsAllowed(ComponentInteractionState.OFFLINE))
    }

    @Test
    fun `离线优先于错误 错误优先于空数据`() {
        assertEquals(
            ComponentInteractionState.OFFLINE,
            ComponentInteractionContract.resolve(InteractionInput(offline = true, error = true)),
        )
        assertEquals(
            ComponentInteractionState.ERROR,
            ComponentInteractionContract.resolve(InteractionInput(error = true, empty = true)),
        )
    }

    @Test
    fun `错误态禁止事件`() {
        assertFalse(ComponentInteractionContract.eventsAllowed(ComponentInteractionState.ERROR))
    }

    // ── 三、预设快照：与 app 侧 companion 预设逐条对应 ──────────────────────

    @Test
    fun `五个预设快照解析态与许可口径正确`() {
        assertEquals(ComponentInteractionState.DEFAULT, ComponentInteractionContract.resolve(InteractionInput.Default))
        assertTrue(ComponentInteractionContract.eventsAllowed(ComponentInteractionContract.resolve(InteractionInput.Default)))

        assertEquals(ComponentInteractionState.DISABLED, ComponentInteractionContract.resolve(InteractionInput.Disabled))
        assertFalse(ComponentInteractionContract.eventsAllowed(ComponentInteractionContract.resolve(InteractionInput.Disabled)))

        assertEquals(ComponentInteractionState.LOADING, ComponentInteractionContract.resolve(InteractionInput.Loading))
        assertFalse(ComponentInteractionContract.eventsAllowed(ComponentInteractionContract.resolve(InteractionInput.Loading)))

        assertEquals(ComponentInteractionState.EMPTY, ComponentInteractionContract.resolve(InteractionInput.Empty))
        assertTrue(ComponentInteractionContract.eventsAllowed(ComponentInteractionContract.resolve(InteractionInput.Empty)))

        assertEquals(ComponentInteractionState.OFFLINE, ComponentInteractionContract.resolve(InteractionInput.Offline))
        assertFalse(ComponentInteractionContract.eventsAllowed(ComponentInteractionContract.resolve(InteractionInput.Offline)))

        assertEquals(ComponentInteractionState.ERROR, ComponentInteractionContract.resolve(InteractionInput.Error))
        assertFalse(ComponentInteractionContract.eventsAllowed(ComponentInteractionContract.resolve(InteractionInput.Error)))
    }
}
