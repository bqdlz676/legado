package io.legado.app.core.syncmigrate.rollback

/**
 * 分步回退状态机：从栈顶向下逆退，遇失败停在最近一致点，遇不可逆步骤标记只读（纯 JVM 内核）。
 *
 * 逆退顺序：栈顶（最近一步）先逆，依次向栈底；已逆退步骤按逆退先后列入结论的 undone 清单。
 * 口径：
 * - 栈空 → [RollbackOutcome.Failed]，无可回退一致点。
 * - 某步逆操作执行失败（[failedLabel] 命中）→ 已逆退前缀落地，该步记为阻断，出部分回退。
 * - 某步不可逆 → 已逆退前缀落地，该步标签锁只读，出只读锁定；只读即不再尝试逆退。
 * - 全部可逆且无失败 → 全量回退。
 * 时间戳一律 [nowMs] 入参；本件不读系统时钟、不碰 IO、不起线程。
 */
object RollbackMachine {

    /**
     * 执行一次回退决策。
     *
     * @param stack 当前逆操作栈。
     * @param failedLabel 本次逆操作失败的步骤标签；null 表示无失败。
     * @param nowMs 决策时间戳（毫秒）；不得为负。
     */
    fun rollback(
        stack: RollbackStack,
        failedLabel: String? = null,
        nowMs: Long,
    ): RollbackOutcome {
        require(nowMs >= 0L) { "时间戳不得为负: $nowMs" }
        if (stack.isEmpty()) {
            return RollbackOutcome.Failed(reason = "空栈无可回退步骤", atMs = nowMs)
        }

        val undone = mutableListOf<RollbackStep>()
        // 从栈顶向栈底遍历；steps 末位是栈顶。
        for (step in stack.steps.asReversed()) {
            when {
                step.label == failedLabel -> {
                    // 逆操作失败：停在最近一致点，阻断步保留，不再向下逆退。
                    return RollbackOutcome.PartialRollback(
                        undone = undone.toList(),
                        blocked = step,
                        atMs = nowMs,
                    )
                }
                !step.reversible -> {
                    // 不可逆：前缀已逆退，该步锁只读，禁止二次尝试。
                    return RollbackOutcome.ReadOnlyLocked(
                        undone = undone.toList(),
                        lockedField = step.label,
                        reason = "步骤不可逆，回退停止并标记只读",
                        atMs = nowMs,
                    )
                }
                else -> undone.add(step)
            }
        }

        return RollbackOutcome.RolledBack(undone = undone.toList(), atMs = nowMs)
    }
}
