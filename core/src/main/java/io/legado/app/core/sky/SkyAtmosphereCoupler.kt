package io.legado.app.core.sky

import io.legado.app.core.layers.ArbiterLod
import io.legado.app.core.perf.SkyDegradeLadder
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * 地球引擎 · 星空 × 昼夜 × 大气耦合裁决器（纯 JVM 纯函数内核，零平台依赖）。
 *
 * 归属：星空跟着书内时间与地理视点真实演化。既有九件管星表 / 坐标 / 星等 / 连线 / 宿属 /
 * 流星 / 历表 / 星卡；[SkyDegradeLadder] 管帧预算档位与三层开关。本件只做「视点 + 时刻 +
 * 季节 + 天气 + 光污染 + LOD + 降级档 + 可见层集」到「大气背景参数 / 星等阈值 / 银河黄道
 * 连线可见度 / 晨昏蒙影阶段 / 月相压暗 / 白昼压制判定 / 降级保效果清单」的耦合裁决；不画
 * 像素、不做 shader、不重算星表坐标、不读时钟 / 网络 / 文件 / 随机。
 *
 * 规格回源：深度上限 11.5 / 实体分界 6.5（切片-26:65–66，规格:349–350）；夜空底墨色压暗、
 * 暖辉走金系（切片-26:82–83，规格:181–182），色值只回传规格色板 token 名，不写裸 hex；
 * 降档次序由阶梯件冻结（切片-26:142，规格:300），本件只读档位剖面出清单，不改阶梯；昼夜
 * 系数复用既有太阳方向链路（切片-27:71）；快照只放标量 + 枚举 + 不可变清单（切片-27:399）。
 *
 * 兜底口径：规格未给的物理常量（蒙影角度、污染基线星等、满月压暗、天气折减）在常量注释标
 * 「兜底」并给通用天文来源；月相缺离角时走朔望月均值历。硬非法落 [CouplerVerdict.InsufficientData]；
 * 可选项缺失落保守基线并在 notes 留痕；不抛异常穿透、不返 `null`。同输入两次裁决逐序相等。
 */
object SkyAtmosphereCoupler {

    // ── 规格锚定常量 ──
    /** 星等深度上限 11.5（切片-26:65，规格:349，写死不许改）。 */
    const val MAG_DEPTH_LIMIT: Double = 11.5
    /** 实体星与密度层分界 6.5（切片-26:66，规格:350）。 */
    const val MAG_BRIGHT_ENTITY: Double = 6.5
    /** 夜间亮度基线（既有 NIGHT_BRIGHTNESS=0.15f 口径，切片-27:85）。 */
    const val NIGHT_BRIGHTNESS_BASE: Double = 0.15
    /** 自转轴视觉倾角 23.5（历算 23.44 双轨口径，切片-27:144）。 */
    const val AXIAL_TILT_DEG: Double = 23.5

    // ── 兜底天文常量（规格未给，来源见注释） ──
    /** 民用蒙影下限 −6°（通用天文定义，航海历书标准口径）。 */
    const val TWILIGHT_CIVIL_DEG: Double = -6.0
    /** 航海蒙影下限 −12°（通用天文定义）。 */
    const val TWILIGHT_NAUTICAL_DEG: Double = -12.0
    /** 天文蒙影下限 −18°（通用天文定义）。 */
    const val TWILIGHT_ASTRONOMICAL_DEG: Double = -18.0
    /** 暗夜 DARK 基线极限星等（兜底 Bortle 1–2 郊野约 6.5 等）。 */
    const val MAG_BASE_DARK: Double = 6.5
    /** 城郊 MODERATE 基线（兜底 Bortle 4 约 5.0 等）。 */
    const val MAG_BASE_MODERATE: Double = 5.0
    /** 城市 BRIGHT 基线（兜底 Bortle 7 约 4.0 等）。 */
    const val MAG_BASE_BRIGHT: Double = 4.0
    /** 满月压暗星等上限 1.2（兜底：满月夜极限星等 6.5→5.3）。 */
    const val MOON_MAG_PENALTY_MAX: Double = 1.2
    /** 民用蒙影星等折减 2.0（兜底经验）。 */
    const val MAG_PENALTY_CIVIL: Double = 2.0
    /** 航海蒙影星等折减 1.0（兜底经验）。 */
    const val MAG_PENALTY_NAUTICAL: Double = 1.0
    /** 天文蒙影星等折减 0.35（兜底经验）。 */
    const val MAG_PENALTY_ASTRONOMICAL: Double = 0.35
    /** 薄雾天气星等折减 0.8（兜底经验）。 */
    const val MAG_PENALTY_HAZY: Double = 0.8
    /** 阴雨星等折减 2.5（兜底经验；暗层与银河连线一并关闭）。 */
    const val MAG_PENALTY_OVERCAST: Double = 2.5
    /** 朔望月均值 29.530588853 天（兜底 Meeus 均值，缺离角推月相用）。 */
    const val SYNODIC_MONTH_DAYS: Double = 29.530588853
    /** 朔望历参考历元儒略日（兜底：2000-01-06 新月附近，只给定性月相）。 */
    const val JD_NEW_MOON_EPOCH: Double = 2451550.1
    /** 星等阈值合法下界 0.5（兜底：亮星不被星等裁剪误删）。 */
    const val MAG_FLOOR: Double = 0.5
    /** J2000.0 历元儒略日（时间换算锚点，与历表件同口径）。 */
    private const val JD_J2000: Double = 2451545.0

    /** 昼夜阶段：昼 / 民用 / 航海 / 天文蒙影 / 夜；极昼极夜另由标记位给出。 */
    enum class DayPhase { DAY, CIVIL_TWILIGHT, NAUTICAL_TWILIGHT, ASTRONOMICAL_TWILIGHT, NIGHT }

    /** 晨昏蒙影三段；非蒙影阶段为 null。 */
    enum class TwilightBand { CIVIL, NAUTICAL, ASTRONOMICAL }

    /** 月相八相；四正朔 / 上弦 / 望 / 下弦供相位钉测，余四相为过渡相。 */
    enum class MoonPhase {
        NEW_MOON, WAXING_CRESCENT, FIRST_QUARTER, WAXING_GIBBOUS,
        FULL_MOON, WANING_GIBBOUS, LAST_QUARTER, WANING_CRESCENT,
    }

    /** 光污染三档（兜底 Bortle 归并档；本件只需三档可见性）。 */
    enum class LightPollution { DARK, MODERATE, BRIGHT }

    /** 天气（可缺；缺省按晴留痕）。 */
    enum class Weather { CLEAR, HAZY, OVERCAST }

    /** 季节（可缺；advisory 标记，不参与星等阈值计算，留接线层作物候对照）。 */
    enum class Season { SPRING, SUMMER, AUTUMN, WINTER }

    /** 星空层角色；降级保效果清单按此枚举逐项留 / 砍。 */
    enum class SkyLayerRole {
        STAR_POINTS, MILKY_WAY, ZODIAC_LINE,
        CONSTELLATION_LINES, DUST_PARTICLES, METEOR_SHOWER,
    }

    /** 规格色板 token 名（只回传名，不写裸 hex；紫靛不进主视觉）。 */
    enum class PaletteToken { INK, STONE_BLUE, GOLD, SILK, PAPER }

    /** 观测视点快照；经纬度可缺，缺省走视点缺失兜底。海拔只留痕，不参与大气折减。 */
    data class ObserverPoint(
        val latDeg: Double,
        val lngDeg: Double,
        val altitudeMeters: Double? = null,
    )

    /** 观测时刻快照；JD / UTC 毫秒 / 地方太阳时至少给一种，全缺走时刻缺失兜底；不读系统时钟。 */
    data class ObservationMoment(
        val julianDay: Double? = null,
        val utcMillis: Long? = null,
        val localSolarHours: Double? = null,
    )

    /**
     * 耦合裁决输入（不可变快照）。
     *
     * @param sunAltitudeDeg 太阳高度角（度）；上游历表 / 坐标解算直给优先，缺省低精度估算
     * @param moonElongationDeg 日月黄经差（度，[0,360)）；可由 [PlanetEphemeris] 给
     * @param moonIllumination 月面照光比例 [0,1]；给定时不再由离角反推
     * @param ladderLevel 降级阶梯档位剖面（只读开关与 magLimit 封顶，不改阶梯）
     * @param visibleLayerRoles 当前可见层集；空集按全量角色推演
     */
    data class CouplerRequest(
        val observer: ObserverPoint? = null,
        val moment: ObservationMoment? = null,
        val sunAltitudeDeg: Double? = null,
        val season: Season? = null,
        val weather: Weather? = null,
        val lightPollution: LightPollution? = null,
        val moonElongationDeg: Double? = null,
        val moonIllumination: Double? = null,
        val lod: ArbiterLod? = null,
        val ladderLevel: SkyDegradeLadder.SkyLevel? = null,
        val visibleLayerRoles: Set<SkyLayerRole> = emptySet(),
    )

    /** 单档大气背景参数；token 不写裸 hex，brightness 为背景亮度乘子 [0,1]。 */
    data class AtmosphereBand(
        val baseToken: PaletteToken,
        val glowToken: PaletteToken,
        val brightness: Double,
    )

    /** 三档大气散射色值表：昼 / 蒙影 / 夜各一条；夜间亮度单列。 */
    data class AtmospherePalette(
        val day: AtmosphereBand,
        val twilight: AtmosphereBand,
        val night: AtmosphereBand,
        val nightBrightness: Double,
    )

    /** 月相与月照压暗快照；elongationDeg 归一 [0,360)，dimMag 为星等压暗量。 */
    data class MoonProfile(
        val phase: MoonPhase,
        val elongationDeg: Double,
        val illuminationFraction: Double,
        val moonlightDimMag: Double,
    )

    /** 星空可见性裁决快照；magLimit 为综合可见星等阈值，浅于此值可见。 */
    data class VisibilityProfile(
        val magLimit: Double,
        val milkyWayVisible: Boolean,
        val zodiacLineVisible: Boolean,
        val constellationLinesVisible: Boolean,
        val skySuppressedByDay: Boolean,
        val nightBrightness: Double,
    )

    /** 降级档保效果清单：保留角色 / 被砍角色 / 留痕理由；阶梯档位本身由阶梯件裁定。 */
    data class CapabilityPlan(
        val retained: List<SkyLayerRole>,
        val dropped: List<SkyLayerRole>,
        val reason: String,
    )

    /** 一次耦合裁决的完整产物（不可变）。 */
    data class CoupledProfile(
        val observerKnown: Boolean,
        val timeKnown: Boolean,
        val dayPhase: DayPhase,
        val twilight: TwilightBand?,
        val polarDay: Boolean,
        val polarNight: Boolean,
        val season: Season?,
        val lod: ArbiterLod?,
        val palette: AtmospherePalette,
        val visibility: VisibilityProfile,
        val moon: MoonProfile,
        val capability: CapabilityPlan,
        val notes: List<String>,
    )

    /** 裁决封闭结论：正常耦合 / 输入数据不足。互斥，禁 `null`、禁静默降级。 */
    sealed interface CouplerVerdict {
        data class Coupled(val profile: CoupledProfile) : CouplerVerdict
        data class InsufficientData(val reason: String) : CouplerVerdict
    }

    /** 主裁决入口：纯函数、确定性；校验顺序：坐标有限性量程 → 时刻 / 高度角 / 离角 / 照明 → 兜底 → 昼夜 → 极昼极夜 → 月相 → 星等与可见性 → 清单。 */
    fun adjudicate(request: CouplerRequest): CouplerVerdict {
        val invalid = validate(request)
        if (invalid != null) return CouplerVerdict.InsufficientData(invalid)

        val notes = mutableListOf<String>()
        val observer = request.observer
        val observerKnown = observer != null &&
            observer.latDeg.isFinite() && observer.lngDeg.isFinite()
        if (observer == null) notes += "视点缺失：极昼极夜与地方太阳时不可判，按保守基线出清单"

        val moment = request.moment
        val timeKnown = moment != null && (
            moment.julianDay != null && moment.julianDay!!.isFinite() ||
                moment.utcMillis != null ||
                moment.localSolarHours != null && moment.localSolarHours!!.isFinite()
            )
        if (moment == null) notes += "观测时刻缺失：未做昼夜压制，按暗夜保守基线出参数"

        val weather = request.weather ?: Weather.CLEAR
        if (request.weather == null) notes += "天气缺失：按晴（CLEAR）基线"
        val pollution = request.lightPollution ?: LightPollution.MODERATE
        if (request.lightPollution == null) notes += "光污染缺失：按中度（MODERATE）基线"

        // ① 太阳高度角：直给值优先；缺则低精度估算；再缺不可判昼夜。
        val altitude = resolveSolarAltitude(request, observer, moment, observerKnown, timeKnown, notes)
        val dayPhase = phaseOfAltitude(altitude)
        val twilight = twilightOf(dayPhase)

        // ② 极昼极夜：需纬度与赤纬；缺视点 / 时刻双标记 false 并留痕。
        val declination = if (observerKnown && timeKnown) solarDeclination(moment!!) else Double.NaN
        val polarDay: Boolean
        val polarNight: Boolean
        when {
            !observerKnown || !timeKnown -> { polarDay = false; polarNight = false }
            else -> {
                val phi = observer!!.latDeg
                polarDay = phi * declination >= 0.0 && abs(phi) + abs(declination) >= 90.0
                polarNight = phi * declination < 0.0 && abs(phi) + abs(declination) >= 90.0
            }
        }

        // ③ 月相：离角优先，其次照面比例；全缺走朔望均值历兜底。
        val moon = resolveMoon(request, moment, timeKnown, notes)

        // ④ 星等阈值与可见性。
        val suppressed = dayPhase == DayPhase.DAY || polarDay
        val weatherPenalty = when (weather) {
            Weather.CLEAR -> 0.0
            Weather.HAZY -> MAG_PENALTY_HAZY
            Weather.OVERCAST -> MAG_PENALTY_OVERCAST
        }
        val twilightPenalty = when (dayPhase) {
            DayPhase.DAY -> MAG_PENALTY_CIVIL
            DayPhase.CIVIL_TWILIGHT -> MAG_PENALTY_CIVIL
            DayPhase.NAUTICAL_TWILIGHT -> MAG_PENALTY_NAUTICAL
            DayPhase.ASTRONOMICAL_TWILIGHT -> MAG_PENALTY_ASTRONOMICAL
            DayPhase.NIGHT -> 0.0
        }
        val baselineMag = when (pollution) {
            LightPollution.DARK -> MAG_BASE_DARK
            LightPollution.MODERATE -> MAG_BASE_MODERATE
            LightPollution.BRIGHT -> MAG_BASE_BRIGHT
        }
        var magLimit = baselineMag - weatherPenalty - twilightPenalty - moon.moonlightDimMag
        val ladder = request.ladderLevel
        if (ladder != null) magLimit = minOf(magLimit, ladder.magLimit)
        magLimit = magLimit.coerceIn(MAG_FLOOR, MAG_DEPTH_LIMIT)

        val overcast = weather == Weather.OVERCAST
        val milkyWay = !suppressed &&
            (dayPhase == DayPhase.NIGHT || dayPhase == DayPhase.ASTRONOMICAL_TWILIGHT) &&
            !overcast && pollution != LightPollution.BRIGHT &&
            (ladder == null || ladder.galaxyOn)
        val zodiacVisible = !suppressed && !overcast
        val linesVisible = !suppressed && !overcast &&
            (dayPhase == DayPhase.NIGHT || dayPhase == DayPhase.ASTRONOMICAL_TWILIGHT ||
                dayPhase == DayPhase.NAUTICAL_TWILIGHT)

        val visibility = VisibilityProfile(
            magLimit = magLimit,
            milkyWayVisible = milkyWay,
            zodiacLineVisible = zodiacVisible,
            constellationLinesVisible = linesVisible,
            skySuppressedByDay = suppressed,
            nightBrightness = NIGHT_BRIGHTNESS_BASE,
        )

        val palette = AtmospherePalette(
            day = AtmosphereBand(PaletteToken.PAPER, PaletteToken.GOLD, 1.0),
            twilight = AtmosphereBand(PaletteToken.SILK, PaletteToken.GOLD, 0.55),
            night = AtmosphereBand(PaletteToken.INK, PaletteToken.GOLD, NIGHT_BRIGHTNESS_BASE),
            nightBrightness = NIGHT_BRIGHTNESS_BASE,
        )

        val capability = planCapability(ladder, request.visibleLayerRoles, suppressed, notes)

        return CouplerVerdict.Coupled(
            CoupledProfile(
                observerKnown = observerKnown,
                timeKnown = timeKnown,
                dayPhase = dayPhase,
                twilight = twilight,
                polarDay = polarDay,
                polarNight = polarNight,
                season = request.season,
                lod = request.lod,
                palette = palette,
                visibility = visibility,
                moon = moon,
                capability = capability,
                notes = notes.toList(),
            ),
        )
    }

    // ── 校验 ──

    /** 入口闸门；返回 null 表示通过硬口径，否则给中文理由。 */
    private fun validate(request: CouplerRequest): String? {
        request.observer?.let { obs ->
            if (!obs.latDeg.isFinite() || obs.latDeg < -90.0 || obs.latDeg > 90.0) {
                return "纬度非法：须为有限值且 ∈ [−90,90]，实得 ${obs.latDeg}"
            }
            if (!obs.lngDeg.isFinite() || obs.lngDeg < -180.0 || obs.lngDeg >= 180.0) {
                return "经度非法：须为有限值且 ∈ [−180,180)，实得 ${obs.lngDeg}"
            }
        }
        request.moment?.let { m ->
            if (m.julianDay != null && !m.julianDay!!.isFinite()) {
                return "儒略日非有限值：${m.julianDay}"
            }
            if (m.localSolarHours != null &&
                (!m.localSolarHours!!.isFinite() || m.localSolarHours!! < 0.0 || m.localSolarHours!! >= 24.0)
            ) {
                return "地方太阳时非法：须 ∈ [0,24)，实得 ${m.localSolarHours}"
            }
        }
        if (request.sunAltitudeDeg != null && !request.sunAltitudeDeg!!.isFinite()) {
            return "太阳高度角非有限值：${request.sunAltitudeDeg}"
        }
        if (request.moonElongationDeg != null && !request.moonElongationDeg!!.isFinite()) {
            return "日月黄经差非有限值：${request.moonElongationDeg}"
        }
        request.moonIllumination?.let { k ->
            if (!k.isFinite() || k < 0.0 || k > 1.0) return "月面照光比例非法：须 ∈ [0,1]，实得 $k"
        }
        return null
    }

    // ── 昼夜与太阳几何 ──

    /** 解算太阳高度角：直给值优先；缺则纬度 + 时刻低精度估算；再缺返回不可判哨兵。 */
    private fun resolveSolarAltitude(
        request: CouplerRequest, observer: ObserverPoint?, moment: ObservationMoment?,
        observerKnown: Boolean, timeKnown: Boolean, notes: MutableList<String>,
    ): Double? {
        request.sunAltitudeDeg?.let { return it }
        if (!observerKnown || !timeKnown) {
            notes += "高度角缺失且视点 / 时刻不全：昼夜阶段按夜保守基线"
            return null
        }
        val phi = Math.toRadians(observer!!.latDeg)
        val delta = Math.toRadians(solarDeclination(moment!!))
        val hourAngle = hourAngleDeg(moment, observer.lngDeg, notes)
        val sinH = sin(phi) * sin(delta) + cos(phi) * cos(delta) * cos(Math.toRadians(hourAngle))
        notes += "高度角由低精度赤纬 + 时角估算（非历表解算）"
        return Math.toDegrees(asin(sinH.coerceIn(-1.0, 1.0)))
    }

    /** 太阳赤纬低精度式：δ = 23.5°·sin(2π(N−81)/365.25)（既有 Sun.kt 口径，切片-27:144）。 */
    private fun solarDeclination(moment: ObservationMoment): Double {
        val dayOfYear = dayOfYear(julianDayOf(moment))
        val gamma = 2.0 * Math.PI * (dayOfYear - 81.0) / 365.25
        return AXIAL_TILT_DEG * sin(gamma)
    }

    /** 地方时角：地方太阳时优先，其次经度修正的 UTC 时；缺经度按 UTC 时留痕。 */
    private fun hourAngleDeg(moment: ObservationMoment, lngDeg: Double?, notes: MutableList<String>): Double {
        moment.localSolarHours?.let { return 15.0 * (it - 12.0) }
        val utcHours = utcHoursOf(moment)
        val solarHours = if (lngDeg != null) utcHours + lngDeg / 15.0 else {
            notes += "经度缺失：时角按 UTC 时，未做经度修正"
            utcHours
        }
        return 15.0 * (solarHours - 12.0)
    }

    /** 高度角落昼夜阶段；不可判（null）按夜保守基线。 */
    private fun phaseOfAltitude(altitude: Double?): DayPhase = when {
        altitude == null -> DayPhase.NIGHT
        altitude > 0.0 -> DayPhase.DAY
        altitude > TWILIGHT_CIVIL_DEG -> DayPhase.CIVIL_TWILIGHT
        altitude > TWILIGHT_NAUTICAL_DEG -> DayPhase.NAUTICAL_TWILIGHT
        altitude > TWILIGHT_ASTRONOMICAL_DEG -> DayPhase.ASTRONOMICAL_TWILIGHT
        else -> DayPhase.NIGHT
    }

    /** 阶段 → 蒙影段；昼 / 夜为 null。 */
    private fun twilightOf(phase: DayPhase): TwilightBand? = when (phase) {
        DayPhase.CIVIL_TWILIGHT -> TwilightBand.CIVIL
        DayPhase.NAUTICAL_TWILIGHT -> TwilightBand.NAUTICAL
        DayPhase.ASTRONOMICAL_TWILIGHT -> TwilightBand.ASTRONOMICAL
        DayPhase.DAY, DayPhase.NIGHT -> null
    }

    // ── 月相 ──

    /** 月相快照：离角优先；缺离角时按照面比例定性；全缺走朔望均值历兜底。 */
    private fun resolveMoon(
        request: CouplerRequest, moment: ObservationMoment?, timeKnown: Boolean, notes: MutableList<String>,
    ): MoonProfile {
        val elongation = request.moonElongationDeg?.let { normalizeCircle(it) }
        if (elongation != null) {
            val illumination = request.moonIllumination ?: illuminationFromElongation(elongation)
            return moonProfile(elongation, illumination, notes, ephemeris = false)
        }
        if (request.moonIllumination != null) {
            val illumination = request.moonIllumination!!
            notes += "未给日月离角：月相按照面比例定性，离角记 0"
            return MoonProfile(phaseByIllumination(illumination), 0.0, illumination,
                illumination * MOON_MAG_PENALTY_MAX)
        }
        if (!timeKnown) {
            notes += "时刻与离角全缺：月相按朔（NEW_MOON）保守基线，不压暗星空"
            return MoonProfile(MoonPhase.NEW_MOON, 0.0, 0.0, 0.0)
        }
        val jd = julianDayOf(moment!!)
        val fallbackElongation = normalizeCircle((jd - JD_NEW_MOON_EPOCH) / SYNODIC_MONTH_DAYS * 360.0)
        val illumination = illuminationFromElongation(fallbackElongation)
        notes += "未给日月离角：月相走朔望月均值历兜底，仅定性"
        return moonProfile(fallbackElongation, illumination, notes, ephemeris = true)
    }

    /** 由离角组装月相；照面比例 k = (1 − cos ε)/2（通用天文相位公式）。 */
    private fun moonProfile(
        elongation: Double, illumination: Double, notes: MutableList<String>, ephemeris: Boolean,
    ): MoonProfile {
        val phase = phaseByElongation(elongation)
        if (ephemeris) notes += "月相为均值历兜底值，非历表解算"
        return MoonProfile(phase, elongation, illumination.coerceIn(0.0, 1.0),
            illumination * MOON_MAG_PENALTY_MAX)
    }

    /** 离角 → 照面比例：k = (1 − cos ε)/2。 */
    private fun illuminationFromElongation(elongation: Double): Double =
        (1.0 - cos(Math.toRadians(elongation))) / 2.0

    /** 离角 → 八相；四正带宽 45°，过渡相补其余。 */
    private fun phaseByElongation(elongation: Double): MoonPhase = when (elongation) {
        in 337.5..360.0, in 0.0..22.5 -> MoonPhase.NEW_MOON
        in 22.5..67.5 -> MoonPhase.WAXING_CRESCENT
        in 67.5..112.5 -> MoonPhase.FIRST_QUARTER
        in 112.5..157.5 -> MoonPhase.WAXING_GIBBOUS
        in 157.5..202.5 -> MoonPhase.FULL_MOON
        in 202.5..247.5 -> MoonPhase.WANING_GIBBOUS
        in 247.5..292.5 -> MoonPhase.LAST_QUARTER
        else -> MoonPhase.WANING_CRESCENT
    }

    /** 照面比例 → 定性月相（缺离角粗归并）：近朔 / 近望 / 弦月之间。 */
    private fun phaseByIllumination(k: Double): MoonPhase = when {
        k <= 0.125 -> MoonPhase.NEW_MOON
        k <= 0.375 -> MoonPhase.FIRST_QUARTER
        k <= 0.625 -> MoonPhase.FULL_MOON
        else -> MoonPhase.LAST_QUARTER
    }

    // ── 降级保效果清单 ──

    /** 阶梯剖面 → 被砍角色；L0 全保，次序与切片-26:142 降档链一致。 */
    private fun droppedRoles(ladder: SkyDegradeLadder.SkyLevel?): Set<SkyLayerRole> = when (ladder) {
        null -> emptySet()
        SkyDegradeLadder.SkyLevel.L0_FULL -> emptySet()
        SkyDegradeLadder.SkyLevel.L1_METEOR_OFF -> setOf(SkyLayerRole.METEOR_SHOWER)
        SkyDegradeLadder.SkyLevel.L2_DUST_OFF ->
            setOf(SkyLayerRole.METEOR_SHOWER, SkyLayerRole.DUST_PARTICLES)
        SkyDegradeLadder.SkyLevel.L3_MAG_LIMIT ->
            setOf(SkyLayerRole.METEOR_SHOWER, SkyLayerRole.DUST_PARTICLES)
        SkyDegradeLadder.SkyLevel.L4_GALAXY_OFF ->
            setOf(SkyLayerRole.METEOR_SHOWER, SkyLayerRole.DUST_PARTICLES, SkyLayerRole.MILKY_WAY)
    }

    /** 按阶梯剖面出保 / 砍清单；请求可见集为空按全量角色推演。 */
    private fun planCapability(
        ladder: SkyDegradeLadder.SkyLevel?, visibleRoles: Set<SkyLayerRole>,
        suppressed: Boolean, notes: MutableList<String>,
    ): CapabilityPlan {
        val requested = if (visibleRoles.isEmpty()) SkyLayerRole.entries.toSet() else visibleRoles
        val dropped = droppedRoles(ladder)
        val retained = requested.filter { it !in dropped }
        val cut = requested.filter { it in dropped }
        val reason = when {
            suppressed -> "白昼 / 极昼压制：星空层整体待天光落后再评估；阶梯清单另附"
            ladder == null -> "未接降级阶梯：请求可见集全保"
            else -> "阶梯档「${ladder.stepLabel}」：保 ${retained.joinToString { it.name }}；砍 ${cut.joinToString { it.name }}"
        }
        if (ladder != null) notes += "降级档：${ladder.stepLabel}；保效果 ${retained.size} 项，砍 ${cut.size} 项"
        return CapabilityPlan(retained = retained, dropped = cut, reason = reason)
    }

    // ── 时间换算（只由入参推导，不引日期库） ──

    /** 取儒略日：JD = 2440587.5 + utcMillis/86400000；毫秒戳缺省用给定 JD。 */
    private fun julianDayOf(moment: ObservationMoment): Double {
        moment.utcMillis?.let { return 2440587.5 + it / 86_400_000.0 }
        return moment.julianDay ?: JD_J2000
    }

    /** UTC 日内小时：毫秒戳推日内时分；JD 取小数部分；缺省正午 12 时。 */
    private fun utcHoursOf(moment: ObservationMoment): Double {
        moment.utcMillis?.let {
            val dayMs = (it % 86_400_000L + 86_400_000L) % 86_400_000L
            return dayMs / 3_600_000.0
        }
        moment.julianDay?.let { return (((it % 1.0) + 1.0) % 1.0) * 24.0 }
        return 12.0
    }

    /** 儒略日 → 年内日序（1..365，兜底近似）：J2000 锚取年度周期余数，不做闰年 / 月日换算。 */
    private fun dayOfYear(jd: Double): Int {
        val cycle = ((jd - JD_J2000) % 365.25 + 365.25) % 365.25
        return (floor(cycle).toInt() + 1).coerceIn(1, 365)
    }

    /** 角度归一到 [0,360)；非有限值原样返回交上层闸门。 */
    private fun normalizeCircle(deg: Double): Double {
        if (!deg.isFinite()) return deg
        val wrapped = deg % 360.0
        return if (wrapped < 0.0) wrapped + 360.0 else wrapped
    }
}
