package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ButtonPort] 契约语义单测（FU-201，纯 JVM，零 Android / ui 依赖）。
 *
 * 本测试钉端口 KDoc 契约与 [FakeButtonPort] 的快照 / 动作留痕语义；生产桥接实现见
 * app 侧 `ButtonPortAdapter`，不在本件覆盖。每条断言可失败：不断言恒真、不只断非空。
 *
 * 断言分组：① 单位 / 顺序（参数位序、可空类型、动作发生序）；② 三态快照语义；
 * ③ 动作登记与拒收；④ 可换性与只读留痕。
 */
class ButtonPortTest {

    /** 装配一个初始为「可用、未按压、无错误」的内存假件。 */
    private fun port(
        enabled: Boolean = true,
        pressed: Boolean = false,
        error: String? = null,
    ) = FakeButtonPort(ButtonState(enabled = enabled, pressed = pressed, error = error))

    // ============================== ① 单位 / 顺序 ==============================

    @Test
    fun `state constructor order is enabled pressed error`() {
        // 参数位序硬闸：第一 enabled、第二 pressed、第三 error；换位会导致回读错位。
        val state = ButtonState(enabled = false, pressed = true, error = "加载失败")
        assertFalse(state.enabled)
        assertTrue(state.pressed)
        assertEquals("加载失败", state.error)
    }

    @Test
    fun `error field is nullable String accepting null and message`() {
        // 单位 / 类型口径：error 为可空 String；null 与非空串两种取值都按原样回读。
        val noError = ButtonState(enabled = true, pressed = false, error = null)
        val withError = ButtonState(enabled = true, pressed = false, error = "重试中")
        assertNull(noError.error)
        assertEquals("重试中", withError.error)
    }

    @Test
    fun `dispatch records actions in occurrence order`() {
        // 顺序断言：动作按发生序留痕，先登记者排在前。
        val subject = port()
        subject.dispatch(ButtonAction.Tap("确认"))
        subject.dispatch(ButtonAction.Tap("重试"))
        val recorded = subject.recordedActions()
        assertEquals(2, recorded.size)
        assertEquals("确认", (recorded[0] as ButtonAction.Tap).tag)
        assertEquals("重试", (recorded[1] as ButtonAction.Tap).tag)
    }

    // ============================== ② 三态快照语义 ==============================

    @Test
    fun `snapshot replays initial state fields`() {
        val subject = port(enabled = false, pressed = true, error = "离线")
        val state = subject.snapshot()
        assertFalse(state.enabled)
        assertTrue(state.pressed)
        assertEquals("离线", state.error)
    }

    @Test
    fun `setSnapshot replaces whole state without mutating old fields`() {
        val subject = port()
        subject.setSnapshot(ButtonState(enabled = false, pressed = false, error = null))
        assertFalse(subject.snapshot().enabled)
        assertNull(subject.snapshot().error)
    }

    @Test
    fun `pressed flag is independent from enabled`() {
        // pressed 只供按压反馈，不反推可用态；禁用态下 pressed 仍可被快照表达。
        val subject = port(enabled = false, pressed = true)
        assertFalse(subject.snapshot().enabled)
        assertTrue(subject.snapshot().pressed)
    }

    @Test
    fun `error state does not merge into disabled flag`() {
        // 错误态与禁用态并列：有错但 enabled 仍为 true，端口不替调用方合并闸位。
        val subject = port(enabled = true, error = "出错待恢复")
        assertTrue(subject.snapshot().enabled)
        assertEquals("出错待恢复", subject.snapshot().error)
    }

    // ============================== ③ 动作登记与拒收 ==============================

    @Test
    fun `tap action tag is forwarded verbatim`() {
        val subject = port()
        subject.dispatch(ButtonAction.Tap("进详情"))
        val tap = subject.recordedActions().first() as ButtonAction.Tap
        assertEquals("进详情", tap.tag)
    }

    @Test
    fun `blank tag tap is rejected and traced with placeholder`() {
        // 坏入参：空白 tag 拒收，以占位项留痕，不进业务动作队列。
        val subject = port()
        subject.dispatch(ButtonAction.Tap("   "))
        val recorded = subject.recordedActions()
        assertEquals(1, recorded.size)
        assertEquals("<rejected-blank-tag>", (recorded.first() as ButtonAction.Tap).tag)
    }

    @Test
    fun `empty string tag also falls into rejection branch`() {
        val subject = port()
        subject.dispatch(ButtonAction.Tap(""))
        assertEquals("<rejected-blank-tag>",
            (subject.recordedActions().first() as ButtonAction.Tap).tag)
    }

    @Test
    fun `recorded count equals dispatch call count`() {
        val subject = port()
        subject.dispatch(ButtonAction.Tap("a"))
        subject.dispatch(ButtonAction.Tap("b"))
        subject.dispatch(ButtonAction.Tap("c"))
        assertEquals(3, subject.recordedActions().size)
    }

    @Test
    fun `action sealed set holds only Tap branch`() {
        // 封闭集合：端口侧动作仅 Tap 一支；登记项运行时类型必须是 ButtonAction.Tap。
        val subject = port()
        subject.dispatch(ButtonAction.Tap("单点"))
        assertTrue(subject.recordedActions().first() is ButtonAction.Tap)
    }

    // ============================== ④ 可换性与只读留痕 ==============================

    @Test
    fun `port is swappable through interface type`() {
        // 可换性：以接口类型持有假件并调用，不抛异常、不依赖具体实现。
        val subject: ButtonPort = port(enabled = false)
        assertEquals(false, subject.snapshot().enabled)
    }

    @Test
    fun `recorded actions list is a read-only copy`() {
        // 留痕快照只读：先取列表引用，后续 dispatch 不回灌已返回的副本。
        val subject = port()
        subject.dispatch(ButtonAction.Tap("first"))
        val snapshot = subject.recordedActions()
        subject.dispatch(ButtonAction.Tap("second"))
        assertEquals(1, snapshot.size)
        assertEquals(2, subject.recordedActions().size)
    }

    @Test
    fun `disabled snapshot stays disabled after dispatch`() {
        // 端口不就地改写状态：一次点击动作不把禁用态翻回可用。
        val subject = port(enabled = false)
        subject.dispatch(ButtonAction.Tap("无效点击"))
        assertFalse(subject.snapshot().enabled)
    }
}
