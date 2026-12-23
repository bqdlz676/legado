package io.legado.app.core.host.tocdepth2

import io.legado.app.core.host.tocdepth2.Depth2Event
import io.legado.app.core.host.tocdepth2.Depth2Mark
import io.legado.app.core.host.tocdepth2.Depth2Stage
import io.legado.app.core.host.tocdepth2.Depth2State
import io.legado.app.core.host.tocdepth2.Depth2Normalized
import io.legado.app.core.host.tocdepth2.Depth2Row
import io.legado.app.core.host.tocdepth2.TocDepth2Stats

/**
 * 章节层级标记归一化迁移器（纯 JVM，可单测）。
 *
 * 迁移要点：
 * - 原始层级 1..4 为合法；小于 1 或大于 4 记 abnormal，并先夹到 1..4，夹值记 clamped；
 * - 跳级修补：夹住后的层级高于上一行加一（父级缺失）时，向下补到上一行加一，记 repaired；
 *   首行上一级视为 0，故首行任何高于 1 的值都补到 1；
 * - 修补结果仍不得超过 4；缩进级 = 归一化层级 - 1；
 * - 四态：Ready / Degraded（异常级数或跳级修补）/ Empty（零行）/ Failed。
 */
class TocDepth2Host {

    /** 当前归一化快照（不可变，外部只读）。 */
    var state: Depth2State = Depth2State(emptyList(), emptyList())
        private set

    /** 宿主显式状态。 */
    var stage: Depth2Stage = Depth2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Depth2Mark = Depth2Mark.PLAIN
        private set

    /** 最近一次事件携带的入参时间戳；宿主不读系统时钟。 */
    var lastEventMs: Long = 0
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TocDepth2Stats = TocDepth2Stats.Empty
        private set

    private var rows: List<Depth2Row> = emptyList()
    private var normalized: List<Depth2Normalized> = emptyList()

    /** 归一化行数（派生值，对外只读）。 */
    val normalizedCount: Int
        get() = normalized.size

    /** 事件入口。 */
    fun dispatch(event: Depth2Event): Depth2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is Depth2Event.DataReady -> onDataReady(event.rows, event.nowMs)
            is Depth2Event.DataMissing -> onDataMissing(event.reason, event.nowMs)
            Depth2Event.Reset -> onReset()
        }
        return state
    }

    private fun onDataReady(raw: List<Depth2Row>, nowMs: Long) {
        lastEventMs = nowMs
        rows = raw
        var repaired = 0
        var abnormal = 0
        var clamped = 0
        var prevLevel = 0
        normalized = raw.map { row ->
            val isAbnormal = row.rawLevel < 1 || row.rawLevel > 4
            var clampedLevel = row.rawLevel
            if (isAbnormal) {
                abnormal += 1
                clamped += 1
                clampedLevel = if (row.rawLevel < 1) 1 else 4
            }
            val upper = prevLevel + 1
            var level = clampedLevel
            var didRepair = false
            if (clampedLevel > upper) {
                didRepair = true
                level = upper
                repaired += 1
            }
            if (level > 4) {
                level = 4
            }
            prevLevel = level
            Depth2Normalized(
                id = row.id,
                title = row.title,
                level = level,
                indent = level - 1,
                repaired = didRepair,
                abnormal = isAbnormal,
            )
        }
        val degraded = abnormal > 0 || repaired > 0
        stats = stats.copy(
            repairedCount = stats.repairedCount + repaired,
            abnormalCount = stats.abnormalCount + abnormal,
            clampedCount = stats.clampedCount + clamped,
            degradedCount = stats.degradedCount + if (degraded) 1 else 0,
        )
        when {
            rows.isEmpty() -> {
                stage = Depth2Stage.Empty
                lastMark = Depth2Mark.PLAIN
                reason = ""
            }
            degraded -> {
                stage = Depth2Stage.Degraded
                lastMark = Depth2Mark.DEGRADED
                reason = ""
            }
            else -> {
                stage = Depth2Stage.Ready
                lastMark = Depth2Mark.PLAIN
                reason = ""
            }
        }
        publish()
    }

    private fun onDataMissing(reason: String, nowMs: Long) {
        lastEventMs = nowMs
        rows = emptyList()
        normalized = emptyList()
        stage = Depth2Stage.Failed
        this.reason = reason
        lastMark = Depth2Mark.INVALID
        publish()
    }

    private fun onReset() {
        rows = emptyList()
        normalized = emptyList()
        stage = Depth2Stage.Empty
        reason = ""
        lastMark = Depth2Mark.PLAIN
        publish()
    }

    private fun publish() {
        state = Depth2State(rows = rows, normalized = normalized)
    }
}
