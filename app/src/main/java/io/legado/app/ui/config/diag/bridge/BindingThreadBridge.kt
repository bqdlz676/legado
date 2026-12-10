package io.legado.app.ui.config.diag.bridge

import io.legado.app.core.host.bindingthread.BindingThreadEvent
import io.legado.app.core.host.bindingthread.BindingThreadHost
import io.legado.app.core.host.bindingthread.Hole
import io.legado.app.ui.config.diag.DiagBlock

/**
 * 线装书脊 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把孔位归一表与拉线增量翻译成 core [BindingThreadHost] 事件；
 * 排序 / 丢弃 / 钳制 / 缝制封顶规则收口在 core，本桥不抄第二份。
 */
class BindingThreadBridge(
    private val host: BindingThreadHost = BindingThreadHost(),
) {

    /** 上孔位图并拉线一个增量；孔位 y 越界由 core 丢弃，非有限浮点进 Failed。 */
    fun inspect(holes: List<Float>, pullDelta: Float, nowMs: Long = 0L): Unit {
        host.dispatch(
            BindingThreadEvent.DataReady(
                holes.mapIndexed { index, y -> Hole(index = index, y = y) },
            ),
        )
        host.dispatch(BindingThreadEvent.Pull(pullDelta))
    }

    /** 复位到无孔态；累计统计不清零。 */
    fun reset() {
        host.dispatch(BindingThreadEvent.Reset)
    }

    /** 当前 core 显式状态名。 */
    fun stageName(): String = host.stage.name

    /** Failed 携带的原因；常规态为空串。 */
    fun reason(): String = host.reason ?: ""

    /** 最近一次处置标记。 */
    fun lastMark(): String = host.lastMark.name

    /** 累计统计只读快照。 */
    fun stats(): Map<String, Long> =
        host.stats.snapshot().mapValues { it.value.toLong() }

    /** 收口为面板只读视图模型。 */
    fun diag(): DiagBlock {
        val state = host.state
        return DiagBlock(
            hostKey = "bindingthread",
            title = "线装书脊",
            stage = stageName(),
            reason = reason(),
            summary = "孔 ${state.holes.size} · 张力 ${"%.2f".format(state.tension)} · 已缝 ${state.stitched}",
            stats = stats(),
        )
    }
}
