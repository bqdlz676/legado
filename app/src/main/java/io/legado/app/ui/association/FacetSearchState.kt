package io.legado.app.ui.association

/**
 * WB22 · 关联条目检索与分面状态机模型（纯 Kotlin，不接 Compose、不碰平台类型、不引视图层）。
 *
 * 为什么存在：关联条目列表在「空闲 → 检索中 → 有结果 / 无结果 / 分面非法 / 失败」之间有
 * 六条出口。若用一个可变 loading 布尔加可空 error 串与可空结果集，边界会藏进可空字段；
 * 本件把每条出口钉成 sealed 分支，生效分面、关键字与检索序号随状态携带，消费方按态穷尽
 * 分支，禁 null 兜底、禁静默降级。
 *
 * 〔分工〕本件只定义分面模型、六态、事件、归约出口与集中阈值；分面叠加 / 移除、并集交集
 * 口径与序号丢弃规则见 [FacetSearchReducer]。
 */

// ─────────────────────────── 分面模型 ───────────────────────────

/**
 * 分面维度：在册四类——类别、朝代、来源、亲疏。
 *
 * 同维度多个取值按并集（OR）归为一组；跨维度各组之间取交集（AND），组合口径由归约器与
 * 接入层查询构造落地，本枚举只登记维度身份。
 */
enum class FacetDimension {

    /** 类别：条目所属内容类别（人物 / 地名 / 典故 / 名物等大类）。 */
    CATEGORY,

    /** 朝代：条目归属的历史朝代。 */
    DYNASTY,

    /** 来源：条目语料 / 出处来源。 */
    SOURCE,

    /** 亲疏：与当前锚条目的关系亲疏档位。 */
    CLOSENESS,
}

/**
 * 单个分面勾选：身份为 [dimension] + 归一化 [value]。
 *
 * [value] 经 trim 后不得为空白；空白分面在归约器入口被拒，不落进生效分面集，不静默挂成
 * 空标签。维度由枚举承担，编译期即排除未在册维度。
 *
 * @property dimension 分面维度（在册四类之一）。
 * @property value 归一化后的分面取值；空白判非法，由归约器拒绝。
 */
data class Facet(
    val dimension: FacetDimension,
    val value: String,
)

// ─────────────────────────── 原因码 ───────────────────────────

/**
 * 分面非法原因码：与 [FacetSearchState.FacetInvalid] 分支一一对应，供上层按码提示，
 * 不靠匹配字符串猜状态。
 */
enum class FacetInvalidReason {

    /** 分面值 trim 后为空白，无法归属任何在册取值。 */
    BLANK_VALUE,
}

/**
 * 归约拒绝原因码：显式拒绝分支逐条登记；拒绝不改写已生效分面集，状态按拒绝后快照回带。
 */
enum class FacetRejectReason {

    /** 新分面加入后将超 [FacetSearchState.MAX_ACTIVE_FACETS] 硬上限，未写入分面集。 */
    TOO_MANY_FACETS,

    /** 分面值空白；状态落 [FacetSearchState.FacetInvalid]，被拒分面原样留痕。 */
    BLANK_FACET_VALUE,

    /** 失败上报原因为空白，无法落日志 / 展示。 */
    FAILED_REASON_BLANK,
}

// ─────────────────────────── 集中阈值 ───────────────────────────

/**
 * 检索结果快照：宿主回传的条目身份清单；状态机只携带条数与生效分面，不持有条目展示字段。
 *
 * @property id 条目身份；接入层去重 / 排序规则不在本件内。
 */
data class FacetEntry(val id: String)

// ─────────────────────────── 六态 ───────────────────────────

/**
 * 检索状态机六态（调用方按分支穷尽，禁 null 兜底、禁静默降级）。
 *
 * 任何一态都携带当前关键字 [keyword]、生效分面 [facets] 与检索序号 [generation]；
 * 改分面 / 改关键字不丢用户已选，边界态同样保留分面，便于改条件后直接回到待检索态。
 */
sealed class FacetSearchState {

    /** 当前检索关键字；trim 后空白视为无条件（不施加文本过滤），不等于非法条件。 */
    abstract val keyword: String

    /** 当前生效分面集；空闲态可为空集，边界态保留拒绝前已生效分面。 */
    abstract val facets: Set<Facet>

    /** 检索序号：每次发起检索单调递增；迟到 / 重复序号的结果上报按序号不符丢弃。 */
    abstract val generation: Long

    /**
     * 空闲：无在途检索。允许预选分面与待检索关键字；尚未发起过检索或分面被清空后回到本态。
     *
     * @param facets 预选生效分面（可为空集）。
     * @param keyword 待检索关键字；空白视为无条件。
     * @param generation 空闲态序号恒为 0；发起检索时由归约器抬升。
     */
    data class Idle(
        override val facets: Set<Facet> = emptySet(),
        override val keyword: String = "",
        override val generation: Long = 0L,
    ) : FacetSearchState()

    /**
     * 检索中：查询已被接受，宿主在途召回；等待与当前序号匹配的结果 / 无结果 / 失败上报。
     *
     * @param generation 本次检索序号；结果上报序号不符时原样保留本态，不推进结果。
     * @param keyword 本次检索关键字。
     * @param facets 本次生效分面集。
     */
    data class Searching(
        override val generation: Long,
        override val keyword: String,
        override val facets: Set<Facet>,
    ) : FacetSearchState()

    /**
     * 有结果：与当前序号匹配的召回非空。
     *
     * @param generation 命中结果对应的检索序号。
     * @param keyword 生效关键字。
     * @param facets 生效分面集。
     * @param resultCount 召回条目条数（恒 > 0；0 条走 [NoResult]）。
     * @property entries 本次召回条目身份快照；展示与排序归接入层。
     */
    data class Results(
        override val generation: Long,
        override val keyword: String,
        override val facets: Set<Facet>,
        val resultCount: Int,
        val entries: List<FacetEntry> = emptyList(),
    ) : FacetSearchState()

    /**
     * 无结果：与当前序号匹配的召回为空；与 [FacetInvalid] 区分——条件合法只是命中 0 条。
     *
     * @param generation 命中空结果对应的检索序号。
     * @param keyword 生效关键字。
     * @param facets 生效分面集。
     */
    data class NoResult(
        override val generation: Long,
        override val keyword: String,
        override val facets: Set<Facet>,
    ) : FacetSearchState()

    /**
     * 分面非法：提交的分面未通过校验，未写入生效分面集。
     *
     * @param reason 非法原因码。
     * @param rejected 被拒分面；可追溯是哪一条触发了非法分支。
     * @param facets 拒绝前已生效分面（原样保留）。
     * @param keyword 当前关键字。
     * @param generation 当前检索序号。
     */
    data class FacetInvalid(
        val reason: FacetInvalidReason,
        val rejected: Facet?,
        override val facets: Set<Facet>,
        override val keyword: String,
        override val generation: Long,
    ) : FacetSearchState()

    /**
     * 失败：宿主检索 / 读取失败，可重试；失败前已生效分面与关键字原样保留。
     *
     * @param reason 失败文案（非空），供宿主展示与落日志。
     * @param keyword 当前关键字。
     * @param facets 失败前已生效分面。
     * @param generation 当前检索序号。
     */
    data class Failed(
        val reason: String,
        override val keyword: String,
        override val facets: Set<Facet>,
        override val generation: Long,
    ) : FacetSearchState()

    /** 当前生效分面条数；空闲态为 0。 */
    val facetCount: Int get() = facets.size

    /** 是否存在已生效分面；用于区分「纯关键字检索」与「分面 + 关键字」两路待检索口径。 */
    val hasActiveFacets: Boolean get() = facets.isNotEmpty()

    /** 按维度 + 取值定位已生效分面；无命中返回 null（仅查询，不做兜底补全）。 */
    fun facetOf(dimension: FacetDimension, value: String): Facet? =
        facets.firstOrNull { it.dimension == dimension && it.value == value }

    /** 是否已勾选某维度取值；叠加幂等判据与单项移除前的存在性判据共用本方法。 */
    fun containsFacet(dimension: FacetDimension, value: String): Boolean =
        facetOf(dimension, value) != null

    /** 关键字是否视为无条件：trim 后空白不施加文本过滤，不归入非法条件。 */
    val keywordUnconditional: Boolean get() = keyword.isBlank()

    /** 按维度取已生效分面取值；无该维度分面返回空列表。同维度取值即并集组。 */
    fun facetsOf(dimension: FacetDimension): List<String> =
        facets.filter { it.dimension == dimension }.map { it.value }

    /**
     * 分面分组视图：维度 → 取值列表。同维度多选取并集，跨维度各组取交集；查询构造层按
     * 本分组落地 OR/AND 组合，状态机本身不做条目过滤。
     */
    fun groupedFacets(): Map<FacetDimension, List<String>> =
        FacetDimension.entries.associateWith { facetsOf(it) }.filterValues { it.isNotEmpty() }

    companion object {

        /**
         * 在册分面数硬上限。
         *
         * 兜底取值：规格切片与功能规格目录 grep「分面 / 筛选条数 / Facet 上限」均无命中，
         * 规格未给上限口径；对齐既有书架筛选兜底口径
         * `app/src/main/java/io/legado/app/ui/main/ShelfFilterState.kt:254`
         * （`MAX_ACTIVE_CONDITIONS = 4` = 在册维度数）。本件同维多选取并集，单维允许多选，
         * 按在册四维每维至多 2 条放宽到 2 × 4 = 8，超出归约器显式拒绝，防分面集堆叠。
         */
        const val MAX_ACTIVE_FACETS: Int = 8

        /** 初始态：空闲、空分面集、空白关键字、序号 0。 */
        val Initial: FacetSearchState = Idle()
    }
}

// ─────────────────────────── 事件 ───────────────────────────

/** 检索状态机事件：发起检索、分面叠加 / 移除 / 清空、结果与失败上报、复位八类。 */
sealed interface FacetSearchEvent {

    /**
     * 发起检索：提交关键字；每次调用检索序号 +1，旧代在途结果随之作废。
     *
     * @param keyword 检索关键字；trim 后空白视为无条件，不按非法条件拒绝。
     */
    data class SubmitQuery(val keyword: String) : FacetSearchEvent

    /**
     * 叠加一条分面；重复同值幂等，同维度异值作为并集组另一取值，总数超上限显式拒绝。
     *
     * @param facet 待叠加分面。
     */
    data class AddFacet(val facet: Facet) : FacetSearchEvent

    /**
     * 单项移除：按维度 + 取值摘掉一条已生效分面；分面缺失时幂等放行，不报错。
     *
     * @param dimension 目标分面维度。
     * @param value 目标分面取值。
     */
    data class RemoveFacet(val dimension: FacetDimension, val value: String) : FacetSearchEvent

    /** 清空全部分面：分面集归零回空闲态；关键字保留，序号复位。 */
    object ClearFacets : FacetSearchEvent

    /**
     * 宿主上报：与 [generation] 序号匹配的召回结果；序号不符（迟到 / 重复）丢弃旧结果。
     *
     * @param generation 本次结果对应的检索序号。
     * @param resultCount 召回条目条数；0 条落无结果态。
     * @param entries 召回条目身份快照；可空由调用方按有序清单传入，空清单与 0 条同口径。
     */
    data class ReportResults(
        val generation: Long,
        val resultCount: Int,
        val entries: List<FacetEntry> = emptyList(),
    ) : FacetSearchEvent

    /**
     * 宿主上报：与 [generation] 序号匹配的召回为空；序号不符丢弃，空结果只对在途检索有意义。
     *
     * @param generation 本次无结果对应的检索序号。
     */
    data class ReportNoResult(val generation: Long) : FacetSearchEvent

    /**
     * 宿主上报：检索 / 读取失败；[reason] 空白视为非法事件，显式拒绝。
     *
     * @param reason 失败文案（非空）。
     */
    data class ReportFailed(val reason: String) : FacetSearchEvent

    /** 复位：回到初始空闲态，清空分面、关键字与序号。 */
    object Reset : FacetSearchEvent
}

// ─────────────────────────── 归约出口 ───────────────────────────

/**
 * 归约结果：接受携带新态；拒绝携带原因与拒绝后快照。
 *
 * 边界不返 null：调用方按 [Accepted] / [Rejected] 两态穷尽处理。
 */
sealed interface FacetSearchResult {

    /** 事件被接受，[state] 为归约后的新快照。 */
    data class Accepted(val state: FacetSearchState) : FacetSearchResult

    /** 事件被显式拒绝；[reason] 记录拒绝原因，[state] 为拒绝后快照（不静默降级）。 */
    data class Rejected(val reason: FacetRejectReason, val state: FacetSearchState) :
        FacetSearchResult
}
