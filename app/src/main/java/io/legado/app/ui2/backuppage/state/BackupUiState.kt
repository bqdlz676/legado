package io.legado.app.ui2.backuppage.state

/**
 * 备份页四态契约。纯 Kotlin sealed interface，渲染层按穷尽 `when` 分派，
 * 不允许出现第五个隐式分支；每态都有人读标题与明确的重试可否（见 [canRetry]）。
 *
 * 状态流转：Idle 发起备份 → Running 逐阶段上报 → Done 落摘要 / Failed 留错误说明；
 * 失败与空闲可重新发起，运行中与完成态不重复触发重试。
 */
sealed interface BackupUiState {

    /** 空闲态：尚未发起备份，展示范围选择与两个入口按钮。 */
    data object Idle : BackupUiState

    /** 运行态：[stage] 是人读阶段名（打包书籍 / 写入封面 …），[percent] 0..100。 */
    data class Running(val stage: String, val percent: Int) : BackupUiState

    /** 完成态：[report] 为本次备份摘要；摘要缺失时由历史列表 / 空态兜底，不留空块。 */
    data class Done(val report: BackupReport?) : BackupUiState

    /** 失败态：[msg] 是人读错误说明；可重试，已选范围在重试路径上保留。 */
    data class Failed(val msg: String) : BackupUiState

    /** 顶栏 / 骨架位展示的人读标题，四态各有兜底文案，不留空。 */
    fun headline(): String = when (this) {
        Idle -> "备份与恢复"
        is Running -> if (stage.isBlank()) "备份进行中…" else stage
        is Done -> "备份完成"
        is Failed -> "备份失败"
    }

    /** 当前态是否允许点重试：运行中与完成态不可重试；空闲与失败态可重试。 */
    fun canRetry(): Boolean = when (this) {
        Idle -> true
        is Running -> false
        is Done -> false
        is Failed -> true
    }
}

/**
 * 备份完成摘要：件数与体积供历史列表、预览卡复用；
 * 时间字符串由上层格式化（时区 / 相对时长）后填入，本件不读系统时钟。
 */
data class BackupReport(
    val createdAt: String,
    val itemCount: Int,
    val totalBytes: Long,
)
