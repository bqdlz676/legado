package io.legado.app.core.host.sealcarveform

/**
 * 形制测算统计件：累计成功失败次数、错误码分流与最近一次几何量快照。
 * 为什么用 data class：统计件只做值携带，equals/hashCode 交给编译器，禁止手写。
 * 空态用 NaN 作为缺省几何量哨兵，而不是 null，保证字段永不悬空。
 */
data class SealcarveFormStats(
    val totalEval: Int,
    val successCount: Int,
    val failureCount: Int,
    val oversizeCount: Int,
    val undersizeCount: Int,
    val nanCount: Int,
    val invalidCount: Int,
    val fitCount: Int,
    val sumInnerSideMm: Double,
    val sumVolumeMm3: Double,
    val lastInnerSideMm: Double,
    val lastVolumeMm3: Double,
    val lastBorderMm: Double,
    val lastFailedCode: FormErrorCode?
) {

    /** 成功率：分母为总次数；totalEval 为 0 时直接返回 0，避免除零。 */
    fun successRate(): Double {
        if (totalEval <= 0) return 0.0
        return successCount.toDouble() / totalEval.toDouble()
    }

    /** 失败率：与成功率互补，口径同为 totalEval 作分母。 */
    fun failureRate(): Double {
        if (totalEval <= 0) return 0.0
        return failureCount.toDouble() / totalEval.toDouble()
    }

    /** 平均内膛边长：仅累计成功布局；无成功记录时返回 NaN 哨兵。 */
    fun averageInnerSideMm(): Double {
        if (successCount <= 0) return Double.NaN
        return sumInnerSideMm / successCount.toDouble()
    }

    /** 平均毛体积：口径同平均内膛，按成功次数均摊。 */
    fun averageVolumeMm3(): Double {
        if (successCount <= 0) return Double.NaN
        return sumVolumeMm3 / successCount.toDouble()
    }

    /** 排版容字率：成功布局中排得下字的比例，分母为成功次数。 */
    fun fitRate(): Double {
        if (successCount <= 0) return 0.0
        return fitCount.toDouble() / successCount.toDouble()
    }

    /** 快照自身：统计件不可变，对外返回当前值副本。 */
    fun snapshot(): SealcarveFormStats = this

    companion object {

        /** 空统计：零计数，几何量用 NaN 哨兵，错误码缺省。 */
        val Empty = SealcarveFormStats(
            totalEval = 0,
            successCount = 0,
            failureCount = 0,
            oversizeCount = 0,
            undersizeCount = 0,
            nanCount = 0,
            invalidCount = 0,
            fitCount = 0,
            sumInnerSideMm = 0.0,
            sumVolumeMm3 = 0.0,
            lastInnerSideMm = Double.NaN,
            lastVolumeMm3 = Double.NaN,
            lastBorderMm = Double.NaN,
            lastFailedCode = null
        )

        /**
         * 按一次测算结果累计出新统计；fit 结论由宿主布局反推是否容字。
         * 为什么返回新对象而不是就地改：保持统计件值语义，回放与比对时不会串改历史。
         */
        fun record(prev: SealcarveFormStats, result: FormResult, fits: Boolean): SealcarveFormStats {
            return when (result) {
                is FormResult.Success -> SealcarveFormStats(
                    totalEval = prev.totalEval + 1,
                    successCount = prev.successCount + 1,
                    failureCount = prev.failureCount,
                    oversizeCount = prev.oversizeCount,
                    undersizeCount = prev.undersizeCount,
                    nanCount = prev.nanCount,
                    invalidCount = prev.invalidCount,
                    fitCount = prev.fitCount + if (fits) 1 else 0,
                    sumInnerSideMm = prev.sumInnerSideMm + result.layout.innerSideMm,
                    sumVolumeMm3 = prev.sumVolumeMm3 + result.layout.stoneVolumeMm3,
                    lastInnerSideMm = result.layout.innerSideMm,
                    lastVolumeMm3 = result.layout.stoneVolumeMm3,
                    lastBorderMm = result.layout.borderWidthMm,
                    lastFailedCode = null
                )
                is FormResult.Failure -> {
                    val (over, under, nan, invalid) = breakdown(result.code)
                    SealcarveFormStats(
                        totalEval = prev.totalEval + 1,
                        successCount = prev.successCount,
                        failureCount = prev.failureCount + 1,
                        oversizeCount = prev.oversizeCount + over,
                        undersizeCount = prev.undersizeCount + under,
                        nanCount = prev.nanCount + nan,
                        invalidCount = prev.invalidCount + invalid,
                        fitCount = prev.fitCount,
                        sumInnerSideMm = prev.sumInnerSideMm,
                        sumVolumeMm3 = prev.sumVolumeMm3,
                        lastInnerSideMm = prev.lastInnerSideMm,
                        lastVolumeMm3 = prev.lastVolumeMm3,
                        lastBorderMm = prev.lastBorderMm,
                        lastFailedCode = result.code
                    )
                }
            }
        }

        /** 错误码分流：把七种码归到四个可累计的桶里，便于统计看板收敛。 */
        private fun breakdown(code: FormErrorCode): Quad {
            return when (code) {
                FormErrorCode.OVERSIZE -> Quad(1, 0, 0, 0)
                FormErrorCode.UNDERSIZE -> Quad(0, 1, 0, 0)
                FormErrorCode.NOT_A_NUMBER -> Quad(0, 0, 1, 0)
                else -> Quad(0, 0, 0, 1)
            }
        }
    }

    /** 分流计数内部载体：四项分别对应超界、不足、非数、其他非法。 */
    private data class Quad(val over: Int, val under: Int, val nan: Int, val invalid: Int)
}
