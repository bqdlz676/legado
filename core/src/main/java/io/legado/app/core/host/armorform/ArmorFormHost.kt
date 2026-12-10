package io.legado.app.core.host.armorform

/** 片长/片宽允许的毫米上限：超过视为录入异常，避免极巨值撑爆浮点区间。 */
private const val EXTREME_MAX = 1.0e6

/** 片长/片宽允许的毫米下限：低于此视为极微退化量，记 E_EXTREME。 */
private const val EXTREME_MIN = 1.0e-9

/**
 * armorform 计算宿主：四段校验通过后再算派生量，全程不抛异常。
 * 适用条件：入参四项几何量齐备；厚度允许为零，叠量必须落在 [0, 片长) 内。
 */
object ArmorFormHost {

    /** 覆盖率高档下界：≥ 此值归 HIGH。 */
    private const val COVERAGE_HIGH = 0.8
    /** 覆盖率中档下界：≥ 此值归 MID，否则 LOW。 */
    private const val COVERAGE_MID = 0.5
    /** 刚柔指数 STIFF 下界：≥ 此值归 STIFF。 */
    private const val RIGIDITY_STIFF = 0.08
    /** 刚柔指数 MID 下界：≥ 此值归 MID，否则 SOFT。 */
    private const val RIGIDITY_MID = 0.02

    /** 主入口：按 NaN → 负值 → 零尺寸 → 叠量越界 → 极值的顺序排查，任一失败即返回失败对象。 */
    fun evaluate(raw: RawScales): ArmorFormResult {
        // 第一段先查 NaN：NaN 与任何数比较都为假，必须先于大小判断拦住，否则会漏判。
        val nanCode = checkNaN(raw)
        if (nanCode != null) {
            return ArmorFormResult.Fail(ArmorFormFailure(nanCode, raw))
        }
        // 第二段查负值：几何量非负，叠量为负属于录入笔误，不自动取正以免掩盖错误。
        val negCode = checkNegative(raw)
        if (negCode != null) {
            return ArmorFormResult.Fail(ArmorFormFailure(negCode, raw))
        }
        // 第三段查零尺寸：片长片宽为零时面积与长度比无意义，判 E_ZERO_DIM。
        val zeroCode = checkZeroDim(raw)
        if (zeroCode != null) {
            return ArmorFormResult.Fail(ArmorFormFailure(zeroCode, raw))
        }
        // 第四段查叠量越界：叠量达到或超过片长时露出长度非正，铺装不成立。
        val overflowCode = checkOverflow(raw)
        if (overflowCode != null) {
            return ArmorFormResult.Fail(ArmorFormFailure(overflowCode, raw))
        }
        // 第五段查极值：片长片宽超出上下阈值判 E_EXTREME，厚度不参与极值夹紧。
        val extremeCode = checkExtreme(raw)
        if (extremeCode != null) {
            return ArmorFormResult.Fail(ArmorFormFailure(extremeCode, raw))
        }
        // 校验全过，进入派生量计算；失败分支在此之后不再出现。
        return ArmorFormResult.Ok(compute(raw))
    }

    /** NaN 排查：四项任一为 NaN 即返回 E_NAN_INPUT；适用所有浮点入参的第一道闸。 */
    private fun checkNaN(raw: RawScales): ArmorFormErrorCode? {
        if (raw.length.isNaN() || raw.width.isNaN() || raw.thickness.isNaN() || raw.overlap.isNaN()) {
            return ArmorFormErrorCode.E_NAN_INPUT
        }
        return null
    }

    /** 负值排查：长/宽/厚/叠任一小于零即返回 E_NEGATIVE；零值不在此段处理，留给零尺寸段。 */
    private fun checkNegative(raw: RawScales): ArmorFormErrorCode? {
        if (raw.length < 0.0 || raw.width < 0.0 || raw.thickness < 0.0 || raw.overlap < 0.0) {
            return ArmorFormErrorCode.E_NEGATIVE
        }
        return null
    }

    /** 零尺寸排查：片长或片宽为零返回 E_ZERO_DIM；厚度为零合法，由 blank 包另行记档。 */
    private fun checkZeroDim(raw: RawScales): ArmorFormErrorCode? {
        if (raw.length == 0.0 || raw.width == 0.0) {
            return ArmorFormErrorCode.E_ZERO_DIM
        }
        return null
    }

    /** 叠量越界排查：叠量 ≥ 片长返回 E_OVERFLOW；叠量恰为片长时露出长度为零，一并拦入此码。 */
    private fun checkOverflow(raw: RawScales): ArmorFormErrorCode? {
        if (raw.overlap >= raw.length) {
            return ArmorFormErrorCode.E_OVERFLOW
        }
        return null
    }

    /** 极值排查：片长片宽越过 EXTREME_MIN/MAX 返回 E_EXTREME；辅助识别录入的离谱数值。 */
    private fun checkExtreme(raw: RawScales): ArmorFormErrorCode? {
        if (raw.length > EXTREME_MAX || raw.width > EXTREME_MAX) {
            return ArmorFormErrorCode.E_EXTREME
        }
        if (raw.length < EXTREME_MIN || raw.width < EXTREME_MIN) {
            return ArmorFormErrorCode.E_EXTREME
        }
        return null
    }

    /** 派生量计算：在已校验的合法入参上算主口径三项与备查量；纯函数，重复调用结果一致。 */
    private fun compute(raw: RawScales): ArmorFormOutcome {
        // 露出长度：片长扣掉被邻片压住的叠量，是面积类与活动度类比值的共同分子。
        val exposedLength = raw.length - raw.overlap
        // 名义面积：整片未扣叠压的面积，作为覆盖率比值的分母。
        val nominalArea = raw.length * raw.width
        // 露出面积：宽乘露出长度，扣压后的净面积。
        val exposedArea = raw.width * exposedLength
        // 覆盖率：露出面积比名义面积，几何上等价于露出长度比片长；夹紧到 [0,1] 防浮点越界。
        val coverage = clamp01(exposedArea / nominalArea)
        // 活动度：叠量占片长比例的补数，叠量为零即满活动度，叠量趋近片长即近僵死。
        val mobility = clamp01(1.0 - raw.overlap / raw.length)
        // 搭接率：叠量比片长，与活动度互补，专门衡量叠压密实程度。
        val overlapRatio = clamp01(raw.overlap / raw.length)
        // 等效厚度：搭接处尾片按叠量占比加权叠加一层，叠量为零时厚度保持不变。
        val eqThickness = raw.thickness * (1.0 + raw.overlap / raw.length)
        // 刚柔指数：厚度比片长，仅作记记排序参考；片长已在前面保证非零非微。
        val stiffness = raw.thickness / raw.length
        // 长宽比：片长比片宽，用于识别狭长片与方片；片宽已保证非零。
        val aspect = raw.length / raw.width
        return ArmorFormOutcome(
            coverage = coverage,
            mobility = mobility,
            eqThickness = eqThickness,
            nominalArea = nominalArea,
            exposedArea = exposedArea,
            overlapRatio = overlapRatio,
            stiffness = stiffness,
            aspect = aspect
        )
    }

    /** 比值夹紧工具：浮点可能给出 1.0000000002 或 -1e-16，统一夹到 [0,1]，适用所有占比类派生量。 */
    private fun clamp01(v: Double): Double {
        if (v < 0.0) return 0.0
        if (v > 1.0) return 1.0
        return v
    }

    /** 覆盖率分档：按露出占比归高/中/低三档；高档下界 COVERAGE_HIGH，中档下界 COVERAGE_MID。 */
    fun bandOf(coverage: Double): CoverageBand {
        if (coverage >= COVERAGE_HIGH) return CoverageBand.HIGH
        if (coverage >= COVERAGE_MID) return CoverageBand.MID
        return CoverageBand.LOW
    }

    /** 刚柔分档：按刚柔指数归软/中/刚三档；STIFF 下界 RIGIDITY_STIFF，MID 下界 RIGIDITY_MID，仅作记记展示，不代表现实性能。 */
    fun rigidityOf(stiffness: Double): Rigidity {
        if (stiffness >= RIGIDITY_STIFF) return Rigidity.STIFF
        if (stiffness >= RIGIDITY_MID) return Rigidity.MID
        return Rigidity.SOFT
    }
}
