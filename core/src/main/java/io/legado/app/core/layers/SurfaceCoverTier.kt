package io.legado.app.core.layers

import kotlin.math.abs

/**
 * 四季枚举；季节由调用方入参给定，本件不按时钟 / 时区推算。
 */
enum class Season(val displayName: String) {
    /** 春。 */
    SPRING("春"),

    /** 夏。 */
    SUMMER("夏"),

    /** 秋。 */
    AUTUMN("秋"),

    /** 冬。 */
    WINTER("冬"),
}

/**
 * 七种地表覆盖类型（切片-17:11–17 表七行逐字对齐，不增第八类）。
 *
 * @param displayName 切片原文类型名
 * @param colorName 切片原文自然色名（P1：不另造紫靛派生色）
 * @param hex 切片原文色值（与 app 层 GlobeSpecSurface 七类基准同值，本件不另立色号）
 */
enum class CoverType(
    val displayName: String,
    val colorName: String,
    val hex: String,
) {
    /** 森林：深绿 #2D5A27，绒布质感树冠微凸（切片-17:11）。 */
    FOREST("森林", "深绿", "#2D5A27"),

    /** 灌木/草地：黄绿 #7A9A3A，平滑带细微斑点（切片-17:12）。 */
    SHRUB_GRASS("灌木/草地", "黄绿", "#7A9A3A"),

    /** 裸土/农田：赭褐 #A08060，平坦偏暖（切片-17:13）。 */
    BARE_SOIL_FARMLAND("裸土/农田", "赭褐", "#A08060"),

    /** 沙漠：沙黄 #D4B896，微波浪纹理（切片-17:14）。 */
    DESERT("沙漠", "沙黄", "#D4B896"),

    /** 雪线：白色 #F0F0EE，高程自动算、半透明叠加（切片-17:15,30）。 */
    SNOW_LINE("雪线", "白色", "#F0F0EE"),

    /** 水域：蓝 #3C6E8A，湖面由覆盖图连续同色区识别（切片-17:16）。 */
    WATER("水域", "蓝", "#3C6E8A"),

    /** 城市/建成区：灰褐 #8A7A6A，都城所在格自动标记（切片-17:17）。 */
    URBAN("城市/建成区", "灰褐", "#8A7A6A"),
}

/**
 * 透明度档；档位因子集中此处定义，不在分支里散落魔法数。
 */
enum class AlphaTier(val label: String, val factor: Double) {
    /** 不透明常规地表。 */
    SOLID("不透明", 1.0),

    /** 雪面半透叠加：alpha 0.85（切片-27:323「雪线白 bgPage alpha 0.85，复用 token」）。 */
    SNOW_OVERLAY("雪面半透叠加", 0.85),

    /** 薄覆兜底档（规格未点名，供上层远档压薄使用）。 */
    VEIL("薄覆", 0.45),
}

/**
 * 明度档；夜间只压明度，不改覆盖类型与色名。
 */
enum class BrightnessTier(val label: String, val factor: Double) {
    /** 白昼正常明度。 */
    DAY("白昼", 1.0),

    /** 夜间压暗：因子 0.15（切片-20:43 暗半球亮度 ×0.15，本件复用为夜间压暗系数）。 */
    NIGHT_DIM("夜间压暗", 0.15),
}

/**
 * 降级 / 留痕标记；数据缺失类迫使裁决落 [CoverVerdict.Degraded]，信息类随档位记录在
 * [CoverTier.flags]，供上层复盘判定口径。
 */
enum class Degradation {
    /** 高程数据缺失：不判雪线 / 水域 / 高程带，类型为中性 provisional。 */
    MISSING_ELEVATION,

    /** 季节缺省：不做季节雪线偏移与季相标记，走中性口径。 */
    MISSING_SEASON,

    /** 坡度缺失：不参与陡坡 / 平坦分档。 */
    MISSING_SLOPE,

    /** 缩放档为 0（非法远档口径）：纹理细节关闭。 */
    ZERO_ZOOM_TIER,

    /** 高程为负（海平面下洼地）：类型按低平洼地规则裁，显式留痕。 */
    BELOW_SEA_LEVEL,

    /** 极地兜底：无覆盖图冰盖像素，|纬度|>66.5° 按雪线持久积雪近似。 */
    POLAR_FALLBACK,
}

/**
 * 一条地表覆盖分档描述（不可变快照；纯描述，不含任何可绘制对象）。
 *
 * @param type 覆盖类型
 * @param colorName 类型对应自然色名（切片原文）
 * @param hex 类型对应色值（切片原文）
 * @param alpha 透明度档
 * @param blendWeight 与底图的混合权重 ∈ [0,1]，越大覆盖层越压过底图
 * @param showTextureDetail 是否显示纹理细节（斑点 / 波浪 / 方格 / 树冠微凸），随缩放档开关
 * @param brightness 明度档；夜间为 [BrightnessTier.NIGHT_DIM]，类型与色名不变
 * @param seasonSensitive 该类型是否随季节调整（雪线阈值 / 草地色相）；色相乘性偏移归渲染层
 * @param flags 本条裁决附带的降级 / 信息标记
 */
data class CoverTier(
    val type: CoverType,
    val colorName: String,
    val hex: String,
    val alpha: AlphaTier,
    val blendWeight: Float,
    val showTextureDetail: Boolean,
    val brightness: BrightnessTier,
    val seasonSensitive: Boolean,
    val flags: Set<Degradation>,
)

/**
 * 裁决结果封闭族：成功 / 可降级继续 / 拒绝三类，恒非 null，不抛异常穿透。
 */
sealed interface CoverVerdict {
    /** 完整命中：无数据缺失类标记。 */
    data class Resolved(val tier: CoverTier) : CoverVerdict

    /** 可降级继续：带数据缺失标记与可读原因，类型为 provisional 口径。 */
    data class Degraded(
        val tier: CoverTier,
        val reason: String,
        val flags: Set<Degradation>,
    ) : CoverVerdict

    /** 拒绝：输入非法（越界 / 非有限），不产出覆盖档位。 */
    data class Rejected(val reason: String) : CoverVerdict
}

/**
 * 地表覆盖层分档与季节切换内核（纯 JVM 纯函数，零平台依赖，不画像素）。
 *
 * 为什么存在：切片-17 规定覆盖图每个像素映射到 7 种地表类型、覆盖决定颜色与微地形；
 * 雪线由高程自动算、不读覆盖图。本件只把「经纬 / 高程 / 坡度 / 季节 / 夜间 / 缩放档」
 * 裁决成一条覆盖分档描述（类型 + 色名 + 透明度档 + 混合权重 + 纹理细节开关 + 明度档），
 * 顶点色、噪声凸起、反光着色一律归渲染层，本件不持有任何画布 / 着色器 / 平台类型。
 *
 * 规格锚点：
 * - 七类覆盖与色值：切片-17-地表覆盖层.md:11–17
 * - 雪线海拔 > 3500m、不读覆盖图：切片-17:15,30；切片-20:36；切片-27:219
 * - 雪面白 alpha 0.85：切片-27:323
 * - 极地冰盖 |纬度| > 66.5°：切片-20:42；切片-19:58
 * - 暗半球亮度 ×0.15：切片-20:43
 * - 季相只做乘性偏移、森林永远是森林：切片-27:217
 *
 * 〔冻结口径〕
 * - 类型集合固定 7 种（切片-17:45），不增「冰川」等第八类；极地冰盖真实色由覆盖图解码，
 *   本纯规则件无图像素，极地命中按雪线兜底并打 [Degradation.POLAR_FALLBACK] 标记。
 * - 纯函数：同输入两次裁决结果全等；不读时钟、不读网络、不按系统时区推算季节——
 *   季节一律由入参 [Season] 给定，缺省走中性口径并打缺季标记。
 * - 边界全部 sealed：坐标越界 / 非有限值落 [CoverVerdict.Rejected]；缺高程 / 缺季节 /
 *   缺坡度 / 缩放档 0 落 [CoverVerdict.Degraded]，带标记与可读原因，禁 null 兜底、
 *   禁静默降级、禁空白态。
 */
object SurfaceCoverTier {

    // ── 规格常量（锚到切片行号；兜底值在交付报告逐条注明理由）──

    /** 雪线基准高程（米）：切片-17:15,30；切片-20:36；切片-27:219 SNOWLINE_METERS=3500.0。 */
    const val SNOWLINE_BASE_M: Double = 3500.0

    /** 极圈纬度（度）：切片-20:42「纬度 > 66.5°」；切片-19:58 极地冰盖口径。 */
    const val POLAR_LAT_DEG: Double = 66.5

    /** 冬季雪线下移量（米）：兜底——切片未给季节雪线数值，按山地气候常识冬降夏升。 */
    const val WINTER_SNOWLINE_SHIFT_M: Double = 500.0

    /** 夏季雪线上移量（米）：兜底，同上。 */
    const val SUMMER_SNOWLINE_SHIFT_M: Double = 500.0

    /** 陡坡阈值（度）：兜底——坡度 ≥ 此值按裸土坡分档，规格未点名坡度角。 */
    const val STEEP_SLOPE_DEG: Double = 25.0

    /** 平坦坡度上限（度）：兜底——洼地判水域的平坦口径。 */
    const val FLAT_SLOPE_DEG: Double = 2.0

    /** 低地上限（米）：兜底——高程带分界，规格未给植被高程带。 */
    const val LOWLAND_MAX_M: Double = 500.0

    /** 中山下限（米）：兜底——同上。 */
    const val HIGHLAND_MIN_M: Double = 2000.0

    /** 干旱带纬度下限（度）：兜底——副热带 / 暖温带干旱带近似。 */
    const val DESERT_LAT_MIN: Double = 20.0

    /** 干旱带纬度上限（度）：兜底。 */
    const val DESERT_LAT_MAX: Double = 45.0

    /** 显示纹理细节所需的最小缩放档：兜底——远档不绘微纹理以控 draw call。 */
    const val DETAIL_MIN_ZOOM: Int = 2

    // ── 失败 / 降级原因常量：集中一处，测试与上层按同一文案回源，禁散落字符串字面量。 ──

    /** 经纬度非有限（NaN / 无穷），无法映射到地表覆盖。 */
    const val REASON_NONFINITE_COORD: String = "经纬度非有限值（NaN/无穷），无法映射到地表覆盖"

    /** 经纬度越界：纬度须 ∈ [-90,90]，经度须 ∈ [-180,180]。 */
    const val REASON_COORD_OUT_OF_RANGE: String = "经纬度越界：纬度须 ∈ [-90,90]，经度须 ∈ [-180,180]"

    /** 高程含非有限值（NaN / 无穷）。 */
    const val REASON_NONFINITE_ELEVATION: String = "高程含非有限值（NaN/无穷）"

    /** 坡度含非有限值（NaN / 无穷）。 */
    const val REASON_NONFINITE_SLOPE: String = "坡度含非有限值（NaN/无穷）"

    /** 迫使裁决落 Degraded 的数据缺失类标记；信息类标记只随档位留痕。 */
    private val DATA_MISSING_FLAGS: Set<Degradation> = setOf(
        Degradation.MISSING_ELEVATION,
        Degradation.MISSING_SEASON,
        Degradation.MISSING_SLOPE,
        Degradation.ZERO_ZOOM_TIER,
    )

    /**
     * 裁决一个地表点位的覆盖分档。纯函数，不读时钟 / 网络 / 全局状态。
     *
     * 裁决顺序固定（保证同输入走同一分支、结果确定）：
     * 坐标合法性 → 极地兜底积雪 → 雪线高程 → 低平洼地水域 → 城池标记 →
     * 陡坡裸土 → 干旱带沙漠 → 高程 / 纬度植被带。
     *
     * @param lat 纬度（度），∈ [-90,90]
     * @param lng 经度（度），∈ [-180,180]
     * @param elevationMeters 高程（米）；null 表示无高程数据
     * @param slopeDegrees 坡度（度）；null 表示坡度缺失
     * @param season 季节；null 表示季节缺省，按中性口径
     * @param isNight 是否夜间；夜间只压明度，不改类型
     * @param zoomTier 当前图层缩放档；≤0 为非法远档口径，纹理细节关闭
     * @param builtUp 上游城池注册表是否命中该格（切片-17:17 都城所在格自动标记城市）；
     *   本件不内置城池名录，默认 false
     */
    fun resolve(
        lat: Double,
        lng: Double,
        elevationMeters: Double?,
        slopeDegrees: Double?,
        season: Season?,
        isNight: Boolean,
        zoomTier: Int,
        builtUp: Boolean = false,
    ): CoverVerdict {
        // ① 坐标合法性：非有限先于越界判，避免 NaN 比较把越界分支盖掉。
        if (!lat.isFinite() || !lng.isFinite()) {
            return CoverVerdict.Rejected(REASON_NONFINITE_COORD)
        }
        if (lat < -90.0 || lat > 90.0 || lng < -180.0 || lng > 180.0) {
            return CoverVerdict.Rejected(REASON_COORD_OUT_OF_RANGE)
        }
        if (elevationMeters != null && !elevationMeters.isFinite()) {
            return CoverVerdict.Rejected(REASON_NONFINITE_ELEVATION)
        }
        if (slopeDegrees != null && !slopeDegrees.isFinite()) {
            return CoverVerdict.Rejected(REASON_NONFINITE_SLOPE)
        }

        val flags = mutableSetOf<Degradation>()
        if (elevationMeters == null) flags.add(Degradation.MISSING_ELEVATION)
        if (season == null) flags.add(Degradation.MISSING_SEASON)
        if (slopeDegrees == null) flags.add(Degradation.MISSING_SLOPE)
        if (zoomTier <= 0) flags.add(Degradation.ZERO_ZOOM_TIER)
        if (elevationMeters != null && elevationMeters < 0.0) {
            flags.add(Degradation.BELOW_SEA_LEVEL)
        }

        val type = classify(lat, elevationMeters, slopeDegrees, season, builtUp, flags)

        val tier = CoverTier(
            type = type,
            colorName = type.colorName,
            hex = type.hex,
            alpha = if (type == CoverType.SNOW_LINE) AlphaTier.SNOW_OVERLAY else AlphaTier.SOLID,
            blendWeight = blendWeight(type),
            showTextureDetail = zoomTier >= DETAIL_MIN_ZOOM,
            brightness = if (isNight) BrightnessTier.NIGHT_DIM else BrightnessTier.DAY,
            seasonSensitive = type == CoverType.SNOW_LINE || type == CoverType.SHRUB_GRASS,
            flags = flags.toSet(),
        )

        val missingFlags = flags.intersect(DATA_MISSING_FLAGS)
        return if (missingFlags.isEmpty()) {
            CoverVerdict.Resolved(tier)
        } else {
            CoverVerdict.Degraded(tier, reasonOf(missingFlags), flags.toSet())
        }
    }

    /** 类型分档主分支；[flags] 顺带收集极地 / 海平面下等信息标记。 */
    private fun classify(
        lat: Double,
        elev: Double?,
        slope: Double?,
        season: Season?,
        builtUp: Boolean,
        flags: MutableSet<Degradation>,
    ): CoverType {
        // ② 极地兜底：|纬度| > 66.5° 按持久积雪近似；真实冰盖色由覆盖图解码（切片-19:58）。
        if (abs(lat) > POLAR_LAT_DEG) {
            flags.add(Degradation.POLAR_FALLBACK)
            return CoverType.SNOW_LINE
        }

        // ③ 雪线：高程 ≥ 当季雪线阈值，白色半透明叠加，不读覆盖图（切片-17:30）。
        if (elev != null && elev >= snowlineMeters(season)) {
            return CoverType.SNOW_LINE
        }

        // ④ 低平洼地水域：高程 ≤ 0 且坡度平坦；无坡度信号不猜水域。
        if (elev != null && elev <= 0.0 && slope != null && slope <= FLAT_SLOPE_DEG) {
            return CoverType.WATER
        }

        // ⑤ 城池标记：上游注册表命中（切片-17:17 都城所在格自动标记城市）。
        if (builtUp) return CoverType.URBAN

        // ⑥ 陡坡裸土：坡度 ≥ 阈值，植被带让位给坡面裸土。
        if (slope != null && slope >= STEEP_SLOPE_DEG) {
            return CoverType.BARE_SOIL_FARMLAND
        }

        // ⑦ 干旱带沙漠：低海拔 + 副热带 / 暖温带纬度近似。
        if (elev != null && elev < LOWLAND_MAX_M &&
            abs(lat) >= DESERT_LAT_MIN && abs(lat) <= DESERT_LAT_MAX
        ) {
            return CoverType.DESERT
        }

        // ⑧ 高程 / 纬度植被带；缺高程时给中性 provisional（草地），留 MISSING_ELEVATION 标记。
        if (elev == null) return CoverType.SHRUB_GRASS
        return when {
            elev < LOWLAND_MAX_M -> CoverType.BARE_SOIL_FARMLAND
            elev < HIGHLAND_MIN_M -> CoverType.FOREST
            else -> CoverType.SHRUB_GRASS
        }
    }

    /** 当季雪线阈值：基准 3500m，冬季下移、夏季上移；春秋与缺季节取中性基准。 */
    private fun snowlineMeters(season: Season?): Double {
        val shift = when (season) {
            Season.WINTER -> -WINTER_SNOWLINE_SHIFT_M
            Season.SUMMER -> SUMMER_SNOWLINE_SHIFT_M
            Season.SPRING, Season.AUTUMN, null -> 0.0
        }
        return SNOWLINE_BASE_M + shift
    }

    /** 各类型与底图混合权重（兜底表；规格未给混合比，数值集中此处，不在分支散落）。 */
    private fun blendWeight(type: CoverType): Float = when (type) {
        CoverType.FOREST -> 0.85f
        CoverType.SHRUB_GRASS -> 0.80f
        CoverType.BARE_SOIL_FARMLAND -> 0.75f
        CoverType.DESERT -> 0.75f
        CoverType.SNOW_LINE -> 0.60f
        CoverType.WATER -> 0.80f
        CoverType.URBAN -> 0.80f
    }

    /** 数据缺失标记 → 可读原因；信息类标记不进 Degraded 原因句。 */
    private fun reasonOf(flags: Set<Degradation>): String = flags.mapNotNull { flag ->
        when (flag) {
            Degradation.MISSING_ELEVATION -> "高程数据缺失，类型为中性 provisional"
            Degradation.MISSING_SEASON -> "季节缺省，按中性口径未做季节偏移"
            Degradation.MISSING_SLOPE -> "坡度缺失，未参与陡坡 / 平坦分档"
            Degradation.ZERO_ZOOM_TIER -> "缩放档为 0，纹理细节关闭"
            else -> null
        }
    }.joinToString("；")
}
