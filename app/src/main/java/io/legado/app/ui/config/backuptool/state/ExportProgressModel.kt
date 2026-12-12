package io.legado.app.ui.config.backuptool.state

/**
 * 单组导出进度：待处理 → 进行中 → 完成 / 失败；单组失败不阻塞其余组收口。
 */
enum class ExportItemStage {
    /** 尚未轮到。 */
    PENDING,

    /** 正在读取该组 DAO 切片并入计划。 */
    RUNNING,

    /** 该组条目已计入导出计划。 */
    DONE,

    /** 该组读取 / 序列化失败；原因由导出桥留痕。 */
    FAILED,
}

/**
 * 单组进度记录（不可变）。
 *
 * @param group 备份分组。
 * @param stage 该组当前进度态。
 * @param entryCount 该组真实条目数（读库成功后回填；读不到回落 0）。
 */
data class ExportGroupProgress(
    val group: BackupScopeGroup,
    val stage: ExportItemStage,
    val entryCount: Int,
)

/**
 * 导出整轮状态机：空闲 → 运行（阶段名 + 百分比）→ 完成（结果记录）/ 失败（人读原因）。
 * 与 `ui2.backuppage.state.BackupUiState` 同形但独立：本面板不引用 ui2 包，避免跨域耦合。
 */
sealed interface ExportStage {

    /** 空闲：尚未发起导出。 */
    data object Idle : ExportStage

    /** 运行中：[stageLabel] 人读阶段名，[percent] 0..100。 */
    data class Running(val stageLabel: String, val percent: Int) : ExportStage

    /** 完成：[record] 回显文件名 / 体积 / 条目数与分组明细。 */
    data class Done(val record: ExportResultRecord) : ExportStage

    /** 失败：[message] 人读错误说明；已选范围在重试路径上保留。 */
    data class Failed(val message: String) : ExportStage
}

/**
 * 导出完成结果记录（不可变）。
 *
 * @param fileName 产物文件名（含日期段与设备名，口径同 `Backup.zipFileNameFor`）。
 * @param totalBytes 产物字节量；取不到落 0，不猜体积。
 * @param entryCount 本轮计入计划的条目总数。
 * @param perGroup 分组明细，顺序与分组枚举一致。
 */
data class ExportResultRecord(
    val fileName: String,
    val totalBytes: Long,
    val entryCount: Int,
    val perGroup: List<ExportGroupProgress>,
)

/** 体积格式化：B / KB / MB 三档，1024 进位；负输入按 0，不抛异常。 */
fun formatBackupBytes(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return when {
        safe < KB -> "$safe B"
        safe < MB -> "${safe / KB} KB"
        else -> "${safe / MB} MB"
    }
}

private const val KB = 1024L
private const val MB = 1024L * KB
