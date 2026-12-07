package io.legado.app.core.host.pinholeblank

import kotlin.math.PI

/**
 * 六种兜底宿主：空釜身、零口径、负腹深、参数全 NaN、极巨、极微。
 *
 * 为什么兜底而不是抛异常：残缺料单在古籍抄录与口传尺寸里很常见，
 * 上层要的是一张可先排产的中性形制，而不是中断流程的异常；
 * 每种输入都映射到确定档位与确定回退值，重复调用结果一致。
 * 适用条件：输入可为任意 Double；判定顺序见 [blank] 注释。
 */
object PinHoleBlankHost {

    /** 形制有效，未命中兜底。 */
    const val CASE_VALID = 0

    /** 兜底档：空釜身，三尺寸全为零。 */
    const val CASE_EMPTY_BODY = 1

    /** 兜底档：零口径，口径为零而腹身非全空。 */
    const val CASE_ZERO_MOUTH = 2

    /** 兜底档：负腹深（含其余尺寸为负的残件）。 */
    const val CASE_NEGATIVE_DEPTH = 3

    /** 兜底档：参数全 NaN 或含无穷大等非有限值。 */
    const val CASE_ALL_NAN = 4

    /** 兜底档：极巨，任一尺寸超上限。 */
    const val CASE_TOO_HUGE = 5

    /** 兜底档：极微，任一正尺寸低于下限。 */
    const val CASE_TOO_TINY = 6

    /** 中性釜身回退口径（毫米）：取常见小釜口沿尺度。 */
    const val DEFAULT_MOUTH = 180.0

    /** 中性釜身回退腹径。 */
    const val DEFAULT_BELLY = 220.0

    /** 中性釜身回退腹深。 */
    const val DEFAULT_DEPTH = 120.0

    /** 尺寸下限：极微档判定阈值。 */
    const val MIN_DIM = 1.0

    /** 尺寸上限：极巨档判定阈值。 */
    const val MAX_DIM = 100000.0

    /**
     * 按输入落入兜底档位并装配确定对象。
     * 判定顺序：非有限 → 负尺寸 → 全零空身 → 零口径 → 极巨 → 极微 → 有效。
     * 顺序不能颠倒：例如全零若先判零口径会漏掉空釜身档；
     * 极微必须在极巨之后，避免负值先被极微接走（负值已归负尺寸档）。
     */
    fun blank(mouth: Double, belly: Double, depth: Double): PinHoleBlankModel {
        val finite = isFinite(mouth) && isFinite(belly) && isFinite(depth)
        return when (classifyCode(mouth, belly, depth)) {
            CASE_ALL_NAN -> recoverAll(CASE_ALL_NAN, mouth, belly, depth, finite)
            CASE_NEGATIVE_DEPTH -> recoverNegative(mouth, belly, depth, finite)
            CASE_EMPTY_BODY -> recoverAll(CASE_EMPTY_BODY, mouth, belly, depth, finite)
            CASE_ZERO_MOUTH -> recoverZeroMouth(mouth, belly, depth, finite)
            CASE_TOO_HUGE -> recoverClamp(CASE_TOO_HUGE, mouth, belly, depth, finite)
            CASE_TOO_TINY -> recoverClamp(CASE_TOO_TINY, mouth, belly, depth, finite)
            else -> PinHoleBlankModel(
                caseCode = CASE_VALID,
                caseLabel = "形制有效",
                mouthDiameter = mouth,
                bellyDiameter = belly,
                bellyDepth = depth,
                recoveredMouth = mouth,
                recoveredBelly = belly,
                recoveredDepth = depth,
                originalFinite = finite,
                recoveredVolume = cavityOf(mouth, belly, depth),
                note = "三尺寸落在有效区间，无需兜底"
            )
        }
    }

    /** 只判档位码：与 [blank] 同序，供统计与测试先看归属再取对象。 */
    fun classifyCode(mouth: Double, belly: Double, depth: Double): Int {
        if (!isFinite(mouth) || !isFinite(belly) || !isFinite(depth)) return CASE_ALL_NAN
        if (depth < 0.0 || mouth < 0.0 || belly < 0.0) return CASE_NEGATIVE_DEPTH
        if (mouth == 0.0 && belly == 0.0 && depth == 0.0) return CASE_EMPTY_BODY
        if (mouth == 0.0) return CASE_ZERO_MOUTH
        if (mouth > MAX_DIM || belly > MAX_DIM || depth > MAX_DIM) return CASE_TOO_HUGE
        if (mouth < MIN_DIM || belly < MIN_DIM || depth < MIN_DIM) return CASE_TOO_TINY
        return CASE_VALID
    }

    /** 非有限或全空身：三段全部回退中性值，不保留 NaN 进下游。 */
    private fun recoverAll(
        code: Int,
        mouth: Double,
        belly: Double,
        depth: Double,
        finite: Boolean
    ): PinHoleBlankModel = PinHoleBlankModel(
        caseCode = code,
        caseLabel = labelOf(code),
        mouthDiameter = mouth,
        bellyDiameter = belly,
        bellyDepth = depth,
        recoveredMouth = DEFAULT_MOUTH,
        recoveredBelly = DEFAULT_BELLY,
        recoveredDepth = DEFAULT_DEPTH,
        originalFinite = finite,
        recoveredVolume = cavityOf(DEFAULT_MOUTH, DEFAULT_BELLY, DEFAULT_DEPTH),
        note = noteOf(code)
    )

    /** 负尺寸：仅负向段回退中性值，其余段为正且有限时保留。 */
    private fun recoverNegative(
        mouth: Double,
        belly: Double,
        depth: Double,
        finite: Boolean
    ): PinHoleBlankModel {
        val rm = if (mouth >= 0.0) mouth else DEFAULT_MOUTH
        val rb = if (belly >= 0.0) belly else DEFAULT_BELLY
        val rd = if (depth >= 0.0) depth else DEFAULT_DEPTH
        return PinHoleBlankModel(
            caseCode = CASE_NEGATIVE_DEPTH,
            caseLabel = labelOf(CASE_NEGATIVE_DEPTH),
            mouthDiameter = mouth,
            bellyDiameter = belly,
            bellyDepth = depth,
            recoveredMouth = rm,
            recoveredBelly = rb,
            recoveredDepth = rd,
            originalFinite = finite,
            recoveredVolume = cavityOf(rm, rb, rd),
            note = noteOf(CASE_NEGATIVE_DEPTH)
        )
    }

    /** 零口径：口径回退中性值，腹径腹深为正则保留。 */
    private fun recoverZeroMouth(
        mouth: Double,
        belly: Double,
        depth: Double,
        finite: Boolean
    ): PinHoleBlankModel {
        val rb = if (belly >= 0.0) belly else DEFAULT_BELLY
        val rd = if (depth >= 0.0) depth else DEFAULT_DEPTH
        return PinHoleBlankModel(
            caseCode = CASE_ZERO_MOUTH,
            caseLabel = labelOf(CASE_ZERO_MOUTH),
            mouthDiameter = mouth,
            bellyDiameter = belly,
            bellyDepth = depth,
            recoveredMouth = DEFAULT_MOUTH,
            recoveredBelly = rb,
            recoveredDepth = rd,
            originalFinite = finite,
            recoveredVolume = cavityOf(DEFAULT_MOUTH, rb, rd),
            note = noteOf(CASE_ZERO_MOUTH)
        )
    }

    /** 极巨 / 极微：逐段夹到 [MIN_DIM, MAX_DIM]，超界段落边界，其余保留。 */
    private fun recoverClamp(
        code: Int,
        mouth: Double,
        belly: Double,
        depth: Double,
        finite: Boolean
    ): PinHoleBlankModel {
        val rm = clamp(mouth)
        val rb = clamp(belly)
        val rd = clamp(depth)
        return PinHoleBlankModel(
            caseCode = code,
            caseLabel = labelOf(code),
            mouthDiameter = mouth,
            bellyDiameter = belly,
            bellyDepth = depth,
            recoveredMouth = rm,
            recoveredBelly = rb,
            recoveredDepth = rd,
            originalFinite = finite,
            recoveredVolume = cavityOf(rm, rb, rd),
            note = noteOf(code)
        )
    }

    /** 单段夹取：低于下限取下限，高于上限取上限，有限正值原样。 */
    private fun clamp(v: Double): Double = when {
        v.isNaN() || v.isInfinite() -> DEFAULT_MOUTH
        v < MIN_DIM -> MIN_DIM
        v > MAX_DIM -> MAX_DIM
        else -> v
    }

    /** 回退形制腔容积估算：圆台公式，三径为正才计入，否则落零。 */
    private fun cavityOf(mouth: Double, belly: Double, depth: Double): Double {
        if (mouth <= 0.0 || belly <= 0.0 || depth <= 0.0) return 0.0
        val m2 = mouth * mouth
        val b2 = belly * belly
        return PI * depth / 12.0 * (m2 + mouth * belly + b2)
    }

    /** 有限性判断：NaN 与无穷大都归非有限档。 */
    private fun isFinite(v: Double): Boolean = !v.isNaN() && !v.isInfinite()

    /** 档位码到中文名的对照。 */
    private fun labelOf(code: Int): String = when (code) {
        CASE_EMPTY_BODY -> "空釜身"
        CASE_ZERO_MOUTH -> "零口径"
        CASE_NEGATIVE_DEPTH -> "负腹深"
        CASE_ALL_NAN -> "参数全 NaN"
        CASE_TOO_HUGE -> "极巨"
        CASE_TOO_TINY -> "极微"
        else -> "未知兜底档"
    }

    /** 档位到人读注记的对照，写清回退口径。 */
    private fun noteOf(code: Int): String = when (code) {
        CASE_EMPTY_BODY -> "三尺寸全零，按中性釜身 ${DEFAULT_MOUTH}/${DEFAULT_BELLY}/${DEFAULT_DEPTH} 排产"
        CASE_ZERO_MOUTH -> "口径为零，回退中性口径 ${DEFAULT_MOUTH}"
        CASE_NEGATIVE_DEPTH -> "尺寸为负，负向段回退中性值，不把负值带入排产"
        CASE_ALL_NAN -> "参数非有限，三段全部回退中性釜身"
        CASE_TOO_HUGE -> "尺寸超上限，逐段夹回 ${MAX_DIM} 以内"
        CASE_TOO_TINY -> "尺寸低于下限，逐段抬到 ${MIN_DIM} 以上"
        else -> "无兜底注记"
    }

    /** 六种兜底档码清单：供统计分布逐档对照。 */
    fun blankCases(): List<Int> = listOf(
        CASE_EMPTY_BODY, CASE_ZERO_MOUTH, CASE_NEGATIVE_DEPTH,
        CASE_ALL_NAN, CASE_TOO_HUGE, CASE_TOO_TINY
    )

    /** 中性回退尺寸三元组：供界面统一展示兜底基准。 */
    fun defaultDimensions(): Triple<Double, Double, Double> =
        Triple(DEFAULT_MOUTH, DEFAULT_BELLY, DEFAULT_DEPTH)

    /** 回退值是否整段取中性默认：全默认件供排产优先消化。 */
    fun isDefaultRecovered(model: PinHoleBlankModel): Boolean =
        model.recoveredMouth == DEFAULT_MOUTH &&
            model.recoveredBelly == DEFAULT_BELLY &&
            model.recoveredDepth == DEFAULT_DEPTH

    /** 档位码到标签的对外只读接口：统计与界面回显统一走此口径。 */
    fun caseLabelOf(code: Int): String = labelOf(code)
}
