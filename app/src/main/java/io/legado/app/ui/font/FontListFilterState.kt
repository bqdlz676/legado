package io.legado.app.ui.font

/**
 * 字体列表筛选状态机 · 条目模型 / 条件 / 状态 / 事件契约（WB48，纯 Kotlin，平台无关，可在 JVM 单测跑通）。
 *
 * 职责边界：本文件只声明条目模型、原始查询、记忆快照、已校验条件、sealed 状态、事件与拒绝原因；
 * 筛选组合规则（来源多选 OR、可用性单选、体积上限单选、跨维度 AND、保序、幂等）收口在
 * [FontListFilter] 的纯函数内，本层不持有可变状态、不接平台类型、不读全局配置。
 *
 * 边界口径：无条件等价 [All]；命中非空落 [Filtered]；条件成立但零命中落 [EmptyResult]；
 * 条件自相矛盾或档位非法落 [Rejected]。空结果与非法条件分属不同 sealed 分支，禁止混态、禁止 null 兜底。
 */

/**
 * 阈值集中表（WB48）。规格有出处的常量逐条锚到 `规格文件:行号`；规格未给的标「兜底」并写明取值理由。
 * 本表只收字节换算与体积档上限，不含筛选规则；规则收口在 [FontListFilter]。
 */
object FontListFilterSpec {

    /** 一兆字节换算系数（字节）：1 MiB = 1024 × 1024 字节，与既有件体积口径一致（兜底，工程惯例取值）。 */
    const val BYTES_PER_MB: Long = 1024L * 1024

    /**
     * 「≤1MB」档上限（字节，含本档边界值）。兜底：规格切片-14 只给「字体子集 ≤200KB」红线
     * （`docs/落文-规格切片/切片-14-字体系统.md:7`），未给列表按整字体文件体积分档；
     * 1MB 覆盖常规单 CJK 常规字重字体，作为轻量档上沿。
     */
    const val ONE_MB_BYTES: Long = BYTES_PER_MB

    /**
     * 「≤2MB」档上限（字节，含本档边界值）。兜底：同上，规格未给；2MB 覆盖粗重字重 /
     * 含较多变体的整字体文件，作为重量档上沿；超过两档的字体由「不限」档保留展示。
     */
    const val TWO_MB_BYTES: Long = 2L * BYTES_PER_MB
}

/**
 * 字体来源分类（列表筛选口径）。
 *
 * 兜底：规格切片-14 未列字体来源分类；三档对齐 WB02 `FontSourceKind` 的回退链口径
 * （系统族 / 用户导入文件 / 打包内置资产），本枚举命名按任务书「系统 / 自定义 / 内置」。
 */
enum class FontListSource {

    /** 平台系统字体族。 */
    SYSTEM,

    /** 用户导入并落盘的自定义字体文件。 */
    CUSTOM,

    /** 打包进 assets/ 的内置字体资产。 */
    BUILTIN,
}

/** 可用性筛选单选档：不限 / 仅可用 / 仅不可用；三档互斥，不可同时取「仅可用」与「仅不可用」。 */
enum class AvailabilityFilter {

    /** 不限可用性。 */
    ALL,

    /** 仅保留当前可用（已就绪、可加载）的条目。 */
    ONLY_AVAILABLE,

    /** 仅保留当前不可用（缺失 / 损坏 / 未下载）的条目。 */
    ONLY_UNAVAILABLE,
}

/** 体积上限单选档：≤1MB / ≤2MB / 不限；档位非法（记忆恢复命中未知档位名）落拒绝或回落分支。 */
enum class SizeTier {

    /** 体积 ≤ [FontListFilterSpec.ONE_MB_BYTES]。 */
    UP_TO_1MB,

    /** 体积 ≤ [FontListFilterSpec.TWO_MB_BYTES]。 */
    UP_TO_2MB,

    /** 不限体积。 */
    UNLIMITED,
}

/**
 * 待筛选字体条目快照（不可变输入）。
 *
 * @param id 字体稳定标识（路径 / 资产名 / 系统族名），用于回填与去重，不参与排序。
 * @param displayName 展示名（文件名或字体族名），原样带到结果列表。
 * @param source 来源分类，见 [FontListSource]。
 * @param available 当前是否可用；false 表示缺失 / 损坏 / 尚未下载。
 * @param bytes 字体文件体积（字节）；<0 视为非法入参，落拒绝分支。
 */
data class FontListItem(
    val id: String,
    val displayName: String,
    val source: FontListSource,
    val available: Boolean,
    val bytes: Long,
)

/**
 * 已校验的生效筛选条件（通过合法性校验后才构造）。
 *
 * @param sources 来源多选集合；空集表示不限来源。集合内多来源之间为 OR 关系。
 * @param availability 可用性单选档，见 [AvailabilityFilter]。
 * @param sizeTier 体积上限单选档，见 [SizeTier]。
 */
data class FilterCondition(
    val sources: Set<FontListSource>,
    val availability: AvailabilityFilter,
    val sizeTier: SizeTier,
) {

    /** 是否为无条件：来源不限 + 可用性不限 + 体积不限；成立时等价于展示全部条目。 */
    val isUnconditional: Boolean
        get() = sources.isEmpty() &&
            availability == AvailabilityFilter.ALL &&
            sizeTier == SizeTier.UNLIMITED
}

/**
 * 新鲜筛选请求的原始查询（可能非法，先校验再落成 [FilterCondition]）。
 *
 * @param sources 期望保留的来源集合；空集表示不限来源。
 * @param onlyAvailable 是否勾选「仅可用」；与 [onlyUnavailable] 同时为 true 构成条件冲突。
 * @param onlyUnavailable 是否勾选「仅不可用」；与 [onlyAvailable] 同时为 true 构成条件冲突。
 * @param sizeTierName 体积上限档枚举名（原始取值）；映射不到已知 [SizeTier] 落非法档位拒绝。
 */
data class FilterQuery(
    val sources: Set<FontListSource>,
    val onlyAvailable: Boolean,
    val onlyUnavailable: Boolean,
    val sizeTierName: String,
)

/**
 * 筛选条件记忆快照（供恢复路径反序列化）。来源与档位以字符串名留存，
 * 恢复时解析；解析不出已知枚举值即视为非法快照，回落全部并标回落。
 *
 * @param sourceNames 留存的来源枚举名集合；空集表示不限来源。
 * @param onlyAvailable 是否留存「仅可用」勾选。
 * @param onlyUnavailable 是否留存「仅不可用」勾选。
 * @param sizeTierName 留存的体积档枚举名；未知名称落非法快照。
 */
data class FilterSnapshot(
    val sourceNames: Set<String>,
    val onlyAvailable: Boolean,
    val onlyUnavailable: Boolean,
    val sizeTierName: String,
)

/**
 * 状态机拒绝原因码：每个非法 / 冲突分支一枚显式码；不存在裸字符串原因、不存在 null 兜底。
 */
enum class FilterRejectReason {

    /** 可用性条件自相矛盾：同时勾选「仅可用」与「仅不可用」。 */
    CONFLICTING_AVAILABILITY,

    /** 体积上限档为未知 / 非法取值，无法映射到 [SizeTier]。 */
    INVALID_SIZE_TIER,

    /** 留存的来源名映射不到任何已知 [FontListSource]。 */
    UNKNOWN_SOURCE,

    /** 条目体积为负：字节计数不可为负，交调用方修正数据源。 */
    NEGATIVE_ITEM_BYTES,
}

/**
 * 状态机状态。四态覆盖：全部 / 已筛选 / 结果为空 / 拒绝。
 * 所有可失败分支都携带结构化原因或条件明细，不出现静默空白态。
 */
sealed interface FontListFilterState {

    /**
     * 全部：无条件展示（含无条件请求，以及记忆非法后回落全部的情形）。
     *
     * @param totalCount 条目总数。
     * @param items 全部条目，保持输入原序。
     * @param restoredFallback 是否由非法记忆快照回落进入；合法无条件请求为 false。
     */
    data class All(
        val totalCount: Int,
        val items: List<FontListItem>,
        val restoredFallback: Boolean = false,
    ) : FontListFilterState

    /**
     * 已筛选：条件合法且命中非空。
     *
     * @param hitCount 命中条目数（= [items].size）。
     * @param condition 生效条件，原样带回便于上层回显筛选面板。
     * @param items 命中条目，保持输入原序，不重排。
     */
    data class Filtered(
        val hitCount: Int,
        val condition: FilterCondition,
        val items: List<FontListItem>,
    ) : FontListFilterState

    /**
     * 结果为空：条件合法但零命中；携带生效条件与条目总数，供上层渲染空态引导。
     * 本分支只表达「无命中」，不承载任何非法条件信息。
     *
     * @param condition 生效条件。
     * @param totalCount 筛选前条目总数。
     */
    data class EmptyResult(
        val condition: FilterCondition,
        val totalCount: Int,
    ) : FontListFilterState

    /**
     * 拒绝：条件自相矛盾、档位非法或入参非法；[reason] 为结构化原因码，[detail] 带回关键明细。
     *
     * @param reason 拒绝原因码，见 [FilterRejectReason]。
     * @param detail 可读说明，带回触发分支的关键取值，便于上层定位数据源 / 记忆问题。
     * @param query 原样回传的原始查询；记忆快照路径无原始查询时为 null。
     */
    data class Rejected(
        val reason: FilterRejectReason,
        val detail: String,
        val query: FilterQuery?,
    ) : FontListFilterState
}

/**
 * 状态机事件。筛选所需条目在事件内带入；本层不直接读注册表 / 文件系统，保持纯函数可测。
 */
sealed interface FontListFilterEvent {

    /**
     * 新鲜筛选请求：按原始查询在条目集上筛选；条件非法落 [FontListFilterState.Rejected]。
     *
     * @param items 待筛选条目。
     * @param query 原始查询，见 [FilterQuery]。
     */
    data class FilterRequested(
        val items: List<FontListItem>,
        val query: FilterQuery,
    ) : FontListFilterEvent

    /**
     * 记忆恢复请求：按留存快照还原上次筛选条件；快照合法则按条件筛选，
     * 快照非法则回落全部并在 [FontListFilterState.All.restoredFallback] 标回落。
     *
     * @param items 待筛选条目。
     * @param snapshot 记忆快照，见 [FilterSnapshot]。
     */
    data class RestoreRequested(
        val items: List<FontListItem>,
        val snapshot: FilterSnapshot,
    ) : FontListFilterEvent
}
