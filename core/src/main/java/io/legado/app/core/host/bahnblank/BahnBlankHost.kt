package io.legado.app.core.host.bahnblank

/**
 * 枋件空态兜底宿主。
 *
 * 六类输入各走一条确定分支：缺值回默认、超量钳上限、贴底托下限。
 * 纯函数，不抛异常；任何分支回的都是字段齐全的结果对象，不回 null。
 */
class BahnBlankHost {

    // 尺寸清洗：NaN 回保底值并打 fallback 标；无穷或超上限回上限并打 clamped 标；
    // 负值回落 0.0。为什么先拦 NaN：NaN 参与比较会全部落空，必须在比较前剔掉。
    internal fun sanitizeDim(
        value: Double,
        fallback: Double,
        max: Double,
        fallbackFlag: Boolean,
        clampFlag: Boolean
    ): SanitizedDim {
        if (value.isNaN()) {
            return SanitizedDim(fallback, true, clampFlag)
        }
        if (value.isInfinite() || value > max) {
            return SanitizedDim(max, fallbackFlag, true)
        }
        if (value < 0.0) {
            return SanitizedDim(0.0, fallbackFlag, clampFlag)
        }
        return SanitizedDim(value, fallbackFlag, clampFlag)
    }

    // 件数清洗：负件数落 0；超上限钳到上限；其余原样。
    internal fun sanitizeCount(count: Int): Pair<Int, Boolean> {
        if (count < 0) return 0 to false
        if (count > BahnBlankInput.OVERLOAD_COUNT) return BahnBlankInput.OVERLOAD_COUNT to true
        return count to false
    }

    // 无构件分支：全部落零值，fallback 标打开，保证空态也有完整对象可渲染。
    private fun resolveEmpty(input: BahnBlankInput): BahnBlankStats =
        BahnBlankStats.of(
            variant = BahnVariant.EMPTY,
            count = 0,
            span = 0.0,
            width = 0.0,
            height = 0.0,
            fallback = true,
            clamped = false,
            errorCode = BahnBlankStats.ERR_OK,
            message = "无构件，落空态"
        )

    // 单斗分支：件数至少 1；尺寸清洗后保留，缺值才回保底。
    private fun resolveSingle(input: BahnBlankInput): BahnBlankStats {
        val count = if (input.count <= 0) 1 else input.count
        val span = sanitizeDim(input.span, BahnBlankInput.FALLBACK_SPAN, BahnBlankInput.OVERLOAD_SPAN, false, false)
        val width = sanitizeDim(input.width, BahnBlankInput.FALLBACK_WIDTH, BahnBlankInput.OVERLOAD_WIDTH, span.fallback, false)
        val height = sanitizeDim(input.height, BahnBlankInput.FALLBACK_HEIGHT, BahnBlankInput.OVERLOAD_HEIGHT, width.fallback, false)
        return BahnBlankStats.of(
            variant = BahnVariant.SINGLE,
            count = count,
            span = span.value,
            width = width.value,
            height = height.value,
            fallback = span.fallback || width.fallback || height.fallback,
            clamped = span.clamped || width.clamped || height.clamped,
            errorCode = BahnBlankStats.ERR_OK,
            message = "单斗，尺寸已校核"
        )
    }

    // 跨度为零分支：跨度强制落 0.0；宽高照常清洗，负跨度不在这里救回。
    private fun resolveZeroSpan(input: BahnBlankInput): BahnBlankStats {
        val count = sanitizeCount(input.count).first
        val width = sanitizeDim(input.width, BahnBlankInput.FALLBACK_WIDTH, BahnBlankInput.OVERLOAD_WIDTH, false, false)
        val height = sanitizeDim(input.height, BahnBlankInput.FALLBACK_HEIGHT, BahnBlankInput.OVERLOAD_HEIGHT, width.fallback, false)
        return BahnBlankStats.of(
            variant = BahnVariant.ZERO_SPAN,
            count = count,
            span = 0.0,
            width = width.value,
            height = height.value,
            fallback = width.fallback || height.fallback,
            clamped = width.clamped || height.clamped,
            errorCode = BahnBlankStats.ERR_OK,
            message = "贴梁短枋，跨度为零"
        )
    }

    // 尺寸全缺分支：三项几何量全回保底默认值，errorCode 记 NaN 已兜底。
    private fun resolveAllNan(input: BahnBlankInput): BahnBlankStats {
        val count = sanitizeCount(input.count).first
        return BahnBlankStats.of(
            variant = BahnVariant.ALL_NAN,
            count = count,
            span = BahnBlankInput.FALLBACK_SPAN,
            width = BahnBlankInput.FALLBACK_WIDTH,
            height = BahnBlankInput.FALLBACK_HEIGHT,
            fallback = true,
            clamped = false,
            errorCode = BahnBlankStats.ERR_NAN_FALLBACK,
            message = "尺寸全缺，已回默认值"
        )
    }

    // 极繁分支：件数与三项尺寸一律钳到上限，clamped 标打开。
    private fun resolveOverloaded(input: BahnBlankInput): BahnBlankStats {
        val (count, countClamped) = sanitizeCount(input.count)
        val span = sanitizeDim(input.span, BahnBlankInput.FALLBACK_SPAN, BahnBlankInput.OVERLOAD_SPAN, false, true)
        val width = sanitizeDim(input.width, BahnBlankInput.FALLBACK_WIDTH, BahnBlankInput.OVERLOAD_WIDTH, false, true)
        val height = sanitizeDim(input.height, BahnBlankInput.FALLBACK_HEIGHT, BahnBlankInput.OVERLOAD_HEIGHT, false, true)
        return BahnBlankStats.of(
            variant = BahnVariant.OVERLOADED,
            count = count,
            span = span.value,
            width = width.value,
            height = height.value,
            fallback = false,
            clamped = countClamped || span.clamped || width.clamped || height.clamped,
            errorCode = BahnBlankStats.ERR_OK,
            message = "超量已钳制到上限"
        )
    }

    // 极简分支：尺寸托到极小保底值，件数托到至少 1，避免零尺寸参与除零。
    private fun resolveMinimal(input: BahnBlankInput): BahnBlankStats {
        val count = if (input.count <= 0) BahnBlankInput.MINIMAL_COUNT else input.count
        val span = floorDim(input.span, BahnBlankInput.MINIMAL_SPAN)
        val width = floorDim(input.width, BahnBlankInput.MINIMAL_WIDTH)
        val height = floorDim(input.height, BahnBlankInput.MINIMAL_HEIGHT)
        return BahnBlankStats.of(
            variant = BahnVariant.MINIMAL,
            count = count,
            span = span,
            width = width,
            height = height,
            fallback = true,
            clamped = false,
            errorCode = BahnBlankStats.ERR_OK,
            message = "贴底极简，已托保底"
        )
    }

    // 极小托底：NaN 或小于保底值回保底值；负值同按保底处理，不保留负尺寸。
    private fun floorDim(value: Double, floor: Double): Double {
        if (value.isNaN() || value < floor) return floor
        if (value.isInfinite()) return BahnBlankInput.OVERLOAD_WIDTH
        return value
    }

    /** 主入口：按变体分支兜底，永不抛异常、永不回 null。 */
    fun resolve(input: BahnBlankInput): BahnBlankStats = when (input.variant) {
        BahnVariant.EMPTY -> resolveEmpty(input)
        BahnVariant.SINGLE -> resolveSingle(input)
        BahnVariant.ZERO_SPAN -> resolveZeroSpan(input)
        BahnVariant.ALL_NAN -> resolveAllNan(input)
        BahnVariant.OVERLOADED -> resolveOverloaded(input)
        BahnVariant.MINIMAL -> resolveMinimal(input)
    }

    /** 批量兜底：逐条解析，空列表回空表；单条异常不影响其余（本层不抛异常），避免一条坏输入拖垮整批。 */
    fun resolveList(inputs: List<BahnBlankInput>): List<BahnBlankStats> {
        if (inputs.isEmpty()) return emptyList()
        val out = ArrayList<BahnBlankStats>(inputs.size)
        for (input in inputs) {
            out.add(resolve(input))
        }
        return out
    }

    /** 变体名分直取：编号非法回“无构件”，不抛异常；展示层按编号取名分不必自己判空查表。 */
    fun labelOf(code: Int): String = BahnVariant.ofCode(code).label

    /** 全部变体名分导出：空态图例列举用；一次取全避免前端再遍历枚举拼装。 */
    fun allLabels(): List<String> = BahnVariant.labels()

    /** 解析值是否全部非 NaN 非负：兜底后应当恒真；此入口供验收层逐条复核，把清洗收口结果显式暴露出去。 */
    fun resolvedClean(stats: BahnBlankStats): Boolean =
        !stats.resolvedSpan.isNaN() && !stats.resolvedWidth.isNaN() &&
            !stats.resolvedHeight.isNaN() && stats.resolvedSpan >= 0.0 &&
            stats.resolvedWidth >= 0.0 && stats.resolvedHeight >= 0.0

    /** 批量件数合计：空表回 0；逐条累加，不依赖结果对象外的状态，纯函数便于对账。 */
    fun totalCount(list: List<BahnBlankStats>): Int = list.sumOf { it.resolvedCount }
}

/** 尺寸清洗中间结果：值与两路标记一起带回，避免重复算标记。 */
internal data class SanitizedDim(
    val value: Double,
    val fallback: Boolean,
    val clamped: Boolean
)
