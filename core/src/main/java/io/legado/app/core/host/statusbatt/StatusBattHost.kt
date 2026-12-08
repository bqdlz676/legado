package io.legado.app.core.host.statusbatt

/**
 * 顶栏电量迁移器（纯 JVM，可单测）。
 *
 * 判据对应：
 * - 图标档位：电量按 25 宽度五段划分，0–4 对应空电到满电；
 * - 低电提醒：电量 ≤ 15 判 lowWarn；充电中不进低电文案，但仍记档位；
 * - 文案键：充电优先 batt.charging，其次低电 batt.low，常规 batt.normal；
 * - 未知哨兵走 Empty；101 钳制到 100 走 Degraded；其余越界走 Failed。
 */
class StatusBattHost {

    /** 最近一次收口结果；初始为未读数空态，不使用 null。 */
    var outcome: BattOutcome = BattOutcome.Empty(
        reasonKey = "batt.initial",
        suggestion = "尚未收到电量读数，电量图标先留空",
    )
        private set

    /** 只读累计统计，不参与状态判定。 */
    var stats: StatusBattStats = StatusBattStats.Empty
        private set

    /**
     * 由电量读数与充电标志收口档位与文案键。
     *
     * @param level 电量读数，合法 [0,100]；-1 为未知哨兵。
     * @param charging 是否接入充电。
     */
    fun resolve(level: Int, charging: Boolean): BattOutcome {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        if (level == BattConst.UNKNOWN_SENTINEL) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            outcome = BattOutcome.Empty(
                reasonKey = "batt.unknown",
                suggestion = "等待电量广播回填，电量图标先留空",
            )
            return outcome
        }
        if (level < BattConst.UNKNOWN_SENTINEL || level > BattConst.RECOVERABLE_MAX) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            outcome = BattOutcome.Failed(
                errorKey = "batt.level-corrupt",
                suggestion = "电量读数超出可修复区间，丢弃本次电量刷新",
            )
            return outcome
        }
        if (level == BattConst.RECOVERABLE_MAX) {
            val clamped = BattConst.LEVEL_MAX
            val tier = tierOf(clamped)
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            outcome = BattOutcome.Degraded(
                level = clamped,
                charging = charging,
                iconTier = tier,
                textKey = textKey(charging, lowWarnOf(clamped)),
                note = "level-clamped",
            )
            return outcome
        }
        val tier = tierOf(level)
        val lowWarn = lowWarnOf(level)
        stats = stats.copy(readyCount = stats.readyCount + 1)
        if (lowWarn) {
            stats = stats.copy(warnCount = stats.warnCount + 1)
        }
        outcome = BattOutcome.Ready(
            level = level,
            charging = charging,
            iconTier = tier,
            lowWarn = lowWarn,
            textKey = textKey(charging, lowWarn),
        )
        return outcome
    }

    /** 电量读数未知：收口空态文案键与建议，等待回填。 */
    fun unknown(): BattOutcome {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        stats = stats.copy(emptyCount = stats.emptyCount + 1)
        outcome = BattOutcome.Empty(
            reasonKey = "batt.unknown",
            suggestion = "等待电量广播回填，电量图标先留空",
        )
        return outcome
    }

    /** 档位：电量 / 25 后钳到 [0,4]。 */
    private fun tierOf(level: Int): Int {
        val clamped = level.coerceIn(BattConst.LEVEL_MIN, BattConst.LEVEL_MAX)
        return (clamped / BattConst.TIER_WIDTH).coerceIn(0, 4)
    }

    /** 低电判定：低于等于阈值即提醒。 */
    private fun lowWarnOf(level: Int): Boolean = level <= BattConst.LOW_THRESHOLD

    /** 文案键优先级：充电 > 低电 > 常规。 */
    private fun textKey(charging: Boolean, lowWarn: Boolean): String = when {
        charging -> "batt.charging"
        lowWarn -> "batt.low"
        else -> "batt.normal"
    }
}
