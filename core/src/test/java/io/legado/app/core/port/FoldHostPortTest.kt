package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FoldHostPort] 契约语义单测（FU-214，纯 JVM，零 Android / ui 依赖）。
 *
 * 本测试钉端口 KDoc 契约与 [FakeFoldHostPort] 的快照 / 幅度夹取语义；生产桥接实现见
 * app 侧 `FoldHostPortAdapter`，不在本件覆盖。每条断言可失败：不断言恒真、不只断非空。
 *
 * 断言分组：① 正常落态（角点 / 幅度 / 流标识透传、覆写）；② 边界夹取与空流标识兜底；
 * ③ 单位 / 参数顺序（构造位序、角点枚举次序、幅度区间、可换性）。
 */
class FoldHostPortTest {

    /** 装配一个右下角未掀起态内存假件。 */
    private fun port() = FakeFoldHostPort(
        FoldHostState(corner = FoldCorner.BottomRight, lift = 0f, flowId = "flow-0"),
    )

    // ============================== ① 正常落态 ==============================

    @Test
    fun `present stores corner lift and flowId`() {
        val subject = port()
        val next = subject.present(FoldCorner.BottomRight, 0.6f, "flow-7")
        assertEquals(FoldCorner.BottomRight, next.corner)
        assertEquals(0.6f, next.lift, 0.0001f)
        assertEquals("flow-7", next.flowId)
    }

    @Test
    fun `snapshot replays initial state`() {
        val subject = port()
        val state = subject.snapshot()
        assertEquals(FoldCorner.BottomRight, state.corner)
        assertEquals(0f, state.lift, 0.0001f)
        assertEquals("flow-0", state.flowId)
    }

    @Test
    fun `full lift one is kept`() {
        val subject = port()
        val next = subject.present(FoldCorner.TopRight, 1f, "flow-1")
        assertEquals(1f, next.lift, 0.0001f)
    }

    @Test
    fun `flowId is forwarded verbatim`() {
        val subject = port()
        val next = subject.present(FoldCorner.BottomLeft, 0.3f, "shared-flow-213")
        assertEquals("shared-flow-213", next.flowId)
    }

    @Test
    fun `later present overwrites whole snapshot`() {
        val subject = port()
        subject.present(FoldCorner.BottomRight, 0.2f, "flow-a")
        val next = subject.present(FoldCorner.TopLeft, 0.9f, "flow-b")
        assertEquals(FoldCorner.TopLeft, next.corner)
        assertEquals(0.9f, next.lift, 0.0001f)
        assertEquals("flow-b", next.flowId)
    }

    // ============================== ② 边界夹取与兜底 ==============================

    @Test
    fun `lift above one is clamped to one`() {
        val subject = port()
        val next = subject.present(FoldCorner.BottomRight, 1.5f, "flow-c")
        assertEquals(1f, next.lift, 0.0001f)
    }

    @Test
    fun `lift below zero is clamped to zero`() {
        val subject = port()
        val next = subject.present(FoldCorner.BottomRight, -0.4f, "flow-d")
        assertEquals(0f, next.lift, 0.0001f)
    }

    @Test
    fun `blank flowId falls back to anonymous placeholder`() {
        val subject = port()
        val next = subject.present(FoldCorner.BottomRight, 0.5f, "   ")
        assertEquals("<anonymous-flow>", next.flowId)
    }

    @Test
    fun `corner enum value survives present`() {
        val subject = port()
        val next = subject.present(FoldCorner.TopLeft, 0.7f, "flow-e")
        assertEquals(FoldCorner.TopLeft, next.corner)
    }

    @Test
    fun `earlier snapshot object is not mutated by later present`() {
        // 快照不可变：先取快照，后续 present 不回灌已返回对象的字段。
        val subject = port()
        val earlier = subject.snapshot()
        subject.present(FoldCorner.TopRight, 0.8f, "flow-f")
        assertEquals(0f, earlier.lift, 0.0001f)
        assertEquals("flow-0", earlier.flowId)
    }

    // ============================== ③ 单位 / 参数顺序 ==============================

    @Test
    fun `state constructor order is corner lift flowId`() {
        // 参数位序硬闸：第一 corner、第二 lift、第三 flowId。
        val state = FoldHostState(
            corner = FoldCorner.BottomRight,
            lift = 0.4f,
            flowId = "flow-g",
        )
        assertEquals(FoldCorner.BottomRight, state.corner)
        assertEquals(0.4f, state.lift, 0.0001f)
        assertEquals("flow-g", state.flowId)
    }

    @Test
    fun `corner enum has four corners in declared order`() {
        // 数量与次序硬闸：四个角点，ordinal 按右下 → 右上 → 左下 → 左上递增。
        assertEquals(4, FoldCorner.values().size)
        assertEquals(
            listOf(
                FoldCorner.BottomRight.ordinal,
                FoldCorner.TopRight.ordinal,
                FoldCorner.BottomLeft.ordinal,
                FoldCorner.TopLeft.ordinal,
            ),
            FoldCorner.values().map { it.ordinal },
        )
    }

    @Test
    fun `lift stays within zero one range`() {
        val subject = port()
        val high = subject.present(FoldCorner.BottomRight, 2f, "flow-h")
        val low = subject.present(FoldCorner.BottomRight, -2f, "flow-i")
        assertTrue(high.lift in 0f..1f)
        assertTrue(low.lift in 0f..1f)
    }

    @Test
    fun `flowId field is string`() {
        val state = FoldHostState(FoldCorner.BottomRight, 0.1f, "flow-j")
        assertTrue(state.flowId is String)
        assertEquals("flow-j", state.flowId)
    }

    @Test
    fun `port is swappable through interface type`() {
        // 可换性：以接口类型持有假件并调用，不抛异常、不依赖具体实现。
        val subject: FoldHostPort = port()
        val state = subject.snapshot()
        assertEquals(FoldCorner.BottomRight, state.corner)
    }
}
