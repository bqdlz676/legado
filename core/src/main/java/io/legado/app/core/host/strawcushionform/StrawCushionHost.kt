package io.legado.app.core.host.strawcushionform

import kotlin.math.PI

/**
 * 蒲团形制 Host：由直径、厚度、绳径推算需绳总长、盘圈数与坐面承压面积。
 * 适用条件：草绳截面按圆处理、盘绕紧密无压缩损耗；超出区间一律返回错误码，不抛异常。
 */
class StrawCushionHost {

    /**
     * 主入口：形制换算。任何非法入参都返回带错误码的结果对象，几何量退化为 0.0。
     * 校验顺序刻意为先有限性、再非正、最后区间：除零风险必须在除法之前排除。
     */
    fun compute(input: StrawCushionFormInput): StrawCushionFormResult {
        val d = input.diameterCm
        val h = input.thicknessCm
        val r = input.ropeDiameterCm

        // 先拦非有限值：NaN/Infinite 参与几何公式会污染全部结果，必须在乘除之前剔除。
        if (!isFinite(d)) {
            return fail(StrawCushionFormResult.CODE_DIAMETER_NAN, "直径非有限值", input)
        }
        if (!isFinite(h)) {
            return fail(StrawCushionFormResult.CODE_THICKNESS_NAN, "厚度非有限值", input)
        }
        if (!isFinite(r)) {
            return fail(StrawCushionFormResult.CODE_ROPE_NAN, "绳径非有限值", input)
        }

        // 绳径≤0 单独先拦：长度公式要除以 r²，不拦会触发除零或无穷大。
        if (r <= 0.0) {
            return fail(StrawCushionFormResult.CODE_ROPE_RANGE, "绳径必须大于 0", input)
        }
        if (d <= 0.0) {
            return fail(StrawCushionFormResult.CODE_DIAMETER_RANGE, "直径必须大于 0", input)
        }
        if (h <= 0.0) {
            return fail(StrawCushionFormResult.CODE_THICKNESS_RANGE, "厚度必须大于 0", input)
        }

        // 区间校验：下限保证可成型，上限保证在常规手作尺寸内；越界不换算，直接报错码。
        if (d < StrawCushionFormResult.DIAMETER_MIN || d > StrawCushionFormResult.DIAMETER_MAX) {
            return fail(StrawCushionFormResult.CODE_DIAMETER_RANGE, "直径超出合理区间", input)
        }
        if (h < StrawCushionFormResult.THICKNESS_MIN || h > StrawCushionFormResult.THICKNESS_MAX) {
            return fail(StrawCushionFormResult.CODE_THICKNESS_RANGE, "厚度超出合理区间", input)
        }
        if (r < StrawCushionFormResult.ROPE_MIN || r > StrawCushionFormResult.ROPE_MAX) {
            return fail(StrawCushionFormResult.CODE_ROPE_RANGE, "绳径超出合理区间", input)
        }

        // 需绳总长：蒲团圆柱体积 ÷ 单绳截面圆面积。
        // V = π(D/2)²H，绳截面 = π(r/2)²，两式相除 π 与 1/4 同时约去，得 L = D²H/r²。
        val ropeLength = (d * d * h) / (r * r)

        // 盘圈数：厚度方向每叠一圈占一个绳径高度，故叠层圈数 = H/r；
        // 径向盘绕密度由坐面面积与绳径共同约束，不在本字段重复计。
        val coilTurns = h / r

        // 坐面承压面积：圆形坐面 π(D/2)²，承压按整面均布估算，不扣中心收口区。
        val seatArea = PI * (d / 2.0) * (d / 2.0)

        return StrawCushionFormResult(
            valid = true,
            errorCode = StrawCushionFormResult.CODE_OK,
            errorMessage = "ok",
            ropeLengthCm = ropeLength,
            coilTurns = coilTurns,
            seatAreaCm2 = seatArea,
            diameterCm = d,
            thicknessCm = h,
            ropeDiameterCm = r
        )
    }

    /**
     * 径向可排绳根数：半径方向能并排多少根草绳，(D/2)/r。
     * 适用条件：与叠层圈数互补，前者看厚度、本方法看盘面；只作工艺估算，不参与总长公式。
     */
    fun radialCoilCount(input: StrawCushionFormInput): Double {
        if (!isFinite(input.ropeDiameterCm) || input.ropeDiameterCm <= 0.0) {
            return 0.0
        }
        return (input.diameterCm / 2.0) / input.ropeDiameterCm
    }

    /**
     * 径厚比 D/H：判断蒲团偏扁还是偏鼓。比值越大越扁，越小越鼓；越界只给提示，不改换算结果。
     * 适用条件：直径与厚度均为正数；非正数回 0.0，避免上层拿无穷大去比较。
     */
    fun proportionRatio(input: StrawCushionFormInput): Double {
        if (input.thicknessCm <= 0.0 || !isFinite(input.diameterCm)) {
            return 0.0
        }
        return input.diameterCm / input.thicknessCm
    }

    /**
     * 成捆数量：需绳总长按每捆标准长度折算，向上取整，保证用料估足不欠。
     * @param bundleLengthCm 每捆绳标准长度，默认 500 厘米；非有限或非正数回 0 捆，防除零。
     */
    fun estimateBundleCount(ropeLengthCm: Double, bundleLengthCm: Double = 500.0): Int {
        if (!isFinite(ropeLengthCm) || !isFinite(bundleLengthCm) ||
            ropeLengthCm <= 0.0 || bundleLengthCm <= 0.0
        ) {
            return 0
        }
        val raw = ropeLengthCm / bundleLengthCm
        return kotlin.math.ceil(raw).toInt()
    }

    /**
     * 坐面平均压强：荷载公斤数除以坐面面积，单位 kg/cm²。
     * 适用条件：荷载非负；面积由形制结果给出。荷载非法回 0.0，不抛异常。
     */
    fun seatPressure(loadKg: Double, result: StrawCushionFormResult): Double {
        if (!result.valid || result.seatAreaCm2 <= 0.0 || loadKg < 0.0 || !isFinite(loadKg)) {
            return 0.0
        }
        return loadKg / result.seatAreaCm2
    }

    /**
     * 形制一句话描述：把直径、厚度、绳径与用料串成可读文本，供卡片与报告引用。
     * 非法结果固定回“形制待核”，不拼接脏数值。
     */
    fun describeForm(result: StrawCushionFormResult): String {
        if (!result.valid) {
            return "形制待核：" + result.errorMessage
        }
        return "直径%.1fcm 厚%.1fcm 绳径%.2fcm，需绳%.0fcm，叠层%.1f圈".format(
            result.diameterCm,
            result.thicknessCm,
            result.ropeDiameterCm,
            result.ropeLengthCm,
            result.coilTurns
        )
    }

    /** 是否紧实：叠层圈数达到厚度/绳径的理论值即视为紧实，供排工艺时挑厚料。 */
    fun isCompact(result: StrawCushionFormResult): Boolean {
        return result.valid && result.coilTurns >= 1.0
    }

    /** 非法结果构造器：几何量统一归零，避免调用方读到上一次残留的脏值。 */
    private fun fail(code: Int, message: String, input: StrawCushionFormInput): StrawCushionFormResult {
        return StrawCushionFormResult(
            valid = false,
            errorCode = code,
            errorMessage = message,
            ropeLengthCm = 0.0,
            coilTurns = 0.0,
            seatAreaCm2 = 0.0,
            diameterCm = input.diameterCm,
            thicknessCm = input.thicknessCm,
            ropeDiameterCm = input.ropeDiameterCm
        )
    }

    /** 有限性判断：NaN 与正负无穷都视为不可用。 */
    private fun isFinite(value: Double): Boolean = !value.isNaN() && !value.isInfinite()
}
