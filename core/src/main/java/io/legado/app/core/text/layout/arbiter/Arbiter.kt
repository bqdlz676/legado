package io.legado.app.core.text.layout.arbiter

/** 仲裁终态。 */
enum class ArbitrationStatus {

    /** 预算步数内冲突清空：所有保留规则不再互斥。 */
    CONVERGED,

    /** 达到步数上限仍有冲突：本层未收口，上交上层兜底（换页 / 缩注 / 降优先级）。 */
    OSCILLATING,

    /** 检出震荡复现后强制收口：只保最高优先级，其余让步。 */
    FORCED,
}

/**
 * 仲裁结果：终态、保住 / 让步规则、用步、末次冲突快照。
 *
 * [satisfied] 仍在争用位上被保住的规则；[conceded] 本轮让步出去的规则，id 不重复。
 * [conflicts] 收口 / 止算时的末次冲突快照；CONVERGED 时为空。
 */
data class ArbitrationResult(
    val status: ArbitrationStatus,
    val satisfied: List<Rule>,
    val conceded: List<Rule>,
    val steps: Int,
    val conflicts: List<Conflict>,
)

/**
 * 版面规则仲裁器：同页冲突按 priority 降序满足，被挤下的规则按 cost 升序让步；
 * 每让一步重算冲突集，直到无冲突、检出震荡强制收口或达到步数上限。
 *
 * 〔为什么注入重算函数〕本层不知道版面布局与量算，冲突由上层 detect 给出；
 * 仲裁器只决定谁让、让几步，不自己量空间。让步一步后必须重算，不沿用上一轮冲突集。
 */
object Arbiter {

    /** 默认步数上限：超过即判 OSCILLATING，不交还无限循环。 */
    const val DEFAULT_MAX_STEPS: Int = 8

    /**
     * @param rules 本页参与仲裁的规则；空集安全返回 CONVERGED。
     * @param maxSteps 让步步数上限；注入值必须 ≥1，≤0 按 1 兜底。
     * @param detect 重算冲突集：输入当前仍在争的规则，返回当前冲突列表。
     */
    fun arbitrate(
        rules: List<Rule>,
        maxSteps: Int = DEFAULT_MAX_STEPS,
        detect: (List<Rule>) -> List<Conflict>,
    ): ArbitrationResult {
        val budget = maxSteps.coerceAtLeast(1)
        val active = rules.toMutableList()
        val conceded = mutableListOf<Rule>()
        val recorder = Convergence.Recorder()
        var steps = 0

        while (steps < budget) {
            val conflicts = detect(active).filter { it.size >= 2 }
            if (conflicts.isEmpty()) {
                return ArbitrationResult(
                    ArbitrationStatus.CONVERGED,
                    active.toList(),
                    conceded.toList(),
                    steps,
                    emptyList(),
                )
            }

            // 震荡复现：同一冲突集第二次出现 → 强制收口，只保最高优先级。
            val repeated = conflicts.firstOrNull { recorder.observe(it) }
            if (repeated != null) {
                val forced = Convergence.resolveForced(repeated)
                if (forced != null) {
                    val (winner, losers) = forced
                    val freshLosers = losers.filterNot { loser ->
                        conceded.any { it.id == loser.id }
                    }
                    active.removeAll(losers)
                    conceded.addAll(freshLosers)
                    steps += 1
                }
                val remaining = detect(active).filter { it.size >= 2 }
                return ArbitrationResult(
                    ArbitrationStatus.FORCED,
                    active.toList(),
                    conceded.toList(),
                    steps,
                    remaining,
                )
            }

            // 让步候选：各冲突集第二名及以后；同一规则去重，让步取 cost 最小者。
            val losers = conflicts.flatMap { conflict ->
                Convergence.rank(conflict.competing).drop(1)
            }.distinctBy { it.id }
            if (losers.isEmpty()) break

            val victim = losers.minWith(
                compareBy({ it.cost }, { it.priority }),
            )
            active.remove(victim)
            conceded.add(victim)
            steps += 1
        }

        val finalConflicts = detect(active).filter { it.size >= 2 }
        val status = if (finalConflicts.isEmpty()) {
            ArbitrationStatus.CONVERGED
        } else {
            ArbitrationStatus.OSCILLATING
        }
        return ArbitrationResult(status, active.toList(), conceded.toList(), steps, finalConflicts)
    }
}
