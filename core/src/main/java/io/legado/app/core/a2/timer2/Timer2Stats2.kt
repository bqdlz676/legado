package io.legado.app.core.a2.timer2

/**
 * timer2 统计画像只读快照。
 *
 * 为什么用不可变快照：时间轮链路可能被上层反复驱动，直接暴露可变字段会让下游读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param placeCount 入轮次数
 * @param drainCount 出轮批次次数
 * @param takenCount 累计到期取出任务数
 * @param migratedCount 累计跨轮迁移任务数
 * @param skippedEmptyCount 累计跳过空槽数
 * @param assumedCount 推定态次数（逾期入轮）
 * @param clampedCount 钳制态次数（轮宽兜底）
 * @param invalidCount 非法态次数（负编号 / 负截止时刻）
 */
data class Timer2Stats2(
    val rounds: Long,
    val placeCount: Long,
    val drainCount: Long,
    val takenCount: Long,
    val migratedCount: Long,
    val skippedEmptyCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Timer2Stats2 = Timer2Stats2(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：入轮 / 出轮回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；落位、迁移与空槽跳过归 [TimerWheel2]。
 */
class Timer2Stats2Recorder {

    private var rounds = 0L
    private var placeCount = 0L
    private var drainCount = 0L
    private var takenCount = 0L
    private var migratedCount = 0L
    private var skippedEmptyCount = 0L
    private var assumed = 0L
    private var clamped = 0L
    private var invalid = 0L

    private fun bump(mark: WheelMark2) {
        when (mark) {
            WheelMark2.ASSUMED -> assumed++
            WheelMark2.CLAMPED -> clamped++
            WheelMark2.INVALID -> invalid++
            WheelMark2.PLAIN -> Unit
        }
    }

    /** 上报一次入轮回执。 */
    fun recordPlace(task: TimerTask2) {
        rounds++
        placeCount++
        bump(task.mark)
    }

    /** 上报一次出轮批次回执。 */
    fun recordDrain(drain: Drain2) {
        rounds++
        drainCount++
        takenCount += drain.taken.size
        migratedCount += drain.migrated.size
        skippedEmptyCount += drain.skippedEmpty
        bump(drain.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Timer2Stats2 =
        Timer2Stats2(
            rounds = rounds,
            placeCount = placeCount,
            drainCount = drainCount,
            takenCount = takenCount,
            migratedCount = migratedCount,
            skippedEmptyCount = skippedEmptyCount,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
