package io.legado.app.ui.config.diag.bridge

import io.legado.app.core.host.bindthread.BindthreadHost
import io.legado.app.core.host.bindthread.BindthreadInput
import io.legado.app.core.host.bindthread.BindthreadResult
import io.legado.app.core.host.bindthread.BindthreadStats
import io.legado.app.ui.config.diag.DiagBlock

/**
 * 锁线装订线量几何 app ↔ core 接线桥（纯 JVM，无 IO / 时钟依赖）。
 *
 * 职责：把帖数 / 每帖页数 / 线径翻译成 core [BindthreadHost.resolve]；
 * 四态判定、线长与道数公式收口在 core，本桥只回读结果与统计。
 */
class BindthreadBridge(
    private val host: BindthreadHost = BindthreadHost(),
) {

    /** 最近一次 core 结果；未评估时为 null。 */
    private var last: BindthreadResult? = null

    /** 按帖数 / 每帖页数 / 线径收口；非法入参由 core 判 Failed，无帖无页判 Empty。 */
    fun resolve(quires: Int, pagesPerSig: Int, threadDiameter: Int): BindthreadResult {
        val result = host.resolve(BindthreadInput(quires, pagesPerSig, threadDiameter))
        last = result
        return result
    }

    /** 当前 core 显式状态名（Ready / Degraded / Empty / Failed）。 */
    fun stageName(): String = last?.let { BindthreadStats.stateOf(it) } ?: "Empty"

    /** Failed / Empty / Degraded 原因键；正常通过为空串。 */
    fun reason(): String = when (val result = last) {
        is BindthreadResult.Failed -> result.reasonKey
        is BindthreadResult.Empty -> result.reasonKey
        is BindthreadResult.Degraded -> result.reasonKey
        else -> ""
    }

    /** 累计统计只读快照（本次结果并入累计口径）。 */
    fun stats(): Map<String, Long> {
        val snapshot = last?.let { BindthreadStats.of(it) } ?: BindthreadStats()
        return mapOf(
            "readyCount" to snapshot.readyCount.toLong(),
            "degradedCount" to snapshot.degradedCount.toLong(),
            "emptyCount" to snapshot.emptyCount.toLong(),
            "failedCount" to snapshot.failedCount.toLong(),
            "threadTotal" to snapshot.threadTotal.toLong(),
            "passTotal" to snapshot.passTotal.toLong(),
        )
    }

    /** 收口为面板只读视图模型。 */
    fun diag(): DiagBlock {
        val summary = when (val result = last) {
            is BindthreadResult.Ready ->
                "每帖 ${result.perSigThread} · 总耗线 ${result.totalThread} · 锁线 ${result.lockPasses} 道 · 折层 ${result.foldLayers}"
            is BindthreadResult.Degraded ->
                "帖过薄：每帖 ${result.perSigThread} · 总耗线 ${result.totalThread} · ${result.reasonKey}"
            is BindthreadResult.Empty -> result.reasonKey
            is BindthreadResult.Failed -> "code=${result.code} · ${result.reasonKey}"
            null -> "尚未输入几何参数"
        }
        return DiagBlock(
            hostKey = "bindthread",
            title = "锁线装订",
            stage = stageName(),
            reason = reason(),
            summary = summary,
            stats = stats(),
        )
    }
}
