package io.legado.app.ui.log

/**
 * 运行日志分卷切割与保留份数判定的状态模型、集中阈值与封闭结论族（纯 Kotlin，零平台依赖）。
 *
 * 为什么存在：日志落盘前，接线层需要一份不碰文件系统、不起线程、不删文件的纯数值规划——
 * 给定已归档卷清单、当前卷字节量、切分阈值与保留份数，确定性产出「是否闭当前卷开新卷、
 * 哪些最旧归档卷超出保留份数应清理、当前卷始终保留」的计划快照。非法输入（当前卷大小为负、
 * 保留份数为负、阈值非正、消息体为负、卷名为空、卷名重复、单条消息超过阈值）与空清单
 * 分别落 sealed 拒绝态或确定序，禁 `null`、禁静默降级、禁默认值兜底。纯函数规划器见
 * [LogRotatePlanner]，本件只承载归档卷模型、阈值常量与结论类型。
 *
 * 〔分域边界（W22）〕本件只管分卷与保留份数的数值判定；日志写入、文件命名、压缩归档、
 * 崩溃落盘归接线层（`app/help/CrashHandler` 等）；备份包分卷归 `ui/backup/BackupShardPlanner`，
 * 批注导出分卷归 `core/annotate/ExportVolumeSplitter`，词库分片归 `core/dict/DictSharder`，
 * 各域口径不同、互不引用；本件不读时钟、不持有平台类型。
 *
 * 〔纯度承诺〕不 import `android.*` / `androidx.*`；同包 `io.legado.app.ui.log` 内类型
 * 直接引用，不跨包引平台 API。
 */

// ─────────────────────────── 集中阈值 ───────────────────────────

/**
 * 日志分卷集中阈值：魔法数只在此处出现一次，改口径只改本对象，规划器与测试都回源这里。
 * 数值口径锚点见各常量 KDoc；规格未给的标兜底理由。
 */
object LogRotateLimits {

    /**
     * 单卷切分字节阈值缺省值：1MB。
     *
     * 〔W21 兜底取值〕规格切片检索「日志 / 分卷 / 滚动 / 卷名 / 保留份数」，未命中运行日志
     * 分卷阈值条文；既有备份域单卷阈值先例 `core/src/main/java/io/legado/app/core/backup/
     * BackupSegmenter.kt:28` 为 4MB（备份条目批次），运行日志为小体量文本流，单卷滚动节奏
     * 应比备份批次更密，故取 1MB 一档；B 段若规格补日志体积口径，只改本常量。
     */
    const val DEFAULT_SPLIT_THRESHOLD_BYTES: Long = 1L * 1024L * 1024L

    /**
     * 归档卷保留份数缺省值：5 份。
     *
     * 〔W21 兜底取值〕规格与既有日志件均无「归档卷保留份数」条文；取 5：当前卷之外保留
     * 最近 5 个已归档卷，超出的最旧卷按规划结果交接线层清理；保留份数为 0 属确定语义，
     * 只留当前卷，不视为非法配置。规格补口径后回填此处。
     */
    const val DEFAULT_KEEP_COUNT: Int = 5
}

// ─────────────────────────── 归档卷模型 ───────────────────────────

/**
 * 已归档日志卷快照（只读入参，规划器不回写、不就地改动）。
 *
 * @property name 卷名；空白（trim 后为空）在守卫闸落 [LogRotatePlanResult.EmptyVolumeName]，
 *   同名重复在守卫闸落 [LogRotatePlanResult.DuplicateVolumeName]。
 * @property sizeBytes 该归档卷已写字节数；字节口径一律用 [Long]，不与 [Int] 混算。
 */
data class LogVolume(
    val name: String,
    val sizeBytes: Long,
)

// ─────────────────────────── 规划结论族 ───────────────────────────

/**
 * 分卷与清理计划封闭结论：已出计划，或七类拒绝态互斥；禁 `null` 兜底、禁静默降级。
 *
 * 消费方按 sealed 分支穷尽；任一拒绝态为终态，后续重算按新入参走。
 */
sealed interface LogRotatePlanResult {

    /**
     * 计划就绪：守卫闸全部通过，切卷与清理名单已定格。
     *
     * @property rotate 是否闭当前卷并开新卷：当前卷字节量达到阈值即为真；规划器不替接线层
     *   命名新卷，新卷命名由接线层在落盘侧完成。
     * @property archived 受检归档卷清单，次序与入参一致（最旧在前、最新在后）。
     * @property retained 清理后保留的归档卷；长度 ≤ 保留份数，取最新的若干份。
     * @property toDelete 应由接线层清理的归档卷名清单；按最旧在前的次序排列，规划器不删文件。
     */
    data class Planned(
        val rotate: Boolean,
        val archived: List<LogVolume>,
        val retained: List<LogVolume>,
        val toDelete: List<String>,
    ) : LogRotatePlanResult

    /** 当前卷大小为负：负体积不是合法卷量；不按 0 静默兜底。 */
    data class InvalidCurrentSize(val reason: String, val currentSize: Long) : LogRotatePlanResult

    /** 保留份数为负：负份数切不出保留序；保留份数为 0 是确定语义，不走本拒绝态。 */
    data class InvalidKeepCount(val reason: String, val keepCount: Int) : LogRotatePlanResult

    /** 切分阈值非正：阈值为零或负，无法判定卷界；不按默认阈值静默兜底。 */
    data class InvalidThreshold(val reason: String, val threshold: Long) : LogRotatePlanResult

    /** 待写入消息体为负：负消息体不是合法输入；不按 0 兜底。 */
    data class InvalidMessageSize(val reason: String, val messageBytes: Long) : LogRotatePlanResult

    /** 卷名为空：trim 后为空串；[offendingIndex] 为涉事归档卷 0 起始下标。 */
    data class EmptyVolumeName(val reason: String, val offendingIndex: Int) : LogRotatePlanResult

    /** 卷名重复：同一卷名在归档清单中出现多次；[duplicates] 为重复卷名升序列表。 */
    data class DuplicateVolumeName(val reason: String, val duplicates: List<String>) : LogRotatePlanResult

    /** 单条消息超过切分阈值：阈值装不下一条消息，任何一卷都会立刻超限；整单拒绝分流。 */
    data class MessageExceedsThreshold(
        val reason: String,
        val messageBytes: Long,
        val threshold: Long,
    ) : LogRotatePlanResult
}
