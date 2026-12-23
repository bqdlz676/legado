package io.legado.app.ui.config.backuptool.bridge

import io.legado.app.R
import io.legado.app.core.backup.restore.rollback.RollbackOutcome
import io.legado.app.ui.config.backuptool.state.FallbackSnapshot
import io.legado.app.ui.config.backuptool.state.FallbackStage
import io.legado.app.ui.config.backuptool.state.ImportDecision
import io.legado.app.ui.config.backuptool.state.PrecheckResult
import io.legado.app.ui.config.backuptool.state.RestoreFailure
import splitties.init.appCtx

/**
 * 导入预检 / 决策 / 兜底桥（X76 二期）：预检结果留档、三选决策登记、失败回滚口径收口。
 *
 * 职责边界：
 *  - 预检条目与冲突由 [BackupDataPort] 只读端口读出；本桥只持有预检快照与用户决策；
 *  - 实际恢复落地仍走既有 `Restore` 公开入口，本桥不另写恢复器；
 *  - 失败兜底不抛错：未落地条目保持原状，已落地条目按恢复前快照回滚，回滚中途再失败的部分
 *    标待人工；回滚收尾标记对齐 core `RollbackGuard` 结果。
 *
 * 文案口径：兜底说明串经 appCtx.getString 取资源（纯 JVM 桥不内联中文）。
 */
class BackupImportBridge {

    private var precheck: PrecheckResult? = null
    private var decision: ImportDecision? = null
    private var failure: RestoreFailure? = null
    private var stage: FallbackStage = FallbackStage.IDLE

    /** 登记预检结果；有表头 / 条目数 / 冲突清单后进入待决策态。 */
    fun loadPrecheck(result: PrecheckResult) {
        precheck = result
        decision = null
        stage = FallbackStage.PRECHECKED
    }

    /** 用户三选：覆盖 / 跳过 / 取消。 */
    fun choose(decision: ImportDecision) {
        this.decision = decision
    }

    /** 恢复动作在途。 */
    fun beginRestore() {
        stage = FallbackStage.RUNNING
    }

    /**
     * 收口失败留痕：异常原因 + 回滚守卫结果。
     *
     * @param reason 人读失败原因；异常 message 为空时落类名兜底。
     * @param outcome 回滚守卫结果；null 表示尚未进入回滚段，回滚清单按空收口。
     */
    fun fail(reason: String, outcome: RollbackOutcome? = null) {
        failure = RestoreFailure(
            reason = reason.ifBlank { appCtx.getString(R.string.backup_import_reason_unknown) },
            rollbackMark = outcome?.mark?.name ?: "NOT_EXECUTED",
            rolledBack = outcome?.rolledBack.orEmpty(),
            pendingManual = outcome?.pendingManual.orEmpty(),
            preservedNote = appCtx.getString(R.string.backup_import_preserved_note),
        )
        stage = FallbackStage.FAILED
    }

    /** 复位：清空预检 / 决策 / 失败留痕，回到空闲基线。 */
    fun reset() {
        precheck = null
        decision = null
        failure = null
        stage = FallbackStage.IDLE
    }

    /** 当前预检结果；未预检为 null。 */
    fun precheck(): PrecheckResult? = precheck

    /** 当前用户决策；未决策为 null。 */
    fun decision(): ImportDecision? = decision

    /** 兜底阶段快照只读视图。 */
    fun snapshot(): FallbackSnapshot = FallbackSnapshot(stage, failure)
}
