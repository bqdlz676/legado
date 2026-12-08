package io.legado.app.core.host.interact

import io.legado.app.core.host.interact.ReadingGestureContract.Contract
import io.legado.app.core.host.interact.ReadingGestureContract.GestureIntent
import io.legado.app.core.host.interact.ReadingGestureContract.GestureOutcome
import io.legado.app.core.host.interact.ReadingGestureContract.PointerPhase
import io.legado.app.core.host.interact.ReadingGestureContract.PointerSample
import io.legado.app.core.host.interact.ReadingGestureContract.RectZone
import io.legado.app.core.host.interact.ReadingGestureContract.ScrollDirection
import io.legado.app.core.host.interact.ReadingGestureContract.TurnDirection
import io.legado.app.core.host.interact.ReadingGestureContract.ViewportSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读页手势意图判定单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 断言全部针对真实意图、方向、落点、位移 / 时长 / 间距比与四态分支；不写恒真断言，
 * 不断言 reason 包含自写常量名。覆盖：单击翻页左右缘、单击唤菜单上下带、单击注音命中区、
 * 长按选中、横向拖动翻页、纵向拖动滚动、双指缩放、边缘内滑返回、起手抖动抑制、
 * 多指冲突、时间戳倒流、坐标非有限、双指间距为 0、事件数超限、空序列数据不足、
 * 未抬起悬置、同输入逐位一致的确定性。
 */
class ReadingGestureContractTest {

    private companion object {
        const val W: Double = 360.0
        const val H: Double = 640.0
        const val POINTER: Int = 0
    }

    /** 组装采样：默认单指，相位 / 坐标 / 时刻由入参覆盖。 */
    private fun sample(
        id: Int = POINTER,
        x: Double,
        y: Double,
        t: Long,
        phase: PointerPhase,
    ): PointerSample = PointerSample(pointerId = id, x = x, y = y, timestampMillis = t, phase = phase)

    /** 组装视口：默认未登记注音命中区；命中区用例按入参覆盖。 */
    private fun viewport(zone: RectZone? = null): ViewportSpec = ViewportSpec(W, H, zone)

    private fun recognize(events: List<PointerSample>, zone: RectZone? = null): GestureOutcome =
        ReadingGestureContract.recognize(events, viewport(zone))

    private fun recognized(outcome: GestureOutcome): GestureIntent {
        assertTrue("结果应为 Recognized", outcome is GestureOutcome.Recognized)
        return (outcome as GestureOutcome.Recognized).intent
    }

    @Test
    fun `tap on right page edge recognized as forward page turn`() {
        // 主路径：右三分之一条带内短按短抬，判下翻页；落点可回读，方向 FORWARD。
        val events = listOf(
            sample(x = 300.0, y = 320.0, t = 0L, phase = PointerPhase.DOWN),
            sample(x = 300.0, y = 320.0, t = 80L, phase = PointerPhase.UP),
        )

        val intent = recognized(recognize(events))

        assertTrue("右缘单击应为翻页意图", intent is GestureIntent.TapPageTurn)
        val tap = intent as GestureIntent.TapPageTurn
        assertEquals("右缘点按方向为下翻", TurnDirection.FORWARD, tap.direction)
        assertEquals("翻页落点 x 回读", 300.0, tap.x, 0.0)
        assertEquals("翻页落点 y 回读", 320.0, tap.y, 0.0)
    }

    @Test
    fun `tap on left page edge recognized as backward page turn`() {
        // 左三分之一条带内短按短抬，判回上一页；方向 BACKWARD，与竖排镜像解耦。
        val events = listOf(
            sample(x = 60.0, y = 320.0, t = 0L, phase = PointerPhase.DOWN),
            sample(x = 60.0, y = 320.0, t = 80L, phase = PointerPhase.UP),
        )

        val intent = recognized(recognize(events))

        assertTrue("左缘单击应为翻页意图", intent is GestureIntent.TapPageTurn)
        assertEquals("左缘点按方向为上翻", TurnDirection.BACKWARD,
            (intent as GestureIntent.TapPageTurn).direction)
    }

    @Test
    fun `tap in top menu band recognized as summon menu`() {
        // 顶部菜单带内单击不翻页，判唤菜单；中区单击同样落菜单通道。
        val events = listOf(
            sample(x = 180.0, y = 40.0, t = 0L, phase = PointerPhase.DOWN),
            sample(x = 180.0, y = 40.0, t = 90L, phase = PointerPhase.UP),
        )

        val intent = recognized(recognize(events))

        assertTrue("顶部菜单带单击应为唤菜单", intent is GestureIntent.TapMenu)
        assertEquals("菜单落点 y 回读", 40.0, (intent as GestureIntent.TapMenu).y, 0.0)
    }

    @Test
    fun `tap inside annotation zone recognized as pronunciation tap`() {
        // 注音命中区优先于菜单带 / 页缘条带：点中夹注区判点按注音，不翻页不唤菜单。
        val zone = RectZone(left = 150.0, top = 280.0, right = 210.0, bottom = 360.0)
        val events = listOf(
            sample(x = 180.0, y = 320.0, t = 0L, phase = PointerPhase.DOWN),
            sample(x = 180.0, y = 320.0, t = 70L, phase = PointerPhase.UP),
        )

        val intent = recognized(recognize(events, zone))

        assertTrue("命中注音区应为点按注音意图", intent is GestureIntent.TapPronunciation)
        val tap = intent as GestureIntent.TapPronunciation
        assertEquals("注音落点 x 回读", 180.0, tap.x, 0.0)
        assertEquals("注音落点 y 回读", 320.0, tap.y, 0.0)
    }

    @Test
    fun `hold inside tap slop beyond threshold recognized as long press select`() {
        // 长按主路径：位移未出容差，驻留 ≥ 长按阈值，判文字选中；驻留时长可回读。
        val events = listOf(
            sample(x = 180.0, y = 320.0, t = 0L, phase = PointerPhase.DOWN),
            sample(x = 180.0, y = 320.0, t = 600L, phase = PointerPhase.UP),
        )

        val intent = recognized(recognize(events))

        assertTrue("容差内长驻应为长按选中", intent is GestureIntent.LongPressSelect)
        val longPress = intent as GestureIntent.LongPressSelect
        assertEquals("长按驻留时长回读", 600L, longPress.holdMillis)
        assertEquals("长按落点 x 回读", 180.0, longPress.x, 0.0)
    }

    @Test
    fun `horizontal drag recognized as page turn drag`() {
        // 横向拖动主路径：净位移出点按容差，横轴主导，判翻页拖动；方向按位移符号裁决。
        val events = listOf(
            sample(x = 100.0, y = 300.0, t = 0L, phase = PointerPhase.DOWN),
            sample(x = 60.0, y = 300.0, t = 40L, phase = PointerPhase.MOVE),
            sample(x = 50.0, y = 300.0, t = 80L, phase = PointerPhase.UP),
        )

        val intent = recognized(recognize(events))

        assertTrue("横向拖动应为翻页拖动", intent is GestureIntent.DragTurn)
        val drag = intent as GestureIntent.DragTurn
        assertEquals("左滑方向为下翻", TurnDirection.FORWARD, drag.direction)
        assertEquals("拖动净位移回读", 50.0, drag.distance, 0.0)
    }

    @Test
    fun `vertical drag recognized as scroll drag`() {
        // 纵向拖动主路径：纵轴主导，判滚动拖动；上滑方向 UP，距离取纵向净位移。
        val events = listOf(
            sample(x = 180.0, y = 200.0, t = 0L, phase = PointerPhase.DOWN),
            sample(x = 180.0, y = 120.0, t = 40L, phase = PointerPhase.MOVE),
            sample(x = 180.0, y = 100.0, t = 80L, phase = PointerPhase.UP),
        )

        val intent = recognized(recognize(events))

        assertTrue("纵向拖动应为滚动拖动", intent is GestureIntent.DragScroll)
        val scroll = intent as GestureIntent.DragScroll
        assertEquals("上滑滚动方向 UP", ScrollDirection.UP, scroll.direction)
        assertEquals("纵向净位移回读", 100.0, scroll.distance, 0.0)
    }

    @Test
    fun `two finger spread recognized as pinch zoom`() {
        // 双指缩放主路径：初态间距 160px，末态拉开到 240px，间距比 1.5 超缩放阈值；
        // 中点取双指末态平均，双指均抬起才成势。
        val events = listOf(
            sample(id = 0, x = 100.0, y = 300.0, t = 0L, phase = PointerPhase.DOWN),
            sample(id = 1, x = 260.0, y = 300.0, t = 0L, phase = PointerPhase.DOWN),
            sample(id = 0, x = 60.0, y = 300.0, t = 40L, phase = PointerPhase.MOVE),
            sample(id = 1, x = 300.0, y = 300.0, t = 40L, phase = PointerPhase.MOVE),
            sample(id = 0, x = 60.0, y = 300.0, t = 80L, phase = PointerPhase.UP),
            sample(id = 1, x = 300.0, y = 300.0, t = 80L, phase = PointerPhase.UP),
        )

        val intent = recognized(recognize(events))

        assertTrue("双指拉开应为缩放意图", intent is GestureIntent.PinchZoom)
        val pinch = intent as GestureIntent.PinchZoom
        assertEquals("缩放间距比回读", 1.5, pinch.spanRatio, 1e-9)
        assertEquals("缩放中点 x 回读", 180.0, pinch.x, 0.0)
        assertEquals("缩放中点 y 回读", 300.0, pinch.y, 0.0)
    }

    @Test
    fun `left edge inward swipe recognized as back gesture`() {
        // 边缘内滑主路径：左边缘带宽起手，横向内移 120px 超最小内滑位移，判返回手势。
        val events = listOf(
            sample(x = 10.0, y = 300.0, t = 0L, phase = PointerPhase.DOWN),
            sample(x = 120.0, y = 300.0, t = 40L, phase = PointerPhase.MOVE),
            sample(x = 130.0, y = 300.0, t = 80L, phase = PointerPhase.UP),
        )

        val intent = recognized(recognize(events))

        assertTrue("左边缘内滑应为返回手势", intent is GestureIntent.EdgeSwipeBack)
        val back = intent as GestureIntent.EdgeSwipeBack
        assertEquals("内滑位移回读", 120.0, back.inwardDistance, 0.0)
    }

    @Test
    fun `initial jitter zigzag suppressed as mistouch`() {
        // 误触抑制：起手窗内横轴反复正负折返 3 次以上，净位移仍在容差内，按手抖误触拒绝，
        // 不产出单击 / 长按 / 拖动任一意图。
        val events = listOf(
            sample(x = 180.0, y = 320.0, t = 0L, phase = PointerPhase.DOWN),
            sample(x = 184.0, y = 320.0, t = 20L, phase = PointerPhase.MOVE),
            sample(x = 176.0, y = 320.0, t = 40L, phase = PointerPhase.MOVE),
            sample(x = 185.0, y = 320.0, t = 60L, phase = PointerPhase.MOVE),
            sample(x = 175.0, y = 320.0, t = 80L, phase = PointerPhase.MOVE),
            sample(x = 180.0, y = 320.0, t = 100L, phase = PointerPhase.UP),
        )

        val outcome = recognize(events)

        assertTrue("抖动折返序列应被拒绝", outcome is GestureOutcome.Rejected)
        assertTrue("拒绝理由指向起手抖动", (outcome as GestureOutcome.Rejected).reason.contains("抖动"))
    }

    @Test
    fun `three simultaneous pointers rejected as multi finger conflict`() {
        // 多指冲突：同屏第三指落下，阅读页只受理单指 / 双指通道，按误触抑制拒绝。
        val events = listOf(
            sample(id = 0, x = 100.0, y = 300.0, t = 0L, phase = PointerPhase.DOWN),
            sample(id = 1, x = 260.0, y = 300.0, t = 0L, phase = PointerPhase.DOWN),
            sample(id = 2, x = 180.0, y = 160.0, t = 10L, phase = PointerPhase.DOWN),
        )

        val outcome = recognize(events)

        assertTrue("三指触点应为多指冲突拒绝", outcome is GestureOutcome.Rejected)
    }

    @Test
    fun `backward timestamp rejected`() {
        // 边界：后一帧时刻早于前一帧，轨迹倒流，显式拒绝，不折算意图。
        val events = listOf(
            sample(x = 180.0, y = 320.0, t = 100L, phase = PointerPhase.DOWN),
            sample(x = 180.0, y = 320.0, t = 80L, phase = PointerPhase.MOVE),
        )

        val outcome = recognize(events)

        assertTrue("时间戳倒流应拒绝", outcome is GestureOutcome.Rejected)
    }

    @Test
    fun `non finite coordinate rejected`() {
        // 边界：坐标为 NaN，非有限值不参与任何距离 / 区带折算，显式拒绝。
        val events = listOf(
            sample(x = Double.NaN, y = 320.0, t = 0L, phase = PointerPhase.DOWN),
        )

        val outcome = recognize(events)

        assertTrue("非有限坐标应拒绝", outcome is GestureOutcome.Rejected)
    }

    @Test
    fun `zero two finger span rejected`() {
        // 边界：双指按下落点重合，间距为 0，缩放轴线无解，显式拒绝。
        val events = listOf(
            sample(id = 0, x = 180.0, y = 320.0, t = 0L, phase = PointerPhase.DOWN),
            sample(id = 1, x = 180.0, y = 320.0, t = 0L, phase = PointerPhase.DOWN),
        )

        val outcome = recognize(events)

        assertTrue("双指间距为 0 应拒绝", outcome is GestureOutcome.Rejected)
    }

    @Test
    fun `event count over limit rejected`() {
        // 边界：采样数超上限，按采样失控拒绝；事件本身坐标 / 时刻合法，命中的是数量闸。
        val events = List(Contract.MAX_EVENTS + 1) { index ->
            sample(x = 1.0, y = 1.0, t = index.toLong(), phase = PointerPhase.DOWN)
        }

        val outcome = recognize(events)

        assertTrue("事件数超限应拒绝", outcome is GestureOutcome.Rejected)
    }

    @Test
    fun `empty sequence reported as insufficient data`() {
        // 边界：空序列不出 Rejected（不是误触），落 InsufficientData，等接线层补首个采样。
        val outcome = recognize(emptyList())

        assertTrue("空序列应为数据不足", outcome is GestureOutcome.InsufficientData)
    }

    @Test
    fun `down without lift stays pending`() {
        // 进行中：只有按下、尚未抬起，序列不成势，落 Pending 等待后续 MOVE / UP 采样。
        val events = listOf(
            sample(x = 180.0, y = 320.0, t = 0L, phase = PointerPhase.DOWN),
        )

        val outcome = recognize(events)

        assertTrue("未抬起应悬置等待", outcome is GestureOutcome.Pending)
    }

    @Test
    fun `same sequence yields identical outcome deterministically`() {
        // 确定性：纯函数不读时钟 / 全局 / 随机；同一序列两次判定逐位相等。
        val events = listOf(
            sample(x = 300.0, y = 320.0, t = 0L, phase = PointerPhase.DOWN),
            sample(x = 300.0, y = 320.0, t = 80L, phase = PointerPhase.UP),
        )

        val first = recognize(events)
        val second = recognize(events)

        assertEquals("同输入两次判定必须逐位一致", first, second)
    }

    @Test
    fun `system cancel rejected`() {
        val events = listOf(
            sample(x = 180.0, y = 320.0, t = 0L, phase = PointerPhase.DOWN),
            sample(x = 180.0, y = 320.0, t = 40L, phase = PointerPhase.CANCEL),
        )
        assertTrue("系统取消应拒绝", recognize(events) is GestureOutcome.Rejected)
    }

    @Test
    fun `coordinate outside viewport rejected`() {
        val events = listOf(
            sample(x = 400.0, y = 320.0, t = 0L, phase = PointerPhase.DOWN),
            sample(x = 400.0, y = 320.0, t = 40L, phase = PointerPhase.UP),
        )
        assertTrue("越出视口应拒绝", recognize(events) is GestureOutcome.Rejected)
    }

    @Test
    fun `illegal viewport spec rejected`() {
        val events = listOf(
            sample(x = 180.0, y = 320.0, t = 0L, phase = PointerPhase.DOWN),
            sample(x = 180.0, y = 320.0, t = 40L, phase = PointerPhase.UP),
        )
        val badViewport = ViewportSpec(0.0, H, null)
        assertTrue("视口非法应拒绝",
            ReadingGestureContract.recognize(events, badViewport) is GestureOutcome.Rejected)
    }

    @Test
    fun `two finger not both lifted pending`() {
        val events = listOf(
            sample(id = 0, x = 100.0, y = 300.0, t = 0L, phase = PointerPhase.DOWN),
            sample(id = 1, x = 260.0, y = 300.0, t = 0L, phase = PointerPhase.DOWN),
            sample(id = 0, x = 100.0, y = 300.0, t = 40L, phase = PointerPhase.UP),
        )
        assertTrue("双指未齐抬应悬置", recognize(events) is GestureOutcome.Pending)
    }

    @Test
    fun `edge swipe below min distance falls back to drag`() {
        val events = listOf(
            sample(x = 10.0, y = 300.0, t = 0L, phase = PointerPhase.DOWN),
            sample(x = 30.0, y = 300.0, t = 40L, phase = PointerPhase.MOVE),
            sample(x = 30.0, y = 300.0, t = 80L, phase = PointerPhase.UP),
        )
        val intent = recognized(recognize(events))
        assertTrue("内滑不足最小位移应走拖动通道", intent is GestureIntent.DragTurn)
    }
}
