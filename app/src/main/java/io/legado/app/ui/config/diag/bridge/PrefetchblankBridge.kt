package io.legado.app.ui.config.diag.bridge

import io.legado.app.core.host.prefetchblank.PfbEvent
import io.legado.app.core.host.prefetchblank.PfbKind
import io.legado.app.core.host.prefetchblank.PrefetchblankHost
import io.legado.app.ui.config.diag.DiagBlock

/**
 * 预取空态 app ↔ core 接线桥（纯 JVM，无 IO / 时钟 / 协程）。
 *
 * 职责：把空态类型 / 上下文 / 自定义建议翻译成 core [PrefetchblankHost.accept] 事件；
 * 文案键选择、建议项清洗截断、上下文超长判非法收口在 core，本桥只回读空态快照与统计。
 */
class PrefetchblankBridge(
    private val host: PrefetchblankHost = PrefetchblankHost(),
) {

    /** 展示空态；上下文超长由 core 判 Failed，自定义建议全空回退内置。 */
    fun show(kind: PfbKind, context: String, customSuggestions: List<String>) {
        host.accept(PfbEvent.Show(kind, context, customSuggestions))
    }

    /** 复位：回到无空态初始态，累计统计不清零。 */
    fun reset() {
        host.accept(PfbEvent.Reset)
    }

    /** 当前 core 显式状态名。 */
    fun stageName(): String = host.stage().name

    /** 拦截原因；正常通过为空串。 */
    fun reason(): String = host.state().reason

    /** 最近一次处置标记。 */
    fun lastMark(): String = host.lastMark.name

    /** 累计统计只读快照。 */
    fun stats(): Map<String, Long> =
        host.stats.snapshot().mapValues { it.value.toLong() }

    /** 收口为面板只读视图模型。 */
    fun diag(): DiagBlock {
        val state = host.state()
        val summary = if (state.copyKey.isBlank()) {
            "尚未展示空态"
        } else {
            "文案键 ${state.copyKey}" +
                if (state.suggestions.isNotEmpty()) " · 建议 ${state.suggestions.joinToString(" / ")}" else ""
        }
        return DiagBlock(
            hostKey = "prefetchblank",
            title = "预取空态",
            stage = stageName(),
            reason = reason(),
            summary = summary,
            stats = stats(),
        )
    }
}
