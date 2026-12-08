package io.legado.app.core.sky

import kotlin.math.max

/**
 * 星空天象层 · 星表内存索引（赤纬带 × 赤经扇区分桶）与金字塔层选择内核
 * （纯 JVM 纯函数，零平台依赖，不联网、不读时钟、不取随机、不内置星表数据）。
 *
 * 给定内存星表行与网格数建成只读分桶索引；按窗口（中心赤经赤纬 + 视场角）与星等上限取回
 * 星点（id + 星等 + 桶号，稳定序：星等升序、id 升序）；按目标星等与目标层给出应载层、应载
 * 条数、是否回退内置层及原因。只做索引与选层，不做抽稀（抽稀属 [StarFieldLodPlanner]）、
 * 不做投影、不接绘制。规格回源：切片-26 §七 判据第 6 条（:158，规格:316，mag≤6.5 全量不许
 * 抽样，[checkFullLoad] 即校验入口）；§八 8.1 第 5 条（:183，规格:90）；§八 8.2 第 18 条
 * （:199，规格:106，L9 / L11 两档，不触碰 `TextureKind`）；星等分界 6.5（:66，规格:350）、
 * 11.5（:65，规格:349）、两级 9 / 11.5 等（:67，规格:351）。
 *
 * 边界口径（边界进类型，禁 `null` / 静默降级）：网格数 <1 → [IndexVerdict.InvalidGrid]；
 * 零有效行 → [IndexVerdict.EmptyCatalog]；非法行进 `invalidStars`；赤经折回 [0,360)；重复 id
 * 保留首条；窗口非法 → [QueryVerdict.InvalidWindow]；目标星等非有限 → [LayerVerdict.InvalidTarget]。
 */
object StarCatalogIndex {
    /** 内置层星等上界（含）；切片-26:66，规格:350，写死不许改。 */
    const val MAG_BUILTIN_CEILING: Double = 6.5
    /** 金字塔 L9 层星等上界（含）；切片-26:67，规格:351（9 等档）。 */
    const val MAG_L9_CEILING: Double = 9.0
    /** 深度星等上限；深于此值不进任何层；切片-26:65，规格:349，写死不许改。 */
    const val MAG_DEPTH_LIMIT: Double = 11.5
    /** 默认赤纬带数；兜底（规格未给网格粒度），12 带对应每带 15° 赤纬宽。 */
    const val DEFAULT_DEC_BANDS: Int = 12
    /** 默认赤经扇区数；兜底，24 扇对应每扇 15° 赤经宽，与赤纬带成近似方格。 */
    const val DEFAULT_RA_SECTORS: Int = 24
    /** 原因码：星等为 NaN / ±Infinity。 */
    const val REASON_MAG_NON_FINITE: String = "MAG_NON_FINITE"
    /** 原因码：赤纬不在 [-90, 90]。 */
    const val REASON_DEC_OUT_OF_RANGE: String = "DEC_OUT_OF_RANGE"
    /** 原因码：赤经 / 赤纬非有限值。 */
    const val REASON_COORD_NON_FINITE: String = "COORD_NON_FINITE"
    /**
     * 待索引星表行快照；字段只读，绝不就地修改入参集合。
     * @param raDeg 赤经（度）；合法 [0,360)，负值 / ≥360 按 360° 取模折回
     * @param decDeg 赤纬（度）；合法 [-90,90]，越界记非法剔除
     * @param magnitude 视星等（Vt），越小越亮；NaN / ±Infinity 记非法剔除
     * @param colorBv 色指数 B−V，可空；空值不着色温（切片-26:228，规格:133）
     * @param mansionId 星官 id，可空；空值不归属星官
     */
    data class CatalogStar(
        val id: String,
        val raDeg: Double,
        val decDeg: Double,
        val magnitude: Double,
        val colorBv: Double? = null,
        val mansionId: String? = null,
    )
    /** 桶坐标：赤纬带号 × 赤经扇区号；均从 0 起按编号遍历，不依赖哈希序。 */
    data class BucketId(val band: Int, val sector: Int)
    /** 窗口命中星点描述：id + 星等 + 所属桶 + 原坐标；只出结果，不含绘制指令。 */
    data class QueryEntry(
        val id: String,
        val raDeg: Double,
        val decDeg: Double,
        val magnitude: Double,
        val colorBv: Double?,
        val mansionId: String?,
        val bucket: BucketId,
    )
    /** 窗口查询结果：命中条目 + 粗筛桶数 + 实际有命中的桶数。 */
    data class QueryResult(
        val entries: List<QueryEntry>,
        val scannedBuckets: Int,
        val matchedBuckets: Int,
    )
    /** 被剔除的非法星表行留痕：原因码 + 原值回显。 */
    data class InvalidCatalogStar(
        val id: String,
        val raDeg: Double,
        val decDeg: Double,
        val magnitude: Double,
        val reasonCode: String,
        val reason: String,
    )
    /** 金字塔 / 内置层三档；下界不含、上界含；序号即由亮到暗。 */
    enum class CatalogLayer(
        val magFloorExclusive: Double,
        val magCeiling: Double,
        val code: String,
    ) {
        /** 内置层：mag ≤ 6.5，实体星全量，不许抽样（切片-26:158，规格:316）。 */
        BUILTIN(Double.NEGATIVE_INFINITY, MAG_BUILTIN_CEILING, "BUILTIN"),
        /** 金字塔 L9：6.5 < mag ≤ 9，对应 SKY_DENSITY_L9（切片-26:199，规格:106）。 */
        L9(MAG_BUILTIN_CEILING, MAG_L9_CEILING, "L9"),
        /** 金字塔 L11：9 < mag ≤ 11.5，对应 SKY_DENSITY_L11（切片-26:199，规格:106）。 */
        L11(MAG_L9_CEILING, MAG_DEPTH_LIMIT, "L11"),
        ;
        /** 某星等是否落在本层区间（下界不含、上界含）。 */
        fun contains(magnitude: Double): Boolean =
            magnitude > magFloorExclusive && magnitude <= magCeiling
    }
    /** 选层请求：自动按目标星等落层，或强制指定某档；强制档落空时按规则回退内置层。 */
    enum class LayerChoice {
        AUTO, FORCE_BUILTIN, FORCE_L9, FORCE_L11,
    }
    /**
     * 选层结论：应载层 + 该层应载条数 + 是否回退内置层 + 回退原因。
     * @param expectedRows 该层在本索引内的应载条数（按层区间统计，不含非法行）
     * @param fallbackToBuiltin true 表示最终层与请求层不一致、已回退内置层
     * @param fallbackReason 回退原因；未回退为 null
     */
    data class LayerDecision(
        val chosen: CatalogLayer,
        val expectedRows: Int,
        val fallbackToBuiltin: Boolean,
        val fallbackReason: String?,
        val requested: LayerChoice,
        val targetMagLimit: Double,
    )
    /**
     * 内置层全量自校验结论：装载条数 vs 导入日志全量口径。
     * @param loadedBuiltinRows 本索引内 mag ≤ 6.5 的实际装载条数
     * @param expectedFullRows 导入日志给出的全量条数口径
     * @param isComplete true 装载条数 == 全量口径；false 有缺失
     * @param missingRows 缺失条数（expected − loaded，下限 0）
     * @param sampled true 有缺失即判被抽样；抽样结果不许当全量正常使用
     */
    data class FullLoadCheck(
        val expectedCeiling: Double,
        val loadedBuiltinRows: Int,
        val expectedFullRows: Int,
        val isComplete: Boolean,
        val missingRows: Int,
        val sampled: Boolean,
    )
    /** 建索引结论封闭状态：建成 / 网格非法 / 空表。三态互斥，禁 `null`、禁静默降级。 */
    sealed interface IndexVerdict {
        /** 建成结论：只读索引 + 非法行留痕 + 重复 id 留痕。 */
        data class Built(
            val index: CatalogIndex,
            val invalidStars: List<InvalidCatalogStar>,
            val duplicateIds: List<String>,
        ) : IndexVerdict
        /** 网格非法：带数 / 扇区数小于 1；本态不建任何桶。 */
        data class InvalidGrid(
            val decBands: Int,
            val raSectors: Int,
            val reason: String,
        ) : IndexVerdict
        /** 星表为空：没有有效行可入桶；非法行随结论带回留痕。 */
        data class EmptyCatalog(
            val reason: String,
            val invalidStars: List<InvalidCatalogStar>,
        ) : IndexVerdict
    }
    /** 窗口查询结论封闭状态：命中 / 窗口参数非法。 */
    sealed interface QueryVerdict {
        /** 正常命中：窗口内条目 + 桶遍历统计。 */
        data class Hit(val result: QueryResult) : QueryVerdict
        /** 窗口非法：中心坐标非有限 / 赤纬越界 / 视场角非有限或越界 [0,180]。 */
        data class InvalidWindow(val reason: String) : QueryVerdict
    }
    /** 选层结论封闭状态：可决策 / 目标星等非法。 */
    sealed interface LayerVerdict {
        /** 可决策：带回 [LayerDecision]。 */
        data class Decided(val decision: LayerDecision) : LayerVerdict
        /** 目标星等非有限；本态不做任何落层判断。 */
        data class InvalidTarget(val targetMagLimit: Double, val reason: String) : LayerVerdict
    }
    /**
     * 建索引：纯函数、确定性；同输入两次返回逐序一致，不就地改入参。
     * 校验顺序：网格数 → 非法分流 → 折回赤经 → 重复 id 去重 → 入桶排序。
     */
    fun build(
        stars: List<CatalogStar>,
        decBands: Int = DEFAULT_DEC_BANDS,
        raSectors: Int = DEFAULT_RA_SECTORS,
    ): IndexVerdict {
        if (decBands < 1 || raSectors < 1) {
            return IndexVerdict.InvalidGrid(
                decBands = decBands,
                raSectors = raSectors,
                reason = "赤纬带数与赤经扇区数必须 ≥1，实得 带=$decBands 扇=$raSectors",
            )
        }
        val invalid = mutableListOf<InvalidCatalogStar>()
        val valid = mutableListOf<CatalogStar>()
        for (star in stars) {
            when {
                !star.magnitude.isFinite() -> invalid += invalidOf(
                    star, REASON_MAG_NON_FINITE, "星等为 NaN 或 ±Infinity，无法参与分桶",
                )
                !star.raDeg.isFinite() || !star.decDeg.isFinite() -> invalid += invalidOf(
                    star, REASON_COORD_NON_FINITE, "赤经 / 赤纬为非有限值",
                )
                star.decDeg < -90.0 || star.decDeg > 90.0 -> invalid += invalidOf(
                    star, REASON_DEC_OUT_OF_RANGE,
                    "赤纬 ${star.decDeg} 越界，合法区间 [-90, 90]",
                )
                else -> valid += star.copy(raDeg = wrapRa(star.raDeg))
            }
        }

        if (valid.isEmpty()) {
            return IndexVerdict.EmptyCatalog(
                reason = "星表为空或全部行非法，无可入桶星点",
                invalidStars = invalid.toList(),
            )
        }
        val seenIds = HashSet<String>()
        val duplicates = mutableListOf<String>()
        val buckets = Array(decBands * raSectors) { mutableListOf<CatalogStar>() }
        for (star in valid) {
            if (!seenIds.add(star.id)) {
                duplicates += star.id
                continue
            }
            buckets[bandOf(star.decDeg, decBands) * raSectors + sectorOf(star.raDeg, raSectors)] += star
        }
        buckets.forEach { it.sortWith(compareBy({ it.magnitude }, { it.id })) }
        val index = CatalogIndex(decBands, raSectors, buckets.map { it.toList() })
        return IndexVerdict.Built(
            index = index,
            invalidStars = invalid.toList(),
            duplicateIds = duplicates.toList(),
        )
    }
    /** 赤经折回 [0,360)：负值与 ≥360 均按 360° 取模。 */
    internal fun wrapRa(raDeg: Double): Double {
        val wrapped = raDeg % 360.0
        return if (wrapped < 0.0) wrapped + 360.0 else wrapped
    }
    /** 赤纬带号：[-90,90] 等分；极点端钳回末带。 */
    internal fun bandOf(decDeg: Double, decBands: Int): Int =
        ((decDeg + 90.0) / 180.0 * decBands).toInt().coerceIn(0, decBands - 1)
    /** 赤经扇区号：[0,360) 等分；360.0 钳回末扇。 */
    internal fun sectorOf(raDeg: Double, raSectors: Int): Int =
        (raDeg / 360.0 * raSectors).toInt().coerceIn(0, raSectors - 1)

    private fun invalidOf(
        star: CatalogStar, reasonCode: String, reason: String,
    ) = InvalidCatalogStar(star.id, star.raDeg, star.decDeg, star.magnitude, reasonCode, reason)
}
/**
 * 建成的只读索引；构造器内部，调用方只能经 [StarCatalogIndex.build] 取得。
 * 内部桶集合为不可变 List，不向外部暴露可变引用；输出排序不依赖任何哈希遍历序。
 */
class CatalogIndex internal constructor(
    private val decBands: Int,
    private val raSectors: Int,
    private val buckets: List<List<StarCatalogIndex.CatalogStar>>,
) {
    /** 赤纬带数（建索引入参原样回显）。 */
    val bandCount: Int get() = decBands
    /** 赤经扇区数（建索引入参原样回显）。 */
    val sectorCount: Int get() = raSectors
    /** 入桶有效行总数（不含非法行与重复 id）。 */
    val totalCount: Int get() = buckets.sumOf { it.size }
    /** 内置层条数：mag ≤ 6.5 的全量口径计数。 */
    val builtinFullCount: Int by lazy { countForLayer(StarCatalogIndex.CatalogLayer.BUILTIN) }
    /** 查某坐标所属桶号；坐标先折回 / 钳位再落桶，纯定位不剔除。 */
    fun bucketOf(raDeg: Double, decDeg: Double): StarCatalogIndex.BucketId {
        val band = StarCatalogIndex.bandOf(decDeg.coerceIn(-90.0, 90.0), decBands)
        val sector = StarCatalogIndex.sectorOf(StarCatalogIndex.wrapRa(raDeg), raSectors)
        return StarCatalogIndex.BucketId(band, sector)
    }
    /** 查指定桶内条数；越界带 / 扇号返回 0，不抛异常。 */
    fun bucketSize(band: Int, sector: Int): Int {
        if (band !in 0 until decBands || sector !in 0 until raSectors) return 0
        return buckets[band * raSectors + sector].size
    }
    /** 某层在本索引内的应载条数；按层区间统计，不含非法行。 */
    fun countForLayer(layer: StarCatalogIndex.CatalogLayer): Int =
        buckets.flatten().count { layer.contains(it.magnitude) }
    /**
     * 窗口查询：中心赤经赤纬 + 视场角 + 星等上限。先按相交桶粗筛（跨 0/360 折返扇区一并
     * 纳入），再按角度精筛，最后稳定序排序。
     * @param fovDeg 视场角（度）；合法 [0,180]，0 退化为点定位，180 为半球窗口
     * @param magLimit 星等上限；仅回 mag ≤ 该值的星
     */
    fun query(
        centerRaDeg: Double, centerDecDeg: Double, fovDeg: Double, magLimit: Double,
    ): StarCatalogIndex.QueryVerdict {
        validateQueryWindow(centerRaDeg, centerDecDeg, fovDeg)?.let { return it }
        val centerRa = StarCatalogIndex.wrapRa(centerRaDeg)
        val half = fovDeg / 2.0
        val decLo = (centerDecDeg - half).coerceIn(-90.0, 90.0)
        val decHi = (centerDecDeg + half).coerceIn(-90.0, 90.0)
        val scanned = scannedBuckets(centerRa, half, decLo, decHi)
        val (matched, matchedBuckets) = matchIn(scanned, centerRa, decLo, decHi, half, magLimit)

        val ordered = matched.sortedWith(compareBy({ it.magnitude }, { it.id }))
        return StarCatalogIndex.QueryVerdict.Hit(
            StarCatalogIndex.QueryResult(
                entries = ordered,
                scannedBuckets = scanned.size,
                matchedBuckets = matchedBuckets.size,
            ),
        )
    }

    /**
     * 窗口入参校验：非有限值 / 赤纬越界 / 视场角越界任一不合法即带回对应 [QueryVerdict.InvalidWindow]，
     * 合法返 null。单独成函数是为把三段早退判定从查询主流程剥离，缩小主方法的数据流图，
     * 便于 codegen 分函数做数据流分析；校验顺序与文案口径与原内联实现逐字一致。
     */
    private fun validateQueryWindow(
        centerRaDeg: Double, centerDecDeg: Double, fovDeg: Double,
    ): StarCatalogIndex.QueryVerdict.InvalidWindow? {
        if (!centerRaDeg.isFinite() || !centerDecDeg.isFinite() || !fovDeg.isFinite()) {
            return StarCatalogIndex.QueryVerdict.InvalidWindow("窗口中心坐标与视场角必须为有限值")
        }
        if (centerDecDeg < -90.0 || centerDecDeg > 90.0) {
            return StarCatalogIndex.QueryVerdict.InvalidWindow(
                "中心赤纬 ${centerDecDeg} 越界，合法区间 [-90, 90]",
            )
        }
        if (fovDeg < 0.0 || fovDeg > 180.0) {
            return StarCatalogIndex.QueryVerdict.InvalidWindow(
                "视场角 ${fovDeg} 越界，合法区间 [0, 180]",
            )
        }
        return null
    }

    /**
     * 枚举窗口相交桶：按赤纬带区间 × 赤经扇区序列展开桶号，带号外层、扇区内层，遍历顺序与原内联实现一致。
     * 单独成函数是为把桶枚举循环移出查询主流程；本步只产出待遍历桶表，不做星点精筛。
     */
    private fun scannedBuckets(
        centerRa: Double, half: Double, decLo: Double, decHi: Double,
    ): List<StarCatalogIndex.BucketId> {
        val bandLo = StarCatalogIndex.bandOf(decLo, decBands)
        val bandHi = StarCatalogIndex.bandOf(decHi, decBands)
        val scanned = mutableListOf<StarCatalogIndex.BucketId>()
        for (band in bandLo..bandHi) {
            for (sector in sectorRange(centerRa, half)) {
                scanned += StarCatalogIndex.BucketId(band, sector)
            }
        }
        return scanned
    }

    /**
     * 桶内精筛：遍历待查桶，按星等上限、赤纬带区间、赤经圆周差逐条过滤，带回命中条目与实际命中桶集合。
     * 单独成函数是为把精筛双循环从查询主流程剥离；过滤条件、桶集合去重语义与原内联实现一致。
     */
    private fun matchIn(
        scanned: List<StarCatalogIndex.BucketId>,
        centerRa: Double, decLo: Double, decHi: Double, half: Double, magLimit: Double,
    ): Pair<List<StarCatalogIndex.QueryEntry>, Set<StarCatalogIndex.BucketId>> {
        val matched = mutableListOf<StarCatalogIndex.QueryEntry>()
        val matchedBuckets = HashSet<StarCatalogIndex.BucketId>()
        for (bucketId in scanned) {
            val bucket = buckets[bucketId.band * raSectors + bucketId.sector]
            for (star in bucket) {
                if (star.magnitude > magLimit) continue
                if (star.decDeg < decLo || star.decDeg > decHi) continue
                if (raCircularDistance(star.raDeg, centerRa) > half) continue
                matched += entryOf(star, bucketId)
                matchedBuckets += bucketId
            }
        }
        return matched.toList() to matchedBuckets
    }
    /**
     * 选层：按目标星等与请求口径给出应载层与应载条数；金字塔层落空或目标深于深度上限时
     * 回退内置层并带原因。
     */
    fun selectLayer(
        targetMagLimit: Double,
        requested: StarCatalogIndex.LayerChoice = StarCatalogIndex.LayerChoice.AUTO,
    ): StarCatalogIndex.LayerVerdict {
        if (!targetMagLimit.isFinite()) {
            return StarCatalogIndex.LayerVerdict.InvalidTarget(
                targetMagLimit, "目标星等必须为有限值",
            )
        }
        val desired = when (requested) {
            StarCatalogIndex.LayerChoice.AUTO -> layerForMagnitude(targetMagLimit)
            StarCatalogIndex.LayerChoice.FORCE_BUILTIN -> StarCatalogIndex.CatalogLayer.BUILTIN
            StarCatalogIndex.LayerChoice.FORCE_L9 -> StarCatalogIndex.CatalogLayer.L9
            StarCatalogIndex.LayerChoice.FORCE_L11 -> StarCatalogIndex.CatalogLayer.L11
        }

        var chosen = desired
        var fallback = false
        var reason: String? = null
        if (targetMagLimit > StarCatalogIndex.MAG_DEPTH_LIMIT) {
            chosen = StarCatalogIndex.CatalogLayer.BUILTIN
            fallback = true
            reason = "目标星等 $targetMagLimit 深于深度上限 ${StarCatalogIndex.MAG_DEPTH_LIMIT}，回退内置层"
        } else if (chosen != StarCatalogIndex.CatalogLayer.BUILTIN &&
            countForLayer(chosen) == 0 &&
            countForLayer(StarCatalogIndex.CatalogLayer.BUILTIN) > 0
        ) {
            val emptyLayer = chosen
            chosen = StarCatalogIndex.CatalogLayer.BUILTIN
            fallback = true
            reason = "所选金字塔层 ${emptyLayer.code} 在本索引内无可用星，回退内置层"
        }

        return StarCatalogIndex.LayerVerdict.Decided(
            StarCatalogIndex.LayerDecision(
                chosen = chosen,
                expectedRows = countForLayer(chosen),
                fallbackToBuiltin = fallback,
                fallbackReason = reason,
                requested = requested,
                targetMagLimit = targetMagLimit,
            ),
        )
    }
    /**
     * 内置层全量自校验：把本索引 mag ≤ 6.5 装载条数与导入日志全量口径比对。
     * 缺失即判抽样（[FullLoadCheck.sampled] = true），不许当全量正常使用。
     * @param importedFullCount 导入日志给出的 mag ≤ 6.5 全量条数；切片-26:158，规格:316
     */
    fun checkFullLoad(importedFullCount: Int): StarCatalogIndex.FullLoadCheck {
        val expected = max(0, importedFullCount)
        val missing = max(0, expected - builtinFullCount)
        return StarCatalogIndex.FullLoadCheck(
            expectedCeiling = StarCatalogIndex.MAG_BUILTIN_CEILING,
            loadedBuiltinRows = builtinFullCount,
            expectedFullRows = expected,
            isComplete = missing == 0,
            missingRows = missing,
            sampled = missing > 0,
        )
    }
    /** 目标星等落层：≤6.5 内置；≤9 L9；≤11.5 L11；更深交给回退分支处理。 */
    private fun layerForMagnitude(magLimit: Double): StarCatalogIndex.CatalogLayer = when {
        magLimit <= StarCatalogIndex.MAG_BUILTIN_CEILING -> StarCatalogIndex.CatalogLayer.BUILTIN
        magLimit <= StarCatalogIndex.MAG_L9_CEILING -> StarCatalogIndex.CatalogLayer.L9
        else -> StarCatalogIndex.CatalogLayer.L11
    }
    /** 赤经圆周差（度）：结果落在 [0,180]，跨 0/360 折返。 */
    private fun raCircularDistance(ra: Double, centerRa: Double): Double {
        val delta = ((ra - centerRa) % 360.0 + 360.0) % 360.0
        return if (delta > 180.0) 360.0 - delta else delta
    }
    /** 窗口覆盖的赤经扇区编号序列；跨 0/360 返回两段连续编号，不依赖哈希序；半宽 ≥180 整球。 */
    private fun sectorRange(centerRa: Double, half: Double): List<Int> {
        if (half >= 180.0) return (0 until raSectors).toList()
        val sLo = StarCatalogIndex.sectorOf(StarCatalogIndex.wrapRa(centerRa - half), raSectors)
        val sHi = StarCatalogIndex.sectorOf(StarCatalogIndex.wrapRa(centerRa + half), raSectors)
        val noWrap = centerRa - half >= 0.0 && centerRa + half < 360.0
        return if (noWrap && sLo <= sHi) (sLo..sHi).toList()
        else (sLo until raSectors).toList() + (0..sHi).toList()
    }

    private fun entryOf(
        star: StarCatalogIndex.CatalogStar, bucketId: StarCatalogIndex.BucketId,
    ) = StarCatalogIndex.QueryEntry(
        star.id, star.raDeg, star.decDeg, star.magnitude, star.colorBv, star.mansionId, bucketId,
    )
}
