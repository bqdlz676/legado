package io.legado.app.core.sky

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * 日月与五星「位置历表 + 留逆判定 + 相互角距」内核（纯 JVM 纯函数，零平台依赖）。
 * 给定 UTC 毫秒戳与天体集合，出地心黄经 / 黄纬 / 赤经 / 赤纬（度）、两两球面角距、
 * 顺行 / 逆行 / 留标记，及合朔、冲、大距、五星连珠判定。不做地平换算（交下游
 * `CelestialCoordinateSolver`）、不绘制、不读时钟、不联网、不内置星表与中文展示句。
 * 太阳取 Meeus 低精度视黄经级数；月亮取 ELP 低阶主项级数；五星取 J2000 低精度开普勒根数
 * + 牛顿迭代解偏近点角。有效年限 [1800, 2200]，越年限仍出数值但置 [BodyPosition.degraded]
 * 留痕，不给假精度。误差预算见 `docs/写码-sky-行星历表-20261202.md`。
 */
object PlanetEphemeris {

    private const val FULL_CIRCLE_DEG: Double = 360.0 // 整圈角度（度）
    private const val DAYS_PER_CENTURY: Double = 36525.0 // 一儒略世纪日数
    private const val JD_UNIX_EPOCH: Double = 2440587.5 // 1970-01-01 00:00 UTC 儒略日
    private const val JD_J2000: Double = 2451545.0 // J2000.0 历元儒略日
    private const val DAY_MS: Double = 86_400_000.0 // 一天毫秒数
    private const val VALID_YEAR_MIN: Int = 1800 // 低精度根数有效年限下界（含）
    private const val VALID_YEAR_MAX: Int = 2200 // 低精度根数有效年限上界（含）
    private const val CONJUNCTION_TOL_DEG: Double = 5.0 // 合朔黄经差容差（度，兜底定性带宽）
    private const val OPPOSITION_TOL_DEG: Double = 175.0 // 冲黄经差容差（度，兜底定性带宽）
    private const val MERCURY_ELONG_DEG: Double = 18.0 // 水星大距距角阈值（度，经验值）
    private const val VENUS_ELONG_DEG: Double = 45.0 // 金星大距距角阈值（度，经验值）
    const val DEFAULT_PEER_SPAN_DEG: Double = 30.0 // 五星连珠默认聚合跨度（度，兜底定性带宽）
    private const val STATION_VEL_DEG_PER_DAY: Double = 0.02 // 留判定速度阈值（度/日）
    private const val STATION_STEP_DAYS: Double = 2.0 // 留时刻估算扫描步长（天）
    private const val STATION_SCAN_STEPS: Int = 200 // 单侧扫描步数（400 天窗口）
    private const val STATION_BISECT_ROUNDS: Int = 6 // 留时刻二分迭代轮数

    /** 天体枚举：`code` 供异象词表 / 史源索引对齐，`labelKey` 为文案键（本件不内置文案）。 */
    enum class BodyId(val code: String, val labelKey: String) {
        SUN("sun", "sky.body.sun"),
        MOON("moon", "sky.body.moon"),
        MERCURY("mercury", "sky.body.mercury"),
        VENUS("venus", "sky.body.venus"),
        MARS("mars", "sky.body.mars"),
        JUPITER("jupiter", "sky.body.jupiter"),
        SATURN("saturn", "sky.body.saturn");

        public companion object {
            /** 按 code 反查枚举；无命中返回 null，交上层落未知天体结论。 */
            fun fromCode(code: String): BodyId? = enumValues<BodyId>().firstOrNull { it.code == code }
        }
    }

    /** 视运动方向：顺行 / 逆行 / 留（速度近零）/ 未知（缺上一时刻不可判）。 */
    enum class Direction { DIRECT, RETROGRADE, STATIONARY, UNKNOWN }

    /** 关系判定类别；无成象关系不进返回序列。 */
    enum class RelationKind { CONJUNCTION, OPPOSITION, GREATEST_ELONGATION, FIVE_PEERS_CONJUNCTION, NONE }

    /** 留时刻信息：已估算 / 未估算（带理由）；缺一侧留时刻记 [Long.MIN_VALUE]。 */
    sealed interface StationInfo {
        /** 已估算上一次 / 下一次留时刻与距下次留天数。 */
        data class Known(
            val prevStationMillis: Long,
            val nextStationMillis: Long,
            val daysToNextStation: Double,
        ) : StationInfo

        /** 未估算：未请求或扫描窗口内未检出留；理由一句中文留痕。 */
        data class NotComputed(val reason: String) : StationInfo
    }

    /**
     * 单天体位置快照。[direction] 缺上一时刻为 [Direction.UNKNOWN]；[velocityDegPerDay]
     * 不可判为 [Double.NaN]；[degraded] 标记越年限只降级留痕；[notes] 为兜底备注。
     */
    data class BodyPosition(
        val body: BodyId,
        val eclipticLongitudeDeg: Double,
        val eclipticLatitudeDeg: Double,
        val raDeg: Double,
        val decDeg: Double,
        val direction: Direction,
        val velocityDegPerDay: Double,
        val station: StationInfo,
        val degraded: Boolean,
        val notes: List<String>,
    )

    /** 两体（或五星组）关系快照；[peers] 非五星连珠为空，[longitudeDiffDeg] 归一到 [−180,180)。 */
    data class BodyRelation(
        val kind: RelationKind,
        val bodyA: BodyId,
        val bodyB: BodyId,
        val peers: List<BodyId>,
        val angularSeparationDeg: Double,
        val longitudeDiffDeg: Double,
    )

    /** 历表解算封闭结论：解得 / 入参非法 / 目标集合为空 / 含未知天体 id；互斥，禁 null 兜底。 */
    sealed interface EphemerisResult {
        /** 正常解算结论。 */
        data class Solved(
            val positions: List<BodyPosition>,
            val relations: List<BodyRelation>,
            val notes: List<String>,
        ) : EphemerisResult

        /** 入参不可受理：阈值非有限 / 非正等。 */
        data class InvalidInput(val reason: String) : EphemerisResult

        /** 目标天体集合为空：无可解算位置。 */
        data class EmptyTargetSet(val reason: String) : EphemerisResult

        /** 含未知天体 id：带回未识别 code 清单；已知天体不并入本结论。 */
        data class UnknownBodyIds(val codes: List<String>, val reason: String) : EphemerisResult
    }

    /** 五星枚举序位（五星连珠聚合用，不含日 / 月）。 */
    private val FIVE_PEERS: List<BodyId> = listOf(
        BodyId.MERCURY, BodyId.VENUS, BodyId.MARS, BodyId.JUPITER, BodyId.SATURN,
    )

    /** 开普勒根数条目：a(AU)、e、i(°)、平黄经 L(°)、近黄经 ϖ(°)、升交点 Ω(°)，各带每世纪速率。 */
    private data class Orbit(
        val a: Double, val da: Double, val e: Double, val de: Double,
        val i: Double, val di: Double, val L: Double, val dL: Double,
        val varpi: Double, val dVarpi: Double, val omegaNode: Double, val dOmega: Double,
    )

    /** 低精度根数表（Meeus《Astronomical Algorithms》第 32 章低精度集，J2000 历元）。 */
    private val ELEMENTS: Map<String, Orbit> = mapOf(
        "earth" to Orbit(1.000001018, -3.5e-8, 0.01670863, -4.205e-5, 0.0, 0.0, 100.46645768, 35999.37244981, 102.93768193, 0.32327364, 0.0, 0.0),
        "mercury" to Orbit(0.387099275, 3.7e-8, 0.20563593, 1.906e-5, 7.00497902, -5.934e-3, 252.25032350, 149472.67411175, 77.45779628, 0.16047689, 48.33076593, -0.12534081),
        "venus" to Orbit(0.72333566, -2.60e-6, 0.00677672, -4.107e-5, 3.39467605, -7.889e-4, 181.97909950, 58517.81538729, 131.60246718, 0.00268329, 76.67984255, -0.27769418),
        "mars" to Orbit(1.52371034, 1.847e-5, 0.09339410, 7.882e-5, 1.84969142, -8.131e-3, 355.45337538, 19140.30268499, 336.06084217, 0.44390162, 49.55953891, -0.29257343),
        "jupiter" to Orbit(5.20292091, -1.9133e-4, 0.04838624, -1.3220e-4, 1.30303969, -1.837e-3, 34.39684405, 3034.74612775, 14.72847983, 0.21252668, 100.47390909, 0.20469106),
        "saturn" to Orbit(9.53707032, 4.5379e-4, 0.05415060, -3.6762e-4, 2.48897235, 1.936e-3, 49.95424423, 1222.49362201, 92.86417685, -0.41897216, 113.66592489, -0.28867794),
    )

    /**
     * 枚举集合入口：解算给定天体在给定时刻的位置与关系。纯函数、确定性。[prevMillis] 缺省则
     * 方向记 [Direction.UNKNOWN]；[includeStationTimes] 默认否（省扫描开销）。
     */
    fun solve(
        ids: List<BodyId>,
        utcMillis: Long,
        prevMillis: Long? = null,
        peerSpanDeg: Double = DEFAULT_PEER_SPAN_DEG,
        includeStationTimes: Boolean = false,
    ): EphemerisResult {
        if (!peerSpanDeg.isFinite() || peerSpanDeg <= 0.0) {
            return EphemerisResult.InvalidInput("五星连珠跨度阈值须为有限正数：$peerSpanDeg")
        }
        if (ids.isEmpty()) return EphemerisResult.EmptyTargetSet("目标天体集合为空，无可解算位置")

        val notes = mutableListOf<String>()
        val jd = julianDay(utcMillis)
        val t = century(jd)
        val year = civilYear(jd)
        val degraded = year < VALID_YEAR_MIN || year > VALID_YEAR_MAX
        if (degraded) notes += "年份 $year 超出低精度根数有效年限 [$VALID_YEAR_MIN, $VALID_YEAR_MAX]，数值仅作定性参考"
        when {
            utcMillis == 0L -> notes += "时间戳为 0（1970-01-01 00:00:00 UTC），按纪元起点解算"
            utcMillis < 0L -> notes += "时间戳为负（1970 年前），按外推儒略日解算"
        }

        val prevLongitudes: Map<BodyId, Double>? = if (prevMillis != null) {
            ids.associateWith { geoEcliptic(it, century(julianDay(prevMillis))).first }
        } else null
        val dtMs = if (prevMillis != null) (utcMillis - prevMillis).toDouble() else 0.0

        val positions = ids.map { body ->
            computePosition(body, t, prevLongitudes?.get(body), dtMs, utcMillis, includeStationTimes, degraded, notes)
        }
        return EphemerisResult.Solved(positions, buildRelations(positions, peerSpanDeg), notes.toList())
    }

    /** 文案 code 集合入口：未知 code 落 [EphemerisResult.UnknownBodyIds]，其余转发 [solve]。 */
    fun solveByCodes(
        codes: List<String>,
        utcMillis: Long,
        prevMillis: Long? = null,
        peerSpanDeg: Double = DEFAULT_PEER_SPAN_DEG,
        includeStationTimes: Boolean = false,
    ): EphemerisResult {
        if (codes.isEmpty()) return EphemerisResult.EmptyTargetSet("目标天体集合为空，无可解算位置")
        val known = mutableListOf<BodyId>(); val unknown = mutableListOf<String>()
        for (code in codes) { val body = BodyId.fromCode(code); if (body == null) unknown += code else known += body }
        if (unknown.isNotEmpty()) {
            return EphemerisResult.UnknownBodyIds(unknown, "未知天体 id：${unknown.joinToString(", ")}；已知天体未并入本结论")
        }
        return solve(known, utcMillis, prevMillis, peerSpanDeg, includeStationTimes)
    }

    /** 两体球面角距（度，球面余弦式）；同经度同纬度返回 0°，余弦值越界钳回。 */
    fun angularSeparation(a: BodyPosition, b: BodyPosition): Double {
        val sa = sin(Math.toRadians(a.eclipticLatitudeDeg))
        val sb = sin(Math.toRadians(b.eclipticLatitudeDeg))
        val ca = cos(Math.toRadians(a.eclipticLatitudeDeg))
        val cb = cos(Math.toRadians(b.eclipticLatitudeDeg))
        val cosR = sa * sb + ca * cb * cos(Math.toRadians(a.eclipticLongitudeDeg - b.eclipticLongitudeDeg))
        return Math.toDegrees(acos(cosR.coerceIn(-1.0, 1.0)))
    }

    /** 一组天体黄经圆跨度（度）：360° 减相邻黄经最大空档；少于 2 体返回 0°。 */
    fun peerSpanDeg(positions: List<BodyPosition>): Double {
        if (positions.size < 2) return 0.0
        val sorted = positions.map { normalizeCircle(it.eclipticLongitudeDeg) }.sorted()
        var maxGap = sorted.first() + FULL_CIRCLE_DEG - sorted.last()
        for (i in 1 until sorted.size) maxGap = max(maxGap, sorted[i] - sorted[i - 1])
        return FULL_CIRCLE_DEG - maxGap
    }

    /** 解算单天体位置快照。 */
    private fun computePosition(
        body: BodyId, t: Double, prevLambda: Double?, dtMs: Double,
        nowMillis: Long, includeStationTimes: Boolean, degraded: Boolean, notes: MutableList<String>,
    ): BodyPosition {
        val (lambda, beta) = geoEcliptic(body, t)
        val (ra, dec) = equatorial(lambda, beta, t)
        val (direction, velocity) = classifyMotion(lambda, prevLambda, dtMs)
        return BodyPosition(
            body, lambda, beta.coerceIn(-90.0, 90.0), ra, dec,
            direction, velocity, estimateStation(body, nowMillis, includeStationTimes), degraded, notes.toList(),
        )
    }

    /** 地心黄道坐标分流：太阳 / 月亮级数，五星日心转地心。 */
    private fun geoEcliptic(body: BodyId, t: Double): Pair<Double, Double> = when (body) {
        BodyId.SUN -> sunEcliptic(t)
        BodyId.MOON -> moonEcliptic(t)
        else -> planetGeoEcliptic(body.code, t)
    }

    /** 太阳低精度视黄经（Meeus 低精度太阳位置，只取黄经分量；黄纬恒 0）。 */
    private fun sunEcliptic(t: Double): Pair<Double, Double> {
        val meanLong = 280.46646 + 36000.76983 * t + 0.0003032 * t * t
        val mRad = Math.toRadians(357.52911 + 35999.05029 * t - 0.0001537 * t * t)
        val center = (1.914602 - 0.004817 * t - 0.000014 * t * t) * sin(mRad) +
            (0.019993 - 0.000101 * t) * sin(2.0 * mRad) + 0.000289 * sin(3.0 * mRad)
        return normalizeCircle(meanLong + center - 0.00569) to 0.0
    }

    /** 月亮低阶主项级数（ELP-lite：黄经 7 项、黄纬 5 项；非全展开摄动）。 */
    private fun moonEcliptic(t: Double): Pair<Double, Double> {
        val d = 297.8501921 + 445267.1114034 * t
        val m = 357.5291092 + 35999.0502909 * t
        val mp = 134.9633964 + 477198.8675055 * t
        val f = 93.2720950 + 483202.0175233 * t
        val lp = 218.3164477 + 481267.88123421 * t
        val lambda = lp + 6.289150877 * sin(mathR(mp)) + 1.274028021 * sin(mathR(2 * d - mp)) +
            0.658309892 * sin(mathR(2 * d)) + 0.185535768 * sin(mathR(2 * d - m)) -
            0.111418270 * sin(mathR(2 * mp)) - 0.055136858 * sin(mathR(2 * d - 2 * mp)) +
            0.056950259 * sin(mathR(2 * d - mp - m))
        val beta = 5.128122881 * sin(mathR(f)) + 0.280602948 * sin(mathR(mp + f)) +
            0.277699014 * sin(mathR(mp - f)) + 0.173722515 * sin(mathR(2 * d - f)) +
            0.055413140 * sin(mathR(2 * d - mp - f))
        return normalizeCircle(lambda) to beta
    }

    /** 五星：日心黄道坐标减地球日心向量，得地心黄经 / 黄纬。 */
    private fun planetGeoEcliptic(code: String, t: Double): Pair<Double, Double> {
        val (px, py, pz) = helioVector(ELEMENTS.getValue(code), t)
        val (ex, ey, ez) = helioVector(ELEMENTS.getValue("earth"), t)
        val x = px - ex; val y = py - ey; val z = pz - ez
        val lambda = normalizeCircle(Math.toDegrees(atan2(y, x)))
        val rho = sqrt(x * x + y * y + z * z)
        val beta = Math.toDegrees(asin((z / rho).coerceIn(-1.0, 1.0)))
        return lambda to beta
    }

    /** 开普勒根数 → 日心黄道直角坐标（AU）。 */
    private fun helioVector(el: Orbit, t: Double): Triple<Double, Double, Double> {
        val a = el.a + el.da * t; val e = el.e + el.de * t; val inc = el.i + el.di * t
        val l = el.L + el.dL * t; val varpi = el.varpi + el.dVarpi * t; val omega = el.omegaNode + el.dOmega * t
        val meanAnomaly = wrap180(l - varpi)
        val (nu, eccAnomaly) = kepler(meanAnomaly, e)
        val r = a * (1.0 - e * cos(eccAnomaly))
        val argLat = Math.toRadians(varpi - omega + nu)
        val ir = Math.toRadians(inc)
        val or = Math.toRadians(omega)
        val x = r * (cos(or) * cos(argLat) - sin(or) * sin(argLat) * cos(ir))
        val y = r * (sin(or) * cos(argLat) + cos(or) * sin(argLat) * cos(ir))
        val z = r * sin(argLat) * sin(ir)
        return Triple(x, y, z)
    }

    /** 牛顿迭代解偏近点角，返回真近点角（度）与偏近点角（弧度）。 */
    private fun kepler(meanAnomalyDeg: Double, e: Double): Pair<Double, Double> {
        val mRad = Math.toRadians(meanAnomalyDeg)
        var ecc = mRad + e * sin(mRad)
        repeat(STATION_BISECT_ROUNDS) {
            ecc -= (ecc - e * sin(ecc) - mRad) / (1.0 - e * cos(ecc))
        }
        val nu = Math.toDegrees(2.0 * atan2(sqrt(1.0 + e) * sin(ecc / 2.0), sqrt(1.0 - e) * cos(ecc / 2.0)))
        return normalizeCircle(nu) to ecc
    }

    /** 黄道 → 赤道：固定黄赤交角低精度式；赤纬钳回 [−90,90]。 */
    private fun equatorial(lambda: Double, beta: Double, t: Double): Pair<Double, Double> {
        val eps = Math.toRadians(23.4392911 - 0.0130042 * t)
        val lr = Math.toRadians(lambda); val br = Math.toRadians(beta)
        val decSin = sin(br) * cos(eps) + cos(br) * sin(eps) * sin(lr)
        val dec = Math.toDegrees(asin(decSin.coerceIn(-1.0, 1.0)))
        val ra = Math.toDegrees(atan2(sin(lr) * cos(eps) - tan(br) * sin(eps), cos(lr)))
        return normalizeCircle(ra) to dec.coerceIn(-90.0, 90.0)
    }

    /** 由上一时刻黄经差判方向；缺上一时刻或时间间隔非正记未知。 */
    private fun classifyMotion(nowLambda: Double, prevLambda: Double?, dtMs: Double): Pair<Direction, Double> {
        if (prevLambda == null || dtMs <= 0.0) return Direction.UNKNOWN to Double.NaN
        val velocity = wrap180(nowLambda - prevLambda) / (dtMs / DAY_MS)
        val direction = if (abs(velocity) <= STATION_VEL_DEG_PER_DAY) Direction.STATIONARY
            else if (velocity < 0.0) Direction.RETROGRADE else Direction.DIRECT
        return direction to velocity
    }

    /** 关系判定：日月合朔 / 冲、内行星大距、五星连珠；无成象关系不进序列。 */
    private fun buildRelations(positions: List<BodyPosition>, peerSpanLimitDeg: Double): List<BodyRelation> {
        val byBody = positions.associateBy { it.body }
        val relations = mutableListOf<BodyRelation>()
        val sun = byBody[BodyId.SUN]
        val moon = byBody[BodyId.MOON]
        if (sun != null && moon != null) {
            val diff = wrap180(moon.eclipticLongitudeDeg - sun.eclipticLongitudeDeg)
            val kind = when {
                abs(diff) <= CONJUNCTION_TOL_DEG -> RelationKind.CONJUNCTION
                abs(diff) >= OPPOSITION_TOL_DEG -> RelationKind.OPPOSITION
                else -> RelationKind.NONE
            }
            if (kind != RelationKind.NONE) {
                relations += BodyRelation(kind, BodyId.SUN, BodyId.MOON, emptyList(), angularSeparation(sun, moon), diff)
            }
        }
        if (sun != null) {
            for (inner in listOf(BodyId.MERCURY, BodyId.VENUS)) {
                val planet = byBody[inner] ?: continue
                val sep = angularSeparation(sun, planet)
                val threshold = if (inner == BodyId.MERCURY) MERCURY_ELONG_DEG else VENUS_ELONG_DEG
                if (sep >= threshold) {
                    relations += BodyRelation(
                        RelationKind.GREATEST_ELONGATION, BodyId.SUN, inner, emptyList(), sep,
                        wrap180(planet.eclipticLongitudeDeg - sun.eclipticLongitudeDeg),
                    )
                }
            }
        }
        val peers = FIVE_PEERS.mapNotNull { byBody[it] }
        if (peers.size == FIVE_PEERS.size && peerSpanDeg(peers) <= peerSpanLimitDeg) {
            relations += BodyRelation(
                RelationKind.FIVE_PEERS_CONJUNCTION,
                FIVE_PEERS.first(), FIVE_PEERS[1], peers.map { it.body }, peerSpanDeg(peers), 0.0,
            )
        }
        return relations.toList()
    }

    /** 留时刻估算：中心差分求速度，符号翻转窗口内二分逼近；未请求 / 窗口未检出留痕。 */
    private fun estimateStation(body: BodyId, nowMillis: Long, include: Boolean): StationInfo {
        if (!include) return StationInfo.NotComputed("未请求留时刻估算（includeStationTimes=false）")
        val nowVelocity = stationVelocity(body, nowMillis)
        var nextMillis = Long.MIN_VALUE
        var prevMillis = Long.MIN_VALUE
        var prevV = nowVelocity
        var prevT = nowMillis
        for (k in 1..STATION_SCAN_STEPS) {
            val t = nowMillis + (k * STATION_STEP_DAYS * DAY_MS).toLong()
            val v = stationVelocity(body, t)
            if (signFlip(prevV, v)) { nextMillis = bisectStation(body, prevT, t); break }
            prevV = v
            prevT = t
        }
        prevV = nowVelocity
        prevT = nowMillis
        for (k in 1..STATION_SCAN_STEPS) {
            val t = nowMillis - (k * STATION_STEP_DAYS * DAY_MS).toLong()
            val v = stationVelocity(body, t)
            if (signFlip(prevV, v)) { prevMillis = bisectStation(body, t, prevT); break }
            prevV = v
            prevT = t
        }
        if (nextMillis == Long.MIN_VALUE && prevMillis == Long.MIN_VALUE) {
            return StationInfo.NotComputed("扫描窗口内未检出留")
        }
        val daysToNext = if (nextMillis != Long.MIN_VALUE) (nextMillis - nowMillis) / DAY_MS else Double.NaN
        return StationInfo.Known(prevMillis, nextMillis, daysToNext)
    }

    /** 速度符号是否翻转（含近零穿越）。 */
    private fun signFlip(a: Double, b: Double): Boolean =
        (a < 0.0 && b >= 0.0) || (a >= 0.0 && b < 0.0)

    /** 两时刻之间速度零点二分逼近（留时刻）。 */
    private fun bisectStation(body: BodyId, lo: Long, hi: Long): Long {
        var left = lo
        var right = hi
        repeat(STATION_BISECT_ROUNDS) {
            val mid = (left + right) / 2L
            if (signFlip(stationVelocity(body, mid), stationVelocity(body, left))) right = mid else left = mid
        }
        return (left + right) / 2L
    }

    /** 中心差分求地心黄经日变化（度/日），供留时刻扫描与二分复用。 */
    private fun stationVelocity(body: BodyId, moment: Long): Double {
        val step = STATION_STEP_DAYS * DAY_MS
        val later = geoEcliptic(body, century(julianDay(moment + step.toLong()))).first
        val earlier = geoEcliptic(body, century(julianDay(moment - step.toLong()))).first
        return wrap180(later - earlier) / (2.0 * STATION_STEP_DAYS)
    }

    /** 毫秒戳 → 儒略日；只由入参推导，不引日期库、不读时钟。 */
    private fun julianDay(utcMillis: Long): Double = JD_UNIX_EPOCH + utcMillis / DAY_MS

    /** 儒略日 → J2000 起算儒略世纪数。 */
    private fun century(jd: Double): Double = (jd - JD_J2000) / DAYS_PER_CENTURY

    /** 度 → 弧度简写。 */
    private fun mathR(deg: Double): Double = Math.toRadians(deg)

    /** 儒略日 → 公历年（粗估后按正算儒略日界钳回，仅用于有效年限比对）。 */
    private fun civilYear(jd: Double): Int {
        var y = 2000 + floor((jd - JD_J2000) / 365.2425).toInt()
        while (gregorianJdn(y + 1, 1, 1) - 0.5 <= jd) y++
        while (gregorianJdn(y, 1, 1) - 0.5 > jd) y--
        return y
    }

    /** 公历日期 → 儒略日数（正午口径，正算式与端口日期表同口径）。 */
    private fun gregorianJdn(year: Int, month: Int, day: Int): Long {
        val a = (14 - month) / 12
        val yy = year + 4800 - a
        val mm = month + 12 * a - 3
        return day + (153 * mm + 2) / 5 + 365L * yy + yy / 4 - yy / 100 + yy / 400 - 32045
    }

    /** 角度归一到 [0,360)；非有限值原样返回交上层闸门。 */
    private fun normalizeCircle(deg: Double): Double {
        if (!deg.isFinite()) return deg
        val wrapped = deg % FULL_CIRCLE_DEG
        return if (wrapped < 0.0) wrapped + FULL_CIRCLE_DEG else wrapped
    }

    /** 黄经差归一到 [−180,180)。 */
    private fun wrap180(deg: Double): Double {
        val wrapped = normalizeCircle(deg)
        return if (wrapped > 180.0) wrapped - FULL_CIRCLE_DEG else wrapped
    }
}
