package io.legado.app.core.layers

import kotlin.math.asin
import kotlin.math.sin

/** 半球口径：本件按单半球出几何；南北半球同时请求落拒绝分支。 */
enum class Hemisphere {
    /** 北半球（季节按节气表原生口径）。 */
    NORTH,
    /** 南半球（季节与北半球相反，纬度取镜像负号）。 */
    SOUTH,
    /** 同时请求两半球：非法组合，不做双份镜像输出。 */
    BOTH,
}

/** 四季口径；季节由节气序号按四立分段派生，不由时钟 / 时区推算。 */
enum class SeasonKind(val label: String) {
    /** 春（立春—谷雨，节气序号 0–5）。 */
    SPRING("春"),
    /** 夏（立夏—大暑，节气序号 6–11）。 */
    SUMMER("夏"),
    /** 秋（立秋—霜降，节气序号 12–17）。 */
    AUTUMN("秋"),
    /** 冬（立冬—大寒，节气序号 18–23）。 */
    WINTER("冬"),
}

/** 几何裁决留痕标记；阻断类迫使结论落 Degraded，信息类只随结果留痕。 */
enum class GeometryFlag {
    /** 节气序号越界（拒绝分支）。 */
    INVALID_JIEQI,
    /** 节气内进度越界（拒绝分支）。 */
    INVALID_PHASE,
    /** 含非有限值（NaN / 无穷，拒绝分支）。 */
    NONFINITE_INPUT,
    /** 年份相位缺省：按中性口径，未做年际微调。 */
    MISSING_YEAR_PHASE,
    /** 缩放档为 0：非法远档口径，锋线不显示。 */
    ZERO_ZOOM_TIER,
    /** 经度步长缺省 / 非正：整条纬线不分段。 */
    NO_SEGMENTATION,
    /** 经度步长大于 360°：夹取为 360°，退化为单段。 */
    STEP_CLAMPED_TO_360,
    /** 雪线纬度原始值越出 ±90°：已夹取并留痕。 */
    SNOWLINE_CLAMPED,
}

/** 经纬点（度；纯标量，不含任何可绘制对象）。 */
data class GeoPoint(val latDeg: Double, val lngDeg: Double)

/** 一条纬线被经度步长切成的线段（首尾两端点）。 */
data class GeoSegment(val start: GeoPoint, val end: GeoPoint)

/**
 * 一条平行纬线的几何描述。[key] 名称键、[label] 展示名、[latDeg] 纬度（北半球为正）、
 * [show] 是否显示、[colorToken] §4.3 既有 token 名（禁裸色值）、[alpha] 透明度 ∈[0,1]、
 * [segments] 按经度步长切段后的端点序列。
 */
data class ParallelLine(
    val key: String,
    val label: String,
    val latDeg: Double,
    val show: Boolean,
    val colorToken: String,
    val alpha: Double,
    val segments: List<GeoSegment>,
)

/**
 * 一条季相色带纬区（按请求半球侧给出符号纬度）。[side] 半球、[latAbsMin]/[latAbsMax]
 * 纬区绝对值（靠赤道 / 靠极地）、[surfaceColorName] 地貌自然色名（对齐 [CoverType.colorName]）、
 * [transitionWeight] 过渡权重 ∈[0,1]、[seasonLabel] 当令季相名（已按半球镜像）。
 */
data class SeasonBand(
    val side: Hemisphere,
    val latAbsMin: Double,
    val latAbsMax: Double,
    val surfaceColorName: String,
    val transitionWeight: Double,
    val seasonLabel: String,
)

/**
 * 一次几何求值的完整不可变快照：回归线 / 直射点 / 雪线纬线 / 物候锋线 / 季相色带。
 * [tropics] 南北回归线（恒对称）、[subsolarLatDeg] 直射点纬度（物理口径不镜像改号）、
 * [subsolarHaloToken]/[subsolarHeartToken] 直射点光晕 / 心部 token、[snowline] 雪线纬线
 * （冲突 16 不画线，show 恒 false）、[phenologyFront] 物候锋线、[bands] 季相色带（极地向赤道排序）、
 * [flags] 留痕标记。
 */
data class PhenologyGeometry(
    val tropics: List<ParallelLine>,
    val subsolarLatDeg: Double,
    val subsolarHaloToken: String,
    val subsolarHeartToken: String,
    val snowline: ParallelLine?,
    val phenologyFront: ParallelLine,
    val bands: List<SeasonBand>,
    val flags: Set<GeometryFlag>,
)

/** 纬度夹取结果：[latDeg] 为夹取后纬度，[outOfRange] 表示原值越界需留痕。 */
data class LatClamped(val latDeg: Double, val outOfRange: Boolean)

/** 几何裁决封闭族：成功 / 可降级继续 / 拒绝三类，恒非 null，不抛异常穿透。 */
sealed interface PhenologyGeometryVerdict {
    /** 完整命中：无阻断类标记。 */
    data class Resolved(val geometry: PhenologyGeometry) : PhenologyGeometryVerdict

    /** 可降级继续：带阻断类标记与可读原因，几何仍完整输出。 */
    data class Degraded(
        val geometry: PhenologyGeometry,
        val reason: String,
        val flags: Set<GeometryFlag>,
    ) : PhenologyGeometryVerdict

    /** 拒绝：输入非法（越界 / 非有限 / 双半球），不产出几何快照。 */
    data class Rejected(val reason: String) : PhenologyGeometryVerdict
}

/**
 * 国学层「回归线 / 直射点 / 雪线 / 物候线几何与季相色带」纯 JVM 内核件。
 *
 * 为什么存在：切片-27 冲突 11 明写「公式线（雪线 / 物候线按纬度带算）」；冲突 16 规定
 * 季相 / 雪线 / 物候线全部走既有着色 pass 与线框 Path，本件只把「节气序号 + 节气内进度 +
 * 年份相位 + 半球 + 缩放档 + 经度步长」裁决成纬度值、线名档、色名档、分段端点序列与色带
 * 纬区，不画像素、不读时钟 / 网络 / 文件、不持有任何平台或 UI 类型。
 *
 * 规格锚点：
 * - 直射纬度 δ = arcsin(sin 23.44° · sin λ)：切片-27:374
 * - 二十四节气黄经等差 15°，立春 315° / 春分 0° / 夏至 90° / 秋分 180° / 冬至 270°：切片-27:432
 * - 回归线 `brandGold` alpha 0.35：切片-27:317；直射点 `colorGlow` + `brandGold`：切片-27:318
 * - 雪线白 `bgPage` alpha 0.85：切片-27:323；物候线 `brandGold` alpha 0.20：切片-27:324
 * - 物候线 1 条锋线、雪线不画线：切片-27:217、切片-27:285、切片-27:512
 * - 季相七类地貌色按 λ 连续插值、森林永远是森林：切片-27:217
 *
 * 〔冻结口径〕纯函数：同输入两次求值结果全等；时刻 / 节气一律由入参给定。边界全部 sealed：
 * 节气越界 / 进度越界 / 非有限 / 双半球落 Rejected；年份相位缺省 / 缩放档 0 落 Degraded；
 * 禁 null 兜底、禁静默降级；色只给 §4.3 既有 token 名与 [CoverType] 自然色名，不出现裸色值。
 */
object PhenologyLineGeometry {

    // ── 规格常量（锚到切片行号；兜底值在交付报告逐条注明理由）──
    /** 公式用黄赤交角（度）：切片-27:374；视觉倾角 23.5 归渲染层，本件不引用。 */
    const val OBLIQUITY_FORMULA_DEG: Double = 23.44
    /** 回归线纬度（度）：兜底——切片未单列回归线数值，按天文学口径等于黄赤交角。 */
    const val TROPIC_LAT_DEG: Double = OBLIQUITY_FORMULA_DEG
    /** 节气数：二十四节气（切片-27:432）。 */
    const val JIEQI_COUNT: Int = 24
    /** 相邻节气太阳黄经差（度）：切片-27:432 等差 15°。 */
    const val JIEQI_LONGITUDE_STEP_DEG: Double = 15.0
    /** 立春锚点黄经（度）：切片-27:432「立春 315°」。 */
    const val SPRING_BEGIN_LONGITUDE_DEG: Double = 315.0
    /** 回归线透明度档：切片-27:317 brandGold alpha 0.35。 */
    const val ALPHA_TROPIC: Double = 0.35
    /** 物候锋线透明度档：切片-27:324 brandGold alpha 0.20。 */
    const val ALPHA_PHENOLOGY_FRONT: Double = 0.20
    /** 雪线白透明度档：切片-27:323 bgPage alpha 0.85。 */
    const val ALPHA_SNOWLINE: Double = 0.85
    /** 回归线 token 名：切片-27:317。 */
    const val TOKEN_TROPIC: String = "brandGold"
    /** 直射点光晕 token 名：切片-27:318。 */
    const val TOKEN_SUBSOLAR_HALO: String = "colorGlow"
    /** 直射点心部 token 名：切片-27:318。 */
    const val TOKEN_SUBSOLAR_HEART: String = "brandGold"
    /** 雪线白 token 名：切片-27:323。 */
    const val TOKEN_SNOWLINE: String = "bgPage"

    // ── 兜底常量（规格未点名，取值理由见交付报告；集中此处，不在分支散落魔法数）──
    /** 雪线基准纬度（度，海平面等效霜线示意）：兜底——切片只给海拔雪线 3500m，未给纬线雪线纬度。 */
    const val SNOWLINE_BASE_LAT_DEG: Double = 55.0
    /** 夏季雪线向极地退缩量（度）：兜底，按气候常识夏退冬进。 */
    const val SNOWLINE_SHIFT_POLEWARD_DEG: Double = 8.0
    /** 冬季雪线向赤道推进量（度）：兜底，同上。 */
    const val SNOWLINE_SHIFT_EQUATORWARD_DEG: Double = 10.0
    /** 物候锋线冬季基准纬度（度）：兜底——锋线纬度带示意，规格只定性「随纬度带移动」。 */
    const val FRONT_WINTER_LAT_DEG: Double = 30.0
    /** 物候锋线夏季基准纬度（度）：兜底，同上。 */
    const val FRONT_SUMMER_LAT_DEG: Double = 55.0
    /** 年份相位对纬度的微调幅度（度）：兜底——年份相位为年际插值预留，缺省取中性 0.5。 */
    const val YEAR_PHASE_NUDGE_DEG: Double = 2.0
    /** 色带过渡权重：森林（对齐同包 SurfaceCoverTier 森林权重 0.85 先例）。 */
    const val WEIGHT_FOREST: Double = 0.85
    /** 色带过渡权重：草灌（对齐同包草灌权重 0.80 先例）。 */
    const val WEIGHT_SHRUB_GRASS: Double = 0.80
    /** 色带过渡权重：裸土农田（对齐同包裸土权重 0.75 先例）。 */
    const val WEIGHT_BARE_SOIL: Double = 0.75
    /** 色带过渡权重：积雪带满覆 1.0。 */
    const val WEIGHT_SNOW: Double = 1.0

    /** §4.3 既有 token 名白名单；本件输出的色名档必须落在其中。 */
    val SPEC_TOKENS: Set<String> = setOf(
        "brandGold", "colorGlow", "bgPage", "textTertiary", "textSecondary",
        "bgSurface", "textPrimary", "colorDivider", "brandCopper", "stoneBlue",
        "textAccent", "colorLink", "bgOverlay",
    )

    /** 二十四节气名（序号 0 立春起，对齐切片-27:432 黄经锚角与同包既有节气序）。 */
    val JIEQI_NAMES: List<String> = listOf(
        "立春", "雨水", "惊蛰", "春分", "清明", "谷雨",
        "立夏", "小满", "芒种", "夏至", "小暑", "大暑",
        "立秋", "处暑", "白露", "秋分", "寒露", "霜降",
        "立冬", "小雪", "大雪", "冬至", "小寒", "大寒",
    )

    /** 节气序号越界：须 ∈ [0,23]。 */
    const val REASON_JIEQI_OUT_OF_RANGE: String = "节气序号越界：须 ∈ [0,23]"

    /** 节气内进度越界：须 ∈ [0,1]。 */
    const val REASON_PHASE_OUT_OF_RANGE: String = "节气内进度越界：须 ∈ [0,1]"

    /** 含非有限值（NaN / 无穷）。 */
    const val REASON_NONFINITE: String = "输入含非有限值（NaN/无穷）"

    /** 南北半球同时请求：本件按单半球出几何。 */
    const val REASON_BOTH_HEMISPHERE: String = "南北半球同时请求：本件按单半球出几何"

    /** 阻断类标记；命中任一即落 Degraded。 */
    private val BLOCKING_FLAGS: Set<GeometryFlag> = setOf(
        GeometryFlag.MISSING_YEAR_PHASE,
        GeometryFlag.ZERO_ZOOM_TIER,
    )

    /**
     * 几何求值主入口。纯函数，不读时钟 / 网络 / 全局状态。
     *
     * @param jieqiIndex 节气序号 0–23（0 = 立春）
     * @param phase 节气内进度 0–1（0 交节时刻，1 交下一节气）
     * @param yearPhase 年份相位 0–1；null 表示缺省，按中性口径并留痕
     * @param hemisphere 请求半球；[Hemisphere.BOTH] 拒绝
     * @param zoomTier 当前缩放档；≤0 为非法远档口径，锋线不显示
     * @param longitudeStepDeg 经度分段步长（度）；null / 非正为不分段，>360° 夹取为 360°
     */
    fun evaluate(
        jieqiIndex: Int,
        phase: Double,
        yearPhase: Double? = null,
        hemisphere: Hemisphere = Hemisphere.NORTH,
        zoomTier: Int = 3,
        longitudeStepDeg: Double? = null,
    ): PhenologyGeometryVerdict {
        // ① 合法性：非有限先于越界判，避免 NaN 比较把越界分支盖掉。
        if (!phase.isFinite() || (yearPhase != null && !yearPhase.isFinite())) {
            return PhenologyGeometryVerdict.Rejected(REASON_NONFINITE)
        }
        if (jieqiIndex < 0 || jieqiIndex >= JIEQI_COUNT) {
            return PhenologyGeometryVerdict.Rejected(REASON_JIEQI_OUT_OF_RANGE)
        }
        if (phase < 0.0 || phase > 1.0) {
            return PhenologyGeometryVerdict.Rejected(REASON_PHASE_OUT_OF_RANGE)
        }
        if (hemisphere == Hemisphere.BOTH) {
            return PhenologyGeometryVerdict.Rejected(REASON_BOTH_HEMISPHERE)
        }

        val flags = mutableSetOf<GeometryFlag>()
        if (yearPhase == null) flags.add(GeometryFlag.MISSING_YEAR_PHASE)
        if (zoomTier <= 0) flags.add(GeometryFlag.ZERO_ZOOM_TIER)
        val step = normalizeStep(longitudeStepDeg, flags)

        // ② 太阳黄经与直射纬度（切片-27:374 公式）。
        val longitude = solarLongitudeDeg(jieqiIndex, phase)
        val subsolarLat = declinationDeg(longitude)

        // ③ 季节派生与半球镜像：南半球季节相反。
        val northSeason = seasonOf(jieqiIndex)
        val effectiveSeason = if (hemisphere == Hemisphere.SOUTH) mirror(northSeason) else northSeason
        val progression = yinYangPhase(subsolarLat)
        val yearNudge = yearPhase?.let { (it - 0.5) * YEAR_PHASE_NUDGE_DEG } ?: 0.0

        // ④ 雪线纬线：基准纬度 + 季节偏移 + 年际微调，越界夹取留痕。
        val snowRaw = snowlineMagnitude(effectiveSeason) + yearNudge
        val snowClamped = clampLatitude(snowRaw)
        if (snowClamped.outOfRange) flags.add(GeometryFlag.SNOWLINE_CLAMPED)
        val snowSigned = if (hemisphere == Hemisphere.SOUTH) -snowClamped.latDeg else snowClamped.latDeg

        // ⑤ 物候锋线：按阴阳进度在冬夏基准纬度间连续推进。
        val frontRaw = FRONT_WINTER_LAT_DEG +
            (FRONT_SUMMER_LAT_DEG - FRONT_WINTER_LAT_DEG) * progression + yearNudge
        val frontClamped = clampLatitude(frontRaw)
        val frontSigned = if (hemisphere == Hemisphere.SOUTH) -frontClamped.latDeg else frontClamped.latDeg

        val tropics = listOf(
            ParallelLine(
                key = "tropic.cancer", label = "北回归线", latDeg = TROPIC_LAT_DEG,
                show = true, colorToken = TOKEN_TROPIC, alpha = ALPHA_TROPIC,
                segments = buildSegments(TROPIC_LAT_DEG, step),
            ),
            ParallelLine(
                key = "tropic.capricorn", label = "南回归线", latDeg = -TROPIC_LAT_DEG,
                show = true, colorToken = TOKEN_TROPIC, alpha = ALPHA_TROPIC,
                segments = buildSegments(-TROPIC_LAT_DEG, step),
            ),
        )

        val snowline = ParallelLine(
            key = "snowline.parallel", label = "雪线纬线", latDeg = snowSigned,
            show = false, // 冲突 16 / 切片-27:285：雪线不画线，走既有积雪阈值着色。
            colorToken = TOKEN_SNOWLINE, alpha = ALPHA_SNOWLINE,
            segments = buildSegments(snowSigned, step),
        )

        val front = ParallelLine(
            key = "phenology.front", label = "物候锋线", latDeg = frontSigned,
            show = zoomTier > 0, colorToken = TOKEN_TROPIC, alpha = ALPHA_PHENOLOGY_FRONT,
            segments = buildSegments(frontSigned, step),
        )

        val bands = buildBands(hemisphere, snowSigned, frontSigned, effectiveSeason)

        val geometry = PhenologyGeometry(
            tropics = tropics,
            subsolarLatDeg = subsolarLat,
            subsolarHaloToken = TOKEN_SUBSOLAR_HALO,
            subsolarHeartToken = TOKEN_SUBSOLAR_HEART,
            snowline = snowline,
            phenologyFront = front,
            bands = bands,
            flags = flags.toSet(),
        )

        return if (flags.intersect(BLOCKING_FLAGS).isEmpty()) {
            PhenologyGeometryVerdict.Resolved(geometry)
        } else {
            PhenologyGeometryVerdict.Degraded(geometry, reasonOf(flags), flags.toSet())
        }
    }

    /** 纬度夹取到 [-90,90]；原值越界时 [LatClamped.outOfRange] 置 true 供留痕。 */
    fun clampLatitude(latDeg: Double): LatClamped {
        if (!latDeg.isFinite()) return LatClamped(0.0, true)
        return when {
            latDeg > 90.0 -> LatClamped(90.0, true)
            latDeg < -90.0 -> LatClamped(-90.0, true)
            else -> LatClamped(latDeg, false)
        }
    }

    /** 节气序号 → 北半球四季分段（四立为界）。 */
    private fun seasonOf(jieqiIndex: Int): SeasonKind = when (jieqiIndex) {
        in 0..5 -> SeasonKind.SPRING
        in 6..11 -> SeasonKind.SUMMER
        in 12..17 -> SeasonKind.AUTUMN
        else -> SeasonKind.WINTER
    }

    /** 南半球季节镜像：春↔秋、夏↔冬。 */
    private fun mirror(season: SeasonKind): SeasonKind = when (season) {
        SeasonKind.SPRING -> SeasonKind.AUTUMN
        SeasonKind.SUMMER -> SeasonKind.WINTER
        SeasonKind.AUTUMN -> SeasonKind.SPRING
        SeasonKind.WINTER -> SeasonKind.SUMMER
    }

    /** 节气序号 + 进度 → 太阳视黄经 λ（度，mod 360）。 */
    private fun solarLongitudeDeg(jieqiIndex: Int, phase: Double): Double {
        val anchor = (SPRING_BEGIN_LONGITUDE_DEG + JIEQI_LONGITUDE_STEP_DEG * jieqiIndex) % 360.0
        val raw = anchor + JIEQI_LONGITUDE_STEP_DEG * phase
        return ((raw % 360.0) + 360.0) % 360.0
    }

    /** 直射纬度 δ = arcsin(sin ε · sin λ)，ε = 23.44°（切片-27:374）。 */
    private fun declinationDeg(lambdaDeg: Double): Double {
        val sinDelta = sin(Math.toRadians(OBLIQUITY_FORMULA_DEG)) * sin(Math.toRadians(lambdaDeg))
        return Math.toDegrees(asin(sinDelta.coerceIn(-1.0, 1.0)))
    }

    /** 阴阳进度：冬至 0、夏至 1，由直射纬度归一化（切片-27:379 口径）。 */
    private fun yinYangPhase(subsolarLatDeg: Double): Double {
        val normalized = (subsolarLatDeg + OBLIQUITY_FORMULA_DEG) / (2.0 * OBLIQUITY_FORMULA_DEG)
        return normalized.coerceIn(0.0, 1.0)
    }

    /** 雪线基准纬度绝对值：夏退冬进，春秋取中性基准。 */
    private fun snowlineMagnitude(season: SeasonKind): Double = when (season) {
        SeasonKind.SUMMER -> SNOWLINE_BASE_LAT_DEG + SNOWLINE_SHIFT_POLEWARD_DEG
        SeasonKind.WINTER -> SNOWLINE_BASE_LAT_DEG - SNOWLINE_SHIFT_EQUATORWARD_DEG
        SeasonKind.SPRING, SeasonKind.AUTUMN -> SNOWLINE_BASE_LAT_DEG
    }

    /** 经度步长归一化：null / 非正不分段；>360° 夹取并留痕。 */
    private fun normalizeStep(step: Double?, flags: MutableSet<GeometryFlag>): Double? {
        if (step == null) return null
        if (!step.isFinite() || step <= 0.0) {
            flags.add(GeometryFlag.NO_SEGMENTATION)
            return null
        }
        if (step > 360.0) {
            flags.add(GeometryFlag.STEP_CLAMPED_TO_360)
            return 360.0
        }
        return step
    }

    /** 按步长把纬线切成端点序列；不分段或步长 ≥360° 时返回整圈单段。 */
    private fun buildSegments(latDeg: Double, step: Double?): List<GeoSegment> {
        if (step == null || step >= 360.0) {
            return listOf(GeoSegment(GeoPoint(latDeg, -180.0), GeoPoint(latDeg, 180.0)))
        }
        val lngs = mutableListOf(-180.0)
        var lng = -180.0 + step
        while (lng < 180.0 - 1e-9) {
            lngs.add(lng)
            lng += step
        }
        lngs.add(180.0)
        return lngs.zipWithNext { a, b -> GeoSegment(GeoPoint(latDeg, a), GeoPoint(latDeg, b)) }
    }

    /** 季相色带：由极地向赤道四段；边界顺序做防御性归正，保证 min ≤ max。 */
    private fun buildBands(
        side: Hemisphere,
        snowSigned: Double,
        frontSigned: Double,
        season: SeasonKind,
    ): List<SeasonBand> {
        val snowAbs = absOf(snowSigned)
        val frontAbs = absOf(frontSigned)
        val tropicAbs = TROPIC_LAT_DEG
        val raw = listOf(
            SeasonBand(side, snowAbs, 90.0, CoverType.SNOW_LINE.colorName, WEIGHT_SNOW, season.label),
            SeasonBand(side, frontAbs, snowAbs, CoverType.FOREST.colorName, WEIGHT_FOREST, season.label),
            SeasonBand(side, tropicAbs, frontAbs, CoverType.SHRUB_GRASS.colorName, WEIGHT_SHRUB_GRASS, season.label),
            SeasonBand(side, 0.0, tropicAbs, CoverType.BARE_SOIL_FARMLAND.colorName, WEIGHT_BARE_SOIL, season.label),
        )
        return raw.map { band ->
            val lo = minOf(band.latAbsMin, band.latAbsMax)
            val hi = maxOf(band.latAbsMin, band.latAbsMax)
            band.copy(latAbsMin = lo, latAbsMax = hi)
        }.sortedWith(compareByDescending { it.latAbsMax })
    }

    private fun absOf(value: Double): Double = if (value < 0.0) -value else value

    /** 阻断 / 信息标记 → 可读原因；信息类标记不进 Degraded 原因句。 */
    private fun reasonOf(flags: Set<GeometryFlag>): String = flags.mapNotNull { flag ->
        when (flag) {
            GeometryFlag.MISSING_YEAR_PHASE -> "年份相位缺省，按中性口径未做年际微调"
            GeometryFlag.ZERO_ZOOM_TIER -> "缩放档为 0，物候锋线不显示"
            else -> null
        }
    }.joinToString("；")
}
