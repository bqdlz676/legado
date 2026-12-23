package io.legado.app.ui.config.backuptool.bridge

import io.legado.app.core.host.importqueue.ImportQueueEvent
import io.legado.app.core.host.importqueue.ImportQueueHost
import io.legado.app.core.host.importqueue.ImportQueueStats
import io.legado.app.core.host.importqueue.ImportStage
import io.legado.app.core.host.importqueue.ImportState
import io.legado.app.core.host.importqueue.ImportMark
import io.legado.app.core.host.importqueue.ImportTask

/**
 * 导入队列槽位 app ↔ core 接线桥（纯 JVM，无容器 / 时钟 / IO 依赖）。
 *
 * 职责：把面板收集的导入任务与调度动作翻译成 core [ImportQueueHost] 队列事件；
 * 同路径判重、单运行槽抢占、收口身份校验（只认 runningId）与计数对账全部收口在 core，
 * 本桥不重复实现第二份调度规则。Host 为桥内部私有字段，构造缝可在测试替换。
 *
 * 口径边界：本桥只服务「备份与导入工具」面板；既有本地书导入 / 恢复流程保留未动，
 * 两者互不替换。
 */
class ImportQueueBridge(
    private val host: ImportQueueHost = ImportQueueHost(),
) {

    /** 批量入队；同路径已存在的任务判 DUPLICATE，不新增。 */
    fun enqueue(tasks: List<ImportTask>): ImportState = host.dispatch(ImportQueueEvent.Enqueue(tasks))

    /** 启动指定任务；已有运行任务时先把它置回 QUEUED（抢占）。 */
    fun start(id: String): ImportState = host.dispatch(ImportQueueEvent.Start(id))

    /** 收口当前运行任务为完成；只能作用于 runningId。 */
    fun finish(id: String): ImportState = host.dispatch(ImportQueueEvent.Finish(id))

    /** 收口当前运行任务为失败；只能作用于 runningId。 */
    fun fail(id: String, reason: String): ImportState = host.dispatch(ImportQueueEvent.Fail(id, reason))

    /** 收口当前运行任务为重复；只能作用于 runningId。 */
    fun markDuplicate(id: String): ImportState = host.dispatch(ImportQueueEvent.MarkDuplicate(id))

    /** 复位到初始快照；累计统计不清零。 */
    fun reset(): ImportState = host.dispatch(ImportQueueEvent.Reset)

    /** 当前队列快照（不可变，外部只读）。 */
    fun state(): ImportState = host.state

    /** 当前宿主显式状态枚举。 */
    fun stage(): ImportStage = host.stage

    /** 最近一次事件的处置标记。 */
    fun lastMark(): ImportMark = host.lastMark

    /** 最近一次可读提示码（无则 null）。 */
    fun lastHint(): String? = host.lastHint

    /** 最近一次失败原因（无则 null）。 */
    fun reason(): String? = host.reason

    /** 只读累计统计。 */
    fun stats(): ImportQueueStats = host.stats
}
