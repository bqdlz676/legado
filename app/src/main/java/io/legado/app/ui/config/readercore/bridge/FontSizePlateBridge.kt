package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.fontsizeplate.PlateEvent
import io.legado.app.core.host.fontsizeplate.PlateMark
import io.legado.app.core.host.fontsizeplate.PlateStage
import io.legado.app.core.host.fontsizeplate.PlateState
import io.legado.app.core.host.fontsizeplate.FontSizePlateHost
import io.legado.app.core.host.fontsizeplate.FontSizePlateStats

/**
 * 字号刻度板 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把预设档位 / 微调 / 直设字号行距 / 提交翻译成 core [FontSizePlateHost] 事件；
 * 字号与行距钳制、非法预设下标、未提交改动标记规则收口在 core。
 */
class FontSizePlateBridge(
    private val host: FontSizePlateHost = FontSizePlateHost(),
) {

    /** 选中第 i 档预设；i ∉ 0..4 由 core 判 invalid。 */
    fun setPreset(index: Int): PlateState = host.dispatch(PlateEvent.SetPreset(index))

    /** 微调字号；步长 0.5sp × delta，钳后无变化不计接受。 */
    fun nudge(delta: Float): PlateState = host.dispatch(PlateEvent.Nudge(delta))

    /** 直设字号；落 dirty，越界由 core 钳制。 */
    fun setSize(valueSp: Float): PlateState = host.dispatch(PlateEvent.SetSize(valueSp))

    /** 直设行距；钳到 [1.0, 2.5]。 */
    fun setLineSpacing(value: Float): PlateState = host.dispatch(PlateEvent.SetLineSpacing(value))

    /** 提交：清 dirty。 */
    fun commit(): PlateState = host.dispatch(PlateEvent.Commit)

    /** 复位到初始快照。 */
    fun reset(): PlateState = host.dispatch(PlateEvent.Reset)

    /** 当前档位快照只读视图。 */
    fun state(): PlateState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): PlateStage = host.stage

    /** 最近一次处置标记。 */
    fun lastMark(): PlateMark = host.lastMark

    /** 最近一次可读提示码；无则 null。 */
    fun lastHint(): String? = host.lastHint

    /** 累计统计只读快照。 */
    fun stats(): FontSizePlateStats = host.stats
}
