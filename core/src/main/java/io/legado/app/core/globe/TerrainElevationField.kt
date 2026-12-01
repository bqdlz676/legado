package io.legado.app.core.globe

import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * 3D 地形隆起高度场内核（纯 JVM 纯函数，零平台依赖，无视觉产出）。
 *
 * 归属理由：网格高程的采样内插、高斯隆起叠加、高度 → 径向抬升位移、坡度 / 法线估算，
 * 全是只吃 Double 标量与不可变二维数组的纯数学；Mesh 三角化、着色器抬顶点偏移、
 * 光照贴图、材质配色一律归渲染层，本文件不持有 GL 类型、不读画布 / 相机上下文。
 *
 * 坐标约定（逐字对齐 [GlobeProjection] / [TileCoordinateContract] 口径）：
 *  - 纬度 lat ∈ [-90, 90]，经度 lng ∈ (-180, 180]；列 x 西→东、行 y 北→南递增，
 *    `heights[y][x]`（y=0 最北行）；归一化 u ∈ [0,1] 西→东、v ∈ [0,1] 北→南。
 *
 * 边界口径（对齐写码期必读 §1.3：边界进类型，禁 `null` / 默认值兜底 / 静默降级）：
 *  - 空网格（无行 / 无列）→ [TerrainSample.EmptyField]；
 *  - 坐标非有限（NaN / 无穷）→ [TerrainSample.InsufficientData]；
 *  - 落在地理范围之外 → [TerrainSample.OutOfBounds]，携带夹取后的边界点；
 *  - 峰半径 ≤ 0、网格出现负高度 / 非有限高度、边界退化、峰参数非法 → 构建期
 *    [FieldBuildResult.InsufficientData]，不造出半残场；
 *  - 网格超尺寸阈值 → 按步长抽稀降级（[FieldBuildResult.Built.degraded] = true），
 *    抽稀后仍为空才落数据不足分支，不直接抛异常穿透。
 */

/**
 * 高斯隆起峰（不可变快照）。
 * @param lat 峰心纬度（度）
 * @param lng 峰心经度（度）
 * @param amplitude 峰心隆起幅度（与网格高程同单位；负值表示局部洼陷，允许作为盆地使用）
 * @param radiusDeg 衰减半径（度）；峰心距 d 处幅值乘 exp(-(d/radiusDeg)²)，
 *   即半径处幅值降到 1/e；半径必须 > 0，否则构建期判数据不足。
 */
data class ReliefPeak(
    val lat: Double,
    val lng: Double,
    val amplitude: Double,
    val radiusDeg: Double,
)

/**
 * 高度场采样统一结果（恒非 null，四态之外不抛异常、不返 `null`）。
 */
sealed interface TerrainSample {

    /**
     * 采样成功。
     * @param height 基底网格高程 + 各峰隆起叠加后的总高度（同网格单位）
     * @param normal 局部切面法线（单位化，局部帧：东向 / 南向 / 上向 +Z），供光照层使用
     * @param slopeRad 坡度角（弧度，法线与上向夹角；平地为 0），供陡峭度判定与光照衰减
     */
    data class Sampled(
        val height: Double,
        val normal: GlobeVec3,
        val slopeRad: Double,
    ) : TerrainSample

    /**
     * 请求点落在地理范围之外；点已按四边夹取到边界上，`clampedPoint` 为
     * `(clampedLat, clampedLng)`，上层若需贴边采样可复用该点，core 不静默把外点当内点。
     */
    data class OutOfBounds(val clampedPoint: Pair<Double, Double>) : TerrainSample

    /** 网格为空（无行或无列），无高程可采；与数据不足区分开，便于上层区分「未装数据」。 */
    object EmptyField : TerrainSample

    /** 数据不足 / 输入退化；reason 为可读原因（非有限坐标等），不静默降级。 */
    data class InsufficientData(val reason: String) : TerrainSample
}

/**
 * 高度场构建结果（构建期边界同样钉进类型，禁 `null` 兜底）。
 */
sealed interface FieldBuildResult {

    /**
     * 构建成功。
     * @param field 不可变高度场快照
     * @param degraded 原网格超尺寸阈值，已按步长抽稀降级；false 表示原样装入
     */
    data class Built(val field: TerrainElevationField, val degraded: Boolean) : FieldBuildResult

    /** 空网格：行列任一为 0，不构成可采样场。 */
    object EmptyField : FieldBuildResult

    /** 输入退化 / 非法；reason 为可读原因，不静默换默认网格。 */
    data class InsufficientData(val reason: String) : FieldBuildResult
}

/** 高度 → 隆起位移换算结果（非有限 / 负高度不产出位移，落数据不足分支）。 */
sealed interface DisplacementResult {

    /** @param displacement 径向抬升位移（同网格单位），已封顶到 [TerrainElevationField.maxLift] */
    data class Ok(val displacement: Double) : DisplacementResult

    /** @param reason 可读原因（非有限高度、负高度等） */
    data class InsufficientData(val reason: String) : DisplacementResult
}

/**
 * 网格高度场：双线性采样 + 多峰高斯隆起 + 位移封顶饱和 + 有限差分法线 / 坡度。
 *
 * 实例只由 [TerrainElevationField.create] 构造；构造前全部边界分支已收口到
 * [FieldBuildResult]，类内方法不再重复做合法性兜底。
 */
class TerrainElevationField private constructor(
    private val heights: List<List<Double>>,
    private val west: Double,
    private val east: Double,
    private val north: Double,
    private val south: Double,
    private val peaks: List<ReliefPeak>,
    /** 最大径向抬升上限（同网格单位）；位移不得越过此值。 */
    val maxLift: Double,
    /** 饱和高度（同网格单位）；达到该高度后位移封顶，不再随高度线性增长。 */
    val saturationHeight: Double,
    /** 原网格是否经抽稀降级；true 仅为元信息，采样口径与常规场一致。 */
    val degraded: Boolean,
) {

    /** 网格列数（西→东）。 */
    val cols: Int = heights.firstOrNull()?.size ?: 0

    /** 网格行数（北→南）。 */
    val rows: Int = heights.size

    private val widthDeg: Double = east - west
    private val heightDeg: Double = north - south

    /**
     * 按经纬度采样。纬度越出 [south, north]、经度越出 [west, east] 落
     * [TerrainSample.OutOfBounds]；非有限坐标落 [TerrainSample.InsufficientData]。
     */
    fun sampleAt(lat: Double, lng: Double): TerrainSample {
        if (!lat.isFinite() || !lng.isFinite()) {
            return TerrainSample.InsufficientData(REASON_NONFINITE_COORD)
        }
        if (cols == 0 || rows == 0) return TerrainSample.EmptyField

        if (lat < south || lat > north || lng < west || lng > east) {
            val clampedLat = lat.coerceIn(south, north)
            val clampedLng = lng.coerceIn(west, east)
            return TerrainSample.OutOfBounds(clampedLat to clampedLng)
        }
        val u = (lng - west) / widthDeg
        val v = (north - lat) / heightDeg
        return sampleUV(u, v)
    }

    /**
     * 按归一化网格坐标采样（u 西→东、v 北→南，均 ∈ [0,1]）；供瓦片 / 索引空间
     * 上层直接落格点，不必先回经纬度。越界同样夹取到边界后落 [TerrainSample.OutOfBounds]。
     */
    fun sampleGrid(u: Double, v: Double): TerrainSample {
        if (!u.isFinite() || !v.isFinite()) {
            return TerrainSample.InsufficientData(REASON_NONFINITE_COORD)
        }
        if (cols == 0 || rows == 0) return TerrainSample.EmptyField

        if (u < 0.0 || u > 1.0 || v < 0.0 || v > 1.0) {
            val cu = u.coerceIn(0.0, 1.0)
            val cv = v.coerceIn(0.0, 1.0)
            val clampedLat = north - cv * heightDeg
            val clampedLng = west + cu * widthDeg
            return TerrainSample.OutOfBounds(clampedLat to clampedLng)
        }
        return sampleUV(u, v)
    }

    /**
     * 高度 → 径向隆起位移：位移 = maxLift × clamp(height / saturationHeight, 0, 1)，
     * 即高度达到饱和点后位移封顶（饱和），任何输入下位移不超过 [maxLift]（上限）。
     * 非有限 / 负高度落 [DisplacementResult.InsufficientData]，不产负位移兜底。
     */
    fun reliefDisplacement(height: Double): DisplacementResult {
        if (!height.isFinite()) {
            return DisplacementResult.InsufficientData(REASON_NONFINITE_HEIGHT)
        }
        if (height < 0.0) {
            return DisplacementResult.InsufficientData(REASON_NEGATIVE_HEIGHT)
        }
        val t = (height / saturationHeight).coerceIn(0.0, 1.0)
        val displacement = (t * maxLift).coerceIn(0.0, maxLift)
        return DisplacementResult.Ok(displacement)
    }

    /** 内点统一采样管线：总高度 → 梯度 → 法线 / 坡度。 */
    private fun sampleUV(u: Double, v: Double): TerrainSample {
        val height = totalHeight(u, v)
        val (gradU, gradV) = gradient(u, v)
        val normal = GlobeVec3(-gradU, -gradV, 1.0).normalize()
        val slopeRad = atan2(sqrt(gradU * gradU + gradV * gradV), 1.0)
        return TerrainSample.Sampled(height = height, normal = normal, slopeRad = slopeRad)
    }

    /** 双线性内插基底高程；单行 / 单列退化时退化为最近格点取值。 */
    private fun baseHeight(u: Double, v: Double): Double {
        if (cols == 1 && rows == 1) return heights[0][0]

        val fx = (u * (cols - 1)).coerceIn(0.0, (cols - 1).toDouble())
        val fy = (v * (rows - 1)).coerceIn(0.0, (rows - 1).toDouble())
        val x0 = floor(fx).toInt().coerceIn(0, (cols - 1).coerceAtLeast(1) - 1)
        val x1 = (x0 + 1).coerceAtMost(cols - 1)
        val y0 = floor(fy).toInt().coerceIn(0, (rows - 1).coerceAtLeast(1) - 1)
        val y1 = (y0 + 1).coerceAtMost(rows - 1)
        val tx = (fx - x0).coerceIn(0.0, 1.0)
        val ty = (fy - y0).coerceIn(0.0, 1.0)

        val h00 = heights[y0][x0]
        val h01 = heights[y0][x1]
        val h10 = heights[y1][x0]
        val h11 = heights[y1][x1]
        val top = h00 + (h01 - h00) * tx
        val bottom = h10 + (h11 - h10) * tx
        return top + (bottom - top) * ty
    }

    /** 多峰高斯隆起叠加：各峰贡献独立计算后求和（可加性，峰序不影响结果）。 */
    private fun peakRelief(u: Double, v: Double): Double {
        val lat = north - v * heightDeg
        val lng = west + u * widthDeg
        var sum = 0.0
        for (peak in peaks) {
            val dLat = lat - peak.lat
            val dLng = lng - peak.lng
            val d = sqrt(dLat * dLat + dLng * dLng)
            val q = d / peak.radiusDeg
            sum += peak.amplitude * exp(-q * q)
        }
        return sum
    }

    /** 总高度 = 基底网格高程 + 隆起叠加；法线 / 位移都以总高度为准。 */
    private fun totalHeight(u: Double, v: Double): Double = baseHeight(u, v) + peakRelief(u, v)

    /**
     * 中心差分估算归一化坐标向梯度 (∂h/∂u, ∂h/∂v)；步长取 [FD_STEP_CELLS] 格，
     * 边界处步长夹回 [0,1]，单侧退化为前 / 后向差分，不在边界外补零高程。
     */
    private fun gradient(u: Double, v: Double): Pair<Double, Double> {
        val du = FD_STEP_CELLS / cols.coerceAtLeast(1)
        val dv = FD_STEP_CELLS / rows.coerceAtLeast(1)
        val uL = (u - du).coerceIn(0.0, 1.0)
        val uR = (u + du).coerceIn(0.0, 1.0)
        val vD = (v - dv).coerceIn(0.0, 1.0)
        val vU = (v + dv).coerceIn(0.0, 1.0)

        val gradU = if (uR > uL) (totalHeight(uR, v) - totalHeight(uL, v)) / (uR - uL) else 0.0
        val gradV = if (vU > vD) (totalHeight(u, vU) - totalHeight(u, vD)) / (vU - vD) else 0.0
        return gradU to gradV
    }

    companion object {

        /**
         * 网格列数 / 行数上限：512。
         * 依据：高度场先供 Mesh 三角化消费，512×512 已超整球可视精度所需；再大的细分
         * 属数据源 / LOD 层职责，core 不默认吞下超大网格，超阈值走抽稀降级分支。
         */
        const val MAX_COLS: Int = 512
        const val MAX_ROWS: Int = 512

        /** 网格总格子数上限：65536（256×256）；与行列上限双闸，任一越过即降级。 */
        const val MAX_CELLS: Int = 65536

        /** 默认最大径向抬升上限（归一化高度场单位）：0.10。 */
        const val DEFAULT_MAX_LIFT: Double = 0.10

        /** 默认饱和高度（归一化单位）：1.0；高度 ≥ 1.0 后位移封顶到 [DEFAULT_MAX_LIFT]。 */
        const val DEFAULT_SATURATION_HEIGHT: Double = 1.0

        /** 有限差分步长（格）：取 1 格，过大抹掉细节、过小在 Double 下归零。 */
        private const val FD_STEP_CELLS: Double = 1.0

        // ── 失败原因常量：集中一处，测试与上层按同一文案回源，禁散落字符串字面量。 ──

        /** 采样坐标非有限（NaN / 无穷），无法映射到网格。 */
        const val REASON_NONFINITE_COORD: String = "经纬度非有限值（NaN/无穷），无法映射到高度场网格"

        /** 网格高程含非有限值（NaN / 无穷）。 */
        const val REASON_NONFINITE_HEIGHT: String = "网格高程含非有限值（NaN/无穷）"

        /** 网格出现负高程；core 高度场口径非负，负高度不进入采样管线。 */
        const val REASON_NEGATIVE_HEIGHT: String = "网格出现负高程：高度场口径非负，负高度不参与隆起"

        /** 各行长度不齐，无法构成规则矩形网格。 */
        const val REASON_ROW_MISMATCH: String = "网格各行长度不齐，无法构成规则矩形网格"

        /** 地理边界含非有限值。 */
        const val REASON_BOUNDS_NONFINITE: String = "地理边界含非有限值（NaN/无穷）"

        /** 地理边界退化：西≥东或北≤南。 */
        const val REASON_BOUNDS_INVALID: String = "地理边界退化：西≥东或北≤南，网格无有效覆盖范围"

        /** 峰心坐标 / 幅度非有限。 */
        const val REASON_PEAK_COORD: String = "隆起峰心坐标或幅度非有限（NaN/无穷）"

        /** 峰衰减半径 ≤ 0；半径 0 会让高斯核除零，显式拒绝而不是换默认半径。 */
        const val REASON_PEAK_RADIUS_ZERO: String = "隆起峰衰减半径必须 > 0（半径 0 高斯核退化除零）"

        /** 抬升上限 / 饱和高度参数非法。 */
        const val REASON_LIFT_PARAM_INVALID: String = "抬升上限须为有限非负、饱和高度须 > 0"

        /** 超大网格抽稀后仍为空。 */
        const val REASON_DEGRADED_EMPTY: String = "超大网格抽稀降级后网格为空，无法构成高度场"

        /**
         * 主入口：装入网格高程 + 地理边界 + 隆起峰列表 → 不可变高度场。
         *
         * @param heights 规则矩形高程表 `heights[y][x]`，y=0 最北；函数内不就地修改
         * @param west 西边界经度（度）
         * @param east 东边界经度（度）
         * @param north 北边界纬度（度）
         * @param south 南边界纬度（度）
         * @param peaks 隆起峰不可变快照列表；空列表表示纯基底网格
         * @param maxLift 最大径向抬升上限；默认 [DEFAULT_MAX_LIFT]
         * @param saturationHeight 饱和高度；默认 [DEFAULT_SATURATION_HEIGHT]
         */
        fun create(
            heights: List<List<Double>>,
            west: Double,
            east: Double,
            north: Double,
            south: Double,
            peaks: List<ReliefPeak> = emptyList(),
            maxLift: Double = DEFAULT_MAX_LIFT,
            saturationHeight: Double = DEFAULT_SATURATION_HEIGHT,
        ): FieldBuildResult {
            // ① 空网格：无行或首行无列，落 EmptyField，不造 0×0 场。
            if (heights.isEmpty() || heights.first().isEmpty()) {
                return FieldBuildResult.EmptyField
            }
            val rows = heights.size
            val cols = heights.first().size

            // ② 行长出齐不齐：不齐不是合法矩形网格，落数据不足。
            if (heights.any { it.size != cols }) {
                return FieldBuildResult.InsufficientData(REASON_ROW_MISMATCH)
            }

            // ③ 地理边界：非有限 / 退化（西≥东、北≤南）均拒绝。
            if (!west.isFinite() || !east.isFinite() || !north.isFinite() || !south.isFinite()) {
                return FieldBuildResult.InsufficientData(REASON_BOUNDS_NONFINITE)
            }
            if (west >= east || north <= south) {
                return FieldBuildResult.InsufficientData(REASON_BOUNDS_INVALID)
            }

            // ④ 高程逐格校验：非有限先于负高度判，避免 NaN 比较把负分支盖掉。
            for (row in heights) {
                for (cell in row) {
                    if (!cell.isFinite()) {
                        return FieldBuildResult.InsufficientData(REASON_NONFINITE_HEIGHT)
                    }
                    if (cell < 0.0) {
                        return FieldBuildResult.InsufficientData(REASON_NEGATIVE_HEIGHT)
                    }
                }
            }

            // ⑤ 峰参数：坐标 / 幅度非有限拒绝；半径 ≤ 0 或非有限拒绝（除零退化）。
            for (peak in peaks) {
                if (!peak.lat.isFinite() || !peak.lng.isFinite() || !peak.amplitude.isFinite()) {
                    return FieldBuildResult.InsufficientData(REASON_PEAK_COORD)
                }
                if (!peak.radiusDeg.isFinite() || peak.radiusDeg <= 0.0) {
                    return FieldBuildResult.InsufficientData(REASON_PEAK_RADIUS_ZERO)
                }
            }

            // ⑥ 位移参数：上限非负有限、饱和高度 > 0，否则换算管线无定义。
            if (!maxLift.isFinite() || maxLift < 0.0 || !saturationHeight.isFinite() ||
                saturationHeight <= 0.0
            ) {
                return FieldBuildResult.InsufficientData(REASON_LIFT_PARAM_INVALID)
            }

            // ⑦ 超大网格降级：超行列 / 总量阈值时按步长抽稀，地理边界保持不变；
            //    抽稀后仍为空才落数据不足，不静默抛异常、不砍峰列表。
            var grid = heights
            var degraded = false
            if (cols > MAX_COLS || rows > MAX_ROWS || cols * rows > MAX_CELLS) {
                degraded = true
                val stride = maxOf(
                    ceil(cols.toDouble() / MAX_COLS).toInt(),
                    ceil(rows.toDouble() / MAX_ROWS).toInt(),
                ).coerceAtLeast(1)
                grid = heights
                    .filterIndexed { rowIndex, _ -> rowIndex % stride == 0 }
                    .map { row -> row.filterIndexed { colIndex, _ -> colIndex % stride == 0 } }
                if (grid.isEmpty() || grid.first().isEmpty()) {
                    return FieldBuildResult.InsufficientData(REASON_DEGRADED_EMPTY)
                }
            }

            val field = TerrainElevationField(
                heights = grid,
                west = west,
                east = east,
                north = north,
                south = south,
                peaks = peaks,
                maxLift = maxLift,
                saturationHeight = saturationHeight,
                degraded = degraded,
            )
            return FieldBuildResult.Built(field = field, degraded = degraded)
        }
    }
}
