package io.legado.app.core.globe

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * 河流箭头贴地几何内核（纯 JVM 纯函数，零平台依赖）。
 *
 * 归属理由：给定一条河流折线（经纬度）、一帧地形高度快照与视口投影参数，本内核只做
 * 几何计算——沿线切片、大圆切线朝向、贴地净空、屏幕落点——产出不可变的箭头序列快照；
 * 着色、材质、粒子、翻转动画一律归渲染 / 皮肤层，本文件不产出任何视觉效果。
 *
 * 只读消费既有投影 API：[GlobeProjection]（经纬度 ↔ 单位向量、大圆夹角 / 弧长 / slerp）
 * 与 [GlobeProjectionTransform]（模型方向 → 屏幕像素 + 正面可见标记）；本文件不改它们一行。
 *
 * 边界口径（对齐写码期必读 §1.3：边界进类型，禁 `null` / 空列表冒充成功）：
 *  - 折线点不足、高程快照缺失 / 点数不齐、投影未提供或视口非法 → [RiverArrowResult.InsufficientData]；
 *  - 整条折线退化（全零长度）、整条位于视口背面、沿线无有效段 → [RiverArrowResult.Skipped]；
 *  - 其余 → [RiverArrowResult.Produced]，箭头列表恒非空。
 */
object RiverArrowGeometry {

    /**
     * 退化段夹角阈值（弧度）：两端方向夹角小于此值视为零长度退化段，不落箭头。
     * 依据：对齐 [GlobeProjection.greatCircleSlerp] 内部 `omega < 1e-6` 的极近退化口径，
     * 两处用同一阈值，避免同一段在投影侧不退化、在箭头侧退化的口径分裂。
     */
    const val DEGENERATE_ARC_RAD: Double = 1e-6

    /**
     * 箭头沿河流中心线的中心间距（公里）。
     * 依据：整球 / 大洲视角下方向指示箭头既不能密到叠成一串、也不能疏到丢掉流向感；
     * 取固定公里间距作几何基准，缩放比相关的疏密二次调节归皮肤层，core 不读相机距离。
     */
    const val ARROW_SPACING_KM: Double = 250.0

    /**
     * 单支箭头长度上限（公里）。
     * 依据：长段若被一支箭头占满，视觉上变成整条线段而不是「指示标」；封顶后长段按间距
     * 切多支，短段长度不超过本段弧长。
     */
    const val MAX_ARROW_LENGTH_KM: Double = 120.0

    /**
     * 可落箭头的最短段弧长（公里）；短于此值的段方向意义不足，跳过不画。
     * 依据：与 [ARROW_SPACING_KM] 同属地图比例尺基准量；小于该长度的弯段在整球视角下
     * 像素长度不足一支箭头，落上去只会糊成点。
     */
    const val MIN_ARROW_ARC_KM: Double = 20.0

    /**
     * 箭头贴地抬升净空（米，相对地形表面）。
     * 依据：对齐 [io.legado.app.core.campaign.FlankSightContract] 的遮挡高差口径
     * （OCCLUSION_HEIGHT_DIFF_M = 30 m），取同一量级避免箭头埋进地形褶皱；最终视觉高度
     * 由皮肤层按材质厚度二次调，本常量只给几何基准净空。
     */
    const val ARROW_LIFT_M: Double = 30.0

    /** 切线数值差分步长（弧度）：取方向上前后各 ε 的 slerp 差作切线，ε 过大曲率失真、过小浮点归零。 */
    private const val TANGENT_EPS_RAD: Double = 1e-4

    /**
     * 主入口：河流折线 + 高度快照 + 投影变换 → 贴地箭头几何序列。
     *
     * @param waypoints 河流折线地理坐标，顺序即流向；不可变列表，函数内不就地修改
     * @param snapshot 地形高度快照；`null` / `available=false` / 点数不齐均落数据不足分支
     * @param transform 视口投影变换；`null` 或视口参数非法落数据不足分支
     */
    fun produce(
        waypoints: List<RiverWaypoint>,
        snapshot: RiverHeightSnapshot?,
        transform: GlobeProjectionTransform?,
    ): RiverArrowResult {
        // ① 折线点数：少于 2 个构不成线段，属输入数据不足，不拿单点造箭头。
        if (waypoints.size < 2) {
            return RiverArrowResult.InsufficientData(
                reason = "河流折线点不足 2 个（实得 ${waypoints.size} 个）",
            )
        }
        // ② 坐标合法性：非有限经纬度无法投影，按数据不足收口，不钳制成赤道 / 本初子午线兜底。
        if (waypoints.any { !it.lat.isFinite() || !it.lng.isFinite() }) {
            return RiverArrowResult.InsufficientData(
                reason = "折线存在非有限经纬度（NaN / 无穷）",
            )
        }
        // ③ 高度快照：未提供 / 标记不可用 = 地形数据缺失，不许按零高程贴地兜底。
        if (snapshot == null || !snapshot.available) {
            return RiverArrowResult.InsufficientData(
                reason = "地形高度快照缺失或标记不可用",
            )
        }
        // ④ 快照与折线必须逐点对齐；点数不齐说明两份快照不是同一帧，拒绝猜对齐关系。
        if (snapshot.elevationsM.size != waypoints.size) {
            return RiverArrowResult.InsufficientData(
                reason = "高度快照点数 ${snapshot.elevationsM.size} 与折线点数 ${waypoints.size} 不齐",
            )
        }
        // ⑤ 投影变换：未提供 = 投影不可用；视口宽高 / 半径非有限或半径非正，投影几何不成立。
        if (transform == null) {
            return RiverArrowResult.InsufficientData(
                reason = "投影不可用：未提供投影变换",
            )
        }
        if (!transform.viewportWidth.isFinite() ||
            !transform.viewportHeight.isFinite() ||
            !transform.radiusPx.isFinite() ||
            transform.radiusPx <= 0f
        ) {
            return RiverArrowResult.InsufficientData(
                reason = "投影视口参数非法（宽 / 高 / 半径须为有限正值，radiusPx=${transform.radiusPx}）",
            )
        }

        val arrows = mutableListOf<RiverArrowMarker>()
        var degenerateSegments = 0
        var offViewportSegments = 0
        var elevationMissingSegments = 0
        var tooShortSegments = 0

        for (i in 0 until waypoints.size - 1) {
            val a = waypoints[i]
            val b = waypoints[i + 1]
            val dirA = GlobeProjection.direction(a.lat, a.lng)
            val dirB = GlobeProjection.direction(b.lat, b.lng)

            val angle = GlobeProjection.centralAngle(dirA, dirB)
            if (angle < DEGENERATE_ARC_RAD) {
                degenerateSegments++
                continue
            }

            val elevA = snapshot.elevationsM[i]
            val elevB = snapshot.elevationsM[i + 1]
            if (elevA == null || elevB == null || !elevA.isFinite() || !elevB.isFinite()) {
                elevationMissingSegments++
                continue
            }

            val projA = transform.project(dirA)
            val projB = transform.project(dirB)
            // 任一端点落在背面半球 = 该段跨在视口外；整段丢弃，箭头不贴着球面背面画。
            if (!projA.visible || !projB.visible) {
                offViewportSegments++
                continue
            }

            val arcKm = GlobeProjection.arcKm(dirA, dirB)
            if (arcKm < MIN_ARROW_ARC_KM) {
                tooShortSegments++
                continue
            }

            val slots = slotCount(arcKm)
            val shareKm = arcKm / slots
            for (k in 0 until slots) {
                val t = (k + 0.5) / slots
                val mid = GlobeProjection.greatCircleSlerp(dirA, dirB, t)
                val elev = elevA + (elevB - elevA) * t
                val tangent = tangentAt(dirA, dirB, t)
                val azimuth = azimuthRad(mid, tangent)
                arrows.add(
                    RiverArrowMarker(
                        segmentIndex = i,
                        latLng = GlobeProjection.latLng(mid),
                        direction = mid,
                        screen = transform.project(mid),
                        tangent = tangent,
                        azimuthRad = azimuth,
                        lengthKm = minOf(shareKm, MAX_ARROW_LENGTH_KM),
                        terrainElevationM = elev,
                        liftOffsetM = ARROW_LIFT_M,
                    ),
                )
            }
        }

        // ⑥ 全部无效段按原因分型收口；空列表绝不冒充 Produced。
        if (arrows.isEmpty()) {
            return when {
                degenerateSegments == waypoints.size - 1 ->
                    RiverArrowResult.Skipped("整条折线为零长度退化段，无流向可标")
                offViewportSegments == waypoints.size - 1 ->
                    RiverArrowResult.Skipped("整条河流位于视口背面 / 投影圆盘外")
                elevationMissingSegments == waypoints.size - 1 ->
                    RiverArrowResult.InsufficientData("沿线高程采样全部缺失，无法贴地定位")
                else ->
                    RiverArrowResult.Skipped("沿线无可落箭头的有效段（短段 / 视口外 / 退化）")
            }
        }
        return RiverArrowResult.Produced(arrows = arrows.toList())
    }

    /** 一段弧长上的箭头槽数：不足一个间距仍落一支居中箭头；间距充裕则按间距切槽。 */
    private fun slotCount(arcKm: Double): Int {
        val bySpacing = floor(arcKm / ARROW_SPACING_KM).toInt()
        return if (bySpacing < 1) 1 else bySpacing
    }

    /** 大圆段上 t 处的切线方向（模型空间单位向量）；端点处 clamp 步长，差分归零退化为端向差。 */
    private fun tangentAt(a: GlobeVec3, b: GlobeVec3, t: Double): GlobeVec3 {
        val t0 = (t - TANGENT_EPS_RAD).coerceIn(0.0, 1.0)
        val t1 = (t + TANGENT_EPS_RAD).coerceIn(0.0, 1.0)
        val p0 = GlobeProjection.greatCircleSlerp(a, b, t0)
        val p1 = GlobeProjection.greatCircleSlerp(a, b, t1)
        val diff = p1 - p0
        if (diff.lengthSquared() < 1e-18) return (b - a).normalize()
        return diff.normalize()
    }

    /**
     * 切线相对当地正北的方位角（弧度，顺时针：北 0、东 π/2、南 π、西 -π/2）。
     * 北向 / 东向切向量由该点单位方向解析求导得到；投影倾斜 / 偏航由相机变换链统一施加，
     * 这里给模型空间方位，屏幕侧旋向由渲染链换算。
     */
    private fun azimuthRad(dir: GlobeVec3, tangent: GlobeVec3): Double {
        val (latDeg, lngDeg) = GlobeProjection.latLng(dir)
        val lat = latDeg * GlobeProjection.DEG2RAD
        val lng = lngDeg * GlobeProjection.DEG2RAD
        val north = GlobeVec3(-sin(lat) * sin(lng), cos(lat), -sin(lat) * cos(lng)).normalize()
        val east = GlobeVec3(cos(lng), 0.0, -sin(lng)).normalize()
        return atan2(tangent.dot(east), tangent.dot(north))
    }
}

/**
 * 河流折线航点（地理坐标，纯数据；不携带平台位置句柄）。
 * @param lat 纬度（十进制度，[-90, 90]）
 * @param lng 经度（十进制度，(-180, 180]）
 */
data class RiverWaypoint(val lat: Double, val lng: Double)

/**
 * 河流沿线地形高度快照（不可变纯数据；与折线逐点对齐）。
 * @param available 快照是否有效；`false` = 地形数据缺失 / 过期未采，调用方必须落数据不足分支
 * @param elevationsM 各航点高程（米，基准面由上层统一约定）；`null` = 该点高程采样缺失，
 *   对应段跳过；非有限值按缺失处理
 */
data class RiverHeightSnapshot(
    val available: Boolean,
    val elevationsM: List<Double?>,
)

/**
 * 一支贴地箭头的几何快照（纯数据，渲染侧只读它摆放，不回写）。
 * @param segmentIndex 所属折线段下标（0 起，对应 waypoints[i] → waypoints[i+1]）
 * @param latLng 箭头落点经纬度（弧度无关，十进制度）
 * @param direction 落点模型空间单位方向
 * @param screen 落点投影到屏幕的坐标 / 深度 / 可见标记
 * @param tangent 沿线流向切线（模型空间单位向量）
 * @param azimuthRad 相对当地正北的方位角（弧度，顺时针）
 * @param lengthKm 箭头长度（公里），已封顶 [RiverArrowGeometry.MAX_ARROW_LENGTH_KM]
 * @param terrainElevationM 落点地形高程（米）
 * @param liftOffsetM 箭头相对地形表面的贴地抬升净空（米）
 */
data class RiverArrowMarker(
    val segmentIndex: Int,
    val latLng: Pair<Double, Double>,
    val direction: GlobeVec3,
    val screen: GlobeProjectedPoint,
    val tangent: GlobeVec3,
    val azimuthRad: Double,
    val lengthKm: Double,
    val terrainElevationM: Double,
    val liftOffsetM: Double,
)

/**
 * 箭头几何产出结论封闭分型：成功产出 / 跳过（有数据但本段不画）/ 数据不足（缺输入，待补）。
 * 三态之外不返回 `null`、不抛异常穿透；空列表只允许出现在 [Skipped] / [InsufficientData]。
 */
sealed interface RiverArrowResult {

    /**
     * 成功产出：箭头列表恒非空。
     * @param arrows 贴地箭头几何序列，顺序沿河流流向
     */
    data class Produced(val arrows: List<RiverArrowMarker>) : RiverArrowResult

    /**
     * 跳过：输入齐全，但整条折线当前帧不落箭头（退化 / 全部在视口外 / 段过短）。
     * @param reason 跳过理由（中文短句，可直接展示）
     */
    data class Skipped(val reason: String) : RiverArrowResult

    /**
     * 数据不足：折线 / 高程 / 投影任一关键输入缺失或非法；上层必须走待补数据分支，
     * 不得把本态解释为「无河流」或「无箭头可画」。
     * @param reason 缺数据理由（中文短句，可直接展示）
     */
    data class InsufficientData(val reason: String) : RiverArrowResult
}
