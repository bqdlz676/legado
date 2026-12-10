package io.legado.app.core.host.brocadeform

/**
 * 折算结果外壳：code != [FormCode.OK] 时 model 回落到 [FORM_EMPTY_MODEL]，
 * 调用方先判码再取数；外壳内不放 null。
 */
data class FormOutcome(
    val code: Int,
    val message: String,
    val model: BrocadeFormModel
)

/**
 * 锦幅形制折算入口。
 *
 * 校验顺序（先脏值、后负号、再零值、最后上限）：
 * 1. NaN / 无穷先拦截——浮点脏值一旦进入乘法，结果会静默变成 NaN，事后难以追查；
 * 2. 负数拦截——幅宽、纬密、经线数、匹长在物理上都不可为负；
 * 3. 零值逐档拦截，错误码区分退化原因，便于上层分别给提示；
 * 4. 上限拦截——超上限判溢出，不做截断静默默认。
 *
 * 除零保护：所有除法先判分母是否为 0；纬密为 0 在第 3 步已被挡回。
 */
class BrocadeFormHost {

    /**
     * 折算一条锦幅。
     *
     * @param widthCm 门幅（cm），必填
     * @param density 纬密（根/cm），必填
     * @param warpEnds 经线数（根），必填
     * @param lengthCm 匹长（cm）；缺省按方幅约定取门幅——三个必填输入不含匹长，
     *   方幅是可复现的缺省约定，显式传入即可覆盖
     */
    fun compute(
        widthCm: Double,
        density: Double,
        warpEnds: Long,
        lengthCm: Double = widthCm
    ): FormOutcome {
        if (isDirty(widthCm) || isDirty(density) || isDirty(lengthCm)) {
            return fail(FormCode.ERR_NAN, "入参含 NaN 或无穷", widthCm, density, warpEnds, lengthCm)
        }
        if (widthCm < 0.0 || density < 0.0 || warpEnds < 0L || lengthCm < 0.0) {
            return fail(FormCode.ERR_NEGATIVE, "存在负参数", widthCm, density, warpEnds, lengthCm)
        }
        if (widthCm == 0.0) {
            return fail(FormCode.ERR_ZERO_WIDTH, "门幅为 0", widthCm, density, warpEnds, lengthCm)
        }
        if (density == 0.0) {
            return fail(FormCode.ERR_ZERO_DENSITY, "纬密为 0", widthCm, density, warpEnds, lengthCm)
        }
        if (lengthCm == 0.0) {
            return fail(FormCode.ERR_ZERO_LENGTH, "匹长为 0", widthCm, density, warpEnds, lengthCm)
        }
        if (widthCm > FORM_MAX_WIDTH_CM || density > FORM_MAX_DENSITY ||
            warpEnds > FORM_MAX_WARP_ENDS || lengthCm > FORM_MAX_LENGTH_CM
        ) {
            return fail(FormCode.ERR_OVERFLOW, "超过注记上限", widthCm, density, warpEnds, lengthCm)
        }

        val area = widthCm * lengthCm
        val wefts = density * lengthCm
        val warpLength = warpEnds * lengthCm
        val warpDensity = if (widthCm != 0.0) warpEnds / widthCm else 0.0

        val model = BrocadeFormModel(
            widthCm = widthCm,
            density = density,
            warpEnds = warpEnds,
            lengthCm = lengthCm,
            areaCm2 = area,
            totalWefts = wefts,
            warpLengthCm = warpLength,
            warpDensity = warpDensity
        )
        return FormOutcome(FormCode.OK, "ok", model)
    }

    /** 批量折算：逐条独立判码，单条失败不影响其余；返回与入参等长的外壳列表 */
    fun computeBatch(entries: List<FormInput>): List<FormOutcome> =
        entries.map { entry ->
            compute(entry.widthCm, entry.density, entry.warpEnds, entry.lengthCm)
        }

    /** 把一条结果复算成另一个匹长下的量：面积与投纬随匹长线性缩放，经线总长同理 */
    fun rescaleByLength(base: BrocadeFormModel, newLengthCm: Double): FormOutcome {
        if (isDirty(newLengthCm) || newLengthCm < 0.0 || newLengthCm == 0.0) {
            return fail(FormCode.ERR_NEGATIVE, "新匹长非法", base.widthCm, base.density, base.warpEnds, newLengthCm)
        }
        if (newLengthCm > FORM_MAX_LENGTH_CM) {
            return fail(FormCode.ERR_OVERFLOW, "新匹长超上限", base.widthCm, base.density, base.warpEnds, newLengthCm)
        }
        val ratio = if (base.lengthCm > 0.0) newLengthCm / base.lengthCm else 0.0
        val model = base.copy(
            lengthCm = newLengthCm,
            areaCm2 = base.widthCm * newLengthCm,
            totalWefts = base.density * newLengthCm,
            warpLengthCm = base.warpEnds * newLengthCm,
            warpDensity = base.warpDensity
        )
        return FormOutcome(FormCode.OK, "rescale ratio=$ratio", model)
    }

    private fun isDirty(v: Double): Boolean = v.isNaN() || v.isInfinite()

    private fun fail(
        code: Int,
        message: String,
        widthCm: Double,
        density: Double,
        warpEnds: Long,
        lengthCm: Double
    ): FormOutcome {
        val echo = BrocadeFormModel(
            widthCm = widthCm,
            density = density,
            warpEnds = warpEnds,
            lengthCm = lengthCm,
            areaCm2 = 0.0,
            totalWefts = 0.0,
            warpLengthCm = 0.0,
            warpDensity = 0.0
        )
        return FormOutcome(code, message, echo)
    }
}

/** 批量折算的入参条目；匹长为 null 时走方幅缺省 */
data class FormInput(
    val widthCm: Double,
    val density: Double,
    val warpEnds: Long,
    val lengthCm: Double = widthCm
)
