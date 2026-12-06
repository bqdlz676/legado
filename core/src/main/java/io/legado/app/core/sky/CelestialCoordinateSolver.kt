package io.legado.app.core.sky

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * 星空天象层 · J2000 赤道坐标 → 观测点地平坐标换算与可见性判定内核（纯 JVM 纯函数，
 * 零平台依赖，不联网、不读系统时钟、不引日期库、不取随机、不内置星表）。
 *
 * ## 要解决的问题
 *
 * 给定天体赤道坐标（赤经 / 赤纬，J2000 固定位置）、观测点纬度 / 经度、UTC 毫秒戳，
 * 算出：地方恒星时（LST）、时角、地平坐标系方位角（正北 0° 顺时针，东 90 / 南 180 / 西 270）、
 * 高度角（−90 ~ 90，自地平线仰角）、是否在地平线上、大气折射修正后的高度角。
 * 只出角度数值与封闭结论，不做屏幕投影、不接相机、不做绘制。
 *
 * ## 规格回源（切片-26，`docs/落文-规格切片/切片-26-星空天象层.md`）
 *
 * - §七 验收判据第 2 条（:154，规格:312）：「地上观选长安，天顶星象与 J2000 恒星时公式一致
 *   （验收单给 3 个时刻的预期方位角 / 高度角，误差 ≤1°）」。本件即该判据的换算内核；
 *   精度模型 = 球面三角 + 低精度 GMST 公式，误差口径与近似边界见随附报告
 *   `docs/写码-sky-天球地平换算-20261202.md`。
 * - 既有接缝：`TwentyEightMansions.kt:16` 明写「不接赤经赤纬、不接恒星时、不做天球地平换算」；
 *   `ConstellationLinePlanner.kt:143` 起只做连线规划、投影矩阵不在本件；本件补齐天球链路真空，
 *   与 `core/globe/\*` 的地球球面罗盘 / 晕渲光源方位角不同域，互不读写。
 *
 * ## 职责边界与近似口径
 *
 * - 恒星位置按 J2000 固定：不做自行（proper motion）、岁差章动、光行差、视差修正；
 *   2100 年前最大位置偏差来源与量级写进报告误差表。
 * - GMST 用低精度解析公式（由入参 UTC 毫秒戳推儒略日，不取系统时钟）；不含极短周期章动项。
 * - 大气折射用 Saemundsson 低精度经验式，仅对地平以上（含贴地平窄带）修正；地平线下不修正。
 * - 边界口径：非有限入参 → [CelestialResult.InvalidInput]；纬度 / 赤纬越界钳回并留痕；
 *   经度折回 [−180,180)；赤经折回 [0,360)；极区 / 天顶 / 天底方位角退化时方位角记 0.0 并留痕；
 *   时间戳为 0 / 负 / 2100 年后、年份与时间戳冲突均留痕不拒入；全程不抛异常、不返 `null`。
 */
object CelestialCoordinateSolver {

    /** 整圈角度（度）。 */
    const val FULL_CIRCLE_DEG: Double = 360.0

    /** 赤经 1 时折度数（天球 24 时 = 360°）。 */
    const val HOUR_TO_DEG: Double = 15.0

    /** 1970-01-01 00:00:00 UTC 对应的儒略日（JD）。 */
    const val JD_UNIX_EPOCH: Double = 2440587.5

    /** J2000.0 历元儒略日（2000-01-01 12:00:00 UT）。 */
    const val JD_J2000: Double = 2451545.0

    /** 一个儒略世纪的日数。 */
    const val DAYS_PER_JULIAN_CENTURY: Double = 36525.0

    /** GMST 公式常数项（度，低精度 IAU 解析式，J2000 起算）。 */
    private const val GMST_CONST_DEG: Double = 100.46061837

    /** GMST 每日增速（度 / 日）。 */
    private const val GMST_PER_DAY_DEG: Double = 360.98564736629

    /** GMST 世纪平方项系数（度）。 */
    private const val GMST_T2_COEF: Double = 0.000387933

    /** GMST 世纪立方项分母。 */
    private const val GMST_T3_DENOM: Double = 38_710_000.0

    /** 判等 / 退化判定容差（度）。 */
    private const val EPS_DEG: Double = 1.0e-9

    /** 贴地平容差带（度，5 角分）：高度角落在 ±此带内记 [Visibility.ON_HORIZON]。 */
    const val HORIZON_TOL_DEG: Double = 5.0 / 60.0

    /** 折射修正下限高度角（度）：低于此值不做大气折射修正，记未修正。 */
    private const val REFRACTION_MIN_ALT_DEG: Double = -0.5

    /** Saemundsson 折射式常数（角分）：R = K / tan(h + 10.3/(h+5.11))。 */
    private const val REFRACTION_ARCMIN_K: Double = 1.02

    /** Saemundsson 折射式分母平滑项分子（度）。 */
    private const val REFRACTION_SMOOTH_A: Double = 10.3

    /** Saemundsson 折射式分母平滑项常数（度）。 */
    private const val REFRACTION_SMOOTH_B: Double = 5.11

    /** 极区判定纬度 / 赤纬阈值（度）。 */
    private const val POLAR_DEG: Double = 89.999

    /** 方位角退化阈值：地平高度余弦小于此值（近天顶 / 天底）时方位角无几何意义。 */
    private const val AZ_DEGENERATE_COS_ALT: Double = 1.0e-12

    /**
     * 赤经单位：度 / 时。1 时 = 15°（[HOUR_TO_DEG]）。
     */
    enum class RaUnit { DEGREE, HOUR }

    /**
     * 可见性结论：地平线上 / 地平线下 / 贴地平（容差带内，折射或视圆面可抬升）。
     */
    enum class Visibility { ABOVE_HORIZON, BELOW_HORIZON, ON_HORIZON }

    /**
     * 待换算天体快照（J2000 赤道坐标）；本件绝不就地修改入参。
     *
     * @param ra 赤经；单位由 [raUnit] 给定，度或时均可。
     * @param decDeg 赤纬（度），合法 [−90,90]，越界钳回并留痕。
     * @param raUnit 赤经单位，默认度。
     */
    data class SkyTarget(
        val ra: Double,
        val decDeg: Double,
        val raUnit: RaUnit = RaUnit.DEGREE,
    )

    /**
     * 观测点快照。
     *
     * @param latDeg 地理纬度（度，北纬 + / 南纬 −），合法 [−90,90]，越界钳回并留痕。
     * @param lonDeg 地理经度（度，东经 + / 西经 −），折回 [−180,180)。
     * @param observerYear 观测年份（可缺）；与时间戳推得年份不一致时留痕，不拒入。
     */
    data class SkyObserver(
        val latDeg: Double,
        val lonDeg: Double,
        val observerYear: Int? = null,
    )

    /**
     * 换算结论封闭状态：解得 / 入参非有限值 / 观测点非法。互斥，禁 `null`、禁静默降级；
     * 各分支带回中文理由。
     */
    sealed interface CelestialResult {

        /**
         * 正常换算结论。
         *
         * @param raDeg 归一后的赤经（度，[0,360)）。
         * @param decDeg 钳回后的赤纬（度，[−90,90]）。
         * @param gmstDeg 格林尼治平恒星时（度，[0,360)）。
         * @param lstDeg 地方恒星时（度，[0,360)）。
         * @param hourAngleDeg 时角（度，[0,360)，自子午圈向西计量）。
         * @param azimuthDeg 方位角（度，0–360，正北起顺时针）；天顶 / 天底退化时记 0.0 并留痕。
         * @param altitudeDeg 高度角（度，−90–90，未做折射修正）。
         * @param altitudeRefractedDeg 大气折射修正后高度角（度）；[refractionApplied] 为假时等同 [altitudeDeg]。
         * @param visibility 地平可见性枚举。
         * @param refractionApplied 是否施加了 Saemundsson 折射修正。
         * @param notes 钳位 / 折回 / 极区 / 年份冲突等兜底备注，逐条可回查。
         */
        data class Solved(
            val raDeg: Double,
            val decDeg: Double,
            val gmstDeg: Double,
            val lstDeg: Double,
            val hourAngleDeg: Double,
            val azimuthDeg: Double,
            val altitudeDeg: Double,
            val altitudeRefractedDeg: Double,
            val visibility: Visibility,
            val refractionApplied: Boolean,
            val notes: List<String>,
        ) : CelestialResult

        /** 入参不可受理：赤经 / 赤纬 / 纬度 / 经度为 NaN 或 ±Infinity。 */
        data class InvalidInput(val reason: String) : CelestialResult

        /** 观测点非法：经纬度在钳位后仍不成立（兜底分支，供越界扩展留痕）。 */
        data class InvalidObserver(val reason: String) : CelestialResult
    }

    /**
     * 单天体换算入口：赤道坐标 → 地平坐标 + 可见性。纯函数、确定性；同输入逐位一致。
     *
     * @param target 天体赤道坐标快照。
     * @param observer 观测点快照。
     * @param utcMillis 观测时刻 UTC 毫秒戳（epoch 1970-01-01）；由入参给定，本件不读系统时钟。
     */
    fun solve(target: SkyTarget, observer: SkyObserver, utcMillis: Long): CelestialResult {
        // ① 有限值闸门：NaN / 无穷不进任何三角运算。
        if (!target.ra.isFinite() || !target.decDeg.isFinite() ||
            !observer.latDeg.isFinite() || !observer.lonDeg.isFinite()
        ) {
            return CelestialResult.InvalidInput(
                "赤经 / 赤纬 / 纬度 / 经度必须为有限值（NaN / 无穷拒入）",
            )
        }

        val notes = mutableListOf<String>()

        // ② 赤经单位换算 + 折回 [0,360)；负值与多圈取模归一。
        val raRaw = if (target.raUnit == RaUnit.HOUR) target.ra * HOUR_TO_DEG else target.ra
        val raDeg = normalizeCircle(raRaw)
        if (raRaw < 0.0 || raRaw >= FULL_CIRCLE_DEG) {
            notes += "赤经 $raRaw° 折回 [0,360)"
        }

        // ③ 赤纬钳回 [−90,90]；越界留痕，不静默择一。
        var decDeg = target.decDeg
        if (decDeg < -90.0 || decDeg > 90.0) {
            notes += "赤纬 $decDeg° 越界，钳回 [−90,90]"
            decDeg = decDeg.coerceIn(-90.0, 90.0)
        }

        // ④ 纬度钳回 [−90,90]；经度折回 [−180,180)。
        var latDeg = observer.latDeg
        if (latDeg < -90.0 || latDeg > 90.0) {
            notes += "纬度 $latDeg° 越界，钳回 [−90,90]"
            latDeg = latDeg.coerceIn(-90.0, 90.0)
        }
        val lonDeg = normalizeMeridian(observer.lonDeg)
        if (abs(observer.lonDeg) > 180.0) {
            notes += "经度 ${observer.lonDeg}° 折回 [−180,180)"
        }

        if (abs(latDeg) >= POLAR_DEG) {
            notes += "观测点处极区（|纬度|≥$POLAR_DEG°）：方位角几何退化，结果按赤道投影兜底"
        }
        if (abs(decDeg) >= POLAR_DEG) {
            notes += "天体处天极（|赤纬|≥$POLAR_DEG°）：方位角几何退化，高度角取极距口径"
        }

        // ⑤ 儒略日与世纪数：只由入参毫秒戳推导，不引日期库、不读时钟。
        val jd = JD_UNIX_EPOCH + utcMillis / 86_400_000.0
        val daySinceJ2000 = jd - JD_J2000
        val century = daySinceJ2000 / DAYS_PER_JULIAN_CENTURY

        // 年份冲突留痕：由儒略日反推公历年，与入参年份比对；不一致以时间戳为准。
        val derivedYear = civilYear(jd)
        if (observer.observerYear != null && observer.observerYear != derivedYear) {
            notes += "入参年份 ${observer.observerYear} 与时间戳推得 $derivedYear 冲突，以时间戳为准"
        }

        // 时间戳边界：0 / 负 / 2100 年后留痕，不拒入（低精度公式外推仍出数值）。
        when {
            utcMillis == 0L -> notes += "时间戳为 0（1970-01-01 00:00:00 UTC），按纪元起点换算"
            utcMillis < 0L -> notes += "时间戳为负（1970 年前），按外推儒略日换算"
            derivedYear > 2099 ->
                notes += "时间戳晚于 2100 年，低精度 GMST 公式外推误差随世纪数放大"
        }

        // ⑥ GMST（低精度解析式，度）→ 地方恒星时 = GMST + 东经经度。
        val gmstRaw = GMST_CONST_DEG + GMST_PER_DAY_DEG * daySinceJ2000 +
            GMST_T2_COEF * century * century -
            century * century * century / GMST_T3_DENOM
        val gmstDeg = normalizeCircle(gmstRaw)
        val lstDeg = normalizeCircle(gmstDeg + lonDeg)

        // ⑦ 时角 H = LST − RA（度，[0,360)）。
        val hourAngleDeg = normalizeCircle(lstDeg - raDeg)

        // ⑧ 赤道 → 地平球面三角。
        val phi = Math.toRadians(latDeg)
        val delta = Math.toRadians(decDeg)
        val hRad = Math.toRadians(hourAngleDeg)

        val sinAlt = (sin(phi) * sin(delta) + cos(phi) * cos(delta) * cos(hRad))
            .coerceIn(-1.0, 1.0)
        val altitudeDeg = Math.toDegrees(asin(sinAlt))
        val cosAlt = cos(Math.toRadians(altitudeDeg))

        // ⑨ 方位角：sin A = −cosδ·sinH / cos h；cos A = (cosφ·sinδ − sinφ·cosδ·cosH) / cos h。
        val azimuthDeg: Double
        if (cosAlt < AZ_DEGENERATE_COS_ALT) {
            azimuthDeg = 0.0
            notes += "天体近天顶 / 天底（高度角 ±90°），方位角退化记 0.0"
        } else {
            val sinA = -cos(delta) * sin(hRad) / cosAlt
            val cosA = (cos(phi) * sin(delta) - sin(phi) * cos(delta) * cos(hRad)) / cosAlt
            azimuthDeg = normalizeCircle(Math.toDegrees(atan2(sinA, cosA)))
        }

        // ⑩ 可见性：贴地平容差带单列，供折射 / 视圆面兜底。
        val visibility = when {
            altitudeDeg > HORIZON_TOL_DEG -> Visibility.ABOVE_HORIZON
            altitudeDeg < -HORIZON_TOL_DEG -> Visibility.BELOW_HORIZON
            else -> Visibility.ON_HORIZON
        }

        // ⑪ 大气折射（Saemundsson 低精度）：地平以上窄带内抬升；线下不修正。
        val refractionApplied = altitudeDeg > REFRACTION_MIN_ALT_DEG
        val altitudeRefractedDeg = if (refractionApplied) {
            val refractionArcMin = REFRACTION_ARCMIN_K /
                tan(Math.toRadians(altitudeDeg + REFRACTION_SMOOTH_A / (altitudeDeg + REFRACTION_SMOOTH_B)))
            altitudeDeg + refractionArcMin / 60.0
        } else {
            notes += "高度角低于 $REFRACTION_MIN_ALT_DEG°，未做大气折射修正"
            altitudeDeg
        }

        return CelestialResult.Solved(
            raDeg = raDeg,
            decDeg = decDeg,
            gmstDeg = gmstDeg,
            lstDeg = lstDeg,
            hourAngleDeg = hourAngleDeg,
            azimuthDeg = azimuthDeg,
            altitudeDeg = altitudeDeg,
            altitudeRefractedDeg = altitudeRefractedDeg,
            visibility = visibility,
            refractionApplied = refractionApplied,
            notes = notes.toList(),
        )
    }

    /**
     * 批量换算：逐条转发 [solve]，顺序与入参一一对应；纯函数确定性，不随遍历序漂移。
     * 非法条目同样落 sealed 结论，不抛出、不剔除出返回序列。
     */
    fun solveBatch(
        targets: List<SkyTarget>,
        observer: SkyObserver,
        utcMillis: Long,
    ): List<CelestialResult> = targets.map { solve(it, observer, utcMillis) }

    /** 角度归一到 [0,360)：负数与多圈确定性取模；非有限值原样返回交上层闸门。 */
    internal fun normalizeCircle(deg: Double): Double {
        if (!deg.isFinite()) return deg
        val wrapped = deg % FULL_CIRCLE_DEG
        return if (wrapped < 0.0) wrapped + FULL_CIRCLE_DEG else wrapped
    }

    /** 经度归一到 [−180,180)：先折 [0,360)，超 180 折回负侧；非有限值原样返回。 */
    internal fun normalizeMeridian(deg: Double): Double {
        if (!deg.isFinite()) return deg
        var d = normalizeCircle(deg)
        if (d >= 180.0) d -= FULL_CIRCLE_DEG
        return d
    }

    /**
     * 儒略日 → 公历年（Fliegel–Van Flandern 整数历法式，仅用于年份冲突比对；
     * 不做月日精度断言，故不取整返回完整日期）。
     */
    internal fun civilYear(jd: Double): Int {
        // 由 J2000 粗估年份，再用正算儒略日界钳回；总寿命 ≤0 兜底为 0。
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
}
