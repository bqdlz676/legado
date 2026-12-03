package io.legado.app.core.globe

import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tan

/**
 * 地形高程晕渲内核（纯 JVM 纯函数，零平台依赖，只出数值，不绘图、不上屏、不引图形库）。
 *
 * 归属理由：由规则矩形高程点阵算「每格受光明暗系数 + 等高线采样位」全是纯数学——中心差分
 * 求梯度、坡度 / 坡向、固定方位光源受光、山脊增强 / 山谷压暗、等高距分级与超密抽稀（保留
 * 极值点）；画布取色、位图缓存、纹理上传、墨色叠印归视觉层另单。
 *
 * 坐标约定（对齐 [TerrainElevationField] / [GlobeProjection]）：列 x 西→东、行 y 北→南
 * 递增，`heights[y][x]`（y=0 最北行）；梯度 (gx, gy) 为东向 / 南向变化率，法线 = (-gx,-gy,1)。
 *
 * 与两件只读参考件的分工：[TerritoryLayerContract]（W106 势力疆界）管多边形形状、邻接与
 * 四色套色索引，本件不判势力归属、不套色；[PaperNoiseTexture]（W120 纸面噪声，core.render）
 * 管纤维 / 颗粒噪声通道，本件不生成纹理、不叠颗粒。一句话：W106 画疆界，W120 铺纸面颗粒，
 * 本件只算地形晕渲明暗与等高线位。
 *
 * 边界口径：空阵 / 行列不齐 / 非有限值 / 方位角越界 / 等高距 ≤0 / 坡度上限越界 / 强度越界 →
 * [HillshadeResult.InsufficientData]；单行单列退化网格落 [HillshadeResult.Degraded]；等高线
 * 超密度抽稀、极值点强制保留，落 [HillshadeResult.Smoothed]。禁 `null` 兜底、禁静默降级。
 * 确定性：无随机数、无时钟、无外部状态，同输入两次逐位相同。
 */
object TerrainHillshade {

    // ─────────────────────────── 常量（阈值 / 系数集中一处，调参只动本块） ───────────────────────────

    /** 默认光源方位角（度，顺时针自正北起算）：315° 即西北上光，古地图晕渲常用侧上方位。 */
    const val TerrainHillshade.DEFAULT_LIGHT_AZIMUTH_DEG: Double = 315.0

    /** 默认光源高度角（度，自地平线向上仰角）：45° 中侧光，坡向反差与平地亮度折中。 */
    const val TerrainHillshade.DEFAULT_LIGHT_ALTITUDE_DEG: Double = 45.0

    /** 默认等高距（与高程同单位）：相邻两条等高线的高差；≤0 拒入，不按 1 兜底。 */
    const val TerrainHillshade.DEFAULT_CONTOUR_INTERVAL: Double = 10.0

    /** 默认坡度上限（弧度）：π/4（45°）；超过此坡度的梯度按上限饱和，避免陡崖受光翻转。 */
    const val TerrainHillshade.DEFAULT_SLOPE_CAP_RAD: Double = Math.PI / 4.0

    /** 默认晕渲强度：明暗系数随受光起伏的放大倍率；0 即全平，1 为满反差。 */
    const val TerrainHillshade.DEFAULT_INTENSITY: Double = 0.6

    /** 默认等高线采样位密度上限（格）：超过后按步长抽稀，极值点不抽；渲染预算归 W54 另单。 */
    const val TerrainHillshade.DEFAULT_MAX_CONTOUR_SAMPLES: Int = 4096

    /** 山脊增强权重：局部峰点在受光系数上额外提亮的量（系数增量，闭区间内夹回）。 */
    private const val RIDGE_BOOST: Double = 0.12

    /** 山谷压暗权重：局部谷点在受光系数上额外压暗的量（系数减量，闭区间内夹回）。 */
    private const val VALLEY_DEEPEN: Double = 0.12

    /** 平地基础系数：无坡度、无起伏时的中灰底色；与受光项相乘前的基准。 */
    private const val BASE_COEFFICIENT: Double = 0.5

    /** 合法方位角上界（不含）：顺时针 360° 一圈；360 与 0 同义但入口按越界拒入，不静默归一。 */
    private const val AZIMUTH_MAX_DEG: Double = 360.0

    /** 合法高度角上界（含）：90° 即正顶光；>90° 光线在地平线下，语义不成立。 */
    private const val ALTITUDE_MAX_DEG: Double = 90.0

    /** 坡度上限下界（不含）：0 弧度无坡度可饱和，拒入而不是按最小角兜底。 */
    private const val SLOPE_CAP_MIN_RAD: Double = 0.0

    // ── 出口文案常量：Degraded / Smoothed 的 reason 字符串集中一处；拒入原因走枚举，不另立字符串。 ──

    /** 退化网格：单行 / 单列，梯度沿缺失轴无法中心差分，按单侧 / 平地口径出系数。 */
    private const val REASON_DEGENERATE_GRID: String = "单行 / 单列退化网格：梯度沿缺失轴按平地口径收口"

    /** 抽稀原因：等高线采样位超密度上限，已按步长抽稀，极值点全部保留。 */
    private const val REASON_THINNED: String = "等高线采样位超密度上限，已按步长抽稀并保留极值点"

    /**
     * 主入口：规则矩形高程表 + 光源 / 等高距配置 → 四态结果之一。
     * 输入列表不可变，函数内不就地修改；同输入两次调用逐位相同。
     *
     * @param heights 规则矩形高程表 `heights[y][x]`，y=0 最北行；函数内不就地修改
     * @param config 光源方位 / 高度、等高距、坡度上限、强度、抽稀上限；默认 [HillshadeConfig.Default]
     */
    fun shade(
        heights: List<List<Double>>,
        config: HillshadeConfig = HillshadeConfig.Default,
    ): HillshadeResult {
        // ① 空网格：无行或首行无列，显式不足分支，不产空系数表兜底。
        if (heights.isEmpty() || heights.first().isEmpty()) {
            return HillshadeResult.InsufficientData(HillshadeInsufficientReason.NO_ELEVATION)
        }
        val rows = heights.size
        val cols = heights.first().size

        // ② 行长出齐不齐：不齐不是合法矩形网格，落数据不足。
        if (heights.any { it.size != cols }) {
            return HillshadeResult.InsufficientData(HillshadeInsufficientReason.ROW_MISMATCH)
        }

        // ③ 高程逐格校验：非有限先于一切几何计算，避免 NaN 比较把后续分支盖掉。
        for (row in heights) {
            for (cell in row) {
                if (!cell.isFinite()) {
                    return HillshadeResult.InsufficientData(HillshadeInsufficientReason.NON_FINITE_ELEVATION)
                }
            }
        }

        // ④ 配置合法性：方位角 / 高度角 / 等高距 / 坡度上限 / 强度逐项闸口，任一非法整体拒入。
        if (!config.lightAzimuthDeg.isFinite() ||
            config.lightAzimuthDeg < 0.0 || config.lightAzimuthDeg >= AZIMUTH_MAX_DEG
        ) {
            return HillshadeResult.InsufficientData(HillshadeInsufficientReason.AZIMUTH_OUT_OF_RANGE)
        }
        if (!config.lightAltitudeDeg.isFinite() ||
            config.lightAltitudeDeg <= 0.0 || config.lightAltitudeDeg > ALTITUDE_MAX_DEG
        ) {
            return HillshadeResult.InsufficientData(HillshadeInsufficientReason.ALTITUDE_OUT_OF_RANGE)
        }
        if (!config.contourInterval.isFinite() || config.contourInterval <= 0.0) {
            return HillshadeResult.InsufficientData(HillshadeInsufficientReason.CONTOUR_INTERVAL_INVALID)
        }
        if (!config.slopeCapRad.isFinite() ||
            config.slopeCapRad <= SLOPE_CAP_MIN_RAD || config.slopeCapRad > Math.PI / 2.0
        ) {
            return HillshadeResult.InsufficientData(HillshadeInsufficientReason.SLOPE_CAP_OUT_OF_RANGE)
        }
        if (!config.intensity.isFinite() || config.intensity < 0.0 || config.intensity > 1.0) {
            return HillshadeResult.InsufficientData(HillshadeInsufficientReason.INTENSITY_OUT_OF_RANGE)
        }

        // ⑤ 退化网格：单行 / 单列沿缺失轴无邻格做中心差分；系数按平地口径出，不抛异常。
        val degenerate = rows == 1 || cols == 1
        val cells = computeCells(heights, rows, cols, config)
        val contours = computeContours(heights, rows, cols, config)

        if (degenerate) {
            return HillshadeResult.Degraded(
                cells = cells,
                contours = contours,
                reason = REASON_DEGENERATE_GRID,
            )
        }

        // ⑥ 等高线抽稀：超密度上限按步长抽，局部峰 / 谷极值点强制保留，不进抽稀集。
        val extremumKeys = collectExtrema(heights, rows, cols)
        val thinned = thinContours(contours, extremumKeys, config.maxContourSamples)
        val dropped = contours.size - thinned.size

        return if (dropped > 0) {
            HillshadeResult.Smoothed(
                cells = cells,
                contours = thinned,
                dropped = dropped,
                reason = REASON_THINNED,
            )
        } else {
            HillshadeResult.Shaded(cells = cells, contours = thinned)
        }
    }

    // ─────────────────────────── 梯度 / 受光 ───────────────────────────

    /** 逐格算明暗系数：差分梯度 → 坡度 / 坡向 → 上限饱和 → 光源点积受光 → 脊提谷压 → 夹回 [0,1]。 */
    private fun computeCells(
        heights: List<List<Double>>,
        rows: Int,
        cols: Int,
        config: HillshadeConfig,
    ): List<List<ShadeCell>> {
        val azRad = Math.toRadians(config.lightAzimuthDeg)
        val altRad = Math.toRadians(config.lightAltitudeDeg)
        // 光源单位向量：水平分量按方位角拆东向 / 北向，上向分量为高度角正弦；
        // 局部帧 y 轴向南，北向分量取负号。
        val lightEast = sin(azRad) * cos(altRad)
        val lightNorth = cos(azRad) * cos(altRad)
        val lightUp = sin(altRad)
        val capTan = tan(config.slopeCapRad)

        return List(rows) { y ->
            List(cols) { x ->
                val (gx, gy) = gradientAt(heights, rows, cols, x, y)
                // 坡度上限饱和：梯度模长超过 tan(cap) 即按比例缩到上限，陡崖受光不再翻转。
                val gradMag = hypot(gx, gy)
                val scale = if (gradMag > capTan && gradMag > 0.0) capTan / gradMag else 1.0
                val gxC = gx * scale
                val gyC = gy * scale

                val slopeRad = atan2(hypot(gxC, gyC), 1.0)
                // 坡向：法线在水平面的朝向，方位角制 [0, 2π)，0 为正北、顺时针递增。
                val aspectRad = normalizeAngle(atan2(gxC, -gyC))

                val normalLen = hypot(hypot(gxC, gyC), 1.0)
                val nx = -gxC / normalLen
                val ny = -gyC / normalLen
                val nz = 1.0 / normalLen
                val dot = nx * lightEast + ny * (-lightNorth) + nz * lightUp
                val illumination = dot.coerceIn(0.0, 1.0)

                var coefficient = BASE_COEFFICIENT + 0.5 * config.intensity * (illumination - 0.5)
                val relief = reliefKind(heights, rows, cols, x, y)
                coefficient += when (relief) {
                    ReliefKind.RIDGE -> RIDGE_BOOST
                    ReliefKind.VALLEY -> -VALLEY_DEEPEN
                    ReliefKind.PLAIN -> 0.0
                }
                ShadeCell(
                    row = y,
                    col = x,
                    coefficient = coefficient.coerceIn(0.0, 1.0),
                    slopeRad = slopeRad,
                    aspectRad = aspectRad,
                )
            }
        }
    }

    /** 中心差分估算 (东向 gx, 南向 gy)；边界格单侧前 / 后向差分，不在域外补零高程。 */
    private fun gradientAt(
        heights: List<List<Double>>,
        rows: Int,
        cols: Int,
        x: Int,
        y: Int,
    ): Pair<Double, Double> {
        val gx = when {
            cols == 1 -> 0.0
            x == 0 -> heights[y][1] - heights[y][0]
            x == cols - 1 -> heights[y][cols - 1] - heights[y][cols - 2]
            else -> (heights[y][x + 1] - heights[y][x - 1]) / 2.0
        }
        val gy = when {
            rows == 1 -> 0.0
            y == 0 -> heights[1][x] - heights[0][x]
            y == rows - 1 -> heights[rows - 1][x] - heights[rows - 2][x]
            else -> (heights[y + 1][x] - heights[y - 1][x]) / 2.0
        }
        return gx to gy
    }

    /** 坡向角归一到 [0, 2π)；atan2 原值 ∈ (-π, π]，负角补一圈。 */
    private fun normalizeAngle(rad: Double): Double {
        val twoPi = 2.0 * Math.PI
        var a = rad % twoPi
        if (a < 0.0) a += twoPi
        return a
    }

    // ─────────────────────────── 山脊 / 山谷判别 ───────────────────────────

    /** 局部地形类别：RIDGE 局部峰、VALLEY 局部谷、PLAIN 邻格持平或既非峰也非谷。 */
    private enum class ReliefKind { RIDGE, VALLEY, PLAIN }

    /** 四邻格比较：高于全部邻格为脊，低于全部邻格为谷；边界格只比现存邻格，持平归 PLAIN。 */
    private fun reliefKind(
        heights: List<List<Double>>,
        rows: Int,
        cols: Int,
        x: Int,
        y: Int,
    ): ReliefKind {
        val here = heights[y][x]
        val neighbors = neighborValues(heights, rows, cols, x, y)
        if (neighbors.isEmpty()) return ReliefKind.PLAIN
        return when {
            neighbors.all { here > it } -> ReliefKind.RIDGE
            neighbors.all { here < it } -> ReliefKind.VALLEY
            else -> ReliefKind.PLAIN
        }
    }

    /** 取四邻格高程（越界邻格不补零，直接不入列）；供脊谷判别与极值点收集复用。 */
    private fun neighborValues(
        heights: List<List<Double>>,
        rows: Int,
        cols: Int,
        x: Int,
        y: Int,
    ): List<Double> {
        val out = mutableListOf<Double>()
        if (x > 0) out += heights[y][x - 1]
        if (x < cols - 1) out += heights[y][x + 1]
        if (y > 0) out += heights[y - 1][x]
        if (y < rows - 1) out += heights[y + 1][x]
        return out
    }

    /** 极值格键集（"row,col"）：抽稀时强制保留，脊 / 谷判别口径与系数增强一致。 */
    private fun collectExtrema(
        heights: List<List<Double>>,
        rows: Int,
        cols: Int,
    ): Set<String> {
        val keys = mutableSetOf<String>()
        for (y in 0 until rows) {
            for (x in 0 until cols) {
                if (reliefKind(heights, rows, cols, x, y) != ReliefKind.PLAIN) {
                    keys += "$y,$x"
                }
            }
        }
        return keys
    }

    // ─────────────────────────── 等高线分级与抽稀 ───────────────────────────

    /** 等高线扫描：邻边比较等高级别（floor(h/等高距)），跨越即记采样位；同格双边重复只记一次。 */
    private fun computeContours(
        heights: List<List<Double>>,
        rows: Int,
        cols: Int,
        config: HillshadeConfig,
    ): List<ContourSample> {
        val byKey = LinkedHashMap<String, ContourSample>()
        val interval = config.contourInterval

        fun crossing(low: Double, high: Double, row: Int, col: Int) {
            if (high == low) return
            val levelLow = Math.floor(low / interval)
            val levelHigh = Math.floor(high / interval)
            if (levelLow == levelHigh) return
            val level = (minOf(levelLow, levelHigh) + 1.0) * interval
            val key = "$row,$col"
            byKey.putIfAbsent(key, ContourSample(row = row, col = col, level = level))
        }

        for (y in 0 until rows) {
            for (x in 0 until cols) {
                if (x < cols - 1) crossing(heights[y][x], heights[y][x + 1], y, x)
                if (y < rows - 1) crossing(heights[y][x], heights[y + 1][x], y, x)
            }
        }
        return byKey.values.toList()
    }

    /** 超密度抽稀：按 `ceil(size/上限)` 步长隔位保留；极值格不论步长强制保留，避免峰谷断线。 */
    private fun thinContours(
        contours: List<ContourSample>,
        extremumKeys: Set<String>,
        maxSamples: Int,
    ): List<ContourSample> {
        if (contours.size <= maxSamples) return contours
        val stride = ceil(contours.size.toDouble() / maxSamples).toInt().coerceAtLeast(1)
        val kept = mutableListOf<ContourSample>()
        contours.forEachIndexed { index, sample ->
            val isExtremum = extremumKeys.contains("${sample.row},${sample.col}")
            if (index % stride == 0 || isExtremum) kept += sample
        }
        return kept
    }
}

// ─────────────────────────── 输入 / 输出数据 ───────────────────────────

/**
 * 单格晕渲快照（不可变）。
 * @param coefficient 明暗系数 [0,1]：1 受光面最亮，0 背光 / 深谷最暗
 * @param slopeRad 坡度角（弧度，平地 0），已按坡度上限饱和
 * @param aspectRad 坡向角（弧度，[0,2π)，0 正北、顺时针），供朝向判别取用
 */
data class ShadeCell(
    val row: Int,
    val col: Int,
    val coefficient: Double,
    val slopeRad: Double,
    val aspectRad: Double,
)

/**
 * 等高线采样位（不可变）。
 * @param row 采样格行下标；@param col 采样格列下标
 * @param level 跨到的等高线标高（高程同单位）；相邻标高差即配置等高距
 */
data class ContourSample(
    val row: Int,
    val col: Int,
    val level: Double,
)

/** 拒入原因枚举：数据 / 配置不足，未产出有效系数表，reason 说明拒入分支。 */
enum class HillshadeInsufficientReason {
    /** 高程阵为空：无行或首行无列。 */
    NO_ELEVATION,

    /** 各行长度不齐，无法构成规则矩形网格。 */
    ROW_MISMATCH,

    /** 高程含 NaN / ±Infinity，梯度与受光链无定义。 */
    NON_FINITE_ELEVATION,

    /** 光源方位角不在 [0,360) 度。 */
    AZIMUTH_OUT_OF_RANGE,

    /** 光源高度角不在 (0,90] 度。 */
    ALTITUDE_OUT_OF_RANGE,

    /** 等高距 ≤ 0 或非有限，分级间距无定义。 */
    CONTOUR_INTERVAL_INVALID,

    /** 坡度上限不在 (0, π/2] 弧度。 */
    SLOPE_CAP_OUT_OF_RANGE,

    /** 晕渲强度不在 [0,1]。 */
    INTENSITY_OUT_OF_RANGE,
}

/** 晕渲结果（sealed 四态；恒非 null，四态之外不抛异常、不返 `null`）。 */
sealed interface HillshadeResult {

    /** 正常成晕渲：无退化、未抽稀；[cells] 系数 / 坡度 / 坡向齐备，[contours] 未抽稀。 */
    data class Shaded(
        val cells: List<List<ShadeCell>>,
        val contours: List<ContourSample>,
    ) : HillshadeResult

    /** 抽稀分支：超密度上限按步长抽稀、极值点强制保留；[dropped] 为抽掉位数，系数表完整。 */
    data class Smoothed(
        val cells: List<List<ShadeCell>>,
        val contours: List<ContourSample>,
        val dropped: Int,
        val reason: String,
    ) : HillshadeResult

    /** 退化出口：单行 / 单列无法中心差分，系数按平地 / 单侧口径收口；上层不得按完整坡向消费。 */
    data class Degraded(
        val cells: List<List<ShadeCell>>,
        val contours: List<ContourSample>,
        val reason: String,
    ) : HillshadeResult

    /** 数据 / 配置不足：未产出有效系数表，[reason] 说明拒入分支。 */
    data class InsufficientData(val reason: HillshadeInsufficientReason) : HillshadeResult
}

/**
 * 光源 / 等高线 / 饱和参数集中配置；阈值系数钉在这一处，调参只动本类，函数体不散落魔法数。
 */
data class HillshadeConfig(
    /** 光源方位角（度，顺时针自正北）；须 ∈ [0,360)，默认 [TerrainHillshade.DEFAULT_LIGHT_AZIMUTH_DEG]。 */
    val lightAzimuthDeg: Double = TerrainHillshade.DEFAULT_LIGHT_AZIMUTH_DEG,
    /** 光源高度角（度，自地平线向上）；须 ∈ (0,90]，默认 [TerrainHillshade.DEFAULT_LIGHT_ALTITUDE_DEG]。 */
    val lightAltitudeDeg: Double = TerrainHillshade.DEFAULT_LIGHT_ALTITUDE_DEG,
    /** 等高距（高程同单位）；须 > 0，默认 [TerrainHillshade.DEFAULT_CONTOUR_INTERVAL]。 */
    val contourInterval: Double = TerrainHillshade.DEFAULT_CONTOUR_INTERVAL,
    /** 坡度上限（弧度）；须 ∈ (0, π/2]，默认 [TerrainHillshade.DEFAULT_SLOPE_CAP_RAD]。 */
    val slopeCapRad: Double = TerrainHillshade.DEFAULT_SLOPE_CAP_RAD,
    /** 晕渲强度倍率；须 ∈ [0,1]，默认 [TerrainHillshade.DEFAULT_INTENSITY]。 */
    val intensity: Double = TerrainHillshade.DEFAULT_INTENSITY,
    /** 等高线采样位密度上限；超过即抽稀，默认 [TerrainHillshade.DEFAULT_MAX_CONTOUR_SAMPLES]。 */
    val maxContourSamples: Int = TerrainHillshade.DEFAULT_MAX_CONTOUR_SAMPLES,
) {
    companion object {
        /** 默认配置实例；单测可调参拷贝（copy）后传入。 */
        val Default: HillshadeConfig = HillshadeConfig()
    }
}
