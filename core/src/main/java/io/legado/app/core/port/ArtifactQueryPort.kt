package io.legado.app.core.port

/**
 * 名物查询端口：把「检索内核」与「数据来源」解耦（纯 JVM，A 段纯新增）。
 *
 * ## 为什么需要它
 * 名物检索（人物 / 地名 / 草木 / 鸟兽 / 器物 / 星宿……）最终要落库表、缓存或在线字典；
 * 功能编排一旦直调某个数据源实现，纯 JVM 单测就无法模拟「数据源未就绪 / 库存为空 / 无命中」
 * 三类边界。本端口只抽象「按一次查询条件拿回命中条目清单」：生产实现接真实名物库，
 * 测试实现接内存快照，两者可在不改编排逻辑的前提下互换。
 *
 * ## 职责边界（分工写明，防重复造轮子）
 * - 本件：定义查询请求 / 结果条目 / 端口接口 / 一个内存实现——关键字与类目过滤、别名命中
 *   计入、确定性兜底排序、四态边界收口。
 * - W119（core/compute 多源排序融合）：相关性评分、路权重、RRF 融合与同分定序；本内存
 *   实现不打分，只做确定性兜底次序。
 * - W136（core/compute 检索词扩展）：同义称谓 / 上下位扩词 / 归一放宽；本层只做 trim 与
 *   逐字子串包含，不做繁简 / 异体 / 拼音 / 近义扩展。
 * - W104（app/help/artifact 条目装配）：条目详情五块装配；本层只回命中条目引用，不装配详情。
 *
 * ## 边界口径
 * 四态 sealed [ArtifactQueryResult]：命中 / 无命中 / 数据源未就绪 / 数据或参数不足；
 * 禁 `null` 兜底、禁静默降级、禁空白态。纯 JVM：不 import Android / ui 包。
 */
interface ArtifactQueryPort {

    /**
     * 数据源就绪探测：`false` 表示名物库尚未加载 / 已失效 / 连接断开；查询入口必须先落
     * [ArtifactQueryResult.Unavailable]，不得在未就绪状态下继续校验参数或扫描空库。
     */
    fun isDataSourceReady(): Boolean

    /**
     * 执行一次同步名物查询；返回 [ArtifactQueryResult]，命中与失败原因全部落在分型里，
     * 不抛异常穿透、不返回 `null`。
     *
     * @param request 查询条件快照；本层只读它，不就地改字段。
     */
    fun query(request: ArtifactQueryRequest): ArtifactQueryResult
}

/**
 * 查询默认上限：调用方未显式传 [ArtifactQueryRequest.limit] 时，单次返回的命中条数。
 * 为什么留默认值：列表首屏可容纳条数有限；默认值只兜底，上层可按需覆盖。
 */
const val DEFAULT_QUERY_LIMIT: Int = 20

/**
 * 查询上限硬上界：单次请求命中条数超过此值视为上层未先截断，显式拒绝而不是在实现层硬砍。
 * 为什么设上界：名物库全量扫描式拉取会撑爆内存与首屏，截断闸必须前置到参数校验。
 */
const val MAX_QUERY_LIMIT: Int = 100

/**
 * 章范围（含端点，按章序号闭区间）；`null` 表达不限章范围。
 *
 * @param fromChapter 起始章序号（≥1）；与 [toChapter] 倒序由查询入口拒绝。
 * @param toChapter 结束章序号（≥1）。
 */
data class ArtifactChapterRange(
    val fromChapter: Int,
    val toChapter: Int,
)

/**
 * 一次名物查询的纯数据描述（领域类型，不携带平台请求句柄）。
 *
 * @param keyword 检索关键字；trim 后为空由入口落 [ArtifactQueryResult.InsufficientData]。
 * @param categories 类目集合（类目 wire 名，如「人物」「草木」）；空集表达不限类目。
 * @param chapterRange 章范围；`null` 表达不限章范围。
 * @param limit 命中条数上限；≤0 或超 [MAX_QUERY_LIMIT] 由入口拒绝。
 * @param includeAliases 是否把别名 / 异称纳入命中；`false` 时只比正名，别名命中不计入。
 */
data class ArtifactQueryRequest(
    val keyword: String,
    val categories: Set<String> = emptySet(),
    val chapterRange: ArtifactChapterRange? = null,
    val limit: Int = DEFAULT_QUERY_LIMIT,
    val includeAliases: Boolean = true,
)

/**
 * 命中途径；正名命中信号强于别名命中，兜底排序与界面标注以此区分。
 */
enum class ArtifactMatchSource {

    /** 正名子串命中；最强信号，兜底排序中排在别名命中之前。 */
    PRIMARY_NAME,

    /** 别名 / 异称子串命中；仅 [ArtifactQueryRequest.includeAliases] 为 `true` 时可达。 */
    ALIAS,
}

/**
 * 单条命中条目：条目引用 + 命中片段 + 命中途径；不携带详情装配结果（详情归 W104）。
 *
 * @param id 条目主键，供详情页一级回链。
 * @param primaryName 正名；清单主名以此为准。
 * @param category 条目所属类目 wire 名。
 * @param snippet 命中片段（数据源装配好的一句上下文注记）；无片段时为空串，不猜上下文。
 * @param source 命中途径，见 [ArtifactMatchSource]。
 */
data class ArtifactHit(
    val id: String,
    val primaryName: String,
    val category: String,
    val snippet: String,
    val source: ArtifactMatchSource,
)

/**
 * 查询结论封闭分型：四种出口一一对应一条边界分支，禁 `null`、禁裸抛、禁静默降级。
 */
sealed interface ArtifactQueryResult {

    /**
     * 命中：[hits] 为定序命中清单；兜底次序见 [InMemoryArtifactQueryPort] KDoc。
     */
    data class Found(
        val hits: List<ArtifactHit>,
    ) : ArtifactQueryResult

    /**
     * 无命中：数据源就绪、参数合法、类目已知，但全库无条目对上；[query] 回传原请求，
     * [reason] 记未中口径；不得拿近似别名 / 默认类目冒充命中。
     */
    data class NoHit(
        val query: ArtifactQueryRequest,
        val reason: String,
    ) : ArtifactQueryResult

    /**
     * 数据源未就绪：库表未加载 / 缓存失效 / 连接断开；上层走待补数据分支，
     * 不得把本态解释为「无命中」。
     */
    data class Unavailable(
        val reason: String,
    ) : ArtifactQueryResult

    /**
     * 数据 / 参数不足：关键字空白、上限越界、类目未知、章范围倒序或负序号、库存为空、
     * 条目残缺；[reason] 非空，带定位口径。
     */
    data class InsufficientData(
        val reason: String,
    ) : ArtifactQueryResult
}

/**
 * 内存实现的条目原料快照（只读注入；本层不回查库表、不联网补字段）。
 *
 * @param id 条目主键；空白属坏数据，入口前拒绝。
 * @param primaryName 正名；空白属坏数据，不拿别名冒充正名。
 * @param aliases 别名 / 异称清单；空列表表达未登记别名，不与空串别名混用。
 * @param category 类目 wire 名；必须落在实现注入的已知类目集内，否则该条按坏数据拒绝。
 * @param chapters 条目出现章序号集合；空集合表达未登记章次，章范围过滤下不计入。
 * @param snippet 命中片段注记；无片段传空串。
 */
data class ArtifactRecord(
    val id: String,
    val primaryName: String,
    val aliases: List<String>,
    val category: String,
    val chapters: Set<Int>,
    val snippet: String,
)

/**
 * 内存查询实现：按注入快照做关键字 / 类目 / 章范围过滤，别名命中计入，确定性兜底排序。
 *
 * 为什么按快照注入而不是挂数据源 lambda：测试用例只需要「喂哪些条目、期望什么结论」，
 * 查表语义最直白，断言时一眼看出装配了哪条原料；真实库表实现另单交付，不在本件。
 *
 * 排序口径（确定性兜底，不是相关性评分）：正名命中在前 → 正名字典序 → 条目 id 字典序；
 * 同一快照两次查询结果次序一致，不依赖哈希序。相关性打分 / 多源融合归 W119。
 *
 * @param records 条目原料快照；只读持有，不就地改写。
 * @param knownCategories 已知类目 wire 名集合；请求类目不在此集合即「类目未知」拒绝。
 * @param ready 数据源就绪标志；`false` 时查询一律落 [ArtifactQueryResult.Unavailable]。
 */
class InMemoryArtifactQueryPort(
    private val records: List<ArtifactRecord>,
    private val knownCategories: Set<String>,
    private val ready: Boolean = true,
) : ArtifactQueryPort {

    override fun isDataSourceReady(): Boolean = ready

    override fun query(request: ArtifactQueryRequest): ArtifactQueryResult {
        // ① 数据源未就绪：先于一切参数校验，避免在断库状态下把参数细节泄露给展示层。
        if (!ready) {
            return ArtifactQueryResult.Unavailable("名物数据源未就绪：库表未加载或已失效")
        }

        val keyword = request.keyword.trim()

        // ② 关键字空白：无名可检索，属上层参数错误；不拿空串匹配全库造成满库假命中。
        if (keyword.isEmpty()) {
            return ArtifactQueryResult.InsufficientData("关键字为空白：检索词必须 trim 后非空")
        }

        // ③ 上限越界：≤0 没有可承载任何命中的语义；超硬上界属上层未先截断，
        //    显式拒绝而不是在实现层硬砍。
        if (request.limit <= 0) {
            return ArtifactQueryResult.InsufficientData(
                "命中上限必须 ≥1，实际为 ${request.limit}",
            )
        }
        if (request.limit > MAX_QUERY_LIMIT) {
            return ArtifactQueryResult.InsufficientData(
                "命中上限超出硬上界 $MAX_QUERY_LIMIT，实际为 ${request.limit}；须上层先截断",
            )
        }

        // ④ 类目未知：请求类目不在已知类目集内，显式拒绝；不静默归到默认类目。
        val unknownCategories = request.categories.filter { it !in knownCategories }
        if (unknownCategories.isNotEmpty()) {
            return ArtifactQueryResult.InsufficientData(
                "类目未知：${unknownCategories.joinToString("、")} 不在已登记类目集内",
            )
        }

        // ⑤ 章范围倒序 / 负序号：闭区间端点非法，属参数错误；null 表达不限章范围，不进本分支。
        val range = request.chapterRange
        if (range != null) {
            if (range.fromChapter < 1 || range.toChapter < 1) {
                return ArtifactQueryResult.InsufficientData(
                    "章序号必须 ≥1，实际起 ${range.fromChapter} / 止 ${range.toChapter}",
                )
            }
            if (range.fromChapter > range.toChapter) {
                return ArtifactQueryResult.InsufficientData(
                    "章范围倒序：起 ${range.fromChapter} 晚于止 ${range.toChapter}",
                )
            }
        }

        // ⑥ 库存为空：数据源就绪但未登记任何条目，属数据不足；
        //    与「有库无命中」的 [ArtifactQueryResult.NoHit] 显式区分。
        if (records.isEmpty()) {
            return ArtifactQueryResult.InsufficientData(
                "名物库存为空：数据源已就绪但未登记任何条目",
            )
        }

        // ⑦ 条目残缺：id / 正名 / 类目空白属上层坏数据，整条拒绝而不是拿别名冒充正名。
        val broken = records.firstOrNull {
            it.id.isBlank() || it.primaryName.isBlank() || it.category.isBlank()
        }
        if (broken != null) {
            val brokenId = broken.id.ifBlank { "<空id>" }
            return ArtifactQueryResult.InsufficientData(
                "条目残缺：id / 正名 / 类目不得为空（残缺条目 $brokenId）",
            )
        }

        // ⑧ 逐条过滤：类目 → 章范围 → 关键字（正名优先，别名按开关计入）。
        val matched = mutableListOf<ArtifactHit>()
        for (record in records) {
            if (request.categories.isNotEmpty() && record.category !in request.categories) continue
            if (!inChapterRange(record, range)) continue
            val hitSource = matchSource(record, keyword, request.includeAliases) ?: continue
            matched += ArtifactHit(
                id = record.id,
                primaryName = record.primaryName.trim(),
                category = record.category,
                snippet = record.snippet,
                source = hitSource,
            )
        }

        // ⑨ 无命中：参数合法、库在，但比对全部不中，落 NoHit 并带回原请求。
        if (matched.isEmpty()) {
            return ArtifactQueryResult.NoHit(
                query = request,
                reason = "无条目匹配关键字「$keyword」",
            )
        }

        // ⑩ 确定性兜底排序：正名命中在前；同位次按正名字典序，再按 id 字典序。
        val ordered = matched.sortedWith(HIT_COMPARATOR)
        return ArtifactQueryResult.Found(ordered.take(request.limit))
    }

    /** 章范围过滤：未传范围全过；传范围则条目章次集合与闭区间有交集才算命中。 */
    private fun inChapterRange(record: ArtifactRecord, range: ArtifactChapterRange?): Boolean {
        if (range == null) return true
        return record.chapters.any { it in range.fromChapter..range.toChapter }
    }

    /**
     * 关键字比对：先比正名（[ArtifactMatchSource.PRIMARY_NAME]），正名不中再按开关比别名；
     * 两路都不中返回 `null`。只做逐字子串包含，归一 / 扩词归 W136。
     */
    private fun matchSource(
        record: ArtifactRecord,
        keyword: String,
        includeAliases: Boolean,
    ): ArtifactMatchSource? {
        if (record.primaryName.contains(keyword)) return ArtifactMatchSource.PRIMARY_NAME
        if (includeAliases && record.aliases.any { it.trim().contains(keyword) }) {
            return ArtifactMatchSource.ALIAS
        }
        return null
    }

    private companion object {
        /** 兜底排序比较器：命中途径（正名在前）→ 正名字典序 → id 字典序；三级键保证确定性。 */
        val HIT_COMPARATOR = compareBy<ArtifactHit>(
            { it.source.ordinal },
            { it.primaryName },
            { it.id },
        )
    }
}
