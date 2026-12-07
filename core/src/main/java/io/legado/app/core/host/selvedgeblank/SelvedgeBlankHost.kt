package io.legado.app.core.host.selvedgeblank

/**
 * 六类兜底入口。
 *
 * 判定顺序（先全脏、再单脏、再零值、再负值、再越界、最后极微）：
 * 1. 全 NaN：门幅与纬密都是 NaN / 无穷，整体回落到零值；
 * 2. 单字段脏值：只有一个字段脏，另一字段保留，脏字段回落零；
 * 3. 空锦幅：门幅为 0；
 * 4. 零纬密：纬密为 0；
 * 5. 负经线数：经线数为负，钳到 0；
 * 6. 极巨：任一参数超上限，超限字段钳到上限；
 * 7. 极微：任一正参数低于精度下限，视为零；
 * 8. 其余为正常入参，原样返回。
 *
 * 为什么按这个顺序：全脏值必须最先判，否则零值/负值分支会先吃到 NaN 比较结果；
 * 脏值不拦截干净，后面的 == 0.0 与大小比较都会得到不可靠结论。
 */
class SelvedgeBlankHost {

    /**
     * 解析一组锦幅参数，返回兜底结果；任何分支都不抛异常、不放 null。
     */
    fun resolve(width: Double, density: Double, warps: Long): BlankResult {
        val widthDirty = width.isNaN() || width.isInfinite()
        val densityDirty = density.isNaN() || density.isInfinite()

        if (widthDirty && densityDirty) {
            return BlankResult(
                code = BlankCode.ALL_NAN,
                message = "门幅与纬密全为 NaN 或无穷",
                safeWidth = 0.0,
                safeDensity = 0.0,
                safeWarps = 0L,
                recovered = true
            )
        }
        if (widthDirty || densityDirty) {
            return BlankResult(
                code = BlankCode.DIRTY_FIELD,
                message = "单字段为 NaN 或无穷，脏字段回落零",
                safeWidth = if (widthDirty) 0.0 else width,
                safeDensity = if (densityDirty) 0.0 else density,
                safeWarps = warps.coerceAtLeast(0L),
                recovered = true
            )
        }
        if (width == 0.0) {
            return BlankResult(
                code = BlankCode.EMPTY_CANVAS,
                message = "空锦幅：门幅为 0",
                safeWidth = 0.0,
                safeDensity = density,
                safeWarps = warps.coerceAtLeast(0L),
                recovered = true
            )
        }
        if (density == 0.0) {
            return BlankResult(
                code = BlankCode.ZERO_DENSITY,
                message = "零纬密",
                safeWidth = width,
                safeDensity = 0.0,
                safeWarps = warps.coerceAtLeast(0L),
                recovered = true
            )
        }
        if (warps < 0L) {
            return BlankResult(
                code = BlankCode.NEGATIVE_WARPS,
                message = "负经线数，钳到零",
                safeWidth = width,
                safeDensity = density,
                safeWarps = 0L,
                recovered = true
            )
        }
        if (width > BLANK_MAX_WIDTH || density > BLANK_MAX_DENSITY || warps > BLANK_MAX_WARPS) {
            return BlankResult(
                code = BlankCode.OVERSIZE,
                message = "极巨：超上限字段钳到上限",
                safeWidth = width.coerceAtMost(BLANK_MAX_WIDTH),
                safeDensity = density.coerceAtMost(BLANK_MAX_DENSITY),
                safeWarps = warps.coerceAtMost(BLANK_MAX_WARPS),
                recovered = true
            )
        }
        if (width < BLANK_MIN_EPS || density < BLANK_MIN_EPS) {
            return BlankResult(
                code = BlankCode.UNDERFLOW,
                message = "极微：低于精度下限，视为零",
                safeWidth = if (width < BLANK_MIN_EPS) 0.0 else width,
                safeDensity = if (density < BLANK_MIN_EPS) 0.0 else density,
                safeWarps = warps,
                recovered = true
            )
        }
        return BlankResult(
            code = BlankCode.OK,
            message = "ok",
            safeWidth = width,
            safeDensity = density,
            safeWarps = warps,
            recovered = false
        )
    }

    /** 批量解析：逐条独立兜底，返回与入参等长的结果列表 */
    fun resolveBatch(entries: List<BlankInput>): List<BlankResult> =
        entries.map { resolve(it.width, it.density, it.warps) }

    /** 六类主兜底是否都在批次里出现过，供盘点兜底覆盖度 */
    fun coversSixKinds(results: List<BlankResult>): Boolean {
        val codes = results.map { it.code }.toSet()
        return codes.contains(BlankCode.EMPTY_CANVAS) &&
            codes.contains(BlankCode.ZERO_DENSITY) &&
            codes.contains(BlankCode.NEGATIVE_WARPS) &&
            codes.contains(BlankCode.ALL_NAN) &&
            codes.contains(BlankCode.OVERSIZE) &&
            codes.contains(BlankCode.UNDERFLOW)
    }

    /** 单条是否极巨：任一字段超上限；脏值不计入极巨，先走脏值分支 */
    fun isOversize(width: Double, density: Double, warps: Long): Boolean =
        !width.isNaN() && !density.isNaN() &&
            (width > BLANK_MAX_WIDTH || density > BLANK_MAX_DENSITY || warps > BLANK_MAX_WARPS)

    /** 单条是否极微：任一正字段低于精度下限；零值不归入极微，归零值分支 */
    fun isUnderflow(width: Double, density: Double): Boolean =
        (width > 0.0 && width < BLANK_MIN_EPS) || (density > 0.0 && density < BLANK_MIN_EPS)

    /** 批次中未被兜底的正常条目数 */
    fun cleanCount(results: List<BlankResult>): Int =
        results.count { it.code == BlankCode.OK }

    /** 批次中经过钳制/回落的条目列表，供追溯兜底动作 */
    fun recoveredResults(results: List<BlankResult>): List<BlankResult> =
        results.filter { it.recovered }

    /** 单条是否含脏浮点（NaN / 无穷）；经线数为 Long，不参与浮点判脏 */
    fun hasDirtyField(width: Double, density: Double): Boolean =
        width.isNaN() || width.isInfinite() || density.isNaN() || density.isInfinite()

    /** 批次中极巨条目数 */
    fun oversizeCount(results: List<BlankResult>): Int =
        results.count { it.code == BlankCode.OVERSIZE }

    /** 批次中极微条目数 */
    fun underflowCount(results: List<BlankResult>): Int =
        results.count { it.code == BlankCode.UNDERFLOW }

    /** 批次正常条目占比；空批次记 0 */
    fun cleanRatio(results: List<BlankResult>): Double {
        if (results.isEmpty()) return 0.0
        return cleanCount(results).toDouble() / results.size
    }
}

/** 批量解析入参条目 */
data class BlankInput(
    val width: Double,
    val density: Double,
    val warps: Long
)
