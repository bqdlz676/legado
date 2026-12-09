package io.legado.app.ui.config.diag.bridge

import io.legado.app.core.host.pomefruit.FruitEvent
import io.legado.app.core.host.pomefruit.FruitStage
import io.legado.app.core.host.pomefruit.PomefruitHost
import io.legado.app.ui.config.diag.DiagBlock

/**
 * 石榴纹籽格排布 app ↔ core 接线桥（纯 JVM，纯整数）。
 *
 * 职责：把果径 / 籽数翻译成 core [PomefruitHost.dispatch] 检查事件；
 * 开方取整 / 余数 / 过密判定收口在 core，本桥只回读结论与统计。
 */
class PomefruitBridge(
    private val host: PomefruitHost = PomefruitHost(),
) {

    /** 按果径、籽数收口；负值进 Failed，任一为零落 Empty，格径过密落 Degraded。 */
    fun inspect(fruitDiameter: Int, seedCount: Int, nowMs: Long) {
        host.dispatch(FruitEvent.Inspect(fruitDiameter, seedCount, nowMs))
    }

    /** 复位：清空排布结论，累计统计不清零。 */
    fun reset() {
        host.dispatch(FruitEvent.Reset)
    }

    /** 当前 core 显式状态名（FruitStage 为 sealed interface，显式映射，不取对象名）。 */
    fun stageName(): String = when (host.stage) {
        FruitStage.Ready -> "Ready"
        FruitStage.Degraded -> "Degraded"
        FruitStage.Empty -> "Empty"
        FruitStage.Failed -> "Failed"
    }

    /** Failed 原因码；常规态为 0，映射为可读键。 */
    fun reason(): String = host.lastHint.ifBlank { "" }

    /** 最近一次处置标记。 */
    fun lastMark(): String = host.lastMark.name

    /** 累计统计只读快照。 */
    fun stats(): Map<String, Long> =
        host.stats.snapshot().mapValues { it.value.toLong() }

    /** 收口为面板只读视图模型。 */
    fun diag(): DiagBlock {
        val state = host.state
        val summary = if (state.seedCount == 0 && state.fruitDiameter == 0) {
            "尚未输入果径与籽数"
        } else {
            "行列 ${state.rows}×${state.cols} · 余籽 ${state.leftover} · 格径 ${state.cellDiameter}" +
                if (state.dense) " · 过密" else ""
        }
        return DiagBlock(
            hostKey = "pomefruit",
            title = "籽格排布",
            stage = stageName(),
            reason = reason(),
            summary = summary,
            stats = stats(),
        )
    }
}
