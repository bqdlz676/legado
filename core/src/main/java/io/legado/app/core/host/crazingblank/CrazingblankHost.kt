package io.legado.app.core.host.crazingblank

/**
 * 六种兜底判定宿主。
 * 判定优先级写死：全 NaN → 空枕体 → 零枕宽 → 负枕高 → 极巨 → 极微 → 有效。
 * 同一输入只归一类，保证多次调用结果一致（幂等）；所有分支都返回确定对象。
 */
class CrazingblankHost {

    /**
     * 解析枕体输入并归入兜底情形。
     * @return 固定 [BlankResult]；非法输入收敛为安全值，不返回 null、不抛异常。
     */
    fun resolve(length: Double, width: Double, height: Double): BlankResult {
        // 全 NaN 最先判：NaN 与 0 比较恒为 false，必须用 isNaN 显式识别。
        if (length.isNaN() && width.isNaN() && height.isNaN()) {
            return allNaN()
        }

        val safeLength = clamp(length, BLANK_LENGTH_MAX)
        val safeWidth = clamp(width, BLANK_WIDTH_MAX)
        val safeHeight = clamp(height, BLANK_HEIGHT_MAX)

        return when {
            // 空枕体：三维全为零，枕体尚未成形。
            length == 0.0 && width == 0.0 && height == 0.0 -> emptyBody()

            // 零枕宽：宽度为零，枕面不成立。
            width == 0.0 -> zeroWidth()

            // 负枕高：高度为负，几何上不成立。
            height < 0.0 -> negativeHeight()

            // 极巨：任一维超出上限，按上限收敛，并统计越界维度数。
            length > BLANK_LENGTH_MAX || width > BLANK_WIDTH_MAX || height > BLANK_HEIGHT_MAX -> {
                val triggers = countOversize(length, width, height)
                oversize(safeLength, safeWidth, safeHeight, triggers)
            }

            // 极微：任一维为正但低于有效下限，按下限收敛，并统计偏弱维度数。
            belowMin(length) || belowMin(width) || belowMin(height) -> {
                val triggers = countUndersize(length, width, height)
                val raisedLength = safeLength.coerceAtLeast(BLANK_MIN_DIM)
                undersize(raisedLength, safeWidth, safeHeight, triggers)
            }

            // 有效：安全值即原值，未走兜底收敛。
            else -> BlankResult.of(
                BlankKind.OK,
                safeLength,
                safeWidth,
                safeHeight,
                "参数有效",
                false,
                0,
                clampRatio(safeLength, safeWidth, safeHeight)
            )
        }
    }

    /** 空枕体兜底：三维归零，标记已收敛，触发维度记三。 */
    fun emptyBody(): BlankResult = BlankResult.of(
        BlankKind.EMPTY_BODY, 0.0, 0.0, 0.0, "空枕体：三维全零", true, 3, 0.0
    )

    /** 零枕宽兜底：长高取常用值，宽记零，触发维度记一。 */
    fun zeroWidth(): BlankResult = BlankResult.of(
        BlankKind.ZERO_WIDTH, 20.0, 0.0, 10.0, "零枕宽：宽度为零", true, 1, 0.25
    )

    /** 负枕高兜底：高度负值收敛为零，长宽取常用值，触发维度记一。 */
    fun negativeHeight(): BlankResult = BlankResult.of(
        BlankKind.NEGATIVE_HEIGHT, 20.0, 10.0, 0.0, "负枕高：高度为负", true, 1, 0.25
    )

    /** 全 NaN 兜底：三维归零，与空枕体区分开码，触发维度记三。 */
    fun allNaN(): BlankResult = BlankResult.of(
        BlankKind.ALL_NAN, 0.0, 0.0, 0.0, "参数全 NaN", true, 3, 0.0
    )

    /** 极巨兜底：安全值已在上限内，触发维度由 resolve 统计后传入。 */
    fun oversize(length: Double, width: Double, height: Double, triggers: Int): BlankResult =
        BlankResult.of(
            BlankKind.OVERSIZE,
            length,
            width,
            height,
            "极巨：超出上限已收敛",
            true,
            triggers,
            clampRatio(length, width, height)
        )

    /** 极微兜底：安全值已抬到下限以上，触发维度由 resolve 统计后传入。 */
    fun undersize(length: Double, width: Double, height: Double, triggers: Int): BlankResult =
        BlankResult.of(
            BlankKind.UNDERSIZE,
            length,
            width,
            height,
            "极微：低于下限已收敛",
            true,
            triggers,
            clampRatio(length, width, height)
        )

    /** 兜底常用枕长：缺省补估时取用，与 Model 常量保持一致。 */
    fun defaultLength(): Double = BLANK_DEFAULT_LENGTH

    /** 兜底常用枕宽。 */
    fun defaultWidth(): Double = BLANK_DEFAULT_WIDTH

    /** 兜底常用枕高。 */
    fun defaultHeight(): Double = BLANK_DEFAULT_HEIGHT

    /**
     * 逐维诊断：分别检查长、宽、高的状态，返回条目列表。
     * 用途：兜底结果之外给出可追溯的单维问题，便于人工复核定位。
     */
    fun diagnose(length: Double, width: Double, height: Double): List<DimensionIssue> = listOf(
        DimensionIssue("枕长", dimensionStatus(length, BLANK_LENGTH_MAX), length),
        DimensionIssue("枕宽", dimensionStatus(width, BLANK_WIDTH_MAX), width),
        DimensionIssue("枕高", dimensionStatus(height, BLANK_HEIGHT_MAX), height)
    )

    /** 单维状态判定：非有限、零值、负值、超上限、低于下限、有效六类。 */
    private fun dimensionStatus(value: Double, max: Double): String = when {
        !value.isFinite() -> "非有限值"
        value == 0.0 -> "零值"
        value < 0.0 -> "负值"
        value > max -> "超上限"
        value < BLANK_MIN_DIM -> "低于下限"
        else -> "有效"
    }

    /** 收敛单维：非有限值归零；负值归零；超上限截断；其余保留。 */
    private fun clamp(value: Double, max: Double): Double = when {
        !value.isFinite() -> 0.0
        value < 0.0 -> 0.0
        value > max -> max
        else -> value
    }

    /** 极微判定：为正且小于有效下限；零与负值已由其他分支先行处理。 */
    private fun belowMin(value: Double): Boolean = value > 0.0 && value < BLANK_MIN_DIM

    /** 统计超上限维度数：分别对照三维上限，越界即计入。 */
    private fun countOversize(length: Double, width: Double, height: Double): Int {
        var n = 0
        if (length > BLANK_LENGTH_MAX) n += 1
        if (width > BLANK_WIDTH_MAX) n += 1
        if (height > BLANK_HEIGHT_MAX) n += 1
        return n
    }

    /** 统计偏弱维度数：分别对照有效下限，低于下限即计入。 */
    private fun countUndersize(length: Double, width: Double, height: Double): Int {
        var n = 0
        if (belowMin(length)) n += 1
        if (belowMin(width)) n += 1
        if (belowMin(height)) n += 1
        return n
    }

    /** 安全值折减比：各维安全值除以上限后取均值，空值维度不拉低整体。 */
    private fun clampRatio(length: Double, width: Double, height: Double): Double {
        val parts = listOf(
            length / BLANK_LENGTH_MAX,
            width / BLANK_WIDTH_MAX,
            height / BLANK_HEIGHT_MAX
        )
        return parts.average()
    }
}
