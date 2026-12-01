package io.legado.app.core.globe

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow

/**
 * 地图指北针与比例尺标注内核（纯 JVM 纯函数，零平台依赖，不联网、不持画布、不碰绘制）。
 *
 * 归属理由：给定手绘古图的图上正上方位势（上北下南 / 上南下北 / 偏斜朝向）、视口地面
 * 跨度与像素宽、已被其他标注占用的四角清单，本件只产出两类纯决策——指北针（正北相对
 * 图上正上的夹角、朝向归类、四角择位避让）与比例尺（视口跨度 → 1/2/5 整刻度、古制
 * 今制双标文字、缩放迟滞档位）。文字实测、画布绘制、图标贴图、手势命中归上层另单。
 *
 * 与同包两件的分工（边界互不越界）：
 *  - [CameraFocusContract]（W131 镜头推近）：管「镜头从哪推到哪、分几段、何时换档、
 *    目标怎么锚住」；本件只读当前帧视口快照算指北与比例尺，不管推近轨迹、不产临界点、
 *    不做偏航抑制，镜头运动完全归 W131。
 *  - [TileLodContract]（W70 底图分级）：管「要哪几张瓦片、各算哪一级 LOD、缺瓦顶替」；
 *    本件不产瓦片坐标、不读瓦片表、不碰缺瓦降级，瓦片加载调度归 W70。
 *  - 一句话：W131 管镜头怎么走、W70 管底图取哪瓦，本件只管「指北针指向哪、放哪角、
 *    比例尺画多长、标什么字」；实际描针、画条、贴图、文字测量另单接线。
 *
 * 朝向约定：upBearingDeg 为图上正上方边在真实罗盘中的方位角（度，顺时针自正北起算），
 * 0 = 上北下南，180 = 上南下北，90 = 上东下西，270 = 上西下东，其余为偏斜朝向；
 * 合法区间 [0, 360)，越界显式拒绝，不在内核里静默回绕或夹取后假装合法。
 *
 * 边界口径（对齐写码期必读 §1.3：边界进类型，禁 `null` / 默认值兜底 / 静默降级）：
 * 视口跨度 ≤0、像素宽 ≤0、朝向角越界或非有限、已占位列表非法、比例尺精度上下限倒置或
 * 越界 → [MapMarkResult.InsufficientData]；四角全被占用 → [MapMarkResult.Unanchored]；
 * 比例尺条长压出精度上下限 → [MapMarkResult.Clamped]；其余 → [MapMarkResult.Placed]。
 * 全程不抛异常穿透、不返 `null`；无随机数、无外部时钟，同输入两次算出逐位相同结果。
 */
object MapScaleCompass {

    /** 朝向归类容差（度）：方位角距正 / 东 / 南 / 西正位此值以内即归正位朝向，超出为偏斜。 */
    const val FACING_EPS_DEG: Double = 1.0

    /** 比例尺目标条长（px）：整刻度取整后条长围绕此值排布；默认 90px，对齐标注避让留白量级。 */
    const val DEFAULT_TARGET_BAR_PX: Double = 90.0

    /** 比例尺条长软下限（px）：短于此值刻度文字挤成一团，判压出下限走 Clamped。 */
    const val DEFAULT_MIN_BAR_PX: Double = 50.0

    /** 比例尺条长软上限（px）：长于此值挤占地图主体，判压出上限走 Clamped。 */
    const val DEFAULT_MAX_BAR_PX: Double = 160.0

    /** 条长硬下限（px）：任何配置不得要求 ≤0 的退化条长。 */
    const val HARD_MIN_BAR_PX: Double = 1.0

    /** 条长硬上限（px）：不可能要求比视口还宽的比例尺，越界显式拒绝。 */
    const val HARD_MAX_BAR_PX: Double = 400.0

    /** 档位迟滞倍率：上一帧档位代表的地面长度落在目标长度的 [1/倍, 倍] 区间内即保留旧档，
     *  避免缩放临界点附近 1/2/5 档位来回跳变；超出区间才切到新整刻度。 */
    const val HYSTERESIS_FACTOR: Double = 1.25

    /** 今制一市里折合米：1 里 = 500 米。古制历代里长不一（周里 / 唐里 / 明里各异），
     *  历代换算归 chronicle 域，本件只做今制市里对照，不冒充古制实测。 */
    const val METERS_PER_LI: Double = 500.0

    /** 四角择位优先序：指北针惯例落右上，其次左上、右下、左下；同序确定性破平，不随机挑角。 */
    val PREFERRED_ORDER: List<Corner> = listOf(
        Corner.TOP_RIGHT,
        Corner.TOP_LEFT,
        Corner.BOTTOM_RIGHT,
        Corner.BOTTOM_LEFT,
    )

    /**
     * 主入口：一帧视口标注请求 → 指北针 + 比例尺四态之一。
     *
     * @param request 朝向 / 跨度 / 像素宽 / 已占位四角 / 比例尺精度配置 / 上一帧档位
     */
    fun mark(request: MapMarkRequest): MapMarkResult {
        // ① 有限性闸：NaN / 无穷在后续比较里恒假，会把越界分支盖掉，先于一切区间判定。
        if (!request.upBearingDeg.isFinite() || !request.viewportSpanKm.isFinite() ||
            !request.config.minBarPx.isFinite() || !request.config.maxBarPx.isFinite() ||
            !request.config.targetBarPx.isFinite()
        ) {
            return MapMarkResult.InsufficientData(MarkInsufficientReason.NON_FINITE_NUMERIC)
        }

        // ② 朝向角闸：方位角必须落在 [0, 360)；越界直接拒入，不静默回绕到 0。
        if (request.upBearingDeg < 0.0 || request.upBearingDeg >= 360.0) {
            return MapMarkResult.InsufficientData(MarkInsufficientReason.ORIENTATION_OUT_OF_RANGE)
        }

        // ③ 视口跨度闸：≤0 没有「视口覆盖地面范围」定义，每像素地面长度除零无意义。
        if (request.viewportSpanKm <= 0.0) {
            return MapMarkResult.InsufficientData(MarkInsufficientReason.SPAN_NON_POSITIVE)
        }

        // ④ 像素宽闸：≤0 退化窗口，条长像素换算无定义。
        if (request.viewportWidthPx <= 0) {
            return MapMarkResult.InsufficientData(MarkInsufficientReason.PIXEL_WIDTH_NON_POSITIVE)
        }

        // ⑤ 已占位列表闸：同一角重复登记属矛盾记录（到底占没占），显式拒入而不是去重后假装合法。
        if (request.occupied.size != request.occupied.distinct().size) {
            return MapMarkResult.InsufficientData(MarkInsufficientReason.OCCUPIED_LIST_INVALID)
        }

        // ⑥ 比例尺精度闸：硬边界 + 软上下限 + 目标位序，任一非法不静默改默认值。
        val cfg = request.config
        if (cfg.minBarPx < HARD_MIN_BAR_PX || cfg.maxBarPx > HARD_MAX_BAR_PX ||
            cfg.minBarPx > cfg.maxBarPx ||
            cfg.targetBarPx < cfg.minBarPx || cfg.targetBarPx > cfg.maxBarPx
        ) {
            return MapMarkResult.InsufficientData(MarkInsufficientReason.SCALE_PRECISION_INVALID)
        }

        val compass = buildCompass(request)
        val freeCorner = PREFERRED_ORDER.firstOrNull { it !in request.occupied }

        // ⑦ 四角全占：指北针无位可落，出 Unanchored；角度与朝向归类仍留痕供上层调试回显。
        if (freeCorner == null) {
            return MapMarkResult.Unanchored(
                compass = compass.copy(corner = null),
                reason = UnanchorReason.ALL_CORNERS_OCCUPIED,
            )
        }

        val scale = buildScale(request, cfg)

        // ⑧ 条长压出软上下限：档位与文字仍产出，出 Clamped 留痕，不静默把条长改回目标值。
        return when {
            scale.barPx < cfg.minBarPx -> MapMarkResult.Clamped(
                scale = scale,
                reason = ScaleClampReason.BAR_BELOW_MIN_PX,
            )
            scale.barPx > cfg.maxBarPx -> MapMarkResult.Clamped(
                scale = scale,
                reason = ScaleClampReason.BAR_ABOVE_MAX_PX,
            )
            else -> MapMarkResult.Placed(
                compass = compass.copy(corner = freeCorner),
                scale = scale,
            )
        }
    }

    /** 指北针快照装配：针向角、正北夹角、朝向归类、落位四角。 */
    private fun buildCompass(request: MapMarkRequest): CompassSnapshot {
        val bearing = request.upBearingDeg
        // 正北方位角为 0，相对图上正上顺时针量取：针向 = (0 - bearing) 归一到 [0, 360)。
        val needle = ((360.0 - bearing) % 360.0)
        // 正北与图上正上的夹角取短角，落在 [0, 180]。
        val included = min(bearing, 360.0 - bearing)
        return CompassSnapshot(
            upBearingDeg = bearing,
            needleAngleDeg = needle,
            includedAngleDeg = included,
            facing = classifyFacing(bearing),
            corner = null,
        )
    }

    /** 朝向归类：距正 / 东 / 南 / 西正位在 [FACING_EPS_DEG] 内归正位，否则偏斜。 */
    private fun classifyFacing(bearing: Double): MapFacing {
        fun nearestDistance(azimuth: Double): Double {
            val diff = abs(bearing - azimuth)
            return min(diff, 360.0 - diff)
        }
        return when {
            nearestDistance(0.0) <= FACING_EPS_DEG -> MapFacing.NORTH_UP
            nearestDistance(90.0) <= FACING_EPS_DEG -> MapFacing.EAST_UP
            nearestDistance(180.0) <= FACING_EPS_DEG -> MapFacing.SOUTH_UP
            nearestDistance(270.0) <= FACING_EPS_DEG -> MapFacing.WEST_UP
            else -> MapFacing.SKEWED
        }
    }

    /** 比例尺快照装配：每像素地面长度 → 目标整刻度 → 迟滞保留 / 换档 → 双标文字。 */
    private fun buildScale(request: MapMarkRequest, cfg: ScaleConfig): ScaleBarSnapshot {
        val metersPerPx = request.viewportSpanKm * 1000.0 / request.viewportWidthPx
        val targetMeters = cfg.targetBarPx * metersPerPx

        val candidate = niceStep(targetMeters)
        val chosen = retainWithHysteresis(request.previousStep, candidate, targetMeters, metersPerPx, cfg)

        val groundMeters = chosen.valueMeters
        val barPx = groundMeters / metersPerPx
        return ScaleBarSnapshot(
            step = chosen,
            groundMeters = groundMeters,
            barPx = barPx,
            metersPerPx = metersPerPx,
            modernLabel = modernLabel(groundMeters),
            ancientLabel = ancientLabel(groundMeters),
        )
    }

    /**
     * 迟滞换档：上一帧档位仍在精度条长内、且目标长度落在旧档的迟滞带宽内，则保留旧档；
     * 否则切到候选整刻度。带宽口径见 [HYSTERESIS_FACTOR]，防缩放临界点附近档位来回跳。
     */
    private fun retainWithHysteresis(
        previous: ScaleStep?,
        candidate: ScaleStep,
        targetMeters: Double,
        metersPerPx: Double,
        cfg: ScaleConfig,
    ): ScaleStep {
        if (previous == null) return candidate
        val prevMeters = previous.valueMeters
        if (prevMeters <= 0.0) return candidate
        val prevBarPx = prevMeters / metersPerPx
        if (prevBarPx < cfg.minBarPx || prevBarPx > cfg.maxBarPx) return candidate
        val lower = prevMeters / HYSTERESIS_FACTOR
        val upper = prevMeters * HYSTERESIS_FACTOR
        return if (targetMeters >= lower && targetMeters <= upper) previous else candidate
    }

    /**
     * 1/2/5 整刻度取整：在同幂次 1 / 2 / 5 与上一幂次 1 共四个候选里取距目标长度最近者，
     * 尾数 ∈ {1, 2, 5}；并列时按候选序取前者，确定性破平。取最近而非只向上取整，是为了
     * 让「条长短于精度下限」钳制分支可达，且整刻度不会系统性偏长挤占地图主体。
     * 例：630 m → 500 m；130 m → 100 m；18 m → 20 m。
     */
    private fun niceStep(meters: Double): ScaleStep {
        val exp = floor(log10(meters)).toInt()
        val candidates = listOf(
            ScaleStep(1, exp),
            ScaleStep(2, exp),
            ScaleStep(5, exp),
            ScaleStep(1, exp + 1),
        )
        return candidates.minByOrNull { abs(it.valueMeters - meters) }!!
    }

    /** 今制标签：≥1000 m 折公里，否则留米；整数不带小数尾零。 */
    private fun modernLabel(meters: Double): String {
        return if (meters >= 1000.0) {
            formatScalar(meters / 1000.0) + " km"
        } else {
            formatScalar(meters) + " m"
        }
    }

    /** 古制（今制市里对照）标签：米折里，1 里 = [METERS_PER_LI] 米；历代里长换算不在本件。 */
    private fun ancientLabel(meters: Double): String {
        return formatScalar(meters / METERS_PER_LI) + " 里"
    }

    /** 纯数字格式化：≥10 取整，否则保留一位小数并去尾零；不依赖 Locale，避免千分位逗号漂移。 */
    private fun formatScalar(value: Double): String {
        if (value >= 10.0) return floor(value).toLong().toString()
        val oneDecimal = floor(value * 10.0) / 10.0
        val whole = floor(oneDecimal)
        return if (abs(oneDecimal - whole) < 1e-9) {
            whole.toLong().toString()
        } else {
            oneDecimal.toString().trimEnd('0').trimEnd('.')
        }
    }
}

/** 指北针落位四角；声明顺序即屏幕方位，择位优先序见 [MapScaleCompass.PREFERRED_ORDER]。 */
enum class Corner {
    /** 左上角。 */
    TOP_LEFT,

    /** 右上角（指北针惯例位）。 */
    TOP_RIGHT,

    /** 左下角。 */
    BOTTOM_LEFT,

    /** 右下角。 */
    BOTTOM_RIGHT,
}

/** 图上正上方位势归类；SKEWED 为偏离正位的偏斜朝向，夹角仍由快照 includedAngleDeg 给出。 */
enum class MapFacing {
    /** 上北下南（方位角 ≈ 0°）。 */
    NORTH_UP,

    /** 上南下北（方位角 ≈ 180°，古图常见翻转朝向）。 */
    SOUTH_UP,

    /** 上东下西（方位角 ≈ 90°）。 */
    EAST_UP,

    /** 上西下东（方位角 ≈ 270°）。 */
    WEST_UP,

    /** 偏斜朝向：距四个正位均超出容差。 */
    SKEWED,
}

/**
 * 比例尺整刻度档位：尾数 [mantissa] ∈ {1, 2, 5}，幂次 [exponent] 可为负（米以下小刻度）；
 * 代表地面长度 = mantissa × 10^exponent 米。
 */
data class ScaleStep(
    val mantissa: Int,
    val exponent: Int,
) {
    /** 本档代表的地面长度（米）。 */
    val valueMeters: Double get() = mantissa.toDouble() * 10.0.pow(exponent.toDouble())
}

/**
 * 一帧标注请求快照（不可变；调用方按相机当前帧装入，内核不改任何状态）。
 *
 * @param upBearingDeg 图上正上方边的罗盘方位角（度，顺时针自正北）；∉ [0,360) 走 ORIENTATION_OUT_OF_RANGE
 * @param viewportSpanKm 视口水平跨度对应的地面距离（公里，投影层已做球面畸变校正）；≤0 走 SPAN_NON_POSITIVE
 * @param viewportWidthPx 视口像素宽；≤0 走 PIXEL_WIDTH_NON_POSITIVE
 * @param occupied 已被其他标注占用的四角清单；重复登记走 OCCUPIED_LIST_INVALID
 * @param config 比例尺条长精度上下限与目标位；非法走 SCALE_PRECISION_INVALID
 * @param previousStep 上一帧比例尺档位；用于迟滞防跳变，首帧传 null
 */
data class MapMarkRequest(
    val upBearingDeg: Double,
    val viewportSpanKm: Double,
    val viewportWidthPx: Int,
    val occupied: List<Corner> = emptyList(),
    val config: ScaleConfig = ScaleConfig.Default,
    val previousStep: ScaleStep? = null,
)

/**
 * 比例尺条长精度配置（不可变；阈值集中一处，函数体不散落魔法数）。
 *
 * @param minBarPx 条长软下限（px）；压出走 Clamped.BAR_BELOW_MIN_PX
 * @param maxBarPx 条长软上限（px）；压出走 Clamped.BAR_ABOVE_MAX_PX
 * @param targetBarPx 目标条长（px）；必须落在 [minBarPx, maxBarPx] 内
 */
data class ScaleConfig(
    val minBarPx: Double = MapScaleCompass.DEFAULT_MIN_BAR_PX,
    val maxBarPx: Double = MapScaleCompass.DEFAULT_MAX_BAR_PX,
    val targetBarPx: Double = MapScaleCompass.DEFAULT_TARGET_BAR_PX,
) {
    companion object {
        /** 默认配置实例；单测可调参拷贝（copy）后传入。 */
        val Default: ScaleConfig = ScaleConfig()
    }
}

/**
 * 指北针快照（不可变；实例只由 [MapScaleCompass.mark] 成功 / 未锚定分支产出）。
 *
 * @param upBearingDeg 回显请求方位角
 * @param needleAngleDeg 正北针相对图上正上的顺时针夹角（度），归一 [0, 360)
 * @param includedAngleDeg 正北与图上正上的短夹角（度），∈ [0, 180]
 * @param facing 朝向归类
 * @param corner 落位四角；未锚定（四角全占）时为 null
 */
data class CompassSnapshot(
    val upBearingDeg: Double,
    val needleAngleDeg: Double,
    val includedAngleDeg: Double,
    val facing: MapFacing,
    val corner: Corner?,
)

/**
 * 比例尺快照（不可变；实例只由 [MapScaleCompass.mark] 成功 / 钳制分支产出）。
 *
 * @param step 1/2/5 整刻度档位
 * @param groundMeters 刻度代表的地面长度（米）
 * @param barPx 条长像素（= groundMeters / metersPerPx）
 * @param metersPerPx 每像素折合地面米数
 * @param modernLabel 今制双标文字（km / m）
 * @param ancientLabel 古制（今制市里对照）双标文字（里）
 */
data class ScaleBarSnapshot(
    val step: ScaleStep,
    val groundMeters: Double,
    val barPx: Double,
    val metersPerPx: Double,
    val modernLabel: String,
    val ancientLabel: String,
)

/** 拒入原因枚举：输入 / 配置不足，未产出有效标注；reason 说明拒入分支。 */
enum class MarkInsufficientReason {
    /** 朝向角 / 跨度 / 配置边界为 NaN 或无穷：后续比较无定义。 */
    NON_FINITE_NUMERIC,

    /** 方位角 ∉ [0, 360)：朝向口径无定义。 */
    ORIENTATION_OUT_OF_RANGE,

    /** 视口跨度 ≤0：视口覆盖地面范围无定义。 */
    SPAN_NON_POSITIVE,

    /** 视口像素宽 ≤0：条长像素换算无定义。 */
    PIXEL_WIDTH_NON_POSITIVE,

    /** 已占位四角清单重复登记：占用记录自相矛盾。 */
    OCCUPIED_LIST_INVALID,

    /** 比例尺精度上下限 / 目标位越界或倒置：条长判据无方向。 */
    SCALE_PRECISION_INVALID,
}

/** 未锚定原因枚举：指北针角度已算出，但四角无空位可落。 */
enum class UnanchorReason {
    /** 四个角全部被已占位清单占用，指北针无处安放。 */
    ALL_CORNERS_OCCUPIED,
}

/** 钳制原因枚举：比例尺条长压出精度软上下限，档位与文字仍留痕。 */
enum class ScaleClampReason {
    /** 整刻度条长短于软下限：刻度文字过挤。 */
    BAR_BELOW_MIN_PX,

    /** 整刻度条长长于软上限：挤占地图主体。 */
    BAR_ABOVE_MAX_PX,
}

/**
 * 标注决策统一结果（sealed 四态；恒非 null，四态之外不抛异常、不返 `null`）。
 */
sealed interface MapMarkResult {

    /** 正常落位：指北针已有空位、比例尺条长在精度区间内。 */
    data class Placed(
        val compass: CompassSnapshot,
        val scale: ScaleBarSnapshot,
    ) : MapMarkResult

    /** 未锚定：[compass] 角度与朝向已算出，但四角全占；[reason] 说明触发类别。 */
    data class Unanchored(
        val compass: CompassSnapshot,
        val reason: UnanchorReason,
    ) : MapMarkResult

    /** 比例尺钳制：[scale] 已产出但条长压出精度区间；[reason] 说明触限类别。 */
    data class Clamped(
        val scale: ScaleBarSnapshot,
        val reason: ScaleClampReason,
    ) : MapMarkResult

    /** 输入 / 配置不足：未产出有效标注；[reason] 为拒入分支。 */
    data class InsufficientData(val reason: MarkInsufficientReason) : MapMarkResult
}
