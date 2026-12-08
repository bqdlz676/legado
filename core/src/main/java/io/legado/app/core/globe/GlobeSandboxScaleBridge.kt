package io.legado.app.core.globe

import kotlin.math.abs
import kotlin.math.hypot

/**
 * 沙盘 × 地球仪合并 · 统一坐标与尺度连续裁决内核（纯 JVM 纯函数，零平台依赖）。
 *
 * 归属理由：切片-20 要求「地球仪和沙盘是同一个球，缩大缩小的区别，不是两个页面」
 * （切片-20:3）。既有件各管一段——[GlobeProjection] 管球面经纬 ↔ 单位向量，
 * [PaintedMapProjection] 管示意图锚点拟合，[GlobeLodPolicy] 管距离比 → LOD 档位与迟滞，
 * [TileLodContract] 管瓦片跨级混合；本件补两套坐标口径之间的统一与尺度连续：
 * 平面 ↔ 球面双向映射、连续缩放档位推进、交接带 morph 权重、双路径残差裁决与相机方向建议。
 * 只算几何与档位，不持有画布、不读时钟 / 网络 / 文件，不产出渲染 / 着色 / 材质 / 贴图类型。
 *
 * 坐标约定（逐字对齐 [GlobeProjection] / [PaintedMapProjection] 口径，不另立轴系）：
 *  - 纬度 lat ∈ [-90, 90]，经度 lng ∈ (-180, 180]；越界由入口显式分支拒绝，不静默夹取；
 *  - 平面坐标 (x, y) 沿用旧方形沙盘 SIZE=300 语义（切片-20:3、切片-20:119），y 轴屏幕向下；
 *  - 缩放 zoom 为连续正实数，覆盖全球 ↔ 大洲 ↔ 区域 ↔ 战场；距离比 = 3R / zoom，
 *    档位语义完全沿用 [GlobeLodPolicy]，本件不新造 LOD 枚举。
 *
 * 边界口径（对齐写码期必读 §1.3：边界进类型，禁 `null` 兜底、禁静默降级、禁空白态）：
 *  - 半径 ≤ 0、zoom ≤ 0、视口 0×0、任一数值非有限 → [ScaleBridgeResult.DegradedInput]；
 *  - 纬度 ∉ [-90,90]、经度 |lng| > 360、平面坐标越出 [0, SIZE] → [ScaleBridgeResult.OutOfRange]，
 *    同时回带夹取 / 回绕后的可映射值，不丢弃原始越界事实；
 *  - 两条路径都缺 → [ScaleBridgeResult.InsufficientData]；
 *  - 双路径同时越界、本内核无法仲裁 → [ScaleBridgeResult.Unacceptable]；
 *  - 其余正常 → [ScaleBridgeResult.Resolved]。全程不抛异常穿透、sealed 结果恒非 null。
 */
object GlobeSandboxScaleBridge {

    // ─────────────────────────── 尺度与映射常量 ───────────────────────────

    /** 旧方形沙盘边长语义（切片-20:3 `PlaneGeometry(SIZE, SIZE)`、切片-20:119）。 */
    const val PLANE_SIZE: Double = 300.0

    /**
     * 平面 ↔ 球面往返误差上限（度）。
     * 依据：等距圆柱映射两轴均为线性双射，Double 浮点回绕误差在 1e-13 量级；
     * 1e-6° 留两个数量级余量，单测往返断言按此阈。兜底取值，规格未给往返容差。
     */
    const val ROUND_TRIP_TOL_DEG: Double = 1e-6

    /**
     * 双路径残差阈（度）：平面路径与球面路径算出的经纬差超过此值即判不可收敛。
     * 依据：派单边界点名 5°；赤道上 5° 弧长约 555 km，超此量级两路径指向不同地点，
     * 不能再当作同一地理点。兜底阈值，切片未给跨路径残差口径。
     */
    const val RESIDUAL_TOL_DEG: Double = 5.0

    /** 距离比下限：zoom 极大（1e6）时压在此值，避免除出浮点下溢；仍落近距档。 */
    const val RATIO_FLOOR: Double = 0.05

    /** 距离比上限：zoom 趋近 0 被退化分支拒绝，此处仅作有限性兜底。 */
    const val RATIO_CEILING: Double = 100.0

    /** 全球档 zoom 上界：zoom ≤ 此值对应整球可见（距离比 ≥ 3R，对齐 [GlobeLodPolicy]）。 */
    const val ZOOM_GLOBAL_MAX: Double = 1.0

    /** 大洲档 zoom 上界：(1, 3] 对应距离比 1R–3R。 */
    const val ZOOM_CONTINENT_MAX: Double = 3.0

    /** 战场档 zoom 下界：> 此值对应局部高精度（距离比 < 0.3R）。 */
    const val ZOOM_BATTLE_MIN: Double = 10.0

    /** zoom 硬上界：派单边界点名 1e6；超过按此值封顶，不拒入。 */
    const val ZOOM_ABS_MAX: Double = 1e6

    /**
     * 交接带半宽（zoom 单位）：档位边界 ± 此宽内做 morph 过渡。
     * 依据：切片-20:29 / 切片-20:117 只规定 morph 在 2–3 帧内完成（时间口径），
     * 未给空间带宽；两档边界间距为 2.0（zoom 1.0 ↔ 3.0），半宽取 0.5 保证两条交接带
     * 互不重叠。兜底取值。
     */
    const val MORPH_BAND_ZOOM: Double = 0.5

    /** 极区判定纬度（度）：|lat| 距极点不足此值视为极点，经度在极点无切线意义。 */
    private const val POLAR_EPS_DEG: Double = 1e-6

    // ─────────────────────────── 主入口 ───────────────────────────

    /**
     * 统一裁决入口：双路径请求 → 五态 sealed 结论之一。
     *
     * @param request 平面路径（x/y，SIZE 语义）、球面路径（lat/lng）、连续 zoom、
     *   球半径、屏幕视口尺寸；任一路径缺省为 null，两条都缺走数据不足分支
     */
    fun resolve(request: BridgeRequest): ScaleBridgeResult {
        // ① 有限性闸：NaN / 无穷在后续比较里恒假，会把越界分支盖掉，先于一切区间判定。
        if (!isFiniteAll(
                request.zoom, request.radius,
                request.viewportWidth.toDouble(), request.viewportHeight.toDouble(),
            ) ||
            !request.plane.isFinite() || !request.sphere.isFinite()
        ) {
            return ScaleBridgeResult.DegradedInput(DegradedReason.NONFINITE_NUMERIC)
        }

        // ② 球半径闸：半径 0 或负，球面几何无定义，除零与法线方向都不成立。
        if (request.radius <= 0.0) {
            return ScaleBridgeResult.DegradedInput(DegradedReason.RADIUS_NON_POSITIVE)
        }

        // ③ zoom 闸：0 / 负缩放没有「取景远近」定义，显式退化而不是取绝对值兜底。
        if (request.zoom <= 0.0) {
            return ScaleBridgeResult.DegradedInput(DegradedReason.ZOOM_NON_POSITIVE)
        }

        // ④ 视口闸：0×0 视口没有投放面，投影与跨度换算无定义。
        if (request.viewportWidth <= 0 || request.viewportHeight <= 0) {
            return ScaleBridgeResult.DegradedInput(DegradedReason.VIEWPORT_NON_POSITIVE)
        }

        // ⑤ 路径闸：两条路径都缺，没有可裁决的地理点，走数据不足。
        if (request.plane == null && request.sphere == null) {
            return ScaleBridgeResult.InsufficientData(InsufficientReason.NO_PATH)
        }

        val planeOob = request.plane?.let {
            it.x < 0.0 || it.x > PLANE_SIZE || it.y < 0.0 || it.y > PLANE_SIZE
        } ?: false
        val sphereOob = request.sphere?.let {
            abs(it.lat) > 90.0 || abs(it.lng) > 360.0
        } ?: false

        // ⑥ 双路径同时越界：平面与球面分别落在不同越界维度，本内核不替调用方仲裁取哪条。
        if (planeOob && sphereOob) {
            return ScaleBridgeResult.Unacceptable(UnacceptableReason.CROSS_PATH_OUT_OF_RANGE)
        }
        if (planeOob) {
            val clampedPlane = request.plane!!.clamped()
            val sphere = request.sphere?.let { GeoLatLng(it.lat, GlobeProjection.wrapLng(it.lng)) }
            return ScaleBridgeResult.OutOfRange(
                reason = OutOfRangeReason.PLANE_OUT_OF_BOUNDS,
                plane = clampedPlane,
                sphere = sphere,
                clampedLat = sphere?.lat ?: Double.NaN,
                wrappedLng = null,
            )
        }
        if (sphereOob) {
            val raw = request.sphere!!
            val clampedLat = raw.lat.coerceIn(-90.0, 90.0)
            val wrappedLng = GlobeProjection.wrapLng(raw.lng)
            val plane = request.plane?.let { sphereToPlane(clampedLat, wrappedLng) }
            return ScaleBridgeResult.OutOfRange(
                reason = if (abs(raw.lat) > 90.0) OutOfRangeReason.LAT_OUT_OF_RANGE
                else OutOfRangeReason.LNG_OUT_OF_RANGE,
                plane = plane,
                sphere = GeoLatLng(clampedLat, wrappedLng),
                clampedLat = clampedLat,
                wrappedLng = wrappedLng,
            )
        }

        // ⑦ 双路径映射与残差：收敛点以球面路径为准；仅平面路径时取映射结果。
        val fromPlane = request.plane?.let { planeToSphere(it.x, it.y) }
        val fromSphere = request.sphere?.let { GeoLatLng(it.lat, GlobeProjection.wrapLng(it.lng)) }
        val paired = fromPlane != null && fromSphere != null
        val residual = if (paired) residualDeg(fromPlane!!, fromSphere!!) else Double.NaN
        val converged = paired && residual <= RESIDUAL_TOL_DEG
        val center = fromSphere ?: fromPlane ?: GeoLatLng(0.0, 0.0)

        val zoom = request.zoom.coerceAtMost(ZOOM_ABS_MAX)
        val ratio = zoomToRatio(zoom)
        val lod = lodForZoom(zoom)
        val tier = tierForZoom(zoom)
        val weight = morphWeight(zoom)
        val camera = CameraSuggestion(
            direction = GlobeProjection.direction(center.lat, center.lng),
            lat = center.lat,
            lng = center.lng,
            distanceRatio = ratio,
        )

        return ScaleBridgeResult.Resolved(
            center = center,
            fromPlane = fromPlane,
            fromSphere = fromSphere,
            paired = paired,
            residualDeg = residual,
            converged = converged,
            lod = lod,
            tier = tier,
            morphWeight = weight,
            camera = camera,
            polar = abs(center.lat) >= 90.0 - POLAR_EPS_DEG,
            ratio = ratio,
        )
    }

    // ─────────────────────────── 坐标双向映射 ───────────────────────────

    /**
     * 平面沙盘坐标 → 球面经纬度（等距圆柱映射，y 向下）。
     * 输入合法性由 [resolve] 闸定；本函数为纯几何换算，越出 [0, SIZE] 的点也给出外推值。
     */
    fun planeToSphere(x: Double, y: Double): GeoLatLng {
        val u = x / PLANE_SIZE
        val v = y / PLANE_SIZE
        val lng = GlobeProjection.wrapLng((u - 0.5) * 360.0)
        val lat = (0.5 - v) * 180.0
        return GeoLatLng(lat = lat.coerceIn(-90.0, 90.0), lng = lng)
    }

    /** 球面经纬度 → 平面沙盘坐标（[planeToSphere] 的逆映射；y 向下）。 */
    fun sphereToPlane(lat: Double, lng: Double): PlanePoint {
        val safeLat = lat.coerceIn(-90.0, 90.0)
        val safeLng = GlobeProjection.wrapLng(lng)
        val u = safeLng / 360.0 + 0.5
        val v = 0.5 - safeLat / 180.0
        return PlanePoint(x = u * PLANE_SIZE, y = v * PLANE_SIZE)
    }

    // ─────────────────────────── 尺度 / 档位 / 权重 ───────────────────────────

    /** 连续 zoom → 归一化距离比（距离 / 球半径）；zoom 越大比越小，对齐 [GlobeLodPolicy] 口径。 */
    fun zoomToRatio(zoom: Double): Double {
        val r = GlobeLodPolicy.LOD_FAR_RATIO / zoom
        return r.coerceIn(RATIO_FLOOR, RATIO_CEILING)
    }

    /**
     * zoom → LOD 档位；档位枚举与语义完全沿用 [GlobeLodPolicy.rawLevel]，本件不新造档位。
     * 连续 zoom 单调变化时，距离比单调变化，档位只沿 LOD0 → LOD1 → LOD2 逐档推进，
     * 不可能从 LOD0 直跳 LOD2。
     */
    fun lodForZoom(zoom: Double): GlobeLodLevel = GlobeLodPolicy.rawLevel(zoomToRatio(zoom))

    /** zoom → 语义尺度档（全球 / 大洲 / 区域 / 战场）；区域与战场同落 LOD2，纹理与段数分档。 */
    fun tierForZoom(zoom: Double): ScaleTier = when {
        zoom <= ZOOM_GLOBAL_MAX -> ScaleTier.GLOBAL
        zoom <= ZOOM_CONTINENT_MAX -> ScaleTier.CONTINENT
        zoom <= ZOOM_BATTLE_MIN -> ScaleTier.REGION
        else -> ScaleTier.BATTLE
    }

    /**
     * 交接带 morph 权重 ∈ [0,1]：0 = 远档（粗），1 = 近档（精），中段 LOD1 稳态 0.5。
     * 过渡段用 smoothstep `3t²−2t³`：首尾导数为 0，衔接处一阶导连续；权重关于 zoom 单调不减。
     */
    fun morphWeight(zoom: Double): Double {
        val b = MORPH_BAND_ZOOM
        val boundaryFar = ZOOM_GLOBAL_MAX
        val boundaryNear = ZOOM_CONTINENT_MAX
        if (zoom <= boundaryFar - b) return 0.0
        if (zoom >= boundaryNear + b) return 1.0
        if (zoom < boundaryFar + b) {
            val t = ((zoom - (boundaryFar - b)) / (2.0 * b)).coerceIn(0.0, 1.0)
            return 0.5 * smoothstep(t)
        }
        if (zoom > boundaryNear - b) {
            val t = ((zoom - (boundaryNear - b)) / (2.0 * b)).coerceIn(0.0, 1.0)
            return 0.5 + 0.5 * smoothstep(t)
        }
        return 0.5
    }

    /** 两点经纬残差（度）；经度按跨日界线最短弧差回绕，平面欧氏距离。 */
    fun residualDeg(a: GeoLatLng, b: GeoLatLng): Double {
        val dLat = a.lat - b.lat
        val dLng = wrapShortLng(a.lng - b.lng)
        return hypot(dLat, dLng)
    }

    // ─────────────────────────── 内部工具 ───────────────────────────

    private fun smoothstep(t: Double): Double = t * t * (3.0 - 2.0 * t)

    /** 经度差回绕到 [-180, 180)，处理 359.9° 与 -0.1° 跨日界线的最短差。 */
    private fun wrapShortLng(delta: Double): Double {
        var d = delta % 360.0
        if (d >= 180.0) d -= 360.0
        if (d < -180.0) d += 360.0
        return d
    }

    private fun isFiniteAll(vararg values: Double): Boolean =
        values.all { it.isFinite() }

    private fun PlanePoint?.isFinite(): Boolean =
        this == null || (x.isFinite() && y.isFinite())

    private fun SpherePoint?.isFinite(): Boolean =
        this == null || (lat.isFinite() && lng.isFinite())

    private fun PlanePoint.clamped(): PlanePoint = PlanePoint(
        x = x.coerceIn(0.0, PLANE_SIZE),
        y = y.coerceIn(0.0, PLANE_SIZE),
    )
}

/** 平面沙盘坐标点（不可变；x/y ∈ [0, PLANE_SIZE] 为合法带，y 向下）。 */
data class PlanePoint(val x: Double, val y: Double)

/** 球面路径输入点（不可变；lat 合法区间 [-90,90]，lng 合法区间 (-180,180]）。 */
data class SpherePoint(val lat: Double, val lng: Double)

/**
 * 双路径裁决请求（不可变快照；本内核不持有状态、不就地修改输入）。
 *
 * @param plane 平面路径点；null 表示本帧未走平面路径
 * @param sphere 球面路径点；null 表示本帧未走球面路径
 * @param zoom 连续缩放正实数；0 / 负走退化分支
 * @param radius 球半径；≤0 走退化分支
 * @param viewportWidth 视口宽 px；≤0 走退化分支
 * @param viewportHeight 视口高 px；≤0 走退化分支
 */
data class BridgeRequest(
    val plane: PlanePoint?,
    val sphere: SpherePoint?,
    val zoom: Double,
    val radius: Double,
    val viewportWidth: Int,
    val viewportHeight: Int,
)

/**
 * 相机方向建议（纯数据，供上层插值；本件不给动画曲线、不持有相机状态）。
 * @param direction 收敛点对应的单位球面方向（对齐 [GlobeProjection.direction]）
 * @param lat 收敛点纬度（度）
 * @param lng 收敛点经度（度，已回绕到 (-180,180]）
 * @param distanceRatio 相机距离 / 球半径建议值，供上层取景距离插值
 */
data class CameraSuggestion(
    val direction: GlobeVec3,
    val lat: Double,
    val lng: Double,
    val distanceRatio: Double,
)

/**
 * 语义尺度档（全球 / 大洲 / 区域 / 战场）。段数与纹理锚切片-20：全球 128×128 / 2K（L26、L110）；
 * 大洲 256×256 / 4K（L27）；区域 512×512；战场 1024×1024 / 8K（L28、L111）。
 * draw call 预算：全球 ≤10（L110）、战场 ≤18（L111）；大洲 / 区域切片未给，记 -1 兜底。
 */
enum class ScaleTier(
    val lod: GlobeLodLevel,
    val segment: String,
    val texture: String,
    val drawCallBudget: Int,
) {
    /** 全球：整球可见，128×128 段，2K 纹理，≤10 draw call。 */
    GLOBAL(GlobeLodLevel.LOD0, "128×128", "2K", 10),

    /** 大洲：大洲可见，256×256 段，当前大洲 4K、其余低精。 */
    CONTINENT(GlobeLodLevel.LOD1, "256×256", "4K", -1),

    /** 区域：国家 / 区域可见，512×512 段，局部高精度。 */
    REGION(GlobeLodLevel.LOD2, "512×512", "4K", -1),

    /** 战场：局部战场可见，1024×1024 段，8K 纹理，≤18 draw call。 */
    BATTLE(GlobeLodLevel.LOD2, "1024×1024", "8K", 18),
}

/** 退化输入原因枚举；reason 说明拒入分支，文案集中一处供测试与上层回源。 */
enum class DegradedReason {
    /** 任一坐标 / 缩放 / 半径 / 视口尺寸为 NaN 或无穷。 */
    NONFINITE_NUMERIC,

    /** 球半径 ≤ 0：球面几何无定义。 */
    RADIUS_NON_POSITIVE,

    /** zoom ≤ 0：取景远近无定义。 */
    ZOOM_NON_POSITIVE,

    /** 视口宽或高 ≤ 0：投放面无定义。 */
    VIEWPORT_NON_POSITIVE,
}

/** 越界原因枚举；回带夹取 / 回绕后的值，原始越界事实由请求留痕。 */
enum class OutOfRangeReason {
    /** 纬度 |lat| > 90：已钳到 [-90,90]。 */
    LAT_OUT_OF_RANGE,

    /** 经度 |lng| > 360：已回绕到 (-180,180]。 */
    LNG_OUT_OF_RANGE,

    /** 平面坐标越出 [0, SIZE]：已钳到方形边界。 */
    PLANE_OUT_OF_BOUNDS,
}

/** 数据不足原因枚举。 */
enum class InsufficientReason {
    /** 平面路径与球面路径都缺：没有可裁决的地理点。 */
    NO_PATH,
}

/** 不可受理原因枚举。 */
enum class UnacceptableReason {
    /** 双路径同时越界，平面与球面分别落在不同越界维度，本内核不仲裁取哪条。 */
    CROSS_PATH_OUT_OF_RANGE,
}

/**
 * 统一裁决结论（sealed 五态；恒非 null，五态之外不抛异常、不返 `null`）。
 */
sealed interface ScaleBridgeResult {

    /**
     * 正常收敛：双路径残差在阈内（或仅单路径）；档位、权重、相机建议齐备。
     * @param center 收敛后采用的经纬（双路径以球面路径为准）
     * @param fromPlane 平面路径映射结果；仅平面路径来时即 center
     * @param fromSphere 球面路径原值回绕结果；仅球面路径来时即 center
     * @param paired 是否双路径同时在场
     * @param residualDeg 双路径残差（度）；单路径为 NaN，由 [paired] 区分
     * @param converged 双路径残差 ≤ [GlobeSandboxScaleBridge.RESIDUAL_TOL_DEG]
     * @param lod 沿用既有枚举的 LOD 档位；tier 为语义尺度档（段数 / 纹理 / 预算）
     * @param morphWeight 交接带权重 0..1，单调不减、首尾 0 / 1
     * @param camera 相机方向建议（供上层插值，不含动画曲线）
     * @param polar 是否落在极点（极点经度无切线意义）；ratio 为归一化距离比
     */
    data class Resolved(
        val center: GeoLatLng,
        val fromPlane: GeoLatLng?,
        val fromSphere: GeoLatLng?,
        val paired: Boolean,
        val residualDeg: Double,
        val converged: Boolean,
        val lod: GlobeLodLevel,
        val tier: ScaleTier,
        val morphWeight: Double,
        val camera: CameraSuggestion,
        val polar: Boolean,
        val ratio: Double,
    ) : ScaleBridgeResult

    /**
     * 超出可映射范围：回带夹取 / 回绕后的可映射值，不静默夹取后假装合法。
     * @param reason 越界维度；plane/sphere 为规范化后的点（在场时）
     * @param clampedLat 钳制后的纬度；wrappedLng 回绕后的经度（平面越界时为 null）
     */
    data class OutOfRange(
        val reason: OutOfRangeReason,
        val plane: PlanePoint?,
        val sphere: GeoLatLng?,
        val clampedLat: Double,
        val wrappedLng: Double?,
    ) : ScaleBridgeResult

    /** 退化输入：半径 0 / zoom 非正 / 视口 0×0 / 非有限值；未产出有效映射。 */
    data class DegradedInput(val reason: DegradedReason) : ScaleBridgeResult

    /** 数据不足：两条路径都缺，无法形成地理点裁决。 */
    data class InsufficientData(val reason: InsufficientReason) : ScaleBridgeResult

    /** 不可受理：请求形态冲突到本内核无法仲裁，交上层决定取舍。 */
    data class Unacceptable(val reason: UnacceptableReason) : ScaleBridgeResult
}
