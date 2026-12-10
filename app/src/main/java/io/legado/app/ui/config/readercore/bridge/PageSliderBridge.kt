package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.pageslider.PageSliderEvent
import io.legado.app.core.host.pageslider.PageSliderHost
import io.legado.app.core.host.pageslider.PageSliderMark
import io.legado.app.core.host.pageslider.PageSliderStage
import io.legado.app.core.host.pageslider.PageSliderStats
import io.legado.app.core.host.pageslider.SliderState

/**
 * 页面滑杆 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把区间设定 / 跳转 / 步进 / 拖拽起止翻译成 core [PageSliderHost] 事件；
 * 区间合法性、步进对齐、越界钳制、拖拽态收口在 core，本桥只回读滑杆位置。
 */
class PageSliderBridge(
    private val host: PageSliderHost = PageSliderHost(),
) {

    /** 设定区间与步长；min ≥ max 或 step ≤ 0 由 core 拒绝。 */
    fun setRange(min: Int, max: Int, step: Int): SliderState =
        host.dispatch(PageSliderEvent.SetRange(min = min, max = max, step = step))

    /** 直接跳到目标值；越界钳制后按步长对齐。 */
    fun seek(value: Int): SliderState = host.dispatch(PageSliderEvent.Seek(value))

    /** 步进一格；dir > 0 向前、dir < 0 向后。 */
    fun nudge(dir: Int): SliderState = host.dispatch(PageSliderEvent.Nudge(dir))

    /** 进入拖拽态；未 BeginDrag 的拖拽由 core 拒绝。 */
    fun beginDrag(): SliderState = host.dispatch(PageSliderEvent.BeginDrag)

    /** 结束拖拽态。 */
    fun endDrag(): SliderState = host.dispatch(PageSliderEvent.EndDrag)

    /** 清空滑杆。 */
    fun reset(): SliderState = host.dispatch(PageSliderEvent.Reset)

    /** 当前滑杆快照只读视图。 */
    fun state(): SliderState = host.slider

    /** 宿主显式状态枚举。 */
    fun stage(): PageSliderStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): PageSliderMark = host.lastMark

    /** 最近一次可读提示码；无则 null。 */
    fun lastHint(): String? = host.lastHint

    /** 累计统计只读快照。 */
    fun stats(): PageSliderStats = host.stats
}
