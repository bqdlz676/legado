package io.legado.app.core.host.memorialarchform

/** 计算结果密封类：Ok 携带模型，Err 携带错误码与说明；两态都是确定对象，调用方按分支取数。 */
sealed class ArchFormResult {
    /** 折算成功：携带已通过校验的形制模型。 */
    data class Ok(val model: ArchFormModel) : ArchFormResult()

    /** 折算失败：携带错误码与中文说明，不携带 null 模型。 */
    data class Err(val code: ArchFormErrorCode, val message: String) : ArchFormResult()
}

/** 判级报告结果密封类：Ok 携带报告，Err 复用折算错误码，保证失败原因可回溯。 */
sealed class ReportResult {
    /** 判级成功：携带含两段判级的报告。 */
    data class Ok(val report: ArchFormReport) : ReportResult()

    /** 判级失败：折算阶段已拦截，直接回传原错误码与说明。 */
    data class Err(val code: ArchFormErrorCode, val message: String) : ReportResult()
}

/**
 * 牌坊形制折算宿主：把开间数、檐高、柱径折算为通面阔、高宽比、柱长细比，
 * 并在数值之上给出高宽比与长细比两段判级。
 * 设计取向：越界一律返回 Err 错误码，方法体内不抛异常；调用方无需 try-catch。
 */
class ArchFormHost {

    /**
     * 主入口：三项输入折算为形制注记。
     * @param bays 开间数，合法区间 1..9
     * @param eaveHeight 檐高（米），合法区间见常量对象
     * @param columnDiameter 柱径（米），合法区间见常量对象
     * @return 确定的 Ok 或 Err，永不为 null
     */
    fun compute(
        bays: Int,
        eaveHeight: Double,
        columnDiameter: Double
    ): ArchFormResult {
        // 第一步前置排 NaN：NaN 参与大小比较恒为 false，若放进区间校验会被漏判，
        // 因此先用 isNaN 单独拦截，保证后续除法不会得到 NaN 结果。
        if (eaveHeight.isNaN() || columnDiameter.isNaN()) {
            return ArchFormResult.Err(
                ArchFormErrorCode.NAN_INPUT,
                "檐高或柱径为 NaN，无法折算形制"
            )
        }

        // 开间数校验：Int 不存在 NaN，只判数值区间；非正或越界都归 INVALID_BAYS。
        if (bays < ArchFormConstants.MIN_BAYS || bays > ArchFormConstants.MAX_BAYS) {
            return ArchFormResult.Err(
                ArchFormErrorCode.INVALID_BAYS,
                "开间数 $bays 超出 ${ArchFormConstants.MIN_BAYS}..${ArchFormConstants.MAX_BAYS} 区间"
            )
        }

        // 檐高校验：先排区间外；为负、为零、超巨值都在此拦截，避免除出负宽比。
        if (eaveHeight < ArchFormConstants.MIN_HEIGHT || eaveHeight > ArchFormConstants.MAX_HEIGHT) {
            return ArchFormResult.Err(
                ArchFormErrorCode.INVALID_HEIGHT,
                "檐高 $eaveHeight 超出合法区间"
            )
        }

        // 柱径校验：柱径为零会让长细比除零，故下限校验必须在除法之前完成。
        if (columnDiameter < ArchFormConstants.MIN_DIAMETER ||
            columnDiameter > ArchFormConstants.MAX_DIAMETER
        ) {
            return ArchFormResult.Err(
                ArchFormErrorCode.INVALID_DIAMETER,
                "柱径 $columnDiameter 超出合法区间"
            )
        }

        // 通面阔 = 间数 × 单间基准面阔；基准值集中在常量对象，便于统一调整。
        val overallWidth = bays * ArchFormConstants.BASE_BAY_WIDTH

        // 高宽比：檐高除以通面阔；两者均已校验为正，分母不会为零。
        val heightWidthRatio = eaveHeight / overallWidth

        // 柱长细比：以檐高近似柱长（牌坊立柱高度接近檐口高度），再除以柱径。
        val columnSlenderness = eaveHeight / columnDiameter

        // 二阶校验：折算结果仍须为有限值且长细比在常理区间；异常数据回 Err，
        // 不把失衡数值写进模型流到上层。
        if (!heightWidthRatio.isFinite() || !columnSlenderness.isFinite()) {
            return ArchFormResult.Err(
                ArchFormErrorCode.OUT_OF_RANGE,
                "折算结果非有限值，形制失衡"
            )
        }
        if (columnSlenderness > ArchFormConstants.MAX_SLENDERNESS) {
            return ArchFormResult.Err(
                ArchFormErrorCode.OUT_OF_RANGE,
                "柱长细比 $columnSlenderness 超过常理上限"
            )
        }

        return ArchFormResult.Ok(
            ArchFormModel(
                bays = bays,
                eaveHeight = eaveHeight,
                columnDiameter = columnDiameter,
                overallWidth = overallWidth,
                heightWidthRatio = heightWidthRatio,
                columnSlenderness = columnSlenderness
            )
        )
    }

    /**
     * 判级入口：先复用 compute 完成校验与折算，再对两段比值打判级。
     * 折算失败时直接回传原错误码，不重复判级，保证失败口径与 compute 一致。
     */
    fun report(
        bays: Int,
        eaveHeight: Double,
        columnDiameter: Double
    ): ReportResult {
        return when (val base = compute(bays, eaveHeight, columnDiameter)) {
            is ArchFormResult.Ok -> {
                val model = base.model
                ReportResult.Ok(
                    ArchFormReport(
                        model = model,
                        heightVerdict = judgeHeight(model.heightWidthRatio),
                        slendernessVerdict = judgeSlenderness(model.columnSlenderness),
                        bayWidth = ArchFormConstants.BASE_BAY_WIDTH
                    )
                )
            }
            is ArchFormResult.Err -> ReportResult.Err(base.code, base.message)
        }
    }

    /**
     * 批量折算：逐条送入输入列表，返回与入参等长的结果列表；
     * 单条失败不影响其余条目，列表内每项都是确定对象。
     */
    fun computeAll(inputs: List<FormInput>): List<ArchFormResult> {
        return inputs.map { input ->
            compute(input.bays, input.eaveHeight, input.columnDiameter)
        }
    }

    /** 高宽比判级：阈值分界点归属写死在分支，小于扁阔上限归扁阔，余类推。 */
    private fun judgeHeight(ratio: Double): HeightVerdict {
        return when {
            ratio < ArchFormConstants.RATIO_BROAD_MAX -> HeightVerdict.BROAD
            ratio < ArchFormConstants.RATIO_TALL_MIN -> HeightVerdict.BALANCED
            else -> HeightVerdict.TALL
        }
    }

    /** 长细比判级：按粗壮 / 适中 / 纤弱三档分界，分界值归入较高一档。 */
    private fun judgeSlenderness(ratio: Double): SlendernessVerdict {
        return when {
            ratio < ArchFormConstants.SLENDER_STOUT_MAX -> SlendernessVerdict.STOUT
            ratio < ArchFormConstants.SLENDER_MODERATE_MAX -> SlendernessVerdict.MODERATE
            else -> SlendernessVerdict.SLENDER
        }
    }
}
