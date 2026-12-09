package io.legado.app.ui.config.inspector

import io.legado.app.core.host.skincontrast.ContrastEntry
import io.legado.app.core.host.skincontrast.ContrastEvent
import io.legado.app.core.host.skincontrast.ContrastMark
import io.legado.app.core.host.skincontrast.ContrastStage
import io.legado.app.core.host.skincontrast.SkincontrastHost
import io.legado.app.core.host.skincontrast.SkincontrastStats

/**
 * 对比度自检桥（纯 JVM，无 Android / Compose 依赖）。
 *
 * 持有 core [SkincontrastHost]；只做入参翻译与快照透出，WCAG 相对亮度、对比比、
 * 达标门槛与降档建议规则单一源留在 core，本桥不复制第二份。供设置页「高亮对比度自检」
 * 弹层调用；单测经本桥断言 core 状态机收口态与累计统计。
 */
class SkincontrastInspectorBridge(
    private val host: SkincontrastHost = SkincontrastHost(),
) {

    /** 已接受的评估结果序列（按发生顺序；空态为空表）。 */
    fun entries(): List<ContrastEntry> = host.state.entries

    /** 当前宿主收口态：Ready / Degraded / Empty / Failed。 */
    fun stage(): ContrastStage = host.stage

    /** Failed / 拒入原因；常规态为空串。 */
    fun reason(): String = host.reason

    /** 最近一次事件处置标记。 */
    fun lastMark(): ContrastMark = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): SkincontrastStats = host.stats

    /**
     * 评估一对前景 / 背景打包色（0xRRGGBB）与通过门槛。
     *
     * @return 最近一次被接受的评估结果；非法输入被 core 拒入时回读最近一条（可能为 null）。
     */
    fun evaluate(fg: Int, bg: Int, threshold: Float, nowMs: Long = 0L): ContrastEntry? {
        host.dispatch(ContrastEvent.Evaluate(fg = fg, bg = bg, threshold = threshold, nowMs = nowMs))
        return host.state.entries.lastOrNull()
    }

    /** 复位到空态；累计统计不清零。 */
    fun reset() {
        host.dispatch(ContrastEvent.Reset)
    }
}
