package io.legado.app.core.campaign

/**
 * 战役推演 · 双模式（沙盘 A* / 球面大圆）自动裁决内核（纯 JVM，功能侧冻结项）。
 * 〔规格依据〕切片-20《3D沙盘与地球仪合并》:83 沙盘区域走现有引擎（A* + 规则意图 +
 * 兰彻斯特结算）；:84 球面/海上走简化版（大圆弧线 + 遭遇结算，无地形分析）；:85 同一份
 * campaign.json 引擎自动判断模式；:78 沙盘区域 A* 寻路；:79 球面/海洋 Great Circle Arc；
 * :42 极地冰盖纬度 > 66.5°。
 * 〔本件定位〕只判模式与分段：不跑寻路、不算兰彻斯特数值、不做真实结算；不读时钟 / 网络 /
 * 文件；不返 null、不抛运行时异常；不引入平台类型与界面类型。寻路、结算数值、棋子与箭头
 * 渲染归上层与视觉侧。
 * 〔纯函数〕同一输入多次裁决结果一致；路径点乱序时先按 [Waypoint.sequence] 重排并在
 * [ArbitrationResult.orderTrace] 留痕。裁决优先级：战役级闸门 → 坐标口径 / 值域闸门 →
 * 重复标识闸门 → 逐段分类 → 引擎可用性闸门 → 汇总整体模式；前置边界命中即返回封闭态，
 * 不静默降级到最差模式、不猜缺失地形。
 */
interface CampaignModeArbiter {
    /** 地形类型：陆地 / 海域 / 河流 / 山地 / 关隘 / 城池 / 未知。 */
    enum class TerrainKind {
        LAND, SEA, RIVER, MOUNTAIN, PASS, CITY, UNKNOWN,
    }

    /** 路径坐标二选一：一场战役内坐标口径必须一致。 */
    sealed interface GeoCoord {
        /** 球面经纬度（度）；纬度 [-90, 90]、经度 [-180, 180]，越界落不可受理。 */
        data class LatLng(val latDeg: Double, val lngDeg: Double) : GeoCoord

        /** 平面坐标（比例尺兜底见 [Contract.PLANE_SCALE_KM_PER_UNIT]）。 */
        data class Plane(val x: Double, val y: Double) : GeoCoord
    }

    /** 逐段模式：沙盘 A* / 球面大圆 / 陆地降级简化。 */
    enum class SegmentMode {
        /** 沙盘 A*：高精度区内陆地段，带地形分析，兰彻斯特结算（切片-20:83）。 */
        SANDBOX_ASTAR,

        /** 球面大圆：海域 / 河流 / 极区 / 长跨度段，遭遇结算，无地形分析（:84、:79）。 */
        SPHERE_GREAT_CIRCLE,

        /** 陆地降级简化：陆地段缺高程 / 高精度区外 / 高程未缓存，明示只做遭遇结算。 */
        LAND_SIMPLIFIED,
    }

    /** 结算口径：兰彻斯特（沙盘地形分析后）/ 遭遇（简化口径，无地形分析）。 */
    enum class SettlementBasis { LANCHESTER, ENCOUNTER }

    /** 整体模式：纯沙盘 / 纯球面 / 混合分段 / 未裁定（终态无效或引擎不可用时）。 */
    enum class EngineMode { SANDBOX, SPHERE, MIXED, NONE }

    /**
     * 路径点（不可变纯数据）。[id] 局内不得重复；[sequence] 为行军顺序号，并列按 [id]
     * 字典序兜底；[elevationMeters] 为 null 表示高程缺失，陆地段不得假装有地形分析；
     * [realmFactionId] 相邻两点不同即跨势力边界，null = 无登记。
     */
    data class Waypoint(
        val id: String,
        val sequence: Int,
        val coord: GeoCoord,
        val terrain: TerrainKind,
        val inSandboxHighZone: Boolean,
        val elevationMeters: Double?,
        val realmFactionId: String?,
    )

    /** 战役属性（不可变）：[crossesSea] 跨海；[maxSpanKm] ≥ 0，0 落数据不足、负值不可受理；[participantCount] > 0。 */
    data class CampaignAttributes(
        val crossesSea: Boolean,
        val maxSpanKm: Double,
        val participantCount: Int,
    )

    /** 引擎能力快照（不可变）：任一不可用时对应段一律不可推演，不静默降级；[elevationCached] 为高精度高程是否已缓存。 */
    data class EngineCapabilities(
        val sandboxEngineAvailable: Boolean,
        val sphereEngineAvailable: Boolean,
        val elevationCached: Boolean,
    )

    /** 逐段划分（不可变）：[startIndex]/[endIndex] 为定序后点列下标（从 0 起）；[reason] 记录地形 / 跨海 / 量程 / 高程 / 边界各维度依据。 */
    data class RouteSegment(
        val startIndex: Int,
        val endIndex: Int,
        val startId: String,
        val endId: String,
        val mode: SegmentMode,
        val settlement: SettlementBasis,
        val crossRealmBoundary: Boolean,
        val reason: String,
    )

    /** 退化段清单：陆地段从沙盘口径降级为简化遭遇，逐条记录原因。 */
    data class DegradedSegment(
        val segmentIndex: Int,
        val startId: String,
        val endId: String,
        val reason: String,
    )

    /** 受阻需求段：所需引擎不可用，整局不可推演；[missingEngine] 记录缺哪套引擎。 */
    data class BlockedRequirement(
        val segmentIndex: Int,
        val startId: String,
        val endId: String,
        val requiredMode: SegmentMode,
        val missingEngine: String,
        val reason: String,
    )

    /** 裁决封闭结论：可推演 / 可推演但降级 / 不可推演 / 数据不足 / 不可受理，五态互斥。 */
    sealed interface ModeVerdict {
        /** 可推演：各段所需引擎齐备，地形分析口径与高程支撑一致。 */
        data class Deducible(val reason: String) : ModeVerdict
        /** 可推演但降级：存在简化 / 退化段，需向用户明示「只做遭遇结算、无地形分析」。 */
        data class Degraded(val reason: String) : ModeVerdict
        /** 不可推演：某段所需引擎不可用，按规则不静默降级到最差模式。 */
        data class Inadmissible(val reason: String) : ModeVerdict
        /** 数据不足：路径点 / 坐标 / 地形 / 高程等输入缺项，上层须补数据后重判。 */
        data class InsufficientData(val reason: String) : ModeVerdict
        /** 不可受理：战役级字段越界（负跨度、参与方非正、坐标口径混用 / 越界）。 */
        data class NotAccepted(val reason: String) : ModeVerdict
    }

    /** 裁决结果（不可变）；终态无效时仍附上已得段，供上层定位问题段。 */
    data class ArbitrationResult(
        val verdict: ModeVerdict,
        val overallMode: EngineMode,
        val segments: List<RouteSegment>,
        val degraded: List<DegradedSegment>,
        val blocked: List<BlockedRequirement>,
        val promptNoTerrainAnalysis: Boolean,
        val lanchesterSegments: List<Int>,
        val encounterSegments: List<Int>,
        val crossesDateLine: Boolean,
        val polarSegments: List<Int>,
        val orderTrace: List<String>,
    )

    /** 裁决规则口径（纯函数，阈值常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 极区纬度下界（度）：对齐切片-20:42 极地冰盖纬度 > 66.5°。 */
        const val POLAR_LAT_DEG: Double = 66.5

        /** 短跨度上限（公里）：兜底取值，战区沙盘典型半径；依据切片-20:11 战场 512×512 高精度切图。 */
        const val SHORT_MAX_KM: Double = 50.0

        /** 中跨度上限（公里）：兜底取值，超出战区高精度区即按长跨度走球面简化。 */
        const val MEDIUM_MAX_KM: Double = 500.0

        /** 平面坐标比例尺兜底：契约未给平面单位比例尺，1 单位视同 1 公里（W21 兜底，接线期可校准）。 */
        const val PLANE_SCALE_KM_PER_UNIT: Double = 1.0

        /** 日界线经度差阈值（度）：相邻两点经度差绝对值 > 180° 判定跨日界线回绕。 */
        const val DATE_LINE_LNG_DIFF_DEG: Double = 180.0

        /** 纬度每度公里均值（兜底，球面短距离估算用，只做量程分档不做精确测距）。 */
        private const val KM_PER_LAT_DEG: Double = 111.32

        /** 纯函数裁决：战役路径点 + 属性 + 引擎能力 → 封闭结果。不读平台状态、不抛异常、不兜底「顺利推演」。 */
        fun arbitrate(
            waypoints: List<Waypoint>,
            attrs: CampaignAttributes,
            caps: EngineCapabilities,
        ): ArbitrationResult {
            terminalGate(waypoints, attrs)?.let { terminal ->
                return ArbitrationResult(
                    verdict = terminal, overallMode = EngineMode.NONE,
                    segments = emptyList(), degraded = emptyList(), blocked = emptyList(),
                    promptNoTerrainAnalysis = false, lanchesterSegments = emptyList(),
                    encounterSegments = emptyList(), crossesDateLine = false,
                    polarSegments = emptyList(), orderTrace = listOf("战役级闸门未通过，未进入逐段裁决"),
                )
            }

            val orderTrace = mutableListOf<String>()
            val ordered = orderWaypoints(waypoints, orderTrace)
            val segments = mutableListOf<RouteSegment>()
            val degraded = mutableListOf<DegradedSegment>()
            val polarSegments = mutableListOf<Int>()
            var crossesDateLine = false
            var unresolved: String? = null

            for (i in 0 until ordered.size - 1) {
                val a = ordered[i]
                val b = ordered[i + 1]
                val km = estimateKm(a.coord, b.coord)
                val realmBoundary = !a.realmFactionId.isNullOrBlank() &&
                    !b.realmFactionId.isNullOrBlank() && a.realmFactionId != b.realmFactionId

                if (a.coord is GeoCoord.LatLng && b.coord is GeoCoord.LatLng) {
                    if (kotlin.math.abs(a.coord.lngDeg - b.coord.lngDeg) > DATE_LINE_LNG_DIFF_DEG) {
                        crossesDateLine = true
                    }
                    if (kotlin.math.abs(a.coord.latDeg) > POLAR_LAT_DEG ||
                        kotlin.math.abs(b.coord.latDeg) > POLAR_LAT_DEG
                    ) {
                        polarSegments.add(i)
                    }
                }

                when (val classified = classifySegment(a, b, i, km, realmBoundary, attrs, caps, degraded)) {
                    is SegmentClass.Resolved -> segments.add(classified.segment)
                    is SegmentClass.Unresolved -> unresolved = unresolved ?: classified.reason
                }
            }

            if (unresolved != null) {
                return ArbitrationResult(
                    verdict = ModeVerdict.InsufficientData(unresolved), overallMode = EngineMode.NONE,
                    segments = segments, degraded = degraded.toList(), blocked = emptyList(),
                    promptNoTerrainAnalysis = false, lanchesterSegments = emptyList(),
                    encounterSegments = emptyList(), crossesDateLine = crossesDateLine,
                    polarSegments = polarSegments.toList(), orderTrace = orderTrace,
                )
            }

            val blocked = mutableListOf<BlockedRequirement>()
            for (segment in segments) {
                missingEngine(segment.mode, caps)?.let { missing ->
                    blocked.add(
                        BlockedRequirement(
                            segmentIndex = segment.startIndex, startId = segment.startId,
                            endId = segment.endId, requiredMode = segment.mode, missingEngine = missing,
                            reason = "段「${segment.startId} → ${segment.endId}」所需 $missing 不可用，未静默降级",
                        ),
                    )
                }
            }
            if (blocked.isNotEmpty()) {
                return ArbitrationResult(
                    verdict = ModeVerdict.Inadmissible(
                        "有 ${blocked.size} 段所需引擎不可用，整局不可推演；按规则不降级到最差模式",
                    ),
                    overallMode = EngineMode.NONE, segments = segments, degraded = degraded.toList(),
                    blocked = blocked.toList(), promptNoTerrainAnalysis = false,
                    lanchesterSegments = emptyList(), encounterSegments = emptyList(),
                    crossesDateLine = crossesDateLine, polarSegments = polarSegments.toList(),
                    orderTrace = orderTrace,
                )
            }

            val lanchester = segments.filter { it.settlement == SettlementBasis.LANCHESTER }
                .map { it.startIndex }
            val encounter = segments.filter { it.settlement == SettlementBasis.ENCOUNTER }
                .map { it.startIndex }
            val verdict: ModeVerdict = if (degraded.isNotEmpty() ||
                segments.any { it.mode == SegmentMode.LAND_SIMPLIFIED }
            ) {
                ModeVerdict.Degraded(
                    "存在 ${degraded.size} 个陆地退化段与 ${encounter.size} 个遭遇段，需明示只做遭遇结算、无地形分析",
                )
            } else {
                ModeVerdict.Deducible("各段所需引擎齐备，高程与高精度区支撑一致")
            }

            return ArbitrationResult(
                verdict = verdict, overallMode = summarizeMode(segments), segments = segments,
                degraded = degraded.toList(), blocked = emptyList(),
                promptNoTerrainAnalysis = encounter.isNotEmpty(),
                lanchesterSegments = lanchester, encounterSegments = encounter,
                crossesDateLine = crossesDateLine, polarSegments = polarSegments.toList(),
                orderTrace = orderTrace,
            )
        }
        /** 战役级闸门：返回非空即终态；null 表示可进入逐段裁决。 */
        private fun terminalGate(waypoints: List<Waypoint>, attrs: CampaignAttributes): ModeVerdict? {
            if (attrs.participantCount <= 0) {
                return ModeVerdict.NotAccepted("参与方数量为 ${attrs.participantCount}，战役不可受理")
            }
            if (attrs.maxSpanKm < 0.0) {
                return ModeVerdict.NotAccepted("战役最大跨度为负（${attrs.maxSpanKm} 公里），数据异常")
            }
            if (attrs.maxSpanKm == 0.0) {
                return ModeVerdict.InsufficientData("战役跨度为 0 公里，路线无位移，无法推演")
            }
            if (waypoints.isEmpty()) return ModeVerdict.InsufficientData("路径点表为空，无法判定推演模式")
            if (waypoints.size == 1) return ModeVerdict.InsufficientData("仅一个路径点，无法构成行军路线")

            if (waypoints.map { it.coord::class }.toSet().size > 1) {
                return ModeVerdict.NotAccepted("路径点坐标口径混用（经纬度与平面坐标并存），不可受理")
            }
            for (point in waypoints) {
                when (val coord = point.coord) {
                    is GeoCoord.LatLng -> {
                        if (coord.latDeg < -90.0 || coord.latDeg > 90.0) {
                            return ModeVerdict.NotAccepted("点「${point.id}」纬度越界（${coord.latDeg}），不可受理")
                        }
                        if (coord.lngDeg < -180.0 || coord.lngDeg > 180.0) {
                            return ModeVerdict.NotAccepted("点「${point.id}」经度越界（${coord.lngDeg}），不可受理")
                        }
                    }
                    is GeoCoord.Plane -> Unit
                }
                if (point.id.isBlank()) return ModeVerdict.InsufficientData("存在空白点标识，路线记录无法归属")
            }

            val seenIds = mutableSetOf<String>()
            for (point in waypoints) {
                if (!seenIds.add(point.id)) {
                    return ModeVerdict.InsufficientData("点标识「${point.id}」重复登记，路线数据异常")
                }
            }
            return null
        }
        /** 定序：按 sequence 升序，并列按 id 字典序；乱序输入在 orderTrace 留痕。 */
        private fun orderWaypoints(
            waypoints: List<Waypoint>,
            orderTrace: MutableList<String>,
        ): List<Waypoint> {
            val originalIds = waypoints.map { it.id }
            val ordered = waypoints.sortedWith(compareBy({ it.sequence }, { it.id }))
            val orderedIds = ordered.map { it.id }
            if (originalIds != orderedIds) {
                orderTrace.add("路径点乱序，已按 sequence 重排：原序 $originalIds → 定序 $orderedIds")
            } else {
                orderTrace.add("路径点顺序已定序：$orderedIds")
            }
            return ordered
        }

        /** 逐段分类结果：已划分或 unresolved（缺地形 / 高程依据，交数据不足终态）。 */
        private sealed interface SegmentClass {
            data class Resolved(val segment: RouteSegment) : SegmentClass
            data class Unresolved(val reason: String) : SegmentClass
        }
        private fun classifySegment(
            a: Waypoint, b: Waypoint, segmentIndex: Int, km: Double,
            realmBoundary: Boolean, attrs: CampaignAttributes,
            caps: EngineCapabilities, degraded: MutableList<DegradedSegment>,
        ): SegmentClass {
            val water = a.terrain == TerrainKind.SEA || b.terrain == TerrainKind.SEA ||
                a.terrain == TerrainKind.RIVER || b.terrain == TerrainKind.RIVER
            if (water) {
                val note = if (attrs.crossesSea) "；战役跨海口径" else ""
                return SegmentClass.Resolved(
                    RouteSegment(
                        segmentIndex, segmentIndex + 1, a.id, b.id,
                        SegmentMode.SPHERE_GREAT_CIRCLE, SettlementBasis.ENCOUNTER, realmBoundary,
                        "涉水段（${a.terrain} / ${b.terrain}），走球面大圆 + 遭遇结算，无地形分析$note",
                    ),
                )
            }

            val polar = a.coord is GeoCoord.LatLng && b.coord is GeoCoord.LatLng &&
                (kotlin.math.abs((a.coord as GeoCoord.LatLng).latDeg) > POLAR_LAT_DEG ||
                    kotlin.math.abs((b.coord as GeoCoord.LatLng).latDeg) > POLAR_LAT_DEG)
            if (polar) {
                return SegmentClass.Resolved(
                    RouteSegment(
                        segmentIndex, segmentIndex + 1, a.id, b.id,
                        SegmentMode.SPHERE_GREAT_CIRCLE, SettlementBasis.ENCOUNTER, realmBoundary,
                        "极区段（纬度 > ${POLAR_LAT_DEG}°），平面沙盘 A* 不适配，走球面大圆遭遇结算",
                    ),
                )
            }

            val unknown = a.terrain == TerrainKind.UNKNOWN || b.terrain == TerrainKind.UNKNOWN
            if (unknown) {
                val hasElevation = a.elevationMeters != null && b.elevationMeters != null
                if (!hasElevation) {
                    return SegmentClass.Unresolved(
                        "段「${a.id} → ${b.id}」地形未知且高程缺失，无法确认地形口径，需补地形标注",
                    )
                }
                degraded.add(DegradedSegment(segmentIndex, a.id, b.id, "地形类型未知，按陆地简化兜底，需上层补地形标注"))
                return SegmentClass.Resolved(
                    RouteSegment(
                        segmentIndex, segmentIndex + 1, a.id, b.id,
                        SegmentMode.LAND_SIMPLIFIED, SettlementBasis.ENCOUNTER, realmBoundary,
                        "地形未知且有高程参考，保守按陆地简化遭遇结算，不做地形分析",
                    ),
                )
            }

            val highZone = a.inSandboxHighZone && b.inSandboxHighZone
            val hasElevation = a.elevationMeters != null && b.elevationMeters != null
            val inRange = km <= MEDIUM_MAX_KM
            if (highZone && hasElevation && caps.elevationCached && inRange) {
                val spanNote = if (km <= SHORT_MAX_KM) "短跨度" else "中跨度"
                val realmNote = if (realmBoundary) "；跨势力边界" else ""
                return SegmentClass.Resolved(
                    RouteSegment(
                        segmentIndex, segmentIndex + 1, a.id, b.id,
                        SegmentMode.SANDBOX_ASTAR, SettlementBasis.LANCHESTER, realmBoundary,
                        "高精度区内地形段（${a.terrain} / ${b.terrain}），高程齐备且已缓存，走沙盘 A* + 兰彻斯特结算；" +
                            "$spanNote ${"%.1f".format(km)} 公里$realmNote",
                    ),
                )
            }

            val fallback = mutableListOf<String>()
            if (!highZone) fallback.add("位于沙盘高精度区外")
            if (!hasElevation) fallback.add("陆地段缺高程数据，不得假装有地形分析")
            if (!caps.elevationCached) fallback.add("高精度高程未缓存")
            if (!inRange) fallback.add("跨度 ${"%.1f".format(km)} 公里超出战区高精度半径")
            degraded.add(DegradedSegment(segmentIndex, a.id, b.id, fallback.joinToString("；")))
            return SegmentClass.Resolved(
                RouteSegment(
                    segmentIndex, segmentIndex + 1, a.id, b.id,
                    SegmentMode.LAND_SIMPLIFIED, SettlementBasis.ENCOUNTER, realmBoundary,
                    "陆地段降级简化：${fallback.joinToString("；")}，只做遭遇结算",
                ),
            )
        }
        /** 引擎可用性闸门：返回缺的引擎名；null 表示本段所需引擎齐备。 */
        private fun missingEngine(mode: SegmentMode, caps: EngineCapabilities): String? = when (mode) {
            SegmentMode.SANDBOX_ASTAR ->
                if (caps.sandboxEngineAvailable) null else "沙盘 A* 引擎"
            SegmentMode.SPHERE_GREAT_CIRCLE,
            SegmentMode.LAND_SIMPLIFIED ->
                if (caps.sphereEngineAvailable) null else "球面简化引擎"
        }
        /** 整体模式汇总：全沙盘 / 全球面简化 / 混合；空段不进本函数。 */
        private fun summarizeMode(segments: List<RouteSegment>): EngineMode {
            val modes = segments.map { it.mode }.toSet()
            return when {
                modes.all { it == SegmentMode.SANDBOX_ASTAR } -> EngineMode.SANDBOX
                modes.all { it != SegmentMode.SANDBOX_ASTAR } -> EngineMode.SPHERE
                else -> EngineMode.MIXED
            }
        }
        /** 段里程估算（公里）：平面按比例尺兜底；经纬度按等距圆柱近似，只做量程分档。 */
        private fun estimateKm(a: GeoCoord, b: GeoCoord): Double {
            if (a is GeoCoord.Plane && b is GeoCoord.Plane) {
                return kotlin.math.hypot(a.x - b.x, a.y - b.y) * PLANE_SCALE_KM_PER_UNIT
            }
            if (a is GeoCoord.LatLng && b is GeoCoord.LatLng) {
                val dLat = a.latDeg - b.latDeg
                val dLng = (a.lngDeg - b.lngDeg) * kotlin.math.cos(kotlin.math.toRadians((a.latDeg + b.latDeg) / 2.0))
                return KM_PER_LAT_DEG * kotlin.math.hypot(dLat, dLng)
            }
            return 0.0
        }
    }
}

/**
 * 双模式裁决执行器（归功能侧）：规则收口在 [CampaignModeArbiter.Contract]，本对象只做门面转发。
 * 〔写法口径·勿回退〕同 [MarchAdvancePolicy]：实现体内一律用全限定嵌套类型，不裸写嵌套类型。
 */
object CampaignModeArbiterAdvisor : CampaignModeArbiter {

    /** 裁决门面：委托 [CampaignModeArbiter.Contract.arbitrate]，纯函数无附加状态。 */
    fun arbitrate(
        waypoints: List<CampaignModeArbiter.Waypoint>,
        attrs: CampaignModeArbiter.CampaignAttributes,
        caps: CampaignModeArbiter.EngineCapabilities,
    ): CampaignModeArbiter.ArbitrationResult =
        CampaignModeArbiter.Contract.arbitrate(waypoints, attrs, caps)
}
