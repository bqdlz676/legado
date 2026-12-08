package io.legado.app.core.host.ringspiral

/**
 * 同心环压印 · 环距展开状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（主题：环数与外径 → 环距、内径、是否需减环）：
 * - 环距 spacing = 外径 / 环数（整除，先判环数非零）；
 * - 内径 innerDiameter = 外径 - 2 × 环距，负值钳到 0；
 * - 环距 < 3 判定需减环；四态：Ready / Degraded / Empty / Failed；Reset 清空结果。
 */
class SpiralHost {

    /** 当前展开快照（不可变，外部只读）。 */
    var state: SpiralSnapshot = SpiralSnapshot(0, 0, 0, 0, false)
        private set

    /** 宿主显式状态。 */
    var stage: SpiralStage = SpiralStage.Empty
        private set

    /** Failed 携带的原因；常规态为空字符串哨兵，不做 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SpiralMark = SpiralMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SpiralStats = SpiralStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: SpiralEvent): SpiralSnapshot {
        stats = stats.copy(eventTotal = stats.eventTotal + 1, lastMs = stampOf(event))
        when (event) {
            is SpiralEvent.Measure -> onMeasure(event.rings, event.outerDiameter, event.nowMs)
            is SpiralEvent.Invalid -> onInvalid(event.reason, event.nowMs)
            SpiralEvent.Reset -> onReset()
        }
        return state
    }

    private fun stampOf(event: SpiralEvent): Long = when (event) {
        is SpiralEvent.Measure -> event.nowMs
        is SpiralEvent.Invalid -> event.nowMs
        SpiralEvent.Reset -> 0L
    }

    private fun onMeasure(rings: Int, outerDiameter: Int, nowMs: Long) {
        if (rings < 0 || outerDiameter < 0) {
            stage = SpiralStage.Failed
            reason = "rings 与 outerDiameter 不可为负"
            lastMark = SpiralMark.INVALID
            publish(rings, outerDiameter, 0, 0, false)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return
        }
        if (rings == 0 || outerDiameter == 0) {
            stage = SpiralStage.Empty
            reason = ""
            lastMark = SpiralMark.EMPTY
            publish(rings, outerDiameter, 0, 0, false)
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            return
        }
        val spacing = outerDiameter / rings
        val rawInner = outerDiameter - 2 * spacing
        val innerDiameter = if (rawInner < 0) 0 else rawInner
        val needReduce = spacing < 3
        val degraded = needReduce || rawInner < 0 || rings == 1
        stage = if (degraded) SpiralStage.Degraded else SpiralStage.Ready
        lastMark = if (needReduce) SpiralMark.REDUCE else SpiralMark.PLAIN
        reason = ""
        publish(rings, outerDiameter, spacing, innerDiameter, needReduce)
        stats = stats.copy(
            measureCount = stats.measureCount + 1,
            reduceCount = stats.reduceCount + if (needReduce) 1 else 0,
            degradedCount = stats.degradedCount + if (degraded) 1 else 0,
            ringsSum = stats.ringsSum + rings,
            diameterSum = stats.diameterSum + outerDiameter,
        )
    }

    private fun onInvalid(reason: String, nowMs: Long) {
        stage = SpiralStage.Failed
        this.reason = reason
        lastMark = SpiralMark.INVALID
        publish(0, 0, 0, 0, false)
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun onReset() {
        stage = SpiralStage.Empty
        reason = ""
        lastMark = SpiralMark.EMPTY
        publish(0, 0, 0, 0, false)
    }

    private fun publish(rings: Int, outerDiameter: Int, spacing: Int, innerDiameter: Int, needReduce: Boolean) {
        state = SpiralSnapshot(
            rings = rings,
            outerDiameter = outerDiameter,
            spacing = spacing,
            innerDiameter = innerDiameter,
            needReduce = needReduce,
        )
    }
}
