package io.legado.app.ui.config.diag.bridge

import io.legado.app.core.host.prefetchwin.PrefetchwinHost
import io.legado.app.core.host.prefetchwin.WinDirection
import io.legado.app.core.host.prefetchwin.WinEvent
import io.legado.app.ui.config.diag.DiagBlock

/**
 * 预取窗口 app ↔ core 接线桥（纯 JVM，无 IO / 时钟 / 协程）。
 *
 * 职责：把中心章 / 章节总数 / 阅读方向翻译成 core [PrefetchwinHost.dispatch] 解析事件；
 * 候选序、越界钳位与章节总数合法性收口在 core，本桥只回读窗口快照与统计。
 */
class PrefetchwinBridge(
    private val host: PrefetchwinHost = PrefetchwinHost(),
) {

    /** 按中心章、总数与方向解析窗口；总数小于 1 由 core 判 Failed，无候选落 Empty。 */
    fun resolve(center: Int, totalChapters: Int, direction: WinDirection, nowMs: Long) {
        host.dispatch(WinEvent.Resolve(center, totalChapters, direction, nowMs))
    }

    /** 复位：回到无窗口初始态，累计统计不清零。 */
    fun reset() {
        host.dispatch(WinEvent.Reset)
    }

    /** 当前 core 显式状态名。 */
    fun stageName(): String = host.stage.name

    /** Failed / Degraded 携带的原因；正常通过为空串。 */
    fun reason(): String = host.reason

    /** 最近一次处置标记。 */
    fun lastMark(): String = host.lastMark.name

    /** 累计统计只读快照。 */
    fun stats(): Map<String, Long> =
        host.stats.snapshot().mapValues { it.value.toLong() }

    /** 收口为面板只读视图模型。 */
    fun diag(): DiagBlock {
        val state = host.state
        val summary = if (state.chapters.isEmpty() && state.center < 0) {
            "尚未输入章节窗口参数"
        } else {
            "中心 ${state.center} · 向前 ${state.prevCount} · 向后 ${state.nextCount} · " +
                "候选 [${state.chapters.joinToString(", ")}]" +
                if (state.clamped) " · 中心章越界已钳位" else ""
        }
        return DiagBlock(
            hostKey = "prefetchwin",
            title = "章节窗口",
            stage = stageName(),
            reason = reason(),
            summary = summary,
            stats = stats(),
        )
    }
}
