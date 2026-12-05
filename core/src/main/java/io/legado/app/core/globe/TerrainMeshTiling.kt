package io.legado.app.core.globe

import kotlin.math.ceil
import kotlin.math.sqrt

/**
 * 高度场 → 三角网格索引切片（纯 JVM 纯函数，零平台依赖，无视觉产出）。
 *
 * 归属理由：格点编号、四边形切两三角、绕序统一、行列窗口裁剪子集、共享顶点去重压表，
 * 都是只吃不可变标量 / 列表的纯几何；球面投影、法线光照、材质配色、GL 缓冲上传一律归
 * 渲染层，本文件不持有 GL 类型、不读相机 / 画布上下文。
 *
 * 只读消费 W28 高度场：[TerrainElevationField.sampleGrid] 取格点总高度、
 * [TerrainElevationField.reliefDisplacement] 取径向抬顶位移；口径照用，一行不改。
 *
 * 坐标约定（逐字对齐 [TerrainElevationField]）：列 c 西→东、行 r 北→南递增；
 * 平面归一化 x = c/(cols-1) 东向、y = r/(rows-1) 南向；z 分量为径向抬顶位移。
 * 球面展开 / 经纬度反投影归渲染层，本层只给单位平面上的网格几何。
 *
 * 边界口径（对齐写码期必读 §1.3：边界进类型，禁 `null` / 默认值兜底 / 静默降级）：
 *  - 空网格（无行 / 无列）→ [TerrainMeshResult.EmptyField]；
 *  - 行列 <2 无法成格、非有限高度、位移口径拒绝、顶点编号溢出、窗口夹取后为空、上限非法
 *    → [TerrainMeshResult.InsufficientData]；
 *  - 窗口未覆盖全场 → [TerrainMeshResult.Clipped]（子集快照 + 可读原因）；
 *  - 其余 → [TerrainMeshResult.MeshBuilt]。全程不抛异常穿透、不返 `null`、不静默补顶点。
 */

/**
 * 行列裁剪窗口（半开区间）。
 *
 * @param rowStart 首行（含，北向起）
 * @param rowEndExclusive 末行（不含，南向止）
 * @param colStart 首列（含，西向起）
 * @param colEndExclusive 末列（不含，东向止）
 */
data class MeshWindow(
    val rowStart: Int,
    val rowEndExclusive: Int,
    val colStart: Int,
    val colEndExclusive: Int,
)

/**
 * 三角网格构建统一结果（恒非 null，四态之外不抛异常、不返 `null`）。
 */
sealed interface TerrainMeshResult {

    /**
     * 网格构建成功。
     *
     * @param vertices 局部连续编号顶点（已去重：共享角点只入表一次；未被引用的边界点不落表）
     * @param indices 三角形索引展平序列，每 3 个 int 构成一个三角形；绕序全场统一
     * @param degraded true = 网格超顶点上限已抽稀，或源高度场本身经 W28 抽稀降级；
     *   false 表示原样装入全场网格
     */
    data class MeshBuilt(
        val vertices: List<GlobeVec3>,
        val indices: List<Int>,
        val degraded: Boolean,
    ) : TerrainMeshResult

    /**
     * 窗口裁剪子集：只产出可见行列范围内的三角索引；[partial] 为该子集几何快照。
     *
     * @param partial 子集网格（顶点 / 索引 / 降级标记口径同 [MeshBuilt]）
     * @param reason 可读裁剪原因（含夹取后的行列区间与越界夹取标记），不把子集当全场交付
     */
    data class Clipped(val partial: MeshBuilt, val reason: String) : TerrainMeshResult

    /** 高度场为空（无行 / 无列），无可三角化的格点；与数据不足区分开，便于上层区分「未装数据」。 */
    object EmptyField : TerrainMeshResult

    /** 输入退化 / 数据不足；reason 为可读原因，不静默换默认网格。 */
    data class InsufficientData(val reason: String) : TerrainMeshResult
}

/**
 * 高度场网格 → 三角带索引内核；公开入口 [build] 对接 W28 高度场，内部纯函数
 * [buildGrid] 把格点高度 / 位移两条供应线抽成 lambda，便于同包单测逐分支收口。
 */
object TerrainMeshTiling {

    /**
     * 默认顶点数上限：65536（2^16）。
     * 依据：对齐 W28 `MAX_CELLS` 量级，兼容常见 16 位索引缓冲；core 不绑 GL，仅作几何侧
     * 兜底——超出按等步长抽稀降级并置 degraded，而不是硬吞超大网格把索引缓冲撑爆。
     */
    const val DEFAULT_VERTEX_CAP: Int = 65536

    // ── 失败原因常量：集中一处，测试与上层按同一文案回源，禁散落字符串字面量。 ──

    /** 网格行列任一 <2：四边形格无法成立，不出三角索引。 */
    const val REASON_GRID_DEGENERATE: String = "网格行列不足 2：无法构成四边形格，不出三角索引"

    /** 格点高度非有限（NaN / 无穷），位移换算无定义。 */
    const val REASON_NONFINITE_VERTEX: String = "格点高度非有限值（NaN/无穷），无法换算抬顶位移"

    /** 顶点编号越过 Int 上限，索引会回绕成负号。 */
    const val REASON_INDEX_OVERFLOW: String = "顶点编号超出 Int 上限，索引存在溢出回绕风险"

    /** 顶点上限非法（≤0）：除零 / 除负步长无定义，显式拒绝而不是换默认上限。 */
    const val REASON_CAP_INVALID: String = "顶点上限必须为正整数（≤0 抽稀步长无定义）"

    /** 窗口夹取后无有效行列（start≥end），无可见格元。 */
    const val REASON_WINDOW_EMPTY: String = "裁剪窗口夹取后为空：无可见格元"

    /** 窗口未覆盖全场，产出子集索引（区间为夹取后的半开行列）。 */
    const val REASON_WINDOW_CLIPPED: String = "窗口裁剪子集：行 [%d,%d) 列 [%d,%d)，非全场网格"

    /** 窗口含越界值，已夹取回网格内，产出子集索引。 */
    const val REASON_WINDOW_CLIPPED_OUT_OF_BOUNDS: String =
        "窗口含越界行列，已夹取：行 [%d,%d) 列 [%d,%d)，非全场网格"

    /**
     * 主入口：W28 高度场 → 三角网格几何快照。
     *
     * @param field 不可变高度场快照；本函数只读采样与位移口径，不改场内任何状态
     * @param window 可见行列窗口；`null` 表示整场上场。窗口越界先夹取到网格内，不补场外顶点
     * @param vertexCap 顶点数上限；默认 [DEFAULT_VERTEX_CAP]，超出按等步长抽稀并置 degraded
     */
    fun build(
        field: TerrainElevationField,
        window: MeshWindow? = null,
        vertexCap: Int = DEFAULT_VERTEX_CAP,
    ): TerrainMeshResult {
        val rows = field.rows
        val cols = field.cols
        if (rows == 0 || cols == 0) return TerrainMeshResult.EmptyField

        return buildGrid(
            rows = rows,
            cols = cols,
            heightAt = { r, c ->
                val u = if (cols > 1) c / (cols - 1).toDouble() else 0.0
                val v = if (rows > 1) r / (rows - 1).toDouble() else 0.0
                when (val sample = field.sampleGrid(u, v)) {
                    is TerrainSample.Sampled -> sample.height
                    // 场内格点理论上不落越界 / 空场 / 不足；落任一分支按非有限哨兵交核心判拒，
                    // 不在此处静默补 0 高程（对齐边界口径：禁默认值兜底）。
                    else -> Double.NaN
                }
            },
            displace = { field.reliefDisplacement(it) },
            window = window,
            vertexCap = vertexCap,
            sourceDegraded = field.degraded,
        )
    }

    /**
     * 内部纯核心：行列 + 高度供应线 + 位移供应线 → 网格快照。
     *
     * @param rows 网格行数（北→南）
     * @param cols 网格列数（西→东）
     * @param heightAt 格点高度供应线，入参为原始网格行列；返回总高度（非有限由本核心判拒）
     * @param displace 高度 → 径向位移供应线，直接对接 W28 [DisplacementResult] 口径
     * @param window 可见行列窗口；`null` 为全场
     * @param vertexCap 顶点数上限；≤0 落 [TerrainMeshResult.InsufficientData]
     * @param sourceDegraded 源高度场是否已在 W28 侧抽稀降级，仅作元信息透传到 [MeshBuilt.degraded]
     */
    internal fun buildGrid(
        rows: Int,
        cols: Int,
        heightAt: (row: Int, col: Int) -> Double,
        displace: (height: Double) -> DisplacementResult,
        window: MeshWindow? = null,
        vertexCap: Int = DEFAULT_VERTEX_CAP,
        sourceDegraded: Boolean = false,
    ): TerrainMeshResult {
        // ① 空网格：无行 / 无列，落 EmptyField，不造 0×0 网格。
        if (rows <= 0 || cols <= 0) return TerrainMeshResult.EmptyField

        // ② 退化：行列任一 <2 无法构成四边形格（每格需两三角），落数据不足。
        if (rows < 2 || cols < 2) {
            return TerrainMeshResult.InsufficientData(REASON_GRID_DEGENERATE)
        }

        // ③ 上限闸：非正上限步长无定义，显式拒绝，不静默换默认值。
        if (vertexCap <= 0) {
            return TerrainMeshResult.InsufficientData(REASON_CAP_INVALID)
        }

        // ④ 顶点上限抽稀：超 [vertexCap] 时按等步长降采样；步长取长宽同比例的整 ceil，
        //    保证行列同步缩，不把矩形拉成狭长网格。
        val stride = decimationStride(rows, cols, vertexCap)
        val sampledRows = ceil(rows.toDouble() / stride).toInt()
        val sampledCols = ceil(cols.toDouble() / stride).toInt()
        val decimated = stride > 1
        if (sampledRows < 2 || sampledCols < 2) {
            return TerrainMeshResult.InsufficientData(REASON_GRID_DEGENERATE)
        }

        // ⑤ 索引溢出闸：顶点编号 = row*cols+col，先按 Long 判，越过 Int 上限落数据不足，
        //    不在 Int 乘法里静默回绕成负索引。
        val vertexCount = sampledRows.toLong() * sampledCols.toLong()
        if (vertexCount > Int.MAX_VALUE) {
            return TerrainMeshResult.InsufficientData(REASON_INDEX_OVERFLOW)
        }

        // ⑥ 窗口夹取：半开区间按格元 NW 顶点夹到有效格元域 [0, sampledRows-1) /
        //    [0, sampledCols-1)；夹取后任一空段落窗口为空。
        val clamped = clampWindow(window, sampledRows, sampledCols)
            ?: return TerrainMeshResult.InsufficientData(REASON_WINDOW_EMPTY)

        // ⑦ 格点高度与位移：逐点取高度 → 有限性闸 → 位移口径；任一失败落数据不足。
        val heights = ArrayList<Double>(vertexCount.toInt())
        for (r in 0 until sampledRows) {
            val origR = r * stride
            for (c in 0 until sampledCols) {
                val origC = c * stride
                val h = heightAt(origR, origC)
                if (!h.isFinite()) {
                    return TerrainMeshResult.InsufficientData(REASON_NONFINITE_VERTEX)
                }
                when (val disp = displace(h)) {
                    is DisplacementResult.Ok -> heights.add(disp.displacement)
                    is DisplacementResult.InsufficientData ->
                        return TerrainMeshResult.InsufficientData(disp.reason)
                }
            }
        }

        // ⑧ 收集窗口内格元引用到的全局顶点 id；先收集再压表，未被引用的边界点不落顶点缓冲。
        val referenced = LinkedHashSet<Int>()
        val rawIndexTriples = ArrayList<Int>()
        for (r in clamped.rowStart until clamped.rowEndExclusive) {
            for (c in clamped.colStart until clamped.colEndExclusive) {
                val nw = r * sampledCols + c
                val ne = r * sampledCols + c + 1
                val sw = (r + 1) * sampledCols + c
                val se = (r + 1) * sampledCols + c + 1
                // 绕序统一：两三角同右手系（x 东向、y 南向），二维叉积 z 同为正号；
                // 渲染层背面剔除按此固定朝向，不自翻、不逐格换序。
                rawIndexTriples.add(nw)
                rawIndexTriples.add(ne)
                rawIndexTriples.add(se)
                rawIndexTriples.add(nw)
                rawIndexTriples.add(se)
                rawIndexTriples.add(sw)
                referenced.add(nw)
                referenced.add(ne)
                referenced.add(sw)
                referenced.add(se)
            }
        }
        if (referenced.isEmpty()) {
            return TerrainMeshResult.InsufficientData(REASON_WINDOW_EMPTY)
        }

        // ⑨ 全局 id → 局部连续 id 重映射；共享角点只入表一次（去重策略），
        //    顶点坐标取归一化平面位置 + z 位移。
        val localId = HashMap<Int, Int>(referenced.size)
        val vertices = ArrayList<GlobeVec3>(referenced.size)
        for (global in referenced) {
            val gr = global / sampledCols
            val gc = global % sampledCols
            val u = if (sampledCols > 1) gc / (sampledCols - 1).toDouble() else 0.0
            val v = if (sampledRows > 1) gr / (sampledRows - 1).toDouble() else 0.0
            localId[global] = vertices.size
            vertices.add(GlobeVec3(x = u, y = v, z = heights[global]))
        }
        val indices = rawIndexTriples.map { localId.getValue(it) }

        val built = TerrainMeshResult.MeshBuilt(
            vertices = vertices,
            indices = indices,
            degraded = sourceDegraded || decimated,
        )

        // ⑩ 全场覆盖 → MeshBuilt；窗口只切出子集 → Clipped 带原因，不冒充全场。
        val fullCover = clamped.rowStart == 0 && clamped.rowEndExclusive == sampledRows - 1 &&
            clamped.colStart == 0 && clamped.colEndExclusive == sampledCols - 1
        return if (fullCover) {
            built
        } else {
            val reason = if (clamped.outOfBounds) {
                REASON_WINDOW_CLIPPED_OUT_OF_BOUNDS.format(
                    clamped.rowStart, clamped.rowEndExclusive,
                    clamped.colStart, clamped.colEndExclusive,
                )
            } else {
                REASON_WINDOW_CLIPPED.format(
                    clamped.rowStart, clamped.rowEndExclusive,
                    clamped.colStart, clamped.colEndExclusive,
                )
            }
            TerrainMeshResult.Clipped(partial = built, reason = reason)
        }
    }

    /**
     * 抽稀步长：顶点总数超 [cap] 时取长宽同比例的整 ceil 步长；未超限返回 1（不抽稀）。
     * 步长 ≥1，避免除零；返回值仅作内部降采样基准，不暴露给渲染层。
     */
    private fun decimationStride(rows: Int, cols: Int, cap: Int): Int {
        val total = rows.toLong() * cols.toLong()
        if (total <= cap) return 1
        val ratio = total.toDouble() / cap.toDouble()
        return ceil(sqrt(ratio)).toInt().coerceAtLeast(1)
    }

    /** 窗口夹取结果：夹取后半开行列 + 是否曾含越界值（用于裁剪原因文案区分）。 */
    private data class WindowClamp(
        val rowStart: Int,
        val rowEndExclusive: Int,
        val colStart: Int,
        val colEndExclusive: Int,
        val outOfBounds: Boolean,
    )

    /**
     * 窗口夹取：`null` 视为全场；窗口按格元 NW 顶点索引，有效域为
     * `[0, rows-1) × [0, cols-1)`（格元比顶点网格少一行一列）；越界值四边夹回域内；
     * 夹取后任一区间 start≥end 返回 `null`（调用方落窗口为空分支）。
     */
    private fun clampWindow(
        window: MeshWindow?,
        rows: Int,
        cols: Int,
    ): WindowClamp? {
        // 格元行 / 列有效起点域为 [0, rows-2) / [0, cols-2)，独占终点域为 (0, rows-1] / (0, cols-1]。
        val lastCellRow = rows - 2
        val lastCellCol = cols - 2
        val lastRow = rows - 1
        val lastCol = cols - 1
        if (window == null) {
            return WindowClamp(0, lastRow, 0, lastCol, outOfBounds = false)
        }
        val rs = window.rowStart.coerceIn(0, lastCellRow)
        val re = window.rowEndExclusive.coerceIn(1, lastRow)
        val cs = window.colStart.coerceIn(0, lastCellCol)
        val ce = window.colEndExclusive.coerceIn(1, lastCol)
        val oob = window.rowStart != rs || window.rowEndExclusive != re ||
            window.colStart != cs || window.colEndExclusive != ce
        if (rs >= re || cs >= ce) return null
        return WindowClamp(rs, re, cs, ce, outOfBounds = oob)
    }
}
