package io.legado.app.core.syncmigrate.rollback

/**
 * 回退结论封闭族：全量回退 / 部分回退 / 不可逆只读锁定 / 失败（纯 JVM 不可变）。
 *
 * 为什么分四型：全量回退可继续迁移；部分回退停在最近一致点待人工处理；不可逆步骤锁只读
 * 防止二次尝试把数据改坏；失败表示没有可回退的一致点。四型处置路径不同，混在一条结果里
 * 会让上层误判可继续。
 */
sealed interface RollbackOutcome {

    /** 结论时间戳（毫秒）；由调用方入参透传，本件不读系统时钟。 */
    val atMs: Long

    /** 全部步骤可逆，逆操作逐条执行完毕，栈已清空。 */
    data class RolledBack(
        val undone: List<RollbackStep>,
        override val atMs: Long,
    ) : RollbackOutcome

    /** 回退到最近一致点：可逆前缀已逆退，[blocked] 一步逆操作失败，该步及之下状态保留。 */
    data class PartialRollback(
        val undone: List<RollbackStep>,
        val blocked: RollbackStep,
        override val atMs: Long,
    ) : RollbackOutcome

    /** 遇到不可逆步骤：前缀可逆步骤已逆退，[lockedField] 标记只读，禁止再次尝试回退。 */
    data class ReadOnlyLocked(
        val undone: List<RollbackStep>,
        val lockedField: String,
        val reason: String,
        override val atMs: Long,
    ) : RollbackOutcome

    /** 无可回退的一致点（空栈或入参非法），未改动任何状态。 */
    data class Failed(
        val reason: String,
        override val atMs: Long,
    ) : RollbackOutcome
}
