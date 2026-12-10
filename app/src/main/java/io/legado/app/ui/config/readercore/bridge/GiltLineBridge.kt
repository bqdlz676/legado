package io.legado.app.ui.config.readercore.bridge

import io.legado.app.core.host.giltline.GiltlineHost
import io.legado.app.core.host.giltline.GiltlineStats
import io.legado.app.core.host.giltline.LineInput
import io.legado.app.core.host.giltline.LineResult
import io.legado.app.core.host.giltline.LineSnapshot

/**
 * 书口描线 app ↔ core 接线桥（纯 JVM，无容器 / 时钟依赖）。
 *
 * 职责：把线宽 / 间距 / 时间戳翻译成 core [GiltlineHost] 诊断事件；
 * 可容纳线数、首尾余量、居中偏移与降级分支收口在 core，本桥只回读最近诊断结果。
 *
 * 口径：Host 不存最后结果，桥自留最近一份 [LineResult]；Empty / Failed 不带快照。
 */
class GiltLineBridge(
    private val host: GiltlineHost = GiltlineHost(),
) {

    private var lastResult: LineResult? = null

    /** 诊断一次描线排布。 */
    fun diagnose(width: Int, spacing: Int, nowMs: Long): LineResult {
        val result = host.diagnose(LineInput(width = width, spacing = spacing, nowMs = nowMs))
        lastResult = result
        return result
    }

    /** 最近一次结果只读视图；尚未诊断为 null。 */
    fun result(): LineResult? = lastResult

    /** 最近一次可容纳线快照；Empty / Failed 为 null。 */
    fun snapshot(): LineSnapshot? = when (val r = lastResult) {
        is LineResult.Ready -> r.snapshot
        is LineResult.Degraded -> r.snapshot
        is LineResult.Empty, is LineResult.Failed, null -> null
    }

    /** 最近一次原因码；无结果为 null。 */
    fun reason(): String? = lastResult?.let { host.reasonOf(it) }

    /** 最近一次建议码；无结果为 null。 */
    fun suggestion(): String? = lastResult?.let { host.suggestionOf(it) }

    /** 最近一次结果时间戳；无结果为 null。 */
    fun snapshotMs(): Long? = lastResult?.let { host.snapshotMs(it) }

    /** 累计统计只读快照。 */
    fun stats(): GiltlineStats = host.stats()
}
