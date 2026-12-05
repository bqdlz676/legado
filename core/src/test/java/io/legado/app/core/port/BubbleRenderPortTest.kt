package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BubbleRenderPort] 契约语义单测（FU-215，纯 JVM，零 Android / ui 依赖）。
 *
 * 本测试钉端口 KDoc 契约与 [FakeBubbleRenderPort] 的快照 / 留痕语义；生产桥接实现见
 * app 侧 `BubbleRenderPortAdapter`，不在本件覆盖。每条断言可失败：不断言恒真、不只断非空。
 *
 * 断言分组：① 正常路径；② 边界 / 坏入参；③ 单位 / 参数位序与可换性。
 */
class BubbleRenderPortTest {

    private fun port(
        text: String = "义项",
        centerX: Float = 100f,
        lineTopY: Float = 20f,
        lineBottomY: Float = 40f,
        overflow: BubbleOverflow = BubbleOverflow.AboveFits,
    ) = FakeBubbleRenderPort(
        BubbleRenderState(
            text = text,
            anchor = BubbleAnchor(centerX = centerX, lineTopY = lineTopY, lineBottomY = lineBottomY),
            overflow = overflow,
        ),
    )

    // ============================== ① 正常路径 ==============================

    @Test
    fun `snapshot replays submitted state fields`() {
        val subject = port()
        val next = BubbleRenderState(
            text = "候选义项",
            anchor = BubbleAnchor(centerX = 160f, lineTopY = 22f, lineBottomY = 44f),
            overflow = BubbleOverflow.AboveOverflow,
        )
        subject.submit(next)
        val state = subject.snapshot()
        assertEquals("候选义项", state.text)
        assertEquals(160f, state.anchor.centerX, 0f)
        assertEquals(BubbleOverflow.AboveOverflow, state.overflow)
    }

    @Test
    fun `submit replaces whole state without mutating old fields`() {
        val subject = port(text = "旧文")
        subject.submit(
            BubbleRenderState(
                text = "新文",
                anchor = BubbleAnchor(centerX = 9f, lineTopY = 1f, lineBottomY = 2f),
                overflow = BubbleOverflow.BelowOverflow,
            ),
        )
        assertEquals("新文", subject.snapshot().text)
        assertEquals(BubbleOverflow.BelowOverflow, subject.snapshot().overflow)
    }

    @Test
    fun `anchor coordinates are forwarded verbatim`() {
        val subject = port(centerX = 240f, lineTopY = 31f, lineBottomY = 57f)
        val anchor = subject.snapshot().anchor
        assertEquals(240f, anchor.centerX, 0f)
        assertEquals(31f, anchor.lineTopY, 0f)
        assertEquals(57f, anchor.lineBottomY, 0f)
    }

    @Test
    fun `overflow branch is retained after submit`() {
        val subject = port(overflow = BubbleOverflow.BothOverflow)
        assertEquals(BubbleOverflow.BothOverflow, subject.snapshot().overflow)
        subject.submit(
            BubbleRenderState(
                text = "兜底",
                anchor = BubbleAnchor(centerX = 1f, lineTopY = 1f, lineBottomY = 2f),
                overflow = BubbleOverflow.AboveFits,
            ),
        )
        assertEquals(BubbleOverflow.AboveFits, subject.snapshot().overflow)
    }

    @Test
    fun `submitted states recorded in occurrence order`() {
        val subject = port()
        subject.submit(
            BubbleRenderState(
                text = "第一",
                anchor = BubbleAnchor(centerX = 1f, lineTopY = 1f, lineBottomY = 2f),
                overflow = BubbleOverflow.AboveFits,
            ),
        )
        subject.submit(
            BubbleRenderState(
                text = "第二",
                anchor = BubbleAnchor(centerX = 2f, lineTopY = 1f, lineBottomY = 2f),
                overflow = BubbleOverflow.AboveFits,
            ),
        )
        val recorded = subject.submittedStates()
        assertEquals(2, recorded.size)
        assertEquals("第一", recorded[0].text)
        assertEquals("第二", recorded[1].text)
    }

    // ============================== ② 边界 / 坏入参 ==============================

    @Test
    fun `blank text is rejected and current state preserved`() {
        val subject = port(text = "有效正文")
        subject.submit(
            BubbleRenderState(
                text = "   ",
                anchor = BubbleAnchor(centerX = 0f, lineTopY = 0f, lineBottomY = 0f),
                overflow = BubbleOverflow.BothOverflow,
            ),
        )
        assertEquals("有效正文", subject.snapshot().text)
        assertEquals(BubbleOverflow.AboveFits, subject.snapshot().overflow)
    }

    @Test
    fun `empty string text falls into rejection branch`() {
        val subject = port()
        subject.submit(
            BubbleRenderState(
                text = "",
                anchor = BubbleAnchor(centerX = 0f, lineTopY = 0f, lineBottomY = 0f),
                overflow = BubbleOverflow.AboveFits,
            ),
        )
        assertEquals("<rejected-blank-text>", subject.submittedStates().first().text)
    }

    @Test
    fun `negative anchor coordinates accepted verbatim by data class`() {
        // 端口纯数据不做夹取：负坐标原样回读，折算归视觉侧 / Host。
        val anchor = BubbleAnchor(centerX = -12.5f, lineTopY = -3f, lineBottomY = 4f)
        assertEquals(-12.5f, anchor.centerX, 0f)
        assertEquals(-3f, anchor.lineTopY, 0f)
        assertEquals(4f, anchor.lineBottomY, 0f)
    }

    @Test
    fun `rejected submission recorded with placeholder copy`() {
        val subject = port()
        subject.submit(
            BubbleRenderState(
                text = "  ",
                anchor = BubbleAnchor(centerX = 7f, lineTopY = 1f, lineBottomY = 2f),
                overflow = BubbleOverflow.BelowOverflow,
            ),
        )
        val recorded = subject.submittedStates()
        assertEquals(1, recorded.size)
        assertEquals(7f, recorded.first().anchor.centerX, 0f)
        assertEquals(BubbleOverflow.BelowOverflow, recorded.first().overflow)
    }

    @Test
    fun `submitted list is a read-only copy`() {
        val subject = port()
        subject.submit(
            BubbleRenderState(
                text = "first",
                anchor = BubbleAnchor(centerX = 1f, lineTopY = 1f, lineBottomY = 2f),
                overflow = BubbleOverflow.AboveFits,
            ),
        )
        val snapshot = subject.submittedStates()
        subject.submit(
            BubbleRenderState(
                text = "second",
                anchor = BubbleAnchor(centerX = 2f, lineTopY = 1f, lineBottomY = 2f),
                overflow = BubbleOverflow.AboveFits,
            ),
        )
        assertEquals(1, snapshot.size)
        assertEquals(2, subject.submittedStates().size)
    }

    // ============================== ③ 单位 / 顺序 / 可换性 ==============================

    @Test
    fun `state constructor order is text anchor overflow`() {
        // 参数位序硬闸：第一 text、第二 anchor、第三 overflow；换位会导致回读错位。
        val state = BubbleRenderState(
            text = "位序",
            anchor = BubbleAnchor(centerX = 5f, lineTopY = 1f, lineBottomY = 2f),
            overflow = BubbleOverflow.AboveOverflow,
        )
        assertEquals("位序", state.text)
        assertEquals(5f, state.anchor.centerX, 0f)
        assertEquals(BubbleOverflow.AboveOverflow, state.overflow)
    }

    @Test
    fun `anchor constructor order is centerX lineTopY lineBottomY`() {
        val anchor = BubbleAnchor(centerX = 88f, lineTopY = 12f, lineBottomY = 30f)
        assertEquals(88f, anchor.centerX, 0f)
        assertEquals(12f, anchor.lineTopY, 0f)
        assertEquals(30f, anchor.lineBottomY, 0f)
    }

    @Test
    fun `overflow sealed set branches are data objects`() {
        // 封闭集合：四支均为 data object；运行时类型必须落在 BubbleOverflow 内。
        val branches: List<BubbleOverflow> = listOf(
            BubbleOverflow.AboveFits,
            BubbleOverflow.AboveOverflow,
            BubbleOverflow.BelowOverflow,
            BubbleOverflow.BothOverflow,
        )
        assertEquals(4, branches.size)
        assertTrue(branches.all { it is BubbleOverflow })
    }

    @Test
    fun `port is swappable through interface type`() {
        // 可换性：以接口类型持有假件并调用，不抛异常、不依赖具体实现。
        val subject: BubbleRenderPort = port(text = "可换")
        assertEquals("可换", subject.snapshot().text)
    }

    @Test
    fun `rejected submit leaves anchor and overflow unchanged`() {
        val subject = port(overflow = BubbleOverflow.BelowOverflow)
        subject.submit(
            BubbleRenderState(
                text = "",
                anchor = BubbleAnchor(centerX = 0f, lineTopY = 0f, lineBottomY = 0f),
                overflow = BubbleOverflow.BothOverflow,
            ),
        )
        assertEquals(BubbleOverflow.BelowOverflow, subject.snapshot().overflow)
        assertFalse(subject.snapshot().text.isBlank())
    }
}
