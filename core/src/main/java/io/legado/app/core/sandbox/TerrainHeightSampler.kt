package io.legado.app.core.sandbox

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min

/**
 * 规则网格高度采样内核（纯 JVM 纯函数，零平台依赖，无视觉产出）。
 *
 * 归属理由：给定规则矩形高度数组 + 归一化坐标，做双线性内插、按 2 的幂 LOD 抽稀、
 * 分块与每块高度极差统计，全是只吃不可变标量 / 扁平数组的纯数学；GL 缓冲、纹理、
 * 投影、光照一律归渲染层，本文件不持有 GL 类型、不读画布 / 相机 / 时钟上下文。
 *
 * 坐标约定：列 c 西→东、行 r 北→南递增；归一化 u ∈ [0,1] 西→东、v ∈ [0,1] 北→南，
 * 与 globe 包高度场口径对齐；扁平数组下标 = r * width + c。
 *
 * 边界口径（对齐写码期必读 §1.3：边界进类型，禁 `null` / 默认值兜底 / 静默降级 / 空白态）：
 *  - 网格为空 / 宽高 ≤0 / 数组长度 ≠ 宽×高 → 各结果的「网格非法」态；
 *  - 坐标 NaN / 无穷 →「坐标非法」态；
 *  - LOD 步长非 2 的幂或超 [MAX_LOD_FACTOR]、块大小 ≤0 →「参数非法」态；
 *  - 高度含 NaN / 无穷 →「数据异常」态并携带首个异常下标。
 */

/**
 * 规则网格高度快照（不可变）。为什么存在：把宽高与行优先扁平数组绑成一个不可变值，
 * 采样 / 抽稀 / 分块三条管线共用同一份快照，避免各处重复传三元组导致口径漂移。
 *
 * @param width 列数（西→东），必须 > 0
 * @param height 行数（北→南），必须 > 0
 * @param heights 行优先高度扁平数组，下标 = row * width + col；构造时复制入私有快照，
 *   读取时再返副本，调用方就地改写污染不到内部
 */
class TerrainGrid(
    val width: Int,
    val height: Int,
    heights: FloatArray,
) {
    private val snapshot: FloatArray = heights.copyOf()

    /** 高度快照副本；每次读取返回新副本，外部改写不影响内部。 */
    val heights: FloatArray get() = snapshot.copyOf()

    /** 扁平数组长度；与 width × height 的一致性由采样管线统一校验。 */
    val size: Int get() = snapshot.size
}

/**
 * 双线性采样结果（恒非 null，四态之外不抛异常、不返 `null`）。
 */
sealed interface SampleResult {

    /**
     * 采样成功。
     * @param height 内插后的高度（同网格单位）
     * @param clamped 原坐标是否越出 [0,1] 并被钳到边缘格；内点为 false，边缘钳位为 true
     */
    data class Ok(val height: Double, val clamped: Boolean) : SampleResult

    /** 网格非法：为空 / 宽高 ≤0 / 数组长度 ≠ 宽×高；reason 为可读原因。 */
    data class InvalidGrid(val reason: String) : SampleResult

    /** 坐标非法：u / v 为 NaN 或无穷，无法映射到网格。 */
    data class InvalidCoord(val reason: String) : SampleResult

    /** 数据异常：高度含非有限值，index 为首个异常下标。 */
    data class DataAnomaly(val index: Int, val reason: String) : SampleResult
}

/**
 * LOD 抽稀结果（恒非 null）。为什么独立于采样结果：抽稀除网格 / 数据边界外，还有
 * 「步长参数非法」与「抽稀后过小」两条采样管线不存在的分支，混在一个 sealed 里会
 * 让上层无法按类型区分参数错与数据错。
 */
sealed interface LodResult {

    /**
     * 抽稀成功。
     * @param grid 抽稀后的不可变网格快照
     * @param factor 实际使用的抽稀步长（2 的幂）
     */
    data class Ok(val grid: TerrainGrid, val factor: Int) : LodResult

    /** 网格非法：口径同 [SampleResult.InvalidGrid]。 */
    data class InvalidGrid(val reason: String) : LodResult

    /** 参数非法：步长非 2 的幂、≤1 或超上限。 */
    data class InvalidParam(val reason: String) : LodResult

    /** 抽稀后宽或高不足 2，无法构成新网格；拒绝而不是造出单行 / 单列退化场。 */
    data class RejectedTooSmall(val reason: String) : LodResult

    /** 数据异常：高度含非有限值，index 为首个异常下标。 */
    data class DataAnomaly(val index: Int, val reason: String) : LodResult
}

/**
 * 单块统计快照。为什么存在：供后续视锥 / 高度剔除按块跳过不可见区域，块内只留
 * 极差与格子数，不保留原始高度，控制剔除索引体积。
 *
 * @param col 块列索引（西→东，从 0 起）
 * @param row 块行索引（北→南，从 0 起）
 * @param minHeight 块内最低高度
 * @param maxHeight 块内最高高度
 * @param range 高度极差（max - min），剔除判据直接用它
 * @param cellCount 块内实际格子数（边缘块可能不满一块）
 */
data class Tile(
    val col: Int,
    val row: Int,
    val minHeight: Double,
    val maxHeight: Double,
    val range: Double,
    val cellCount: Int,
)

/**
 * 分块索引结果（恒非 null）。
 */
sealed interface TilingResult {

    /**
     * 分块成功。
     * @param blocks 块快照列表，行优先排列（先北后南、先西后东）
     * @param blockCols 块列数
     * @param blockRows 块行数
     */
    data class Ok(
        val blocks: List<Tile>,
        val blockCols: Int,
        val blockRows: Int,
    ) : TilingResult

    /** 网格非法：口径同 [SampleResult.InvalidGrid]。 */
    data class InvalidGrid(val reason: String) : TilingResult

    /** 参数非法：块大小 ≤0。 */
    data class InvalidParam(val reason: String) : TilingResult

    /** 数据异常：高度含非有限值，index 为首个异常下标。 */
    data class DataAnomaly(val index: Int, val reason: String) : TilingResult
}

/**
 * 采样 / 抽稀 / 分块三条纯函数管线的统一入口。为什么做成无状态 object：管线不持有
 * 缓存、不读时钟、不依赖平台类型，同一输入永远得到同一结论；无实例也避免上层误判
 * 成有状态服务而重复构造。
 */
object TerrainHeightSampler {

    /**
     * 双线性采样。坐标归一化到 [0,1]，四邻按距离分配权重；越界坐标钳到边缘格并在
     * [SampleResult.Ok.clamped] 显式标记，不把外点静默当内点。
     *
     * @param grid 规则网格快照
     * @param u 东向归一化坐标（西=0，东=1）
     * @param v 南向归一化坐标（北=0，南=1）
     */
    fun sample(grid: TerrainGrid, u: Double, v: Double): SampleResult {
        when (val check = validateGrid(grid)) {
            is GridCheck.InvalidGrid -> return SampleResult.InvalidGrid(check.reason)
            is GridCheck.DataAnomaly ->
                return SampleResult.DataAnomaly(check.index, check.reason)
            GridCheck.Valid -> Unit
        }
        if (!u.isFinite() || !v.isFinite()) {
            return SampleResult.InvalidCoord(REASON_COORD_NONFINITE)
        }

        val clamped = u < 0.0 || u > 1.0 || v < 0.0 || v > 1.0
        val cu = u.coerceIn(0.0, 1.0)
        val cv = v.coerceIn(0.0, 1.0)

        val width = grid.width
        val height = grid.height
        val heights = grid.heights

        val x = cu * (width - 1)
        val y = cv * (height - 1)
        val x0 = floor(x).toInt().coerceIn(0, width - 1)
        val x1 = min(x0 + 1, width - 1)
        val y0 = floor(y).toInt().coerceIn(0, height - 1)
        val y1 = min(y0 + 1, height - 1)
        val tx = (x - x0).coerceIn(0.0, 1.0)
        val ty = (y - y0).coerceIn(0.0, 1.0)

        val h00 = heights[y0 * width + x0].toDouble()
        val h01 = heights[y0 * width + x1].toDouble()
        val h10 = heights[y1 * width + x0].toDouble()
        val h11 = heights[y1 * width + x1].toDouble()

        val top = h00 + (h01 - h00) * tx
        val bottom = h10 + (h11 - h10) * tx
        val heightAt = top + (bottom - top) * ty
        return SampleResult.Ok(height = heightAt, clamped = clamped)
    }

    /**
     * LOD 抽稀：按 2 的幂步长把相邻 2×2（或更大方阵）格子取平均压成一格；步长 2/4/8
     * 为常用档，上限 [MAX_LOD_FACTOR]。抽稀后宽或高不足 2 时拒绝，不造退化场。
     *
     * @param grid 规则网格快照
     * @param factor 抽稀步长，必须是 >1 的 2 的幂且 ≤ [MAX_LOD_FACTOR]
     */
    fun downsample(grid: TerrainGrid, factor: Int): LodResult {
        when (val check = validateGrid(grid)) {
            is GridCheck.InvalidGrid -> return LodResult.InvalidGrid(check.reason)
            is GridCheck.DataAnomaly ->
                return LodResult.DataAnomaly(check.index, check.reason)
            GridCheck.Valid -> Unit
        }
        if (factor <= 1 || factor > MAX_LOD_FACTOR || !isPowerOfTwo(factor)) {
            return LodResult.InvalidParam(REASON_LOD_PARAM)
        }

        val outWidth = ceil(grid.width.toDouble() / factor).toInt()
        val outHeight = ceil(grid.height.toDouble() / factor).toInt()
        if (outWidth < 2 || outHeight < 2) {
            return LodResult.RejectedTooSmall(REASON_LOD_TOO_SMALL)
        }

        val heights = grid.heights
        val next = FloatArray(outWidth * outHeight)
        for (by in 0 until outHeight) {
            val r0 = by * factor
            val r1 = min(r0 + factor, grid.height)
            for (bx in 0 until outWidth) {
                val c0 = bx * factor
                val c1 = min(c0 + factor, grid.width)
                var sum = 0.0
                var count = 0
                for (r in r0 until r1) {
                    val rowBase = r * grid.width
                    for (c in c0 until c1) {
                        sum += heights[rowBase + c].toDouble()
                        count += 1
                    }
                }
                next[by * outWidth + bx] = (sum / count).toFloat()
            }
        }
        return LodResult.Ok(
            grid = TerrainGrid(outWidth, outHeight, next),
            factor = factor,
        )
    }

    /**
     * 分块索引：按固定块边长把网格切成行列块，逐块统计高度极差供后续剔除。
     * 边缘块不满一块时按实际格子数统计，不补零高程。
     *
     * @param grid 规则网格快照
     * @param blockSize 块边长（格），必须 > 0；默认 [DEFAULT_BLOCK_SIZE]
     */
    fun tile(grid: TerrainGrid, blockSize: Int = DEFAULT_BLOCK_SIZE): TilingResult {
        when (val check = validateGrid(grid)) {
            is GridCheck.InvalidGrid -> return TilingResult.InvalidGrid(check.reason)
            is GridCheck.DataAnomaly ->
                return TilingResult.DataAnomaly(check.index, check.reason)
            GridCheck.Valid -> Unit
        }
        if (blockSize <= 0) {
            return TilingResult.InvalidParam(REASON_BLOCK_PARAM)
        }

        val blockCols = ceil(grid.width.toDouble() / blockSize).toInt()
        val blockRows = ceil(grid.height.toDouble() / blockSize).toInt()
        val heights = grid.heights
        val blocks = ArrayList<Tile>(blockCols * blockRows)

        for (by in 0 until blockRows) {
            val r0 = by * blockSize
            val r1 = min(r0 + blockSize, grid.height)
            for (bx in 0 until blockCols) {
                val c0 = bx * blockSize
                val c1 = min(c0 + blockSize, grid.width)
                var minH = Double.POSITIVE_INFINITY
                var maxH = Double.NEGATIVE_INFINITY
                var count = 0
                for (r in r0 until r1) {
                    val rowBase = r * grid.width
                    for (c in c0 until c1) {
                        val h = heights[rowBase + c].toDouble()
                        if (h < minH) minH = h
                        if (h > maxH) maxH = h
                        count += 1
                    }
                }
                blocks.add(
                    Tile(
                        col = bx,
                        row = by,
                        minHeight = minH,
                        maxHeight = maxH,
                        range = maxH - minH,
                        cellCount = count,
                    ),
                )
            }
        }
        return TilingResult.Ok(blocks = blocks, blockCols = blockCols, blockRows = blockRows)
    }

    /** 校验网格：宽高 / 长度 / 非有限高度三道闸，顺序固定（结构错先于数据错）。 */
    private fun validateGrid(grid: TerrainGrid): GridCheck {
        if (grid.width <= 0 || grid.height <= 0) {
            return GridCheck.InvalidGrid(REASON_GRID_DIM)
        }
        if (grid.heights.isEmpty()) {
            return GridCheck.InvalidGrid(REASON_GRID_EMPTY)
        }
        if (grid.heights.size != grid.width * grid.height) {
            return GridCheck.InvalidGrid(REASON_GRID_LENGTH)
        }
        for (i in grid.heights.indices) {
            if (!grid.heights[i].isFinite()) {
                return GridCheck.DataAnomaly(i, REASON_HEIGHT_NONFINITE)
            }
        }
        return GridCheck.Valid
    }

    /** 判断正整数是否为 2 的幂；负 / 0 直接判否，不依赖位运算补码边界。 */
    private fun isPowerOfTwo(value: Int): Boolean =
        value > 0 && value and (value - 1) == 0

    // ── 集中常量：LOD 上限、默认块边长与失败原因文案，测试与上层按同一文案回源，禁散落字面量。 ──

    /** LOD 步长上限：64。为什么 64：再粗的抽稀一步就把细节抹平到不可用，属数据源职责，core 不默认吞下。 */
    const val MAX_LOD_FACTOR: Int = 64

    /** 默认块边长：16 格。为什么 16：剔除索引粒度与单块开销的折中；上层可按场景覆盖。 */
    const val DEFAULT_BLOCK_SIZE: Int = 16

    /** 网格为空：高度数组长度 0，无高程可采。 */
    const val REASON_GRID_EMPTY: String = "网格为空：高度数组长度为 0，无高程可采"

    /** 网格宽高 ≤0：不构成规则矩形。 */
    const val REASON_GRID_DIM: String = "网格宽高必须 > 0"

    /** 数组长度与宽×高不符：不构成规则网格。 */
    const val REASON_GRID_LENGTH: String = "高度数组长度与 宽×高 不符，不构成规则网格"

    /** 采样坐标非有限（NaN / 无穷）。 */
    const val REASON_COORD_NONFINITE: String = "采样坐标为 NaN/无穷，无法映射到网格"

    /** 网格高度含非有限值（NaN / 无穷）。 */
    const val REASON_HEIGHT_NONFINITE: String = "网格高度含非有限值（NaN/无穷）"

    /** LOD 步长非法：非 2 的幂、≤1 或超上限。 */
    const val REASON_LOD_PARAM: String = "LOD 步长必须为 >1 的 2 的幂且 ≤ 64"

    /** 抽稀后宽或高不足 2。 */
    const val REASON_LOD_TOO_SMALL: String = "降采样后宽或高不足 2，无法构成新网格"

    /** 块边长 ≤0。 */
    const val REASON_BLOCK_PARAM: String = "块大小必须 > 0"
}

/** 网格校验内部分型；为什么私有：结构 / 数据边界只在三条管线入口之间复用，对外仍暴露各自 sealed。 */
private sealed interface GridCheck {
    object Valid : GridCheck
    data class InvalidGrid(val reason: String) : GridCheck
    data class DataAnomaly(val index: Int, val reason: String) : GridCheck
}
