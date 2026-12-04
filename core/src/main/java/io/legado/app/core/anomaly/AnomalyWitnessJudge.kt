package io.legado.app.core.anomaly

import kotlin.math.abs
import io.legado.app.core.anomaly.AnomalyWitnessJudgeContract.WitnessRequest
import io.legado.app.core.anomaly.AnomalyWitnessJudgeContract.WitnessResult

/**
 * 天文学异象「成立判定与强度裁决」纯 JVM 内核（W255，天象异象演化链第三层）。
 * 给定历表快照裁决异象是否成立、强到何种程度：sealed 结论——成立（显 / 常见 / 临界 +
 * 逐条依据明细）/ 不成立（最接近未满足判据与差值）/ 数据不足 / 不可受理。不重算天体位置、
 * 不排演出帧、不做词表匹配与史源回跳；不 import 在飞件。不读时钟 / 网络 / 文件，不取随机，
 * 不内置中文展示句。误差余量口径：余量 ≥ 误差 → 满足；[-误差, +误差) → 临界；< -误差 → 未满足；
 * 两体误差取和，误差 ≤0 按 0 处置并留痕。同输入同输出，明细只按登记序。
 */
interface AnomalyWitnessJudgeContract {
    /** 异象类型（稳定 wire 名，语义对齐词表件；本地副本，接线期由宿主层映射）。 */
    enum class AnomalyKind {
        MARS_RETROGRADE_COR, // 荧惑守心：火星留守心宿
        COMET_BEIDOU,        // 彗孛入斗：彗星 / 孛星犯北斗
        SOLAR_ECLIPSE,       // 日食
        LUNAR_ECLIPSE,       // 月食
        FIVE_PLANETS_ALIGN,  // 五星连珠
        GUEST_STAR,          // 客星出
        VENUS_DAYLIGHT,      // 太白昼见
        SKY_DOG,             // 天狗
        STAR_FALL,           // 星陨（陨星）
        AUSPICIOUS_STAR,     // 景星
    }

    /** 视运动方向（语义对齐行星历表，本地副本）。 */
    enum class Direction { DIRECT, RETROGRADE, STATIONARY, UNKNOWN }

    /** 强度三档：显（余量充裕）/ 常见（成立非极盛）/ 临界（落在误差带宽内）。 */
    enum class Strength { MARKED, COMMON, MARGINAL }

    /** 判据状态；SOFT_MISSING 为可见性软判据缺，不阻断成立。 */
    enum class CriterionState { MET, MISSED, MARGINAL, MISSING, SOFT_MISSING }

    /**
     * 单天体历表快照（自定义 DTO；null = 该量未提供）。
     * @param errorDeg 误差量级（度）；≤0 按 0 余量处置并留痕，NaN 落不可受理。
     * @param angles 两两角距表：对等天体键 → 角距（度）。
     * @param elongationDeg 距角（度，距日角距）；null = 未估算。
     */
    data class BodySnapshot(
        val body: String,
        val eclipticLongitudeDeg: Double?,
        val eclipticLatitudeDeg: Double?,
        val raDeg: Double?,
        val decDeg: Double?,
        val direction: Direction,
        val daysToStation: Double?,
        val angles: Map<String, Double>,
        val errorDeg: Double,
        val elongationDeg: Double?,
    )

    /** 裁决请求（自定义 DTO）；[extras] 附加量（如 `fall-count`），缺省空表。 */
    data class WitnessRequest(
        val kind: AnomalyKind?,
        val bodies: List<BodySnapshot>,
        val sunMoonLongitudeDiffDeg: Double?,
        val observerLatitudeDeg: Double?,
        val observerLongitudeDeg: Double?,
        val extras: Map<String, Double> = emptyMap(),
    )

    /**
     * 单条依据明细：判据键 + 文案键 + 实测值 + 门限 + 误差余量 + 差值（favor 方向为正）+ 状态。
     * 不许只给布尔；实测 / 门限 / 差值都可回读。[withinMarked] 是否进入显档门限，无细分则 null。
     */
    data class CriterionEvidence(
        val criterionKey: String,
        val labelKey: String,
        val observed: Double?,
        val thresholdDeg: Double?,
        val toleranceDeg: Double,
        val gapDeg: Double?,
        val state: CriterionState,
        val detailKey: String,
        val withinMarked: Boolean? = null,
    )

    /** 裁决结论 sealed：成立 / 不成立 / 数据不足 / 不可受理；互斥，禁 null 兜底。 */
    sealed interface WitnessResult {
        /** 成立：类型 + 强度档 + 逐条明细（登记序）。 */
        data class Established(val kind: AnomalyKind, val strength: Strength, val evidences: List<CriterionEvidence>) : WitnessResult
        /** 不成立：[nearestMiss] 为差值最差的未满足判据。 */
        data class Refuted(val kind: AnomalyKind, val nearestMiss: CriterionEvidence, val evidences: List<CriterionEvidence>) : WitnessResult
        /** 数据不足：理由键 + 缺失字段清单（稳定序）+ 已可得明细。 */
        data class Insufficient(val reasonKey: String, val missingFields: List<String>, val evidences: List<CriterionEvidence>) : WitnessResult
        /** 不可受理（非有限值 / 未知类型码）；带理由键，不抛异常、不返 null。 */
        data class Rejected(val reasonKey: String) : WitnessResult
    }

    /** 判据方向：门限口径。 */
    enum class Favor { AT_MOST, AT_LEAST, NEAR_ZERO, NEAR_180, PRESENT_FINITE }
    /** 判定规则、门限与天体键集中处（纯函数；阈值 / 键名单一来源，供单测逐例核对）。 */
    object Contract {

        // ── 天体稳定键（与词表件同字面；本地副本，不 import 在飞件） ──
        const val BODY_SUN: String = "body:sun"
        const val BODY_MOON: String = "body:moon"
        const val BODY_MARS: String = "body:mars"
        const val BODY_VENUS: String = "body:venus"
        const val BODY_XINSU: String = "body:xinsu"
        const val BODY_BEIDOU: String = "body:beidou"
        const val BODY_GUEST_STAR: String = "body:guest-star"
        const val BODY_COMET: String = "body:comet"
        const val BODY_FALLING_STAR: String = "body:falling-star"
        const val BODY_SKY_DOG: String = "body:sky-dog"
        const val BODY_AUSPICIOUS_STAR: String = "body:auspicious-star"

        /** 五星连珠参与聚合的五颗行星键（本地副本，对齐历表 BodyId code 语义）。 */
        val PEER_PLANET_KEYS: List<String> = listOf(
            "body:mercury", BODY_VENUS, BODY_MARS, "body:jupiter", "body:saturn",
        )

        // ── 门限常量（值与出处 / 兜底理由见报告「判定门限表」） ──
        const val COR_SEPARATION_MARKED_DEG: Double = 2.0   // 守心角距显档；兜底：数度带宽
        const val COR_SEPARATION_COMMON_DEG: Double = 5.0   // 守心角距常见档
        const val STATION_WINDOW_DAYS: Double = 30.0        // 守留窗口（天）；兜底：朔望周期内
        val XINSU_BAND_START_DEG: Double = 4.0 * 360.0 / 28.0 // 心宿起度；等分兜底，对齐 TwentyEightMansions.kt:145/:137
        val XINSU_BAND_END_DEG: Double = 5.0 * 360.0 / 28.0   // 心宿止度（左闭右开）
        const val COMET_SEPARATION_MARKED_DEG: Double = 5.0 // 彗孛入斗角距显档；兜底：入斗带宽
        const val COMET_SEPARATION_COMMON_DEG: Double = 10.0
        const val SYZYGY_MARKED_DEG: Double = 1.0           // 朔望黄经差显档；通行：交食在朔望数度内
        const val SYZYGY_COMMON_DEG: Double = 3.0
        const val ECLIPSE_LIMIT_LAT_DEG: Double = 5.5       // 交食限黄纬；通行天文约 5.5°
        const val ALIGN_SPREAD_MARKED_DEG: Double = 10.0    // 五星聚显档；兜底：聚于一宿
        const val ALIGN_SPREAD_COMMON_DEG: Double = 30.0   // 对齐 PlanetEphemeris.kt:36 DEFAULT_PEER_SPAN_DEG
        const val VENUS_ELONGATION_MARKED_DEG: Double = 40.0 // 昼见距角显档；兜底：大距 45–48°
        const val VENUS_ELONGATION_COMMON_DEG: Double = 35.0
        const val PRESENCE_THRESHOLD: Double = 1.0         // 存在性门限：快照在且坐标有限

        // ── 理由键 / 字段键（单测逐字断言） ──
        const val REASON_KIND_MISSING: String = "kind-missing"
        const val REASON_NON_FINITE: String = "input-non-finite"
        const val REASON_UNKNOWN_KIND: String = "kind-unknown"
        const val REASON_BODY_MISSING: String = "body-missing"
        const val REASON_COORD_MISSING: String = "coordinate-missing"
        const val FIELD_KIND: String = "kind"
        const val DETAIL_ERROR_NONPOSITIVE: String = "error-nonpositive"
        const val DETAIL_STATION_CONFLICT: String = "station-days-contradiction"

        /** 各异象必备天体键表（登记序即判据序）。 */
        private val REQUIRED_BODIES: Map<AnomalyKind, List<String>> = mapOf(
            AnomalyKind.MARS_RETROGRADE_COR to listOf(BODY_MARS, BODY_XINSU),
            AnomalyKind.COMET_BEIDOU to listOf(BODY_COMET, BODY_BEIDOU),
            AnomalyKind.SOLAR_ECLIPSE to listOf(BODY_SUN, BODY_MOON),
            AnomalyKind.LUNAR_ECLIPSE to listOf(BODY_MOON, BODY_SUN),
            AnomalyKind.FIVE_PLANETS_ALIGN to PEER_PLANET_KEYS,
            AnomalyKind.GUEST_STAR to listOf(BODY_GUEST_STAR),
            AnomalyKind.VENUS_DAYLIGHT to listOf(BODY_VENUS),
            AnomalyKind.SKY_DOG to listOf(BODY_SKY_DOG),
            AnomalyKind.STAR_FALL to listOf(BODY_FALLING_STAR),
            AnomalyKind.AUSPICIOUS_STAR to listOf(BODY_AUSPICIOUS_STAR),
        )

        /** 软判据键：缺了只留痕，不阻断成立、不计入数据不足。 */
        private val SOFT_CRITERIA: Set<String> = setOf("observer-location", "fall-count")

        /** 按 wire 名反查类型；无命中返回 null。 */
        fun kindByCode(code: String?): AnomalyKind? =
            enumValues<AnomalyKind>().firstOrNull { it.name == code }

        /** 单条裁决入口：纯函数，不抛异常、不返 null；任何边界落 sealed 结论。 */
        fun judge(request: WitnessRequest): WitnessResult {
            if (!finite(request)) return WitnessResult.Rejected(REASON_NON_FINITE)
            val kind = request.kind ?: return WitnessResult.Insufficient(
                REASON_KIND_MISSING, listOf(FIELD_KIND), emptyList(),
            )
            val snapshots = request.bodies.associateBy { it.body }
            val missingBodies = REQUIRED_BODIES.getValue(kind).filter { !snapshots.containsKey(it) }
            if (missingBodies.isNotEmpty()) {
                return WitnessResult.Insufficient(REASON_BODY_MISSING, missingBodies, emptyList())
            }
            val evidences = adjudicate(kind, request, snapshots)
            val missingFields = collectMissingFields(evidences)
            if (missingFields.isNotEmpty()) {
                return WitnessResult.Insufficient(REASON_COORD_MISSING, missingFields, evidences)
            }
            val hard = evidences.filter { it.criterionKey !in SOFT_CRITERIA }
            val missed = hard.filter { it.state == CriterionState.MISSED }
            if (missed.isNotEmpty()) {
                // nearestMiss：差值最接近满足门限（gap 最大、最不负）的未满足判据，非差值最差者。
                val nearest = missed.maxByOrNull { it.gapDeg ?: Double.NEGATIVE_INFINITY }!!
                return WitnessResult.Refuted(kind, nearest, evidences)
            }
            val strength = when {
                hard.any { it.state == CriterionState.MARGINAL } -> Strength.MARGINAL
                hard.all { it.state == CriterionState.MET && it.withinMarked != false } -> Strength.MARKED
                else -> Strength.COMMON
            }
            return WitnessResult.Established(kind, strength, evidences)
        }

        /** 按 wire 名裁决：类型码未命中落 [WitnessResult.Rejected]，其余转发 [judge]。 */
        fun judgeByCode(code: String?, request: WitnessRequest): WitnessResult {
            val kind = kindByCode(code) ?: return WitnessResult.Rejected(REASON_UNKNOWN_KIND)
            return judge(request.copy(kind = kind))
        }

        /** 批量裁决：与入参一一对应，顺序稳定，纯函数确定性。 */
        fun judgeBatch(requests: List<WitnessRequest>): List<WitnessResult> = requests.map { judge(it) }

        // ── 内部实现 ──

        /** 全量有限性：NaN / 无穷落不可受理；null 是「未提供」，归数据不足分支。 */
        private fun finite(request: WitnessRequest): Boolean {
            fun ok(d: Double?): Boolean = d == null || d.isFinite()
            if (!ok(request.sunMoonLongitudeDiffDeg)) return false
            if (!ok(request.observerLatitudeDeg) || !ok(request.observerLongitudeDeg)) return false
            for ((k, v) in request.extras) if (k.isEmpty() || !v.isFinite()) return false
            for (b in request.bodies) {
                if (!ok(b.eclipticLongitudeDeg) || !ok(b.eclipticLatitudeDeg)) return false
                if (!ok(b.raDeg) || !ok(b.decDeg)) return false
                if (!ok(b.daysToStation) || !b.errorDeg.isFinite()) return false
                if (!ok(b.elongationDeg)) return false
                for (v in b.angles.values) if (!v.isFinite()) return false
            }
            return true
        }

        /** 按类型装配判据明细；登记序固定，输出不随遍历序漂移。 */
        private fun adjudicate(
            kind: AnomalyKind, request: WitnessRequest, snapshots: Map<String, BodySnapshot>,
        ): List<CriterionEvidence> = when (kind) {
            AnomalyKind.MARS_RETROGRADE_COR -> marsCor(snapshots)
            AnomalyKind.COMET_BEIDOU -> cometBeidou(snapshots)
            AnomalyKind.SOLAR_ECLIPSE -> eclipse(snapshots, request, lunar = false)
            AnomalyKind.LUNAR_ECLIPSE -> eclipse(snapshots, request, lunar = true)
            AnomalyKind.FIVE_PLANETS_ALIGN -> fivePeersAlign(snapshots)
            AnomalyKind.GUEST_STAR -> presence(BODY_GUEST_STAR, snapshots, "guest-star-present")
            AnomalyKind.VENUS_DAYLIGHT -> venusDaylight(snapshots)
            AnomalyKind.SKY_DOG -> presence(BODY_SKY_DOG, snapshots, "sky-dog-present")
            AnomalyKind.STAR_FALL -> starFall(snapshots, request)
            AnomalyKind.AUSPICIOUS_STAR -> presence(BODY_AUSPICIOUS_STAR, snapshots, "auspicious-star-present")
        } + observerEvidence(request)

        /** 荧惑守心：角距 + 留逆 + 心宿黄经带 三条硬判据。 */
        private fun marsCor(snapshots: Map<String, BodySnapshot>): List<CriterionEvidence> {
            val mars = snapshots.getValue(BODY_MARS)
            val xinsu = snapshots.getValue(BODY_XINSU)
            val sepEvidence = assess(
                "mars-xinsu-separation", "anomaly.criterion.cor.separation",
                mars.angles[BODY_XINSU], COR_SEPARATION_COMMON_DEG, COR_SEPARATION_MARKED_DEG,
                tolerance(mars, xinsu), Favor.AT_MOST,
            )
            val stationEvidence = stationEvidence(mars)
            val bandEvidence = assess(
                "mars-in-xinsu-band", "anomaly.criterion.cor.band",
                mars.eclipticLongitudeDeg, XINSU_BAND_END_DEG, null,
                mars.errorDeg.coerceAtLeast(0.0), Favor.AT_MOST, rangeLow = XINSU_BAND_START_DEG,
            )
            return listOf(sepEvidence, stationEvidence, bandEvidence)
        }

        /** 留逆判据：方向须为留 / 逆行；标留但距留超窗口属标志与天数矛盾，按未满足留痕。 */
        private fun stationEvidence(mars: BodySnapshot): CriterionEvidence {
            val days = mars.daysToStation
            val contradiction = mars.direction == Direction.STATIONARY &&
                days != null && days > STATION_WINDOW_DAYS
            val observed = days ?: if (mars.direction == Direction.RETROGRADE) 0.0 else null
            val state = when {
                mars.direction == Direction.UNKNOWN -> CriterionState.MISSING
                contradiction -> CriterionState.MISSED
                days == null -> CriterionState.MISSING
                mars.direction == Direction.STATIONARY || mars.direction == Direction.RETROGRADE ->
                    if (days <= STATION_WINDOW_DAYS) CriterionState.MET else CriterionState.MISSED
                else -> CriterionState.MISSED
            }
            val gap = if (observed == null) null else STATION_WINDOW_DAYS - observed
            return CriterionEvidence(
                "mars-station-retrograde", "anomaly.criterion.cor.station", observed,
                STATION_WINDOW_DAYS, mars.errorDeg.coerceAtLeast(0.0), gap, state,
                if (contradiction) DETAIL_STATION_CONFLICT else "",
            )
        }

        /** 彗孛入斗：彗星与北斗角距。 */
        private fun cometBeidou(snapshots: Map<String, BodySnapshot>): List<CriterionEvidence> {
            val comet = snapshots.getValue(BODY_COMET)
            val beidou = snapshots.getValue(BODY_BEIDOU)
            return listOf(
                assess(
                    "comet-beidou-separation", "anomaly.criterion.comet.separation",
                    comet.angles[BODY_BEIDOU], COMET_SEPARATION_COMMON_DEG, COMET_SEPARATION_MARKED_DEG,
                    tolerance(comet, beidou), Favor.AT_MOST,
                ),
            )
        }

        /** 交食：朔望黄经差 + 月球黄纬；日食近 0°，月食近 180°。 */
        private fun eclipse(
            snapshots: Map<String, BodySnapshot>, request: WitnessRequest, lunar: Boolean,
        ): List<CriterionEvidence> {
            val moon = snapshots.getValue(BODY_MOON)
            val diffEvidence = assess(
                if (lunar) "moon-sun-opposition" else "sun-moon-conjunction",
                if (lunar) "anomaly.criterion.lunar.opposition" else "anomaly.criterion.solar.conjunction",
                request.sunMoonLongitudeDiffDeg, SYZYGY_COMMON_DEG, SYZYGY_MARKED_DEG,
                moon.errorDeg.coerceAtLeast(0.0), if (lunar) Favor.NEAR_180 else Favor.NEAR_ZERO,
            )
            val latEvidence = assess(
                "moon-ecliptic-latitude", "anomaly.criterion.eclipse.latitude",
                moon.eclipticLatitudeDeg?.let { abs(it) }, ECLIPSE_LIMIT_LAT_DEG, null,
                moon.errorDeg.coerceAtLeast(0.0), Favor.AT_MOST,
            )
            return listOf(diffEvidence, latEvidence)
        }

        /** 五星连珠：五颗行星黄经最大跨度。 */
        private fun fivePeersAlign(snapshots: Map<String, BodySnapshot>): List<CriterionEvidence> {
            val peers = PEER_PLANET_KEYS.mapNotNull { snapshots[it] }
            val longitudes = peers.mapNotNull { it.eclipticLongitudeDeg }
            val spread = if (longitudes.size == PEER_PLANET_KEYS.size) {
                longitudes.maxOrNull()!! - longitudes.minOrNull()!!
            } else null
            val tol = peers.maxOfOrNull { it.errorDeg.coerceAtLeast(0.0) } ?: 0.0
            return listOf(
                assess(
                    "five-peers-longitude-spread", "anomaly.criterion.align.spread",
                    spread, ALIGN_SPREAD_COMMON_DEG, ALIGN_SPREAD_MARKED_DEG, tol, Favor.AT_MOST,
                ),
            )
        }

        /** 太白昼见：金星距角。 */
        private fun venusDaylight(snapshots: Map<String, BodySnapshot>): List<CriterionEvidence> {
            val venus = snapshots.getValue(BODY_VENUS)
            return listOf(
                assess(
                    "venus-elongation", "anomaly.criterion.venus.elongation",
                    venus.elongationDeg, VENUS_ELONGATION_COMMON_DEG, VENUS_ELONGATION_MARKED_DEG,
                    venus.errorDeg.coerceAtLeast(0.0), Favor.AT_LEAST,
                ),
            )
        }

        /** 星陨：陨星体存在性 + 附加计数（未提供为软缺，不阻断）。 */
        private fun starFall(
            snapshots: Map<String, BodySnapshot>, request: WitnessRequest,
        ): List<CriterionEvidence> {
            val present = presence(BODY_FALLING_STAR, snapshots, "falling-star-present")
            val count = request.extras["fall-count"]
            val countEvidence = if (count == null) {
                CriterionEvidence(
                    "fall-count", "anomaly.criterion.starfall.count", null, PRESENCE_THRESHOLD,
                    0.0, null, CriterionState.SOFT_MISSING, "",
                )
            } else {
                assess(
                    "fall-count", "anomaly.criterion.starfall.count", count,
                    PRESENCE_THRESHOLD, null, 0.0, Favor.AT_LEAST,
                )
            }
            return present + countEvidence
        }

        /** 存在性判据：快照在且至少一组天球坐标有限；记录型异象无可比角距显档，成立即常见。 */
        private fun presence(
            key: String, snapshots: Map<String, BodySnapshot>, criterionKey: String,
        ): List<CriterionEvidence> {
            val body = snapshots[key]
            val finiteCoord = body?.let {
                listOf(it.eclipticLongitudeDeg, it.raDeg).any { v -> v != null && v.isFinite() }
            } ?: false
            val observed = if (finiteCoord) PRESENCE_THRESHOLD else null
            val state = if (body == null || !finiteCoord) CriterionState.MISSING else CriterionState.MET
            val error = (body?.errorDeg ?: 0.0).coerceAtLeast(0.0)
            val detail = if ((body?.errorDeg ?: 0.0) <= 0.0) DETAIL_ERROR_NONPOSITIVE else ""
            return listOf(
                CriterionEvidence(
                    criterionKey, "anomaly.criterion.$criterionKey", observed, PRESENCE_THRESHOLD,
                    error,
                    if (observed == null) null else PRESENCE_THRESHOLD - observed, state, detail,
                    withinMarked = false,
                ),
            )
        }

        /** 观测点可见性软判据：缺经纬度只留痕，不阻断成立。 */
        private fun observerEvidence(request: WitnessRequest): List<CriterionEvidence> {
            val present = request.observerLatitudeDeg != null && request.observerLongitudeDeg != null
            return listOf(
                CriterionEvidence(
                    "observer-location", "anomaly.criterion.observer",
                    if (present) 1.0 else null, PRESENCE_THRESHOLD, 0.0,
                    if (present) 0.0 else null,
                    if (present) CriterionState.MET else CriterionState.SOFT_MISSING, "",
                ),
            )
        }

        /** 两体误差之和；≤0 按 0 处置。 */
        private fun tolerance(a: BodySnapshot, b: BodySnapshot): Double =
            (a.errorDeg + b.errorDeg).coerceAtLeast(0.0)

        /** 黄经圈上到目标角的圆距（度）：360° 回绕到 0°，180° 两侧对称。 */
        private fun circularDist(value: Double, target: Double): Double {
            val wrapped = ((value % 360.0) + 360.0) % 360.0
            val d = abs(wrapped - target)
            return if (d < 360.0 - d) d else 360.0 - d
        }

        /**
         * 通用数值判据评估。[rangeLow] 非空为区间判据（黄经带）：实测须落在 [rangeLow, threshold)；
         * [marked] 为显档门限（可空：不分显 / 常见）。
         */
        private fun assess(
            key: String, labelKey: String, observed: Double?, threshold: Double,
            marked: Double?, tolerance: Double, favor: Favor, rangeLow: Double? = null,
        ): CriterionEvidence {
            if (observed == null) {
                return CriterionEvidence(key, labelKey, null, threshold, tolerance, null, CriterionState.MISSING, "")
            }
            val margin = when (favor) {
                Favor.AT_MOST -> threshold - observed
                Favor.AT_LEAST -> observed - threshold
                Favor.NEAR_ZERO -> threshold - circularDist(observed, 0.0)
                Favor.NEAR_180 -> threshold - circularDist(observed, 180.0)
                Favor.PRESENT_FINITE -> PRESENCE_THRESHOLD - observed
            }
            val withinMarked = when {
                marked == null -> null
                favor == Favor.AT_MOST -> observed <= marked + tolerance
                favor == Favor.AT_LEAST -> observed >= marked - tolerance
                favor == Favor.NEAR_ZERO -> circularDist(observed, 0.0) <= marked + tolerance
                favor == Favor.NEAR_180 -> circularDist(observed, 180.0) <= marked + tolerance
                else -> null
            }
            val inBand = rangeLow == null || (observed >= rangeLow - tolerance && observed < threshold + tolerance)
            val state = when {
                !inBand -> CriterionState.MISSED
                margin >= tolerance -> CriterionState.MET
                margin >= -tolerance -> CriterionState.MARGINAL
                else -> CriterionState.MISSED
            }
            val detail = if (tolerance <= 0.0) DETAIL_ERROR_NONPOSITIVE else ""
            return CriterionEvidence(key, labelKey, observed, threshold, tolerance, margin, state, detail, withinMarked)
        }

        /** 收集硬判据缺字段清单；软判据缺不计入数据不足。 */
        private fun collectMissingFields(evidences: List<CriterionEvidence>): List<String> =
            evidences.filter { it.state == CriterionState.MISSING && it.criterionKey !in SOFT_CRITERIA }
                .map { it.criterionKey }
    }
}

/** 判定门面（归功能侧）：规则收口在 [Contract]，本对象只做转发，纯函数无附加状态。 */
object AnomalyWitnessJudge : AnomalyWitnessJudgeContract {
    fun judge(request: AnomalyWitnessJudgeContract.WitnessRequest): AnomalyWitnessJudgeContract.WitnessResult =
        AnomalyWitnessJudgeContract.Contract.judge(request)
    fun judgeByCode(code: String?, request: AnomalyWitnessJudgeContract.WitnessRequest): AnomalyWitnessJudgeContract.WitnessResult =
        AnomalyWitnessJudgeContract.Contract.judgeByCode(code, request)
    fun judgeBatch(requests: List<AnomalyWitnessJudgeContract.WitnessRequest>): List<AnomalyWitnessJudgeContract.WitnessResult> =
        AnomalyWitnessJudgeContract.Contract.judgeBatch(requests)
}
