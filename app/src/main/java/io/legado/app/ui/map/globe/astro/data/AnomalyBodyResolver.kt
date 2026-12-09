package io.legado.app.ui.map.globe.astro.data

/**
 * 异象 body id → 星点投影映射通道（纯 JVM、零平台依赖；判据见 W251 天体稳定键表）。
 *
 * 〔映射口径〕词表天体键分两类：
 * - 星官锚点天体：`body:xinsu` → 心宿 code `xin`；`body:beidou` → 北斗 code `beidou`，
 *   经成员表（[StarStore.memberIdsByAsterism] / `SkyNameIndex.membersOf`）解析到成员星主键；
 * - 历表 / 占位天体：日月五星、客星、彗星、陨星、天狗、景星等不挂星表成员，解析为
 *   未收录（[AnomalyBodyProjection.unresolved]），交 `core/sky/PlanetEphemeris` 历表通道；
 *   本通道不补默认星点、不静默择一、不造空投影。
 *
 * 〔边界〕本件只做 id → 成员星主键映射与投影落点收集；不重算坐标、不做命中判定、
 * 不读盘 / 时钟 / 随机。成员表缺 code 或成员星未进本帧投影时，落点逐颗跳过，不留残点。
 */
object AnomalyBodyResolver {

    /** 天体稳定键前缀；与 W251 `Contract.BODY_*` 同字面，剥离前缀不参与映射。 */
    private const val BODY_PREFIX: String = "body:"

    /**
     * 星官锚点天体 → 星官内码映射表；code 与 `asterisms_index.tsv` 成员表键逐字对齐。
     * 新增锚点天体只扩本表，不在解析分支里写字面 code。
     */
    private val BODY_TO_ASTERISM: Map<String, String> = mapOf(
        "body:xinsu" to "xin",
        "body:beidou" to "beidou",
    )

    /**
     * 解析 body id 集合 → 成员星主键分组。
     *
     * @param bodyIds 词表 / 编排下发的天体 id 清单；去重保序。
     * @param membersByCode 星官内码 → 成员星主键列表（`StarStore.memberIdsByAsterism`）。
     * @return [AnomalyBodyProjection]：已解析分组 + 未收录天体清单；未收录不进 [resolved]。
     */
    fun resolve(
        bodyIds: Collection<String>,
        membersByCode: Map<String, List<Long>>,
    ): AnomalyBodyProjection {
        val resolved = ArrayList<ResolvedAnomalyBody>()
        val unresolved = ArrayList<String>()
        bodyIds.distinct().forEach { bodyId ->
            val code = BODY_TO_ASTERISM[bodyId]
            val members = code?.let { membersByCode[it] }.orEmpty().distinct()
            if (members.isEmpty()) unresolved += bodyId else resolved += ResolvedAnomalyBody(bodyId, members)
        }
        return AnomalyBodyProjection(resolved, unresolved)
    }

    /**
     * 投影落点收集：成员星主键 → 本帧投影坐标；查不到的星点逐颗跳过，不造默认位置。
     *
     * @param resolved [resolve] 产出的已解析分组。
     * @param positionOf 星表主键 → 本帧 (x, y) 投影坐标；未投影返回 null（渲染器投影缓冲回查）。
     */
    fun project(
        resolved: List<ResolvedAnomalyBody>,
        positionOf: (Long) -> Pair<Float, Float>?,
    ): List<AnomalyBodyPoint> {
        val out = ArrayList<AnomalyBodyPoint>()
        resolved.forEach { body ->
            body.starIds.forEach { starId ->
                val pos = positionOf(starId) ?: return@forEach
                out += AnomalyBodyPoint(body.bodyId, starId, pos.first, pos.second)
            }
        }
        return out
    }

    /** 剥离 `body:` 前缀（排障 / 日志回源用；映射判定仍走完整稳定键）。 */
    fun stripPrefix(bodyId: String): String =
        if (bodyId.startsWith(BODY_PREFIX)) bodyId.substring(BODY_PREFIX.length) else bodyId
}

/** 已解析天体：稳定键 + 成员星主键去重清单（登记序即表内序）。 */
data class ResolvedAnomalyBody(
    val bodyId: String,
    val starIds: List<Long>,
)

/** 解析结论：已解析分组 + 未收录天体（历表 / 占位通道待接）；两类互斥分置。 */
data class AnomalyBodyProjection(
    val resolved: List<ResolvedAnomalyBody>,
    val unresolved: List<String>,
)

/** 单条投影落点：天体键 + 成员星主键 + 本帧屏幕坐标。 */
data class AnomalyBodyPoint(
    val bodyId: String,
    val starId: Long,
    val x: Float,
    val y: Float,
)
