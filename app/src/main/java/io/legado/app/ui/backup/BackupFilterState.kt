package io.legado.app.ui.backup

/**
 * 备份条目排除规则与容量预估判定状态机：类别白 / 黑名单匹配、按类别汇总预估、整包容量闸的
 * 模型、阈值与封闭结论族，纯 Kotlin 纯规则内核。
 *
 * 为什么存在：打包备份前，接线层需要一份不碰压缩、不碰加密、不碰写盘的纯规则判定——给定一批
 * 待备份条目的类别与尺寸、一份类别规则集、一道整包字节上限，确定性产出「保留条目 / 排除条目 /
 * 各类别字节合计 / 超出量」；非法输入（类别空名、类别重复登记、上限非正、条目负体积）与
 * 筛选后空集、超容量一律落 sealed 拒绝态或确定序，禁 `null`、禁静默降级、禁默认值兜底。
 * 匹配与汇总的纯函数实现见 [BackupFilterPlanner]，本件只承载条目 / 规则集模型、阈值常量与
 * 结论类型。
 *
 * 〔匹配口径·确定序〕
 * - 类别名先 `trim()` 规范化再比对；比对为精确串、大小写敏感，不做别名归并。
 * - 黑名单先剔，白名单后筛；同一类别同时命中两份名单时黑名单优先（该条排除），并在结论
 *   notes 留痕，不静默吞掉冲突。
 * - 白名单 / 黑名单列表为空表表示该规则不启用（不限制），与「名单里没有任何类别」同口径。
 *
 * 〔分域边界〕本件只管条目级规则匹配与预估汇总；贪心装卷与单卷两道闸归同包
 * [BackupShardPlanner] / [BackupShardState]；切段、FNV 校验值与回包校验归
 * `core/backup/BackupSegmenter.kt`；恢复前版本兼容裁决归 `core/backup/BackupRestoreArbiter.kt`；
 * 字节数值 → 单位串换算归 `ui/file/FileSizeFormatFormatter.kt`；设置项互斥 / 依赖联动归
 * `ui/config/SettingRuleResolver.kt`。本件不读时钟、不起线程、不持有平台类型。
 *
 * 〔纯度承诺〕不 import `android.*` / `androidx.*`；同包 `io.legado.app.ui.backup` 内类型
 * 直接引用，不跨包引平台 API。
 */

// ─────────────────────────── 集中阈值 ───────────────────────────

/**
 * 备份条目筛选集中阈值：魔法数只在此处出现一次，改口径只改本对象，规划器与测试都回源这里。
 * 数值口径锚点见各常量 KDoc；规格未给的标兜底理由。
 */
object BackupFilterLimits {

    /**
     * 整批备份预估字节上限缺省值：4MB。
     *
     * 〔W21 锚点〕既有备份域体积基线 `core/src/main/java/io/legado/app/core/backup/BackupSegmenter.kt:28`
     * `DEFAULT_SEGMENT_BYTES_LIMIT = 4L * 1024L * 1024L`（4MB 单段上限）。规格切片已检索
     * 「备份 / 容量 / 上限 / 预估 / 整包」，无「整包备份容量上限」条文；本件兜底沿用同一档 4MB
     * 体积基线，避免备份域出现两套字节阈值口径。本件闸口是「排除后保留条目预估总量」的整包闸，
     * 与单段切段闸同档不同层：切段闸管单段装不下，本件管整包超量并回报超出量。B 段若规格补
     * 整包口径，只改本常量。
     */
    const val DEFAULT_PACKAGE_BYTES_LIMIT: Long = 4L * 1024L * 1024L
}

// ─────────────────────────── 规则与条目模型 ───────────────────────────

/**
 * 待备份条目（不可变纯数据；判定函数只读它，不就地改字段）。
 *
 * @property category 条目类别名；空白（`trim()` 后为空）落 [BackupFilterResult.EmptyCategoryName]。
 * @property label 条目回源名（书名 / 章节名 / 书签摘录等），仅用于拒绝态留痕与核对。
 * @property byteSize 预估字节量；负数落 [BackupFilterResult.InvalidEntrySize]，零字节合法可保留。
 */
data class BackupFilterEntry(
    val category: String,
    val label: String,
    val byteSize: Long,
)

/**
 * 排除规则集（不可变纯数据；判定函数只读它）。
 *
 * @property allowedCategories 白名单类别表；空表表示不启用白名单（不限制保留范围）。
 * @property excludedCategories 黑名单类别表；空表表示不启用黑名单（不限制排除范围）。
 */
data class BackupFilterRuleSet(
    val allowedCategories: List<String> = emptyList(),
    val excludedCategories: List<String> = emptyList(),
)

/**
 * 类别字节合计项：保留条目按类别汇总的结果，不可变纯数据。
 *
 * @property category 类别名（已 `trim()` 规范化）。
 * @property byteTotal 该类别保留条目字节合计；等于该类各条目 [BackupFilterEntry.byteSize] 之和。
 */
data class CategoryByteTotal(
    val category: String,
    val byteTotal: Long,
)

// ─────────────────────────── 筛选判定结论族 ───────────────────────────

/**
 * 筛选与预估封闭结论：已出保留 / 排除方案，或七类拒绝态互斥；禁 `null` 兜底、禁静默降级。
 *
 * 拒绝态覆盖任务书六类边界：类别空名 [EmptyCategoryName]、类别重复登记 [DuplicateCategory]、
 * 容量上限非正 [InvalidCapacityLimit]、条目尺寸为负 [InvalidEntrySize]、白黑名单双命中走
 * 确定序（黑名单优先，留痕于 [Accepted.notes] / [OverCapacity.notes]）、全部排除后空集
 * [EmptyAfterFilter]；另加空输入 [EmptyInput] 与超容量 [OverCapacity]。
 */
sealed interface BackupFilterResult {

    /**
     * 判定通过：保留条目在限内，排除条目与各类别合计齐备。
     *
     * @property kept 保留条目，保输入顺序。
     * @property excluded 排除条目，保输入顺序。
     * @property byCategory 保留条目按类别汇总；类别按首次出现顺序排列。
     * @property keptBytes 保留条目字节合计；等于 [kept] 各条目尺寸之和。
     * @property excludedBytes 排除条目字节合计；等于 [excluded] 各条目尺寸之和。
     * @property notes 双命中留痕等中文短句，可直接展示核对。
     */
    data class Accepted(
        val kept: List<BackupFilterEntry>,
        val excluded: List<BackupFilterEntry>,
        val byCategory: List<CategoryByteTotal>,
        val keptBytes: Long,
        val excludedBytes: Long,
        val notes: List<String>,
    ) : BackupFilterResult

    /** 总条目为空：条目列表为空，无可筛选内容；上层走空状态提示，不得解释为已筛出空集。 */
    data class EmptyInput(val reason: String) : BackupFilterResult

    /** 整包字节上限非法：上限为零或负，无法判定超量；不按 0 或默认上限静默兜底。 */
    data class InvalidCapacityLimit(val reason: String, val limit: Long) : BackupFilterResult

    /** 类别名为空：条目或规则集类别 `trim()` 后为空白；[offendingLabels] 为涉事条目回源名或规则位。 */
    data class EmptyCategoryName(val reason: String, val offendingLabels: List<String>) : BackupFilterResult

    /** 类别重复登记：同一份名单内 `trim()` 后同名出现多次；[duplicates] 为重复类别名升序列表。 */
    data class DuplicateCategory(val reason: String, val duplicates: List<String>) : BackupFilterResult

    /** 条目大小为负：负体积不是合法条目；[offendingLabels] 为涉事条目回源名，保输入顺序。 */
    data class InvalidEntrySize(val reason: String, val offendingLabels: List<String>) : BackupFilterResult

    /**
     * 筛选后空集：规则把全部条目排除，没有任何保留内容；不解释为通过的空方案。
     *
     * @property excludedCount 被排除条目条数。
     * @property excludedBytes 被排除条目字节合计。
     */
    data class EmptyAfterFilter(
        val reason: String,
        val excludedCount: Int,
        val excludedBytes: Long,
    ) : BackupFilterResult

    /**
     * 超容量拒绝：保留条目预估总量超过整包上限；给出超出量，不静默截断、不丢条目。
     *
     * @property kept 按规则筛出的保留条目（未被容量闸丢弃，原样带回供上层处置）。
     * @property excluded 被规则排除条目。
     * @property byCategory 保留条目按类别汇总。
     * @property keptBytes 保留条目字节合计。
     * @property limit 生效的整包字节上限。
     * @property excessBytes 超出量；等于 [keptBytes] - [limit]，恒为正。
     * @property notes 双命中留痕等中文短句。
     */
    data class OverCapacity(
        val reason: String,
        val kept: List<BackupFilterEntry>,
        val excluded: List<BackupFilterEntry>,
        val byCategory: List<CategoryByteTotal>,
        val keptBytes: Long,
        val limit: Long,
        val excessBytes: Long,
        val notes: List<String>,
    ) : BackupFilterResult
}
