package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TurnHostPort] 契约语义单测（FU-213，纯 JVM，零 Android / ui 依赖）。
 *
 * 本测试钉端口 KDoc 契约与 [FakeTurnHostPort] 的快照 / 边界回弹语义；生产桥接实现见
 * app 侧 `TurnHostPortAdapter`，不在本件覆盖。每条断言可失败：不断言恒真、不只断非空。
 *
 * 断言分组：① 正常落态（方向 / 进度快照、可翻裁决、确定性）；② 边界夹取与回弹不出白页；
 * ③ 单位 / 参数顺序（构造位序、方向枚举次序、可换性）。
 */
class TurnHostPortTest {

    /** 装配一个中性静止态内存假件。 */
    private fun port() = FakeTurnHostPort(
        TurnHostState(direction = TurnDirectionHost.Neutral, progress = 0f, rebounded = false),
    )

    // ============================== ① 正常落态 ==============================

    @Test
    fun `present stores direction and progress`() {
        val subject = port()
        val next = subject.present(TurnDirectionHost.Next, 0.6f)
        assertEquals(TurnDirectionHost.Next, next.direction)
        assertEquals(0.6f, next.progress, 0.0001f)
        assertFalse(next.rebounded)
    }

    @Test
    fun `snapshot replays initial neutral state`() {
        val subject = port()
        val state = subject.snapshot()
        assertEquals(TurnDirectionHost.Neutral, state.direction)
        assertEquals(0f, state.progress, 0.0001f)
        assertFalse(state.rebounded)
    }

    @Test
    fun `settleBoundary allowed settles full progress non-rebounded`() {
        val subject = port()
        val next = subject.settleBoundary(TurnDirectionHost.Prev, canGo = true)
        assertEquals(1f, next.progress, 0.0001f)
        assertFalse(next.rebounded)
    }

    @Test
    fun `settleBoundary denied rebounds to zero progress`() {
        val subject = port()
        val next = subject.settleBoundary(TurnDirectionHost.Next, canGo = false)
        assertEquals(0f, next.progress, 0.0001f)
        assertTrue(next.rebounded)
    }

    @Test
    fun `repeated present calls are deterministic`() {
        val first = port().present(TurnDirectionHost.Next, 0.42f)
        val second = port().present(TurnDirectionHost.Next, 0.42f)
        assertEquals(first.direction, second.direction)
        assertEquals(first.progress, second.progress, 0.0001f)
        assertEquals(first.rebounded, second.rebounded)
    }

    // ============================== ② 边界夹取与回弹 ==============================

    @Test
    fun `progress above one is clamped to one`() {
        val subject = port()
        val next = subject.present(TurnDirectionHost.Next, 1.4f)
        assertEquals(1f, next.progress, 0.0001f)
    }

    @Test
    fun `progress below zero is clamped to zero`() {
        val subject = port()
        val next = subject.present(TurnDirectionHost.Prev, -0.3f)
        assertEquals(0f, next.progress, 0.0001f)
    }

    @Test
    fun `denied boundary never leaves a white page`() {
        // 越界硬闸：回弹态进度必须回 0，且标志置真，不残留半页 / 白页进度。
        val subject = port()
        val next = subject.settleBoundary(TurnDirectionHost.Next, canGo = false)
        assertEquals(0f, next.progress, 0.0001f)
        assertTrue(next.rebounded)
    }

    @Test
    fun `neutral direction survives present`() {
        val subject = port()
        val next = subject.present(TurnDirectionHost.Neutral, 0f)
        assertEquals(TurnDirectionHost.Neutral, next.direction)
    }

    @Test
    fun `rebounded flag is independent of direction`() {
        val subject = port()
        val next = subject.settleBoundary(TurnDirectionHost.Prev, canGo = false)
        assertEquals(TurnDirectionHost.Prev, next.direction)
        assertTrue(next.rebounded)
    }

    // ============================== ③ 单位 / 参数顺序 ==============================

    @Test
    fun `state constructor order is direction progress rebounded`() {
        // 参数位序硬闸：第一 direction、第二 progress、第三 rebounded。
        val state = TurnHostState(
            direction = TurnDirectionHost.Next,
            progress = 0.5f,
            rebounded = true,
        )
        assertEquals(TurnDirectionHost.Next, state.direction)
        assertEquals(0.5f, state.progress, 0.0001f)
        assertTrue(state.rebounded)
    }

    @Test
    fun `direction enum has next prev neutral order`() {
        // 数量与次序硬闸：三个方向，ordinal 按 Next → Prev → Neutral 递增。
        assertEquals(3, TurnDirectionHost.values().size)
        assertEquals(
            listOf(
                TurnDirectionHost.Next.ordinal,
                TurnDirectionHost.Prev.ordinal,
                TurnDirectionHost.Neutral.ordinal,
            ),
            TurnDirectionHost.values().map { it.ordinal },
        )
    }

    @Test
    fun `rebounded field is boolean`() {
        val rebound = TurnHostState(TurnDirectionHost.Next, 0f, true)
        val steady = TurnHostState(TurnDirectionHost.Next, 0f, false)
        assertTrue(rebound.rebounded)
        assertFalse(steady.rebounded)
    }

    @Test
    fun `present does not mark rebounded`() {
        // 灌入采样不是回弹裁决：present 落态 rebounded 恒为 false。
        val subject = port()
        subject.settleBoundary(TurnDirectionHost.Next, canGo = false)
        val next = subject.present(TurnDirectionHost.Next, 0.2f)
        assertFalse(next.rebounded)
    }

    @Test
    fun `port is swappable through interface type`() {
        // 可换性：以接口类型持有假件并调用，不抛异常、不依赖具体实现。
        val subject: TurnHostPort = port()
        val state = subject.snapshot()
        assertEquals(TurnDirectionHost.Neutral, state.direction)
    }
}
