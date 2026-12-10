package io.legado.app.ui.config.inspector

import io.legado.app.core.host.fontsize.FontsizeEvent
import io.legado.app.core.host.fontsize.FontsizeHost
import io.legado.app.core.host.fontsize.FontsizeMark
import io.legado.app.core.host.fontsize.FontsizeStage
import io.legado.app.core.host.fontsize.FontsizeState
import io.legado.app.core.host.fontsize.FontsizeStats

/**
 * 字号分级 / 每行字数预览桥（纯 JVM，无 Android / Compose 依赖）。
 *
 * 持有 core [FontsizeHost]；八档字号、上下界钳位、每行字数折算与过窄回落规则单一源
 * 留在 core，本桥只透传参数与快照。供设置页「字号分级与每行字数」弹层调用。
 */
class FontsizeInspectorBridge(
    private val host: FontsizeHost = FontsizeHost(),
) {

    /** 最近一次字号快照。 */
    fun state(): FontsizeState = host.state

    /** 当前宿主收口态：Ready / Degraded / Empty / Failed。 */
    fun stage(): FontsizeStage = host.stage

    /** Failed 携带的原因；常规态为 null。 */
    fun reason(): String? = host.reason

    /** 最近一次事件处置标记。 */
    fun lastMark(): FontsizeMark = host.lastMark

    /** 最近一次可读提示码（无则 null）。 */
    fun lastHint(): String? = host.lastHint

    /** 累计统计只读快照。 */
    fun stats(): FontsizeStats = host.stats

    /** 下发屏宽 px；非正数拒收落 Empty，过窄降级并回落默认档。 */
    fun resize(widthPx: Int) {
        host.dispatch(FontsizeEvent.Resize(widthPx))
    }

    /** 下发字号（x10 口径：180 表示 18sp）；越界钳位，负值落 Failed。 */
    fun setSize(sizeX10: Int) {
        host.dispatch(FontsizeEvent.SetSize(sizeX10))
    }

    /** 字号上移一档步进。 */
    fun stepUp() {
        host.dispatch(FontsizeEvent.StepUp)
    }

    /** 字号下移一档步进。 */
    fun stepDown() {
        host.dispatch(FontsizeEvent.StepDown)
    }

    /** 复位到初始快照；累计统计不清零。 */
    fun reset() {
        host.dispatch(FontsizeEvent.Reset)
    }
}
