package io.legado.app.ui.imports

/**
 * 书源导入去重与合法字段校验判定链路的 sealed 状态、条目快照、拒绝码与阈值定义
 * （纯 Kotlin，不碰平台 / 视图 / 数据库类型）。
 *
 * 为什么存在：批量导入书源时，「同名同源去重保留最新、缺关键字段拒绝、批量部分失败仍提交
 * 成功项」有多条出口。若用一个可空布尔加计数器，空批次、全条目非法、同名不同源互相顶替、
 * 空白键、超上限、字段类型错都会藏进默认值兜底；本件把每个出口钉成 sealed 分支，接受项 /
 * 拒绝项逐条随态携带，消费方按态穷尽，禁 `null` 兜底、禁静默降级、禁空白态。
 *
 * 〔分工〕本件只定义条目模型、状态、拒绝码与阈值；逐条裁决与批内去重规则见
 * [ImportDedupeResolver]。存量书源时间戳比对、落库写回、界面回显归后置接线层，本件不读
 * DB、不联网、不读系统时钟（时间戳只从入参条目比较）。
 */

/**
 * 导入链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object ImportDedupeLimits {

    /**
     * 单批导入条目数上限；超过此值整批拒绝（[ImportDedupeState.Rejected]），不逐条落地、
     * 不静默截断。
     *
     * 〔W21 锚点〕规格切片 `docs/落文-规格切片/` 全目录检索无「书源导入批量条数上限」专条；
     * 仓内既有批量上限先例取 `app/src/main/java/io/legado/app/ui/rss/ReadMarkState.kt:31`
     * `ReadMarkLimits.MAX_BATCH_SIZE = 200`，本件对齐同量级单批可勾选集合上限，待规格件
     * 确认后回源改一处。
     */
    const val MAX_BATCH_SIZE: Int = 200
}

/**
 * 待导入书源条目（不可变纯数据；适配器层完成 JSON 解析后构造，本件不解析 JSON、不碰 DB）。
 *
 * @property sourceName 书源名；空白串落 [ImportEntryRejectReason.BLANK_SOURCE_NAME]
 * @property sourceUrl 书源地址，去重主键；空白串落 [ImportEntryRejectReason.BLANK_SOURCE_KEY]
 * @property lastUpdateTime 最近更新时间 epoch 毫秒；负值落 [ImportEntryRejectReason.INVALID_TIMESTAMP]
 * @property mismatchedField 解析期发现类型不符的字段名；空串表示字段类型齐全，非空落
 *     [ImportEntryRejectReason.FIELD_TYPE_MISMATCH]
 */
data class ImportSourceEntry(
    val sourceName: String,
    val sourceUrl: String,
    val lastUpdateTime: Long,
    val mismatchedField: String = "",
)

/** 单条拒绝细分码：与 [ImportEntryVerdict.Rejected] 一一对应，供上层按码分支提示。 */
enum class ImportEntryRejectReason {
    /** 去重主键（书源地址）为空白串，归一前显式拒绝，不落空白桶。 */
    BLANK_SOURCE_KEY,

    /** 书源名为空白串。 */
    BLANK_SOURCE_NAME,

    /** 更新时间戳为负值，形态非法。 */
    INVALID_TIMESTAMP,

    /** 必备字段解析期类型不符（适配器层标记字段名后传入）。 */
    FIELD_TYPE_MISMATCH,

    /** 批内同名同源重复条目，保留最新一条，其余被拒。 */
    DUP_IN_BATCH,
}

/** 整批拒绝细分码：与 [ImportDedupeState.Rejected] 一一对应。 */
enum class ImportBatchRejectReason {
    /** 导入批次为空，不产生任何去重计划。 */
    EMPTY_BATCH,

    /** 批次内全部条目被拒绝，无成功项可提交。 */
    ALL_ENTRIES_INVALID,

    /** 批量条目数超 [ImportDedupeLimits.MAX_BATCH_SIZE]，整批拒绝不落地。 */
    BATCH_LIMIT,
}

/**
 * 批量中单个条目的裁决结果（sealed 顶层；接受 / 拒绝分支穷尽，禁 `null`）。
 */
sealed interface ImportEntryVerdict {

    /** 条目在批次内的原始下标，便于上层定位与回显。 */
    val index: Int

    /** 被裁决的原始条目快照。 */
    val entry: ImportSourceEntry

    /**
     * 新条目：存量键集合中无同键，接受新增。
     *
     * @property index 条目原始下标
     * @property entry 被裁决条目
     */
    data class AcceptedNew(
        override val index: Int,
        override val entry: ImportSourceEntry,
    ) : ImportEntryVerdict

    /**
     * 同名同源更新：存量键集合中已有同键，接受为覆盖候选；存量时间戳晚于导入条目的最终
     * 保留判定归接线层读库后再比，本件不读 DB。
     *
     * @property index 条目原始下标
     * @property entry 被裁决条目
     */
    data class AcceptedUpdate(
        override val index: Int,
        override val entry: ImportSourceEntry,
    ) : ImportEntryVerdict

    /**
     * 拒绝条目：带细分原因与可展示说明；部分失败必须逐条列出，不用计数顶替清单。
     *
     * @property index 条目原始下标
     * @property entry 被裁决条目
     * @property reason 单条拒绝细分码
     * @property reasonText 可展示的拒绝原因说明
     */
    data class Rejected(
        override val index: Int,
        override val entry: ImportSourceEntry,
        val reason: ImportEntryRejectReason,
        val reasonText: String,
    ) : ImportEntryVerdict
}

/**
 * 去重计划：接受项（待提交成功项）+ 拒绝项（逐条带原因）。部分失败不影响接受项，
 * 接受项顺序与批次原始顺序一致。
 *
 * @property accepted 接受条目清单（仅 [ImportEntryVerdict.AcceptedNew] /
 *     [ImportEntryVerdict.AcceptedUpdate]）
 * @property rejected 拒绝条目清单，逐条带细分原因
 */
data class ImportDedupePlan(
    val accepted: List<ImportEntryVerdict>,
    val rejected: List<ImportEntryVerdict.Rejected>,
) {

    /** 本批接受条目数。 */
    val acceptedCount: Int
        get() = accepted.size

    /** 本批拒绝条目数。 */
    val rejectedCount: Int
        get() = rejected.size
}

/**
 * 批量裁决状态（sealed 顶层两态；调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface ImportDedupeState {

    /**
     * 计划落定：至少一条接受；拒绝项随计划携带，成功项仍提交，不被失败项拖垮。
     *
     * @property plan 去重计划（接受项 + 拒绝项）
     */
    data class Planned(
        val plan: ImportDedupePlan,
    ) : ImportDedupeState

    /**
     * 整批拒绝：空批次 / 全部条目非法 / 超批量上限；不产生任何接受项。
     *
     * @property reason 整批拒绝细分码
     * @property reasonText 可展示的拒绝原因说明
     * @property rejected 逐条拒绝清单（全条目非法时携带逐条原因；空批次 / 超上限为空清单）
     */
    data class Rejected(
        val reason: ImportBatchRejectReason,
        val reasonText: String,
        val rejected: List<ImportEntryVerdict.Rejected> = emptyList(),
    ) : ImportDedupeState
}
