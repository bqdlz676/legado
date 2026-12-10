package io.legado.app.core.notesidebar.anchorline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnchorResolver] 引线锚点解析单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：界内原样落位、上下边界钳制、相邻间距避让、避让越界钳制、
 * 脏请求剔除留痕、边界倒置退化兜底、同输入两次调用逐字一致。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class AnchorResolverTest {

    /** 夹具快捷构造锚定请求；槽位序 / id / 目标 y 可覆写。 */
    private fun anchor(slot: Int = 0, noteId: String = "a", y: Float = 50f): LineAnchor =
        LineAnchor(slot, noteId, y)

    /** 夹具快捷发起解析，版面边界可覆写。 */
    private fun resolve(
        anchors: List<LineAnchor>,
        top: Float = 0f,
        bottom: Float = 100f,
    ) = AnchorResolver.resolve(anchors, top, bottom)

    @Test
    fun `空表出空锚点且计数归零`() {
        // 红点：空表走进钳制分支产出幽灵锚点，或 inputCount 残留脏值。
        val outcome = resolve(emptyList())
        assertEquals(0, outcome.anchors.size)
        assertEquals(0, outcome.report.inputCount)
        assertEquals(0, outcome.report.resolvedCount)
    }

    @Test
    fun `目标行在界内原样保留不钳制`() {
        // 红点：界内目标被误判越界拉到边界，或避让标记误亮。
        val outcome = resolve(listOf(anchor(y = 50f)))
        assertEquals(50f, outcome.anchors.first().resolvedY, 1e-6f)
        assertEquals(false, outcome.anchors.first().clampedTop)
        assertEquals(false, outcome.anchors.first().clampedBottom)
    }

    @Test
    fun `目标高于上边界钳到上内距`() {
        // 红点：越上界目标原样透出，或未打 clampedTop 标记。
        val outcome = resolve(listOf(anchor(y = -5f)))
        assertEquals(8f, outcome.anchors.first().resolvedY, 1e-6f)
        assertEquals(true, outcome.anchors.first().clampedTop)
        assertEquals(1, outcome.report.clampedTopCount)
    }

    @Test
    fun `目标低于下边界钳到下内距`() {
        // 红点：越下界目标原样透出，或未打 clampedBottom 标记。
        val outcome = resolve(listOf(anchor(y = 120f)))
        assertEquals(92f, outcome.anchors.first().resolvedY, 1e-6f)
        assertEquals(true, outcome.anchors.first().clampedBottom)
        assertEquals(1, outcome.report.clampedBottomCount)
    }

    @Test
    fun `相邻锚点间距不足向下推让`() {
        // 红点：间距不足时两枚锚点叠在同一 y，或未打 gapPushed 标记。
        val outcome = resolve(listOf(anchor(slot = 0, y = 50f), anchor(slot = 1, y = 55f)))
        assertEquals(50f, outcome.anchors[0].resolvedY, 1e-6f)
        assertEquals(66f, outcome.anchors[1].resolvedY, 1e-6f)
        assertEquals(true, outcome.anchors[1].gapPushed)
        assertEquals(1, outcome.report.gapPushedCount)
    }

    @Test
    fun `避让越下界时钳制到底并留痕`() {
        // 红点：推让越下界仍按 prev+gap 透出，或受限避让不留痕。
        val outcome = resolve(listOf(anchor(slot = 0, y = 90f), anchor(slot = 1, y = 91f)))
        assertEquals(92f, outcome.anchors[1].resolvedY, 1e-6f)
        assertEquals(true, outcome.anchors[1].clampedBottom)
        assertEquals(1, outcome.report.traces.size)
    }

    @Test
    fun `空注记 id 剔除留痕`() {
        // 红点：blank noteId 落进解析结果，身份空缺不可回显。
        val outcome = resolve(listOf(anchor(noteId = "  ")))
        assertEquals(0, outcome.anchors.size)
        assertEquals(1, outcome.report.traces.size)
        assertEquals(0, outcome.report.resolvedCount)
    }

    @Test
    fun `负槽位序请求剔除留痕`() {
        // 红点：slotIndex<0 原样进解析，脏槽位序未拦。
        val outcome = resolve(listOf(anchor(slot = -1)))
        assertEquals(0, outcome.anchors.size)
        assertEquals(1, outcome.report.traces.size)
    }

    @Test
    fun `上下界倒置版面压成单线位不抛异常`() {
        // 红点：bottomBound<=topBound 时产出倒置区间，或解析抛运行时异常。
        val outcome = resolve(listOf(anchor(y = 50f)), top = 100f, bottom = 0f)
        assertEquals(1, outcome.report.resolvedCount)
        assertEquals(108f, outcome.anchors.first().resolvedY, 1e-6f)
    }

    @Test
    fun `界内两锚点间距充足不触发避让`() {
        // 红点：间距充足仍被误推让，gapPushed 误亮。
        val outcome = resolve(listOf(anchor(slot = 0, y = 10f), anchor(slot = 1, y = 30f)))
        assertEquals(30f, outcome.anchors[1].resolvedY, 1e-6f)
        assertEquals(false, outcome.anchors[1].gapPushed)
    }

    @Test
    fun `浮点抖动在容差内不误判越界`() {
        // 红点：upper+1e-7 被容差比较误判为越上界，触发无谓钳制。
        val outcome = resolve(listOf(anchor(y = 8.0000001f)))
        assertEquals(false, outcome.anchors.first().clampedTop)
        assertEquals(8.0000001f, outcome.anchors.first().resolvedY, 1e-6f)
    }

    @Test
    fun `同输入两次调用锚点与留痕逐字一致`() {
        // 红点：解析含顺序不确定遍历，两次输出不等。
        val input = listOf(anchor(slot = 1, y = 40f), anchor(slot = 0, y = 20f))
        val first = resolve(input)
        val second = resolve(input)
        assertEquals(first.anchors, second.anchors)
        assertEquals(first.report.traces, second.report.traces)
    }
}
