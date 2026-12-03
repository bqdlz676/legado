package io.legado.app.ui.backup

/**
 * 备份包分卷规划状态机：条目尺寸序列 → 卷切分方案的模型、阈值与封闭结论族，纯 Kotlin 纯规则内核。
 *
 * 为什么存在：打包备份前，接线层需要一份不碰压缩、不碰加密、不碰写盘的纯数值规划——给定一批
 * 待备份条目的尺寸序列与两道上限（单卷字节阈值、单卷条目条数上限），确定性产出每卷的起止下标、
 * 字节合计与卷序号；非法输入（阈值非正、条目负体积、空序列）与卷序异常（非 1 起始、跳号、重复）
 * 一律落 sealed 拒绝态或确定序，禁 `null`、禁静默降级、禁默认值兜底。贪心装卷的纯函数实现见
 * [BackupShardPlanner]，本件只承载条目 / 卷区间模型、阈值常量与结论类型。
 *
 * 〔分域边界〕本件只管分卷数值规划与卷序 / 容量封闭判定；压缩打包、加密档位、落盘与还原接线
 * 归 `app/help/storage/Backup.kt` / `Restore.kt`；core 侧 `core/backup/BackupSegmenter.kt`
 * 管切段 + FNV 校验值 + 回包校验，`core/annotate/ExportVolumeState.kt` 管批注导出分卷（字符口径、
 * 带卷名与总卷数上限），二者与本件正交、互不引用；本件不读时钟、不起线程、不持有平台类型。
 *
 * 〔纯度承诺〕不 import `android.*` / `androidx.*`；同包 `io.legado.app.ui.backup` 内类型
 * 直接引用，不跨包引平台 API。
 */

// ─────────────────────────── 集中阈值 ───────────────────────────

/**
 * 备份分卷集中阈值：魔法数只在此处出现一次，改口径只改本对象，规划器与测试都回源这里。
 * 数值口径锚点见各常量 KDoc；规格未给的标兜底理由。
 */
object BackupShardLimits {

    /**
     * 单卷字节阈值缺省值：4MB。
     *
     * 〔W21 锚点〕既有备份域阈值常量 `core/src/main/java/io/legado/app/core/backup/BackupSegmenter.kt:28`
     * `DEFAULT_SEGMENT_BYTES_LIMIT = 4L * 1024L * 1024L`（4MB）；本件为备份包分卷规划，字节
     * 口径沿用同一档，避免备份域出现两套单卷字节阈值。规格切片已检索「分卷 / 分片 / 备份包 / 单卷 /
     * 卷序」，命中条目均为字体 CJK 子集分片，与备份分卷无关，无规格条文可另锚。
     */
    const val DEFAULT_VOLUME_BYTES_LIMIT: Long = 4L * 1024L * 1024L

    /**
     * 单卷条目条数上限缺省值：500 条 / 卷。
     *
     * 〔W21 兜底〕规格切片与既有备份件（`app/help/storage/BackupConfig.kt` 等）均无「单卷条目
     * 条数上限」条文；既有同域小件口径可参照：`core/annotate/ExportVolumeState.kt:41`
     * `DEFAULT_ENTRIES_PER_VOLUME = 20`（批注导出小批次），大表硬顶先例
     * `core/src/main/java/io/legado/app/core/lang/TextNormalizer.kt:59` 2_000_000（输入长度硬顶）。
     * 备份批次含书库 / 章节 / 书签 / 批注 / 进度多类条目，体量远大于批注小批次，故取 500：字节
     * 阈值先到先闭卷，条数上限是第二道防失控闸，避免单卷条目条数无限膨胀；B 段若规格补条目条数
     * 口径，只改本常量。
     */
    const val DEFAULT_MAX_ENTRIES_PER_VOLUME: Int = 500
}

// ─────────────────────────── 规划产物模型 ───────────────────────────

/**
 * 切出的单个备份卷：不可变纯数据，只携带数值区间与合计，不带条目正文、不带校验值。
 *
 * @property volumeNo 卷序号，1 起始；与条目下标不同源，规划结果按它对齐校验。
 * @property startIndex 本卷起始条目下标（0 起始，含）。
 * @property endIndexExclusive 本卷结束条目下标（不含）；[startIndex] 到 [endIndexExclusive]
 *   即本卷条目区间，相邻卷首尾相接、不重叠、不留空。
 * @property entryCount 本卷条目条数；等于 [endIndexExclusive] - [startIndex]。
 * @property byteTotal 本卷条目字节合计；等于区间内各条目尺寸之和。
 */
data class BackupShardRange(
    val volumeNo: Int,
    val startIndex: Int,
    val endIndexExclusive: Int,
    val entryCount: Int,
    val byteTotal: Long,
)

// ─────────────────────────── 分卷规划结论族 ───────────────────────────

/**
 * 分卷规划封闭结论：已出方案，或五类拒绝态互斥；禁 `null` 兜底、禁静默降级。
 */
sealed interface BackupShardPlanResult {

    /**
     * 规划成功：卷清单按输入顺序排好，序号从 1 连续递增，区间首尾相接。
     *
     * @property ranges 卷清单；每卷起止下标、条目数与字节合计齐备。
     * @property totalEntries 输入条目总数。
     * @property totalBytes 全部条目字节合计。
     */
    data class Planned(
        val ranges: List<BackupShardRange>,
        val totalEntries: Int,
        val totalBytes: Long,
    ) : BackupShardPlanResult

    /** 总条目为空：尺寸序列为空，无可分卷内容；上层走空状态提示，不得解释为已切出空卷。 */
    data class EmptyInput(val reason: String) : BackupShardPlanResult

    /** 单卷字节阈值非法：阈值为零或负，无法判定卷界；不按 0 或默认阈值静默兜底。 */
    data class InvalidBytesLimit(val reason: String, val limit: Long) : BackupShardPlanResult

    /** 单卷条目条数上限非法：上限为零或负，装卷口径无法成立；不按默认条数兜底。 */
    data class InvalidEntriesPerVolumeLimit(val reason: String, val limit: Int) : BackupShardPlanResult

    /** 条目大小为负：负体积不是合法条目；[offendingIndices] 为涉事条目 0 起始下标，升序。 */
    data class InvalidEntrySize(val reason: String, val offendingIndices: List<Int>) : BackupShardPlanResult
}

// ─────────────────────────── 卷序判定结论族 ───────────────────────────

/**
 * 卷序封闭判定：序列有效定序，或三类卷序异常互斥；供规划结果与外部回灌卷清单统一走同一套判定。
 */
sealed interface BackupShardOrderState {

    /** 定序：卷序号从 1 起始、相邻连续、无重复；[volumeNos] 按卷清单顺序列出。 */
    data class Ordered(val volumeNos: List<Int>) : BackupShardOrderState

    /** 卷序非 1 起始：首卷号不是 1；[firstVolumeNo] 为实收首卷号。 */
    data class NotStartingAtOne(val reason: String, val firstVolumeNo: Int) : BackupShardOrderState

    /** 卷序跳号：相邻两处出现断号；[expectedVolumeNo] 为期望号，[actualVolumeNo] 为实收号。 */
    data class HasGap(val reason: String, val expectedVolumeNo: Int, val actualVolumeNo: Int) : BackupShardOrderState

    /** 卷号重复：同一卷号在清单中出现多次；[duplicates] 为重复卷号升序列表。 */
    data class DuplicateVolume(val reason: String, val duplicates: List<Int>) : BackupShardOrderState
}

// ─────────────────────────── 单卷容量判定结论族 ───────────────────────────

/**
 * 容量超限定位项：某卷条目条数超过单卷条数上限。
 *
 * @property volumeNo 涉事卷序号。
 * @property entryCount 该卷实测条目条数。
 * @property limit 生效的单卷条数上限。
 */
data class OffendingVolume(
    val volumeNo: Int,
    val entryCount: Int,
    val limit: Int,
)

/** 单卷容量封闭判定：全部在限内，或存在超限卷；禁 `null` 兜底。 */
sealed interface BackupShardCapacityResult {

    /** 容量在限内：[volumeCount] 受检卷数。 */
    data class CapacityOk(val volumeCount: Int) : BackupShardCapacityResult

    /** 条目数超单卷上限：[offending] 列出全部超限卷及其实测条数与上限。 */
    data class OverEntriesPerVolumeLimit(
        val reason: String,
        val offending: List<OffendingVolume>,
    ) : BackupShardCapacityResult
}
