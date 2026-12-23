package io.legado.app.ui.config.backuptool.bridge

import io.legado.app.R
import io.legado.app.ui.config.backuptool.state.BackupScopeGroup
import io.legado.app.ui.config.backuptool.state.ExportGroupProgress
import io.legado.app.ui.config.backuptool.state.ExportItemStage
import io.legado.app.ui.config.backuptool.state.ExportResultRecord
import io.legado.app.ui.config.backuptool.state.ExportStage
import splitties.init.appCtx

/**
 * 导出进度与结果桥（X76 二期）：逐组进度推进 + 完成回显 / 失败留痕。
 *
 * 职责边界：
 *  - 只记录进度态与结果计数，不直读 DAO、不写包体；真实条目计数由 [BackupDataPort] 只读端口回填；
 *  - 打包落盘仍调既有 `Backup` 公开入口，本桥不另写压缩 / 序列化分支；
 *  - 进度百分比按已收口组数 / 总组数推算，单组失败不阻断其余组收口。
 *
 * 文案口径：阶段人读串经 appCtx.getString 取资源（纯 JVM 桥不内联中文），分组标题取枚举 labelRes。
 */
class BackupExportBridge {

    private val progresses = mutableListOf<ExportGroupProgress>()
    private var stage: ExportStage = ExportStage.Idle

    /** 发起导出：按选中组重置为 PENDING，整轮进 Running。 */
    fun begin(groups: List<BackupScopeGroup>) {
        progresses.clear()
        groups.forEach { group ->
            progresses += ExportGroupProgress(group, ExportItemStage.PENDING, 0)
        }
        stage = ExportStage.Running(appCtx.getString(R.string.backup_export_preparing), 0)
    }

    /** 标记某组进入读取 / 序列化。 */
    fun markRunning(group: BackupScopeGroup) {
        replace(group, ExportItemStage.RUNNING, count = 0)
        val label = appCtx.getString(group.labelRes)
        stage = ExportStage.Running(appCtx.getString(R.string.backup_export_running, label), percent())
    }

    /** 标记某组完成并回填真实条目数。 */
    fun markDone(group: BackupScopeGroup, entryCount: Int) {
        replace(group, ExportItemStage.DONE, count = entryCount)
        val label = appCtx.getString(group.labelRes)
        stage = ExportStage.Running(appCtx.getString(R.string.backup_export_done, label), percent())
    }

    /** 标记某组失败；原因汇总进失败留痕，不中断其余组。 */
    fun markFailed(group: BackupScopeGroup, reason: String) {
        replace(group, ExportItemStage.FAILED, count = 0)
        val label = appCtx.getString(group.labelRes)
        stage = ExportStage.Running(
            appCtx.getString(R.string.backup_export_group_failed, label, reason),
            percent(),
        )
    }

    /** 整轮完成：收口文件名 / 体积 / 条目数与分组明细。 */
    fun finish(fileName: String, totalBytes: Long, entryCount: Int) {
        val record = ExportResultRecord(
            fileName = fileName,
            totalBytes = totalBytes,
            entryCount = entryCount,
            perGroup = progresses.toList(),
        )
        stage = ExportStage.Done(record)
    }

    /** 整轮失败：收口人读原因；已选范围在重试路径上保留。 */
    fun fail(message: String) {
        stage = ExportStage.Failed(message)
    }

    /** 当前整轮状态只读快照。 */
    fun snapshot(): ExportStage = stage

    /** 逐组进度明细只读副本。 */
    fun progresses(): List<ExportGroupProgress> = progresses.toList()

    /** 已收口（完成 / 失败）组数占比，夹到 0..100。 */
    private fun percent(): Int {
        if (progresses.isEmpty()) return 0
        val settled = progresses.count {
            it.stage == ExportItemStage.DONE || it.stage == ExportItemStage.FAILED
        }
        return (settled * 100 / progresses.size).coerceIn(0, 100)
    }

    private fun replace(group: BackupScopeGroup, stage: ExportItemStage, count: Int) {
        val index = progresses.indexOfFirst { it.group == group }
        if (index < 0) return
        progresses[index] = ExportGroupProgress(group, stage, count)
    }
}
