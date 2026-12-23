package io.legado.app.ui.config.backuptool.state

/**
 * 导入兜底阶段机：空闲 → 预检通过 → 运行中 → 失败留痕；成功收口由导入队列面板回显。
 */
enum class FallbackStage {
    /** 空闲：尚未选择备份包。 */
    IDLE,

    /** 预检通过，等待用户三选决策。 */
    PRECHECKED,

    /** 恢复动作在途。 */
    RUNNING,

    /** 中断失败：留痕原因与回滚口径。 */
    FAILED,
}

/**
 * 失败兜底留痕（不可变）。
 *
 * 数据安全口径：导入中断不得破坏现有数据——未落地条目保持原状；已落地条目按恢复前快照回滚，
 * 回滚中途再失败的部分标待人工，不抛错。字段对齐 core `RollbackGuard` 收尾结果。
 *
 * @param reason 失败原因（人读短句；异常 localizedMessage 或类名兜底）。
 * @param rollbackMark 回滚收尾标记：全回滚完成 / 部分待人工 / 无可回滚步骤。
 * @param rolledBack 已成功回滚实体（保持回滚顺序）。
 * @param pendingManual 中途再失败、保留现场待人工处理的实体。
 * @param preservedNote 原数据保留说明，固定兜底文案，不留白。
 */
data class RestoreFailure(
    val reason: String,
    val rollbackMark: String,
    val rolledBack: List<String>,
    val pendingManual: List<String>,
    val preservedNote: String,
)

/**
 * 兜底快照（不可变）。
 *
 * @param stage 当前兜底阶段。
 * @param failure 失败留痕；非 FAILED 态为 null。
 */
data class FallbackSnapshot(
    val stage: FallbackStage,
    val failure: RestoreFailure?,
) {
    companion object {
        /** 空闲基线：阶段 IDLE，无失败留痕。 */
        val IDLE: FallbackSnapshot = FallbackSnapshot(FallbackStage.IDLE, null)
    }
}
