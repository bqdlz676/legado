package io.legado.app.core.reading.state.menu

import io.legado.app.core.reading.state.machine.ReadPhase
import io.legado.app.core.reading.state.select.TextRange

/**
 * 阅读态不可变快照：六态 + 选区 + 锚点，供退出后恢复。
 *
 * 〔口径〕
 * - 全字段只读；选区 / 锚点可空（无选区、未锚定时）。
 * - capturedAtMs 由入参注入（纯 JVM 不读系统钟）。
 */
data class StateSnapshot(
    val phase: ReadPhase,
    val selection: TextRange?,
    val anchor: AnchorResult?,
    val capturedAtMs: Long,
) {
    companion object {
        /** 空快照：Loading + 无选区 + 无锚点，供恢复兜底。 */
        fun empty(nowMs: Long): StateSnapshot =
            StateSnapshot(ReadPhase.Loading, null, null, nowMs)
    }
}
