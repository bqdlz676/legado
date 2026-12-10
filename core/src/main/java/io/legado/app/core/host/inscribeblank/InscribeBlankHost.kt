package io.legado.app.core.host.inscribeblank

/**
 * 空态兜底门面：六种残缺输入全部收敛为确定结果，方法本身不抛异常。
 *
 * 判定顺序写死：非数值 → 负值 → 整面无格 → 单边零格 → 极巨 → 极微。
 * 顺序原因：先除掉无法比较的值（NaN、负），再谈量级；极巨与极微只对有效值比较，
 * 避免把 NaN 或负值误判成极小值。
 */
class InscribeBlankHost {

    /**
     * 兜底入口。
     *
     * @param heightMm 碑高，可能为 NaN、负、极巨或极微
     * @param widthMm 碑宽，口径同碑高
     * @param rows 行数，可能为零、负或极巨
     * @param cols 列数，口径同行数
     * @param rate 可读率，可能为 NaN 或越界
     */
    fun guard(
        heightMm: Double,
        widthMm: Double,
        rows: Int,
        cols: Int,
        rate: Double
    ): InscribeBlankResult {
        return try {
            guardUnsafe(heightMm, widthMm, rows, cols, rate)
        } catch (t: Throwable) {
            // 最后一道兜底：未预见异常也返回全中性的确定对象，绝不向外抛。
            InscribeBlankResult(
                kind = InscribeBlankKind.ALL_NAN,
                safeHeightMm = InscribeBlankResult.DEFAULT_DIMENSION_MM,
                safeWidthMm = InscribeBlankResult.DEFAULT_DIMENSION_MM,
                safeRows = InscribeBlankResult.MIN_GRID,
                safeCols = InscribeBlankResult.MIN_GRID,
                normalizedRate = InscribeBlankResult.NEUTRAL_RATE,
                fallbackApplied = true,
                message = "未预见异常，已按全中性值兜底：${t.javaClass.simpleName}"
            )
        }
    }

    /** 批量兜底：逐条独立处理，单条异常由各条 guard 内部消化，不打断整批。 */
    fun guardBatch(inputs: List<InscribeBlankInput>): List<InscribeBlankResult> {
        return inputs.map { guard(it.heightMm, it.widthMm, it.rows, it.cols, it.rate) }
    }

    /**
     * 确定性自检：同一入参连跑两次，结论字段完全一致才视为确定。
     * 为什么需要：兜底函数必须纯函数化，不能藏随机值或时间相关量；
     * 此方法供测试与预检直接调用，不必在外部重复比较字段。
     */
    fun isDeterministic(
        heightMm: Double,
        widthMm: Double,
        rows: Int,
        cols: Int,
        rate: Double
    ): Boolean {
        val first = guard(heightMm, widthMm, rows, cols, rate)
        val second = guard(heightMm, widthMm, rows, cols, rate)
        return first == second
    }

    /** 情形中文说明：供结果展示与台账汇总统一取文案，避免各处自造措辞。 */
    fun describe(kind: InscribeBlankKind): String {
        return kind.label
    }

    private fun guardUnsafe(
        heightMm: Double,
        widthMm: Double,
        rows: Int,
        cols: Int,
        rate: Double
    ): InscribeBlankResult {
        val safeRate = normalizeRate(rate)

        // 第一种：全 NaN。非数值无法参与任何比较，先替换为中性尺寸。
        if (heightMm.isNaN() || widthMm.isNaN()) {
            return InscribeBlankResult(
                kind = InscribeBlankKind.ALL_NAN,
                safeHeightMm = InscribeBlankResult.DEFAULT_DIMENSION_MM,
                safeWidthMm = InscribeBlankResult.DEFAULT_DIMENSION_MM,
                safeRows = sanitizeGrid(rows),
                safeCols = sanitizeGrid(cols),
                normalizedRate = safeRate,
                fallbackApplied = true,
                message = "碑面尺寸为非数值，已替换为中性尺寸并保留归一化可读率"
            )
        }

        // 第二种：负宽（含负高）。负值属方向录入错误，取绝对值回到正区间。
        if (widthMm < 0.0 || heightMm < 0.0) {
            return InscribeBlankResult(
                kind = InscribeBlankKind.NEGATIVE_WIDTH,
                safeHeightMm = clampDim(absDim(heightMm)),
                safeWidthMm = clampDim(absDim(widthMm)),
                safeRows = sanitizeGrid(rows),
                safeCols = sanitizeGrid(cols),
                normalizedRate = safeRate,
                fallbackApplied = true,
                message = "碑面尺寸为负，已取绝对值回到正区间"
            )
        }

        // 第三种：空格格。行列同时为零，整面无界格，兜底为一格。
        if (rows == 0 && cols == 0) {
            return InscribeBlankResult(
                kind = InscribeBlankKind.BLANK_GRID,
                safeHeightMm = heightMm,
                safeWidthMm = widthMm,
                safeRows = InscribeBlankResult.MIN_GRID,
                safeCols = InscribeBlankResult.MIN_GRID,
                normalizedRate = safeRate,
                fallbackApplied = true,
                message = "行列格同时为零，已兜底为单行单列"
            )
        }

        // 第四种：零行（或单边零格、负格）。缺失的一边补为一格，另一边保留。
        if (rows <= 0 || cols <= 0) {
            return InscribeBlankResult(
                kind = InscribeBlankKind.ZERO_ROW,
                safeHeightMm = heightMm,
                safeWidthMm = widthMm,
                safeRows = sanitizeGrid(rows),
                safeCols = sanitizeGrid(cols),
                normalizedRate = safeRate,
                fallbackApplied = true,
                message = "行或列为零/负，缺失边已补为一格"
            )
        }

        // 第五种：极巨。尺寸或格数超上限，按上限钳制，避免后续除法溢出失真。
        if (heightMm > InscribeBlankResult.MAX_DIMENSION_MM ||
            widthMm > InscribeBlankResult.MAX_DIMENSION_MM ||
            rows > InscribeBlankResult.MAX_GRID ||
            cols > InscribeBlankResult.MAX_GRID
        ) {
            return InscribeBlankResult(
                kind = InscribeBlankKind.HUGE,
                safeHeightMm = clampDim(heightMm),
                safeWidthMm = clampDim(widthMm),
                safeRows = clampGrid(rows),
                safeCols = clampGrid(cols),
                normalizedRate = safeRate,
                fallbackApplied = true,
                message = "输入极巨，已按上限钳制"
            )
        }

        // 第六种：极微。正尺寸低于精度下限，按下限钳制，避免字格除出近零值。
        if (heightMm < InscribeBlankResult.MIN_DIMENSION_MM ||
            widthMm < InscribeBlankResult.MIN_DIMENSION_MM
        ) {
            return InscribeBlankResult(
                kind = InscribeBlankKind.TINY,
                safeHeightMm = floorDim(heightMm),
                safeWidthMm = floorDim(widthMm),
                safeRows = rows,
                safeCols = cols,
                normalizedRate = safeRate,
                fallbackApplied = true,
                message = "输入极微，已按下限钳制"
            )
        }

        // 正常录入：原样保留，可读率仍做区间收敛。
        return InscribeBlankResult(
            kind = InscribeBlankKind.NORMAL,
            safeHeightMm = heightMm,
            safeWidthMm = widthMm,
            safeRows = rows,
            safeCols = cols,
            normalizedRate = safeRate,
            fallbackApplied = false,
            message = "录入正常，未触发兜底"
        )
    }

    /** 可读率归一：NaN 取中性值，越界钳到 [0,1]。 */
    private fun normalizeRate(rate: Double): Double {
        if (rate.isNaN()) {
            return InscribeBlankResult.NEUTRAL_RATE
        }
        return rate.coerceIn(0.0, 1.0)
    }

    /** 格数兜底：零、负统一回到最小格数。 */
    private fun sanitizeGrid(grid: Int): Int {
        return if (grid <= 0) InscribeBlankResult.MIN_GRID else grid
    }

    private fun absDim(v: Double): Double = if (v < 0.0) -v else v

    private fun clampDim(v: Double): Double {
        return v.coerceIn(InscribeBlankResult.MIN_DIMENSION_MM, InscribeBlankResult.MAX_DIMENSION_MM)
    }

    private fun floorDim(v: Double): Double {
        return if (v < InscribeBlankResult.MIN_DIMENSION_MM) {
            InscribeBlankResult.MIN_DIMENSION_MM
        } else v
    }

    private fun clampGrid(grid: Int): Int {
        return if (grid > InscribeBlankResult.MAX_GRID) InscribeBlankResult.MAX_GRID else grid
    }
}
