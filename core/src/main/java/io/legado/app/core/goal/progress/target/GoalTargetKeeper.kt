package io.legado.app.core.goal.progress.target

/**
 * 周期切换时被冻结保留的历史归档（不可变纯数据）。
 *
 * @param period 归档所属周期。
 * @param entries 周期内逐日实绩（日键 → 已读量）；切换周期不删旧账，只冻结留痕。
 */
data class GoalPeriodArchive(
    val period: GoalPeriod,
    val entries: Map<Long, Long>,
)

/**
 * 周期切换结果：新周期目标 + 被冻结的旧周期归档。
 *
 * @param next 新周期生效目标。
 * @param archived 旧周期实绩归档；历史不并入新周期、不丢弃。
 */
data class GoalTargetSwitchResult(
    val next: GoalTargetSpec,
    val archived: GoalPeriodArchive,
)

/**
 * 目标设定纯计算内核：值清洗兜底、周期切换保留历史。
 *
 * 纯函数、确定性：同入参两次调用结果一致；无 I/O、无线程、无可变全局、无随机、不读系统钟。
 * 为什么把兜底与切换放同一对象：二者都是「目标设定」面的裁决，共享 measure/period 口径；
 * 与 `core.habit.DailyGoalRebalancePlanner` 的缺口摊还算法职责不同，不互相引用。
 */
object GoalTargetKeeper {

    /** 兜底原因：目标值非正（0 或负数）。 */
    const val REASON_NON_POSITIVE: String = "target-non-positive"

    /**
     * 清洗目标值：>0 直接采纳；≤0（含 0、负数）回落到「计量日默认 × 周期倍率」并留兜底原因。
     *
     * 为什么 ≤0 必须兜底：0 目标会让下游完成度除零，负目标语义非法；兜底后生效值恒 >0。
     *
     * @param rawValue 调用方填写的目标值。
     * @param measure 计量口径。
     * @param period 统计周期。
     */
    fun sanitize(rawValue: Long, measure: GoalMeasure, period: GoalPeriod): GoalTargetSpec {
        if (rawValue > 0) {
            return GoalTargetSpec(measure, period, rawValue, rawValue, null)
        }
        val fallback = measure.dailyDefault * period.dayMultiplier
        return GoalTargetSpec(measure, period, rawValue, fallback, REASON_NON_POSITIVE)
    }

    /**
     * 周期切换：旧周期实绩冻结为归档保留，新周期按给定新值（≤0 走兜底）重新起步。
     *
     * 为什么历史只冻结不迁移：日/周/月口径不同，并入新周期会污染完成度；旧账留档供回溯。
     *
     * @param current 当前生效目标。
     * @param newPeriod 切换后的周期。
     * @param history 当前周期已积累的逐日实绩（日键 → 已读量），原样冻结进归档。
     * @param newRawValue 新周期填入的目标值；≤0 走兜底。
     */
    fun switchPeriod(
        current: GoalTargetSpec,
        newPeriod: GoalPeriod,
        history: Map<Long, Long>,
        newRawValue: Long,
    ): GoalTargetSwitchResult {
        // 复制一份不可变快照：归档不随调用侧后续改 map 而漂移。
        val archive = GoalPeriodArchive(current.period, history.toMap())
        val next = sanitize(newRawValue, current.measure, newPeriod)
        return GoalTargetSwitchResult(next = next, archived = archive)
    }
}
