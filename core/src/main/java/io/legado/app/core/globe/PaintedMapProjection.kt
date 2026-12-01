package io.legado.app.core.globe

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * 书中手绘地图 · 示意图坐标 → 经纬投影校正内核（纯 JVM 纯函数，零平台依赖，不联网、不读图片）。
 *
 * 归属理由：原著插图多为示意性舆图（非等距投影、比例失真、朝向不定），本件只做一件事——
 * 吃调用方手工描下的已知地标（图上坐标 + 真实经纬），用最小二乘拟合一个二维仿射变换，
 * 把图上任意点映射到经纬，并逐地标回代给出残差与整体拟合质量；图面描点、纹理叠加、
 * 底图套合渲染一律归上层另单，本文件不持有画布、不读图片文件、不碰像素采样。
 *
 * 与同包两件的分工（边界互不越界）：
 *  - [TileLodContract]（W70 瓦片分级）：管「真实底图在某视口下取哪几张瓦片、各算哪一级 LOD」，
 *    输入已是合法经纬；本件不产瓦片编号、不碰 LOD 分级，只负责把示意图上的点校正到那套经纬口径。
 *  - [TerrainElevationField]（W28 地形高度场）：管格点高程采样与隆起位移；本件不读高程、
 *    不产地形几何，拟合出的经纬交高度场 / 瓦片层各自消费。
 *  - 一句话：W70 是真实底图的分级调度，W28 是地形起伏，本件是「示意图 → 经纬」的投影校正。
 *
 * 坐标约定（逐字对齐 [GlobeProjection] / [TileCoordinateContract] 口径）：
 *  - 纬度 lat ∈ [-90, 90]，经度 lng ∈ (-180, 180]；越界由入口显式分支拒绝，不静默夹取；
 *  - 图上坐标 (imageX, imageY) 单位由调用方给定（px 或归一化坐标均可），y 轴沿用屏幕向下约定；
 *    朝向异常（南上北下、左右镜像）由拟合出的线性部分判别为 [MapOrientation] 提示给上层。
 *
 * 边界口径（对齐写码期必读 §1.3：边界进类型，禁 `null` / 默认值兜底 / 静默降级）：
 *  - 地标不足 [MIN_ANCHORS] 个 → [PaintedMapFit.InsufficientAnchors]，带 need/got；
 *  - 地标图上坐标重合、三点共线 / 法方程矩阵奇异 → [PaintedMapFit.InsufficientData]；
 *  - 经纬越界、坐标非有限（NaN / 无穷）、残差阈为负或非有限、坐标系未登记 → 同上，带原因；
 *  - 残差超阈 → [PaintedMapFit.WeakFit]：变换仍保留供参考，但上层不得把示意图点强行投影上底图，
 *    应保留原图上坐标；拟合良好 → [PaintedMapFit.Projected]。全程不抛异常穿透、不返 `null`。
 *
 * 确定性：全程无随机数、无外部状态；同输入两次拟合跑出逐位相同的系数、残差与朝向判定。
 */
object PaintedMapProjection {

    /** 最小地标数：二维仿射有 6 个自由度，3 个地标恰定解；少于 3 个欠定，显式不足分支。 */
    const val MIN_ANCHORS: Int = 3

    /** 默认残差阈（度）：单地标回代平面距离超过此值即判弱拟合。0.05° 约合 5 km 量级，
     *  示意舆图描点误差通常在县域以内；阈值集中在此，调用方可按图幅精度覆写。 */
    const val DEFAULT_MAX_RESIDUAL_DEG: Double = 0.05

    /** 法方程矩阵奇异判据：主元绝对值低于此相对倍数 × 矩阵量级即判退化（除零 / 共线无唯一解）。 */
    private const val MATRIX_SING_EPS: Double = 1e-10

    /** 两地标图上坐标重合判据：x、y 差值均小于此值视为同一点，不构成独立锚点。 */
    private const val COINCIDENT_EPS: Double = 1e-9

    /**
     * 主入口：地标清单 + 坐标系登记名 + 残差阈 → 拟合结果四态之一。
     *
     * @param anchors 已知地标（图上坐标 + 真实经纬）；列表不可变，函数内不就地修改
     * @param crs 目标坐标系登记名；必须落在 [MapCrs.registered] 内，未登记走 CRS_NOT_REGISTERED
     * @param maxResidualDeg 单地标残差上限（度）；< 0 或非有限走 RESIDUAL_THRESHOLD_* 分支
     */
    fun fit(
        anchors: List<MapAnchor>,
        crs: String,
        maxResidualDeg: Double = DEFAULT_MAX_RESIDUAL_DEG,
    ): PaintedMapFit {
        // ① 坐标系闸：未登记的投影带 / 自定义格网不进入本管线，避免把米制坐标当成经纬度拟合。
        if (crs !in MapCrs.registered) {
            return PaintedMapFit.InsufficientData(PaintedInsufficientReason.CRS_NOT_REGISTERED)
        }

        // ② 残差阈闸：负阈值没有「超阈」定义；非有限比较恒假，会把弱拟合误放成投影成功。
        if (!maxResidualDeg.isFinite()) {
            return PaintedMapFit.InsufficientData(PaintedInsufficientReason.RESIDUAL_THRESHOLD_NONFINITE)
        }
        if (maxResidualDeg < 0.0) {
            return PaintedMapFit.InsufficientData(PaintedInsufficientReason.RESIDUAL_THRESHOLD_NEGATIVE)
        }

        // ③ 地标数量闸：少于 3 个欠定，单独成态以便上层区分「还没描够点」与「描了但退化」。
        if (anchors.size < MIN_ANCHORS) {
            return PaintedMapFit.InsufficientAnchors(need = MIN_ANCHORS, got = anchors.size)
        }

        // ④ 逐地标合法性：非有限先于越界判（NaN 比较恒假，会把越界分支盖掉）。
        for (anchor in anchors) {
            if (!anchor.imageX.isFinite() || !anchor.imageY.isFinite() ||
                !anchor.lat.isFinite() || !anchor.lng.isFinite()
            ) {
                return PaintedMapFit.InsufficientData(PaintedInsufficientReason.NONFINITE_COORD)
            }
            if (anchor.lat < -90.0 || anchor.lat > 90.0 ||
                anchor.lng <= -180.0 || anchor.lng > 180.0
            ) {
                return PaintedMapFit.InsufficientData(PaintedInsufficientReason.COORD_OUT_OF_RANGE)
            }
        }

        // ⑤ 重合闸：任两地标图上坐标重合，法方程秩不足，显式退化拒绝而不是造出半残变换。
        for (i in anchors.indices) {
            for (j in i + 1 until anchors.size) {
                if (abs(anchors[i].imageX - anchors[j].imageX) < COINCIDENT_EPS &&
                    abs(anchors[i].imageY - anchors[j].imageY) < COINCIDENT_EPS
                ) {
                    return PaintedMapFit.InsufficientData(PaintedInsufficientReason.ANCHORS_COINCIDENT)
                }
            }
        }

        // ⑥ 法方程组装：经度、纬度两轴各自独立做一元线性最小二乘（仿射 6 自由度）。
        val sums = accumulate(anchors)
        val lngCoeffs = solveAxis(anchors, sums, target = Target.LNG)
            ?: return PaintedMapFit.InsufficientData(PaintedInsufficientReason.DEGENERATE_GEOMETRY)
        val latCoeffs = solveAxis(anchors, sums, target = Target.LAT)
            ?: return PaintedMapFit.InsufficientData(PaintedInsufficientReason.DEGENERATE_GEOMETRY)

        val transform = PaintedTransform(
            lngA = lngCoeffs[0], lngB = lngCoeffs[1], lngC = lngCoeffs[2],
            latD = latCoeffs[0], latE = latCoeffs[1], latF = latCoeffs[2],
            orientation = orientate(lngCoeffs[0], lngCoeffs[1], latCoeffs[0], latCoeffs[1]),
        )

        // ⑦ 回代残差：逐地标预测经纬，平面欧氏距离（度）；整体质量给 RMS 与最大残差。
        val residuals = anchors.map { anchor ->
            val predicted = transform.project(anchor.imageX, anchor.imageY)
            AnchorResidual(
                label = anchor.label,
                givenLat = anchor.lat,
                givenLng = anchor.lng,
                predictedLat = predicted.lat,
                predictedLng = predicted.lng,
                residualDeg = hypot(
                    predicted.lat - anchor.lat,
                    predicted.lng - anchor.lng,
                ),
            )
        }
        val rmsDeg = sqrt(residuals.sumOf { it.residualDeg * it.residualDeg } / residuals.size)
        val maxResidual = residuals.maxOf { it.residualDeg }

        return if (maxResidual > maxResidualDeg) {
            PaintedMapFit.WeakFit(
                transform = transform,
                residuals = residuals,
                rmsDeg = rmsDeg,
                reason = WeakFitReason.RESIDUAL_ABOVE_THRESHOLD,
            )
        } else {
            PaintedMapFit.Projected(transform = transform, residuals = residuals, rmsDeg = rmsDeg)
        }
    }

    /** 拟合汇总量：n、Σx、Σy、Σx²、Σxy、Σy²，两轴共用，避免重复遍历地标。 */
    private data class Sums(
        val n: Int,
        val sx: Double,
        val sy: Double,
        val sxx: Double,
        val sxy: Double,
        val syy: Double,
    )

    private fun accumulate(anchors: List<MapAnchor>): Sums {
        var sx = 0.0; var sy = 0.0; var sxx = 0.0; var sxy = 0.0; var syy = 0.0
        for (a in anchors) {
            sx += a.imageX; sy += a.imageY
            sxx += a.imageX * a.imageX
            sxy += a.imageX * a.imageY
            syy += a.imageY * a.imageY
        }
        return Sums(n = anchors.size, sx = sx, sy = sy, sxx = sxx, sxy = sxy, syy = syy)
    }

    /** 待拟合目标轴：经度行 / 纬度行。 */
    private enum class Target { LNG, LAT }

    /**
     * 单轴最小二乘：解正规方程 A·[k₁,k₂,k₀]ᵀ = v；返回 [x 系数, y 系数, 平移]，
     * 矩阵奇异（共线 / 秩不足）返回 null，由入口落 DEGENERATE_GEOMETRY 分支。
     */
    private fun solveAxis(anchors: List<MapAnchor>, sums: Sums, target: Target): DoubleArray? {
        var st = 0.0; var sxt = 0.0; var syt = 0.0
        for (a in anchors) {
            val t = if (target == Target.LNG) a.lng else a.lat
            st += t; sxt += a.imageX * t; syt += a.imageY * t
        }
        val matrix = arrayOf(
            doubleArrayOf(sums.sxx, sums.sxy, sums.sx),
            doubleArrayOf(sums.sxy, sums.syy, sums.sy),
            doubleArrayOf(sums.sx, sums.sy, sums.n.toDouble()),
        )
        val rhs = doubleArrayOf(sxt, syt, st)
        return solve3(matrix, rhs)
    }

    /**
     * 3×3 高斯消元（部分选主元），自行实现不依赖外部矩阵库；主元近零判奇异返回 null。
     * 为什么只做 3×3：二维仿射正规方程恰好三阶，自写消元比引入线性代数依赖更贴合
     * 「core 纯函数、可被纯 JVM 直接单测」的边界。
     */
    private fun solve3(matrix: Array<DoubleArray>, rhs: DoubleArray): DoubleArray? {
        val a = matrix.map { it.copyOf() }.toTypedArray()
        val b = rhs.copyOf()
        val scale = a.flatMap { it.toList() }.maxOf { abs(it) }.coerceAtLeast(1.0)

        for (col in 0 until 3) {
            var pivot = col
            var best = abs(a[col][col])
            for (r in col + 1 until 3) {
                if (abs(a[r][col]) > best) {
                    best = abs(a[r][col]); pivot = r
                }
            }
            if (best < MATRIX_SING_EPS * scale) return null

            if (pivot != col) {
                val rowSwap = a[col]; a[col] = a[pivot]; a[pivot] = rowSwap
                val rhsSwap = b[col]; b[col] = b[pivot]; b[pivot] = rhsSwap
            }
            val piv = a[col][col]
            for (r in col + 1 until 3) {
                val factor = a[r][col] / piv
                for (c in col until 3) a[r][c] -= factor * a[col][c]
                b[r] -= factor * b[col]
            }
        }

        val x = DoubleArray(3)
        for (r in 2 downTo 0) {
            var s = b[r]
            for (c in r + 1 until 3) s -= a[r][c] * x[c]
            x[r] = s / a[r][r]
        }
        return x
    }

    /**
     * 朝向判别（ advisory 启发式，不参与投影计算）：屏幕 y 向下为基准，正常未镜像的
     * 北上图线性部分行列式为负；行列式符号与 y 行系数符号组合区分北上图 / 南上图 / 镜像图。
     * 既非标准朝上也非镜像的任意旋转落 [MapOrientation.ROTATED_OTHER]，交上层按角度续判。
     */
    private fun orientate(a: Double, b: Double, d: Double, e: Double): MapOrientation {
        val det = a * e - b * d
        return when {
            det >= 0.0 && e > 0.0 -> MapOrientation.SOUTH_UP
            det >= 0.0 && e <= 0.0 -> MapOrientation.MIRRORED
            det < 0.0 && e < 0.0 -> MapOrientation.NORTH_UP
            else -> MapOrientation.ROTATED_OTHER
        }
    }
}

/**
 * 已登记坐标系登记表：本内核只认表里的口径；新投影带（墨卡托米制、地方格网等）
 * 由上层另单在此登记，core 不默认吞下未登记坐标。
 */
object MapCrs {

    /** 已登记：WGS84 十进制度经纬，沙盘与瓦片层、高度场共同使用的口径。 */
    const val GEOGRAPHIC_DEG: String = "geo-deg-wgs84"

    /** 全量登记名集合；入口 [PaintedMapProjection.fit] 据此闸定未登记坐标系。 */
    val registered: Set<String> = setOf(GEOGRAPHIC_DEG)
}

/**
 * 单个已知地标（不可变快照）：图上描点坐标与对应真实经纬成对出现。
 *
 * @param label 地标名（残差清单回源用；不参与拟合计算）
 * @param imageX 图上横坐标（调用方坐标系单位，px 或归一化均可）
 * @param imageY 图上纵坐标（屏幕向下约定）
 * @param lat 真实纬度（度），合法区间 [-90, 90]
 * @param lng 真实经度（度），合法区间 (-180, 180]
 */
data class MapAnchor(
    val label: String,
    val imageX: Double,
    val imageY: Double,
    val lat: Double,
    val lng: Double,
)

/** 经纬单点（不可变）；与同包 [GlobeVec3] 分工：本件是二维经纬，不产球面单位向量。 */
data class GeoLatLng(val lat: Double, val lng: Double)

/**
 * 单地标回代残差（不可变快照）：给定经纬与变换预测经纬成对留痕，供上层定位描点偏差。
 *
 * @param residualDeg 两点平面欧氏距离（度；纬度弧长近似经度弧长，示意舆图精度足够）
 */
data class AnchorResidual(
    val label: String,
    val givenLat: Double,
    val givenLng: Double,
    val predictedLat: Double,
    val predictedLng: Double,
    val residualDeg: Double,
)

/** 图面朝向判别结果（启发式提示；投影计算本身不依赖朝向标签）。 */
enum class MapOrientation {
    /** 北在图上方，y 向下对应向南（常规舆图 / 屏幕坐标）。 */
    NORTH_UP,

    /** 南上北下：古籍常见倒置图，y 向下对应向北。 */
    SOUTH_UP,

    /** 左右镜像：图面东西向与真实地理相反，套合底图前需先翻图。 */
    MIRRORED,

    /** 其余任意旋转：行列式 / 行系数符号落不进上述三类，交上层按旋转角续判。 */
    ROTATED_OTHER,
}

/** 拟合拒入原因枚举；reason 说明拒入分支，文案集中一处供测试与上层回源。 */
enum class PaintedInsufficientReason {
    /** 坐标系登记名不在 [MapCrs.registered] 内（米制投影 / 地方格网等未登记口径）。 */
    CRS_NOT_REGISTERED,

    /** 残差阈非有限（NaN / 无穷），超阈比较无定义。 */
    RESIDUAL_THRESHOLD_NONFINITE,

    /** 残差阈为负：负阈值没有「超阈」语义，显式拒绝而不是取绝对值兜底。 */
    RESIDUAL_THRESHOLD_NEGATIVE,

    /** 地标图上坐标或真实经纬含非有限值（NaN / 无穷）。 */
    NONFINITE_COORD,

    /** 经纬越界：lat ∉ [-90,90] 或 lng ∉ (-180,180]。 */
    COORD_OUT_OF_RANGE,

    /** 两地标图上坐标重合，不构成独立锚点，法方程秩不足。 */
    ANCHORS_COINCIDENT,

    /** 地标共线 / 法方程矩阵奇异，仿射变换无唯一解。 */
    DEGENERATE_GEOMETRY,
}

/** 弱拟合原因枚举；变换仍保留，但上层不得把示意图点强行投影上底图。 */
enum class WeakFitReason {
    /** 至少一个地标回代残差超过残差阈：示意与真实地理偏差过大，保留原图上坐标待人工复核。 */
    RESIDUAL_ABOVE_THRESHOLD,
}

/**
 * 拟合统一结果（sealed 四态；恒非 null，四态之外不抛异常、不返 `null`）。
 */
sealed interface PaintedMapFit {

    /**
     * 拟合良好：全部地标残差在阈内，变换可用于图上点 → 经纬投影。
     * @param transform 拟合出的仿射变换（含朝向判别）
     * @param residuals 逐地标回代残差清单（顺序与输入地标一致）
     * @param rmsDeg 整体残差均方根（度），拟合质量概览
     */
    data class Projected(
        val transform: PaintedTransform,
        val residuals: List<AnchorResidual>,
        val rmsDeg: Double,
    ) : PaintedMapFit

    /**
     * 弱拟合分支：残差超阈。变换与残差仍返回供参考，但上层应保留原图上坐标，
     * 不得把示意图点强行套上真实底图；待补描地标或人工复核后再拟合。
     */
    data class WeakFit(
        val transform: PaintedTransform,
        val residuals: List<AnchorResidual>,
        val rmsDeg: Double,
        val reason: WeakFitReason,
    ) : PaintedMapFit

    /** 地标数量不足 [PaintedMapProjection.MIN_ANCHORS]；need 为最少所需数，got 为实到数。 */
    data class InsufficientAnchors(val need: Int, val got: Int) : PaintedMapFit

    /** 输入 / 配置退化：未产出有效变换；reason 为拒入分支。 */
    data class InsufficientData(val reason: PaintedInsufficientReason) : PaintedMapFit
}

/**
 * 二维仿射变换快照（图上 → 经纬）：
 * `lng = a·x + b·y + c`，`lat = d·x + e·y + f`。
 * 实例只由 [PaintedMapProjection.fit] 成功分支产出，系数不再做合法性兜底。
 */
data class PaintedTransform(
    val lngA: Double,
    val lngB: Double,
    val lngC: Double,
    val latD: Double,
    val latE: Double,
    val latF: Double,
    val orientation: MapOrientation,
) {

    /** 图上任意点 → 经纬；纯函数，不校验落点是否在图幅内（外推由上层决定取舍）。 */
    fun project(x: Double, y: Double): GeoLatLng = GeoLatLng(
        lat = latD * x + latE * y + latF,
        lng = lngA * x + lngB * y + lngC,
    )
}
