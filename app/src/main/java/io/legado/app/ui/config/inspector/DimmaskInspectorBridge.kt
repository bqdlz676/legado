package io.legado.app.ui.config.inspector

import io.legado.app.core.host.dimmask.DimmaskEvent
import io.legado.app.core.host.dimmask.DimmaskHost
import io.legado.app.core.host.dimmask.DimmaskMark
import io.legado.app.core.host.dimmask.DimmaskStage
import io.legado.app.core.host.dimmask.DimmaskStats
import io.legado.app.core.host.dimmask.MaskState

/**
 * 夜间遮罩合成预览桥（纯 JVM，无 Android / Compose 依赖）。
 *
 * 持有 core [DimmaskHost]；并联合成公式、0.85 叠加上限、0.12 可见度保护规则单一源
 * 留在 core，本桥只透传参数与快照。供设置页「夜间遮罩预览」弹层调用。
 */
class DimmaskInspectorBridge(
    private val host: DimmaskHost = DimmaskHost(),
) {

    /** 最近一次合成快照。 */
    fun state(): MaskState = host.state

    /** 当前宿主收口态：Ready / Degraded / Empty / Failed。 */
    fun stage(): DimmaskStage = host.stage

    /** Failed 携带的原因；常规态为 null。 */
    fun reason(): String? = host.reason

    /** 最近一次事件处置标记。 */
    fun lastMark(): DimmaskMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): DimmaskStats = host.stats

    /** 下发系统屏幕亮度（合法域 [0,1]，越界由 core 钳位）。 */
    fun setSystemBrightness(raw: Float) {
        host.dispatch(DimmaskEvent.SetSystemBrightness(raw))
    }

    /** 下发 App 遮罩不透明度（合法域 [0,1]，越界由 core 钳位）。 */
    fun setMaskAlpha(raw: Float) {
        host.dispatch(DimmaskEvent.SetMaskAlpha(raw))
    }

    /** 复位到未初始化态；累计统计不清零。 */
    fun reset() {
        host.dispatch(DimmaskEvent.Reset)
    }
}
