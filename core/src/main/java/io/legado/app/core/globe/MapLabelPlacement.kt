package io.legado.app.core.globe

import kotlin.math.hypot

/**
 * 地图地名标注 · 层级密度与避让决策内核（纯 JVM 纯函数，零平台依赖）。
 *
 * 归属理由：缩放层级 → 标注密度档位、同类矩形互斥避让、类别优先级排队、沿线地名
 * （河流 / 山脉）沿折线取中点位、地形隆起遮挡隐藏判定，全是只吃二维坐标与不可变
 * 数据类的纯几何 / 决策；文字测量、画布绘制、手势命中、地形高程采样一律归上层，
 * 本文件不持有数据源、不读平台上下文，可被纯 JVM 直接单测复用。
 *
 * 优先级口径：城池 > 关隘 > 河流 > 山名；同优先级按「原下标升序 → id 字典序」确定性
 * 破平，全程无随机数，同输入两次跑出逐位相同的标注位与隐藏清单。
 *
 * 边界口径（对齐 core 纯净约定：禁 null、禁裸抛，异常输入进 sealed 结果）：
 *  - 候选为空 → [MapLabelPlacementResult.Empty]；
 *  - 层级越过硬边界 / 边框留白 ≤0 / 标注尺寸 ≤0 / 优先级未知 / 折线点数 <2 /
 *    坐标非有限 / 名称为空 / 配置上下限倒置 → [MapLabelPlacementResult.InsufficientData]，带原因；
 *  - 密度过滤属设计内行为，被过滤标注记入 hidden，不进降级分支；
 *  - 避让冲突或遮挡迫使可标注候选隐藏 → [MapLabelPlacementResult.Degraded]；
 *  - 其余正常落位 → [MapLabelPlacementResult.Placed]。
 */
object MapLabelPlacement {

    /** 层级硬下限：与 [TileCoordinateContract] 的 XYZ 根层级口径对齐（0 级整球一张瓦片）。 */
    const val HARD_MIN_ZOOM: Int = 0

    /** 层级硬上限：与 [TileCoordinateContract.MAX_ZOOM]=18 同口径，超出即拒入，不静默夹到 18。 */
    const val HARD_MAX_ZOOM: Int = 18

    /** 折线总长度退化阈值（世界坐标单位）：低于此值视为重合点，退回首点取位。 */
    const val POLYLINE_EPS: Double = 1e-9

    // ─────────────────────────── 入口决策 ───────────────────────────

    /**
     * 跑一次标注落位决策。输入列表不可变，结果为纯数据快照。
     *
     * @param candidates 地名候选（id 回显、展示名、类别、锚点、估算尺寸、可选沿线折线）
     * @param zoom 请求层级；先过硬边界拒入，合法后再按配置软上下限夹取
     * @param config 密度档位 / 避让留白 / 尺寸估算集中配置
     * @param occlusionProbe 可选遮挡探测端口；传 null 表示本帧不做地形隆起遮挡判定。
     *   为什么用端口注入：高程采样属于地形域，core 内核不直接读地形网格，由上层把遮挡
     *   查询结果以纯函数接口喂入，保持本文件零平台依赖。
     */
    fun place(
        candidates: List<MapLabelCandidate>,
        zoom: Int,
        config: LabelPlacementConfig = LabelPlacementConfig.Default,
        occlusionProbe: LabelOcclusionProbe? = null,
    ): MapLabelPlacementResult {
        // ① 空输入：无候选可落位，显式 Empty，不产出空列表兜底。
        if (candidates.isEmpty()) {
            return MapLabelPlacementResult.Empty
        }

        // ② 层级硬边界：低于根层级或高于 18 级属非法请求，入口即拒，不静默夹取。
        if (zoom < HARD_MIN_ZOOM || zoom > HARD_MAX_ZOOM) {
            return MapLabelPlacementResult.InsufficientData(PlacementInsufficientReason.ZOOM_OUT_OF_RANGE)
        }

        // ③ 配置合法性：避让留白 ≤0 时矩形之间无间隙口径，相交判定退化为贴边即撞；
        //    软上下限倒置夹取无方向。两类非法配置显式分支，不静默改默认值。
        if (config.borderPx <= 0.0) {
            return MapLabelPlacementResult.InsufficientData(PlacementInsufficientReason.INVALID_BORDER)
        }
        if (config.minZoom > config.maxZoom) {
            return MapLabelPlacementResult.InsufficientData(PlacementInsufficientReason.INVALID_CONFIG)
        }

        // ④ 逐候选校验：优先级未知 / 名称空 / 坐标非有限 / 尺寸 0 / 折线退化，任一非法整体拒入。
        //    为什么整体拒入而非跳过单条：边界不写进类型就一定会漏，单测逐分支钉死。
        candidates.forEachIndexed { index, c ->
            if (c.kind == null) {
                return MapLabelPlacementResult.InsufficientData(PlacementInsufficientReason.UNKNOWN_PRIORITY)
            }
            if (c.name.isEmpty()) {
                return MapLabelPlacementResult.InsufficientData(PlacementInsufficientReason.EMPTY_NAME)
            }
            if (!c.anchorX.isFinite() || !c.anchorY.isFinite()) {
                return MapLabelPlacementResult.InsufficientData(PlacementInsufficientReason.NON_FINITE_INPUT)
            }
            if (c.width <= 0.0 || c.height <= 0.0) {
                return MapLabelPlacementResult.InsufficientData(PlacementInsufficientReason.INVALID_LABEL_SIZE)
            }
            c.polyline?.let { line ->
                if (line.size < 2) {
                    return MapLabelPlacementResult.InsufficientData(PlacementInsufficientReason.INVALID_POLYLINE)
                }
                if (line.any { !it.x.isFinite() || !it.y.isFinite() }) {
                    return MapLabelPlacementResult.InsufficientData(PlacementInsufficientReason.INVALID_POLYLINE)
                }
            }
        }

        // ⑤ 软层级夹取：合法请求落在配置 [minZoom, maxZoom] 之外时夹到边界，避免浮点 /
        //    档位漂移让密度档位每帧跳变；夹取后层级仍在硬边界内。
        val effectiveZoom = zoom.coerceIn(config.minZoom, config.maxZoom)

        // ⑥ 层级密度过滤：低层只留要地（城池），逐级放出关隘、河流，高层才放山名；
        //    被过滤标注不是失败，记入 hidden 并标注 DENSITY_FILTERED，供上层回显统计。
        val (eligible, densityHidden) = candidates.partition { isKindShown(it.kind!!, effectiveZoom, config) }

        // ⑦ 排队：优先级降序（城池最先落位），同优先级按原下标、id 字典序确定性破平。
        val ordered = eligible.sortedWith(
            compareBy<MapLabelCandidate> { it.kind!!.rank }
                .thenBy { candidates.indexOf(it) }
                .thenBy { it.id },
        )

        val placedRects = mutableListOf<LabelRect>()
        val visible = mutableListOf<PlacedLabel>()
        val forcedHidden = mutableListOf<PlacedLabel>()

        for (c in ordered) {
            // ⑧ 沿线取位：河流 / 山脉带折线时取弧长中点；点类地名（城池 / 关隘）用锚点。
            val anchor = resolveAnchor(c)
            val rect = LabelRect(anchor.x, anchor.y, c.width, c.height, config.borderPx)

            // ⑨ 遮挡判定：探测端口给出隆起遮挡时隐藏本标注，不进避让排队。
            val occluded = occlusionProbe?.isOccluded(anchor.x, anchor.y) == true
            if (occluded) {
                forcedHidden += c.toPlaced(anchor, alongLine = c.hasPolyline(), hidden = true, LabelHideReason.OCCLUDED)
                continue
            }

            // ⑩ 互斥避让：与已落位矩形相交即隐藏；先落位者优先级更高，后来者让位。
            val conflict = placedRects.any { it.overlaps(rect) }
            if (conflict) {
                forcedHidden += c.toPlaced(anchor, alongLine = c.hasPolyline(), hidden = true, LabelHideReason.AVOIDANCE_CONFLICT)
                continue
            }

            placedRects.add(rect)
            visible += c.toPlaced(anchor, alongLine = c.hasPolyline(), hidden = false, hideReason = null)
        }

        val hidden = densityHidden.map {
            it.toPlaced(GeoPoint(it.anchorX, it.anchorY), alongLine = it.hasPolyline(), hidden = true, LabelHideReason.DENSITY_FILTERED)
        } + forcedHidden

        // ⑪ 出口分流：可见集为空（候选全被隐藏）→ 全隐藏降级；有避让强制隐藏 → 避让降级；
        //    仅有遮挡隐藏 → 部分遮挡降级；隐藏清单只含密度过滤 → 正常 Placed。
        return when {
            visible.isEmpty() -> MapLabelPlacementResult.Degraded(
                labels = visible,
                hidden = hidden,
                reason = PlacementDegradationReason.ALL_LABELS_HIDDEN,
            )
            forcedHidden.any { it.hideReason == LabelHideReason.AVOIDANCE_CONFLICT } ->
                MapLabelPlacementResult.Degraded(
                    labels = visible,
                    hidden = hidden,
                    reason = PlacementDegradationReason.AVOIDANCE_FORCED_HIDE,
                )
            forcedHidden.any { it.hideReason == LabelHideReason.OCCLUDED } ->
                MapLabelPlacementResult.Degraded(
                    labels = visible,
                    hidden = hidden,
                    reason = PlacementDegradationReason.PARTIALLY_OCCLUDED,
                )
            else -> MapLabelPlacementResult.Placed(labels = visible, hidden = hidden)
        }
    }

    // ─────────────────────────── 密度档位 ───────────────────────────

    /**
     * 某类别在给定层级是否放出：层级越低只留要地，逐级放宽。
     * 档位边界钉在配置里：[LabelPlacementConfig.passZoom] / [riverZoom] / [mountainZoom]。
     */
    private fun isKindShown(kind: LabelKind, zoom: Int, config: LabelPlacementConfig): Boolean = when (kind) {
        LabelKind.CITY -> true
        LabelKind.PASS -> zoom >= config.passZoom
        LabelKind.RIVER -> zoom >= config.riverZoom
        LabelKind.MOUNTAIN -> zoom >= config.mountainZoom
    }

    // ─────────────────────────── 沿线取位 ───────────────────────────

    /** 取标注锚点：带折线的线类地名取弧长中点，其余用给定锚点。 */
    private fun resolveAnchor(c: MapLabelCandidate): GeoPoint {
        val line = c.polyline
        if (line.isNullOrEmpty()) return GeoPoint(c.anchorX, c.anchorY)
        return polylineMidpoint(line)
    }

    /**
     * 折线弧长中点：按累计长度走到总长一半处线性插值；折线退化（总长 ≤ [POLYLINE_EPS]）
     * 退回首点。确定性：不随机取样，同一条折线两次取位逐位相同。
     */
    private fun polylineMidpoint(points: List<GeoPoint>): GeoPoint {
        val lengths = DoubleArray(points.size - 1)
        var total = 0.0
        for (i in 0 until points.size - 1) {
            val seg = hypot(points[i + 1].x - points[i].x, points[i + 1].y - points[i].y)
            lengths[i] = seg
            total += seg
        }
        if (total <= POLYLINE_EPS) return points.first()

        val half = total / 2.0
        var acc = 0.0
        for (i in lengths.indices) {
            val seg = lengths[i]
            if (acc + seg >= half) {
                val t = if (seg <= POLYLINE_EPS) 0.0 else (half - acc) / seg
                val a = points[i]
                val b = points[i + 1]
                return GeoPoint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
            }
            acc += seg
        }
        return points.last()
    }
}

// ─────────────────────────── 输入数据 ───────────────────────────

/** 二维点（世界 / 屏幕坐标由上层口径决定；本内核只做几何，不规定投影轴向）。 */
data class GeoPoint(val x: Double, val y: Double)

/**
 * 地名类别；声明顺序即优先级从高到低：城池 > 关隘 > 河流 > 山名。
 * [rank] 越小越优先落位；[alongLine] 标记是否沿折线取位（河流 / 山脉）。
 */
enum class LabelKind(
    /** 优先级秩：0 最高；排队时按秩升序。 */
    val rank: Int,
    /** true = 线类地名，优先沿折线取位；false = 点类地名，用锚点。 */
    val alongLine: Boolean,
) {
    /** 城池：最高优先级，低层唯一保留的要地。 */
    CITY(rank = 0, alongLine = false),

    /** 关隘：次高优先级，中层放出。 */
    PASS(rank = 1, alongLine = false),

    /** 河流：线类，沿折线取位，中高层放出。 */
    RIVER(rank = 2, alongLine = true),

    /** 山名：线类（山脉走向），沿折线取位，高层才放出。 */
    MOUNTAIN(rank = 3, alongLine = true),
}

/**
 * 地名候选（不可变快照）。
 *
 * @param id 回显标识；避让排队的最终破平键，不参与几何计算
 * @param name 展示名；空串走 EMPTY_NAME 分支
 * @param kind 类别；null 表示上游未能判定类别（优先级未知），走 UNKNOWN_PRIORITY 分支
 * @param anchorX 点类锚点 x；线类无折线时退回该锚点
 * @param anchorY 点类锚点 y
 * @param width 标注估算宽（px，世界坐标单位由上层口径定）；≤0 走 INVALID_LABEL_SIZE
 * @param height 标注估算高；≤0 同上
 * @param polyline 沿线折线；null = 点类；非 null 时点 <2 走 INVALID_POLYLINE
 */
data class MapLabelCandidate(
    val id: String,
    val name: String,
    val kind: LabelKind?,
    val anchorX: Double,
    val anchorY: Double,
    val width: Double,
    val height: Double,
    val polyline: List<GeoPoint>? = null,
) {
    /** 是否带有效折线；供输出快照回显 alongLine 标记。 */
    fun hasPolyline(): Boolean = polyline != null && polyline.size >= 2
}

/**
 * 遮挡探测端口（纯 JVM 函数式接口）：由上层地形域实现，内核只询问「该锚点是否被隆起遮挡」。
 * 为什么不内置高程采样：地形网格属于 TerrainElevationField 域，跨域直读会破坏 core 分层；
 * 端口注入后 B 段可换任意遮挡实现，本内核不绑采样口径。
 */
fun interface LabelOcclusionProbe {
    /** 返回 true = 该锚点处于地形隆起阴影 / 遮挡区，本标注隐藏。 */
    fun isOccluded(x: Double, y: Double): Boolean
}

// ─────────────────────────── 输出数据 ───────────────────────────

/**
 * 落位后的单条标注快照；hidden=true 时 [hideReason] 说明隐藏原因，锚点仍保留供上层调试回显。
 *
 * @param alongLine true = 锚点取自折线中点；false = 取自候选锚点
 */
data class PlacedLabel(
    val id: String,
    val name: String,
    val kind: LabelKind,
    val anchorX: Double,
    val anchorY: Double,
    val width: Double,
    val height: Double,
    val alongLine: Boolean,
    val hidden: Boolean,
    val hideReason: LabelHideReason?,
)

/** 隐藏原因枚举（纯 JVM，无平台类型）。 */
enum class LabelHideReason {
    /** 层级密度过滤：当前层级不值得放出该类地名，属设计内隐藏。 */
    DENSITY_FILTERED,

    /** 避让冲突：矩形与已落位标注相交，低优先级让位隐藏。 */
    AVOIDANCE_CONFLICT,

    /** 地形隆起遮挡：探测端口判定锚点被遮挡。 */
    OCCLUDED,
}

/** 降级原因枚举：部分产物仍可用，reason 说明降级由哪一类强制隐藏触发。 */
enum class PlacementDegradationReason {
    /** 避让冲突迫使至少一条可标注候选隐藏。 */
    AVOIDANCE_FORCED_HIDE,

    /** 地形遮挡迫使至少一条候选隐藏；其余标注正常落位。 */
    PARTIALLY_OCCLUDED,

    /** 候选全部被隐藏，可见集为空。 */
    ALL_LABELS_HIDDEN,
}

/** 拒入原因枚举：数据 / 配置不足，未产出有效落位，reason 说明拒入分支。 */
enum class PlacementInsufficientReason {
    /** 请求层级在硬边界 [MapLabelPlacement.HARD_MIN_ZOOM, HARD_MAX_ZOOM] 之外。 */
    ZOOM_OUT_OF_RANGE,

    /** 避让留白 borderPx ≤0，矩形间隙口径无定义。 */
    INVALID_BORDER,

    /** 标注估算宽或高 ≤0，避让矩形退化。 */
    INVALID_LABEL_SIZE,

    /** 候选类别为 null（上游未能判定类别，优先级未知）。 */
    UNKNOWN_PRIORITY,

    /** 折线点数 <2，或折线含非有限坐标，沿线取位无定义。 */
    INVALID_POLYLINE,

    /** 锚点坐标含 NaN / ±Infinity。 */
    NON_FINITE_INPUT,

    /** 展示名为空串。 */
    EMPTY_NAME,

    /** 配置软层级上下限倒置（minZoom > maxZoom），夹取无方向。 */
    INVALID_CONFIG,
}

/**
 * 标注决策结果（sealed）：四态一一对应一条出口分支，禁 null、禁裸抛。
 */
sealed class MapLabelPlacementResult {

    /** 正常落位：[labels] 为可见标注，[hidden] 为本帧隐藏清单（含密度过滤）。 */
    data class Placed(
        val labels: List<PlacedLabel>,
        val hidden: List<PlacedLabel>,
    ) : MapLabelPlacementResult()

    /** 降级分支：部分产物仍可用，[reason] 说明降级触发类别。 */
    data class Degraded(
        val labels: List<PlacedLabel>,
        val hidden: List<PlacedLabel>,
        val reason: PlacementDegradationReason,
    ) : MapLabelPlacementResult()

    /** 空输入：无候选可落位。 */
    object Empty : MapLabelPlacementResult()

    /** 数据 / 配置不足：未产出有效落位，[reason] 说明拒入原因。 */
    data class InsufficientData(val reason: PlacementInsufficientReason) : MapLabelPlacementResult()
}

// ─────────────────────────── 配置 ───────────────────────────

/**
 * 密度档位 / 避让留白 / 层级上下限集中配置。阈值与系数全部钉在这一处，函数体内不散落
 * 魔法数；改调参只动本类。
 */
data class LabelPlacementConfig(
    /** 相邻标注矩形之间的最小留白（px）；≤0 走 INVALID_BORDER 分支。 */
    val borderPx: Double = DEFAULT_BORDER_PX,
    /** 软层级下限；请求层级低于此值夹到此值。 */
    val minZoom: Int = DEFAULT_MIN_ZOOM,
    /** 软层级上限；请求层级高于此值夹到此值。 */
    val maxZoom: Int = DEFAULT_MAX_ZOOM,
    /** 层级 ≥ 此值放出关隘（PASS）；之下只留城池。 */
    val passZoom: Int = DEFAULT_PASS_ZOOM,
    /** 层级 ≥ 此值放出河流（RIVER）；之下只留城池 / 关隘。 */
    val riverZoom: Int = DEFAULT_RIVER_ZOOM,
    /** 层级 ≥ 此值放出山名（MOUNTAIN）；之下不放山名。 */
    val mountainZoom: Int = DEFAULT_MOUNTAIN_ZOOM,
) {
    companion object {
        /** 默认配置实例；单测可调参拷贝（copy）后传入。 */
        val Default: LabelPlacementConfig = LabelPlacementConfig()

        /** 默认避让留白：6px，对齐 RelationGraphProjection 的标签留白量级。 */
        const val DEFAULT_BORDER_PX: Double = 6.0

        /** 软层级下限：与瓦片根层级同口径。 */
        const val DEFAULT_MIN_ZOOM: Int = 0

        /** 软层级上限：与 [MapLabelPlacement.HARD_MAX_ZOOM] 同口径。 */
        const val DEFAULT_MAX_ZOOM: Int = 18

        /** 关隘放出档位：3 级（城 / 郡级视野）。 */
        const val DEFAULT_PASS_ZOOM: Int = 3

        /** 河流放出档位：6 级（区域视野）。 */
        const val DEFAULT_RIVER_ZOOM: Int = 6

        /** 山名放出档位：10 级（近景视野）。 */
        const val DEFAULT_MOUNTAIN_ZOOM: Int = 10
    }
}

// ─────────────────────────── 内部辅助 ───────────────────────────

/** 候选 → 输出快照的私有转换；锚点与沿线标记由决策循环传入。 */
private fun MapLabelCandidate.toPlaced(
    anchor: GeoPoint,
    alongLine: Boolean,
    hidden: Boolean,
    hideReason: LabelHideReason?,
): PlacedLabel = PlacedLabel(
    id = id,
    name = name,
    kind = kind!!,
    anchorX = anchor.x,
    anchorY = anchor.y,
    width = width,
    height = height,
    alongLine = alongLine,
    hidden = hidden,
    hideReason = hideReason,
)

/**
 * 已落位标注矩形（纯几何相交判定，不持有平台文字测量结果）。
 * 矩形以锚点为中心，宽高即候选估算尺寸，四周外扩 [pad] 作为避让留白。
 */
private data class LabelRect(
    val x0: Double,
    val y0: Double,
    val x1: Double,
    val y1: Double,
) {
    constructor(anchorX: Double, anchorY: Double, width: Double, height: Double, pad: Double) : this(
        x0 = anchorX - width / 2.0 - pad,
        y0 = anchorY - height / 2.0 - pad,
        x1 = anchorX + width / 2.0 + pad,
        y1 = anchorY + height / 2.0 + pad,
    )

    /** 矩形相交判定：严格不等式，贴边不判冲突（对齐 RelationGraphProjection 的避让口径）。 */
    fun overlaps(other: LabelRect): Boolean =
        x0 < other.x1 && x1 > other.x0 && y0 < other.y1 && y1 > other.y0
}
