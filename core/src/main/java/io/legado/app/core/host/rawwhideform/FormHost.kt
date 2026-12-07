package io.legado.app.core.host.rawwhideform

// Host 层：把 Model 的纯函数串成一次完整估算。
// 约定：任何入参问题都转成 FormCode，不抛异常；折算顺序固定为
// 校验 → 体积 → 毛重 → 净重 → 渗透 → 成革率 → 成革量，便于逐段留档。

/** 生皮形制估算主机；无外部状态，重复调用同一入参得到同一结果（幂等）。 */
class FormHost {

    /**
     * 校验入参并返回错误码。
     * 判定顺序为什么先查 NaN：NaN 参与比较会全部失真，必须在范围判断之前拦掉；
     * 再查零值（空皮张 / 零厚度），最后才查区间越界。
     */
    fun validate(input: FormInput): FormCode {
        if (!FormMath.isFiniteValue(input.areaSquareMeter)) return FormCode.AREA_NAN
        if (!FormMath.isFiniteValue(input.thicknessMm)) return FormCode.THICKNESS_NAN
        if (!FormMath.isFiniteValue(input.moistureRatio)) return FormCode.MOISTURE_NAN
        if (input.areaSquareMeter == 0.0) return FormCode.AREA_ZERO
        if (input.thicknessMm == 0.0) return FormCode.THICKNESS_ZERO
        if (input.areaSquareMeter < FormConstants.AREA_MIN || input.areaSquareMeter > FormConstants.AREA_MAX) {
            return FormCode.AREA_OUT_OF_RANGE
        }
        if (input.thicknessMm < FormConstants.THICK_MIN || input.thicknessMm > FormConstants.THICK_MAX) {
            return FormCode.THICKNESS_OUT_OF_RANGE
        }
        if (input.moistureRatio < FormConstants.MOIST_MIN || input.moistureRatio > FormConstants.MOIST_MAX) {
            return FormCode.MOISTURE_OUT_OF_RANGE
        }
        return FormCode.OK
    }

    /** 错误码对应的一句注记，固定文案便于留档比对，不随样本漂移。 */
    fun noteFor(code: FormCode): String = when (code) {
        FormCode.OK -> "形制参数在作坊经验区间内，折算可作史注参考。"
        FormCode.AREA_NAN -> "面积非有限数，皮张形制无法成立。"
        FormCode.THICKNESS_NAN -> "厚度非有限数，体积折算中止。"
        FormCode.MOISTURE_NAN -> "含水率非有限数，净重与成革率中止。"
        FormCode.AREA_ZERO -> "面积为零，按空皮张留档，不做除零折算。"
        FormCode.THICKNESS_ZERO -> "厚度为零，体积退化为零，按残片留档。"
        FormCode.AREA_OUT_OF_RANGE -> "面积超出单张皮经验上下限，疑似残片或拼幅。"
        FormCode.THICKNESS_OUT_OF_RANGE -> "厚度超出经验上下限，透鞣条件不足。"
        FormCode.MOISTURE_OUT_OF_RANGE -> "含水率超出鲜皮经验区间，皮态存疑。"
    }

    /**
     * 对单张皮完成全段折算。
     * 越界样本走 invalid 工厂落零值；合法样本逐段调用 FormMath，
     * 任一段都不做隐式兜底，保证结果可逐段回溯。
     */
    fun compute(input: FormInput): FormModel {
        val code = validate(input)
        if (code != FormCode.OK) {
            return FormModel.invalid(input, code, noteFor(code))
        }
        val volume = FormMath.volumeCubicMeter(input.areaSquareMeter, input.thicknessMm)
        val gross = FormMath.grossWeight(volume)
        val net = FormMath.netWeight(gross, input.moistureRatio)
        val ratio = FormMath.penetrationRatio(input.moistureRatio)
        val penetration = input.thicknessMm * ratio
        val yield = FormMath.estimateYield(input.thicknessMm, input.moistureRatio)
        val finished = net * yield
        return FormModel.valid(
            input,
            gross,
            net,
            penetration,
            yield,
            finished,
            noteFor(FormCode.OK)
        )
    }

    /** 批量折算：保持入参顺序，残缺样本带码留在结果里，不丢弃。 */
    fun batchCompute(inputs: List<FormInput>): List<FormModel> =
        inputs.map { compute(it) }

    /** 只取估算可用的样本，供排序与汇总使用。 */
    fun validOnly(models: List<FormModel>): List<FormModel> =
        models.filter { it.usable }

    /** 只取带错误码的样本，供留档复盘。 */
    fun invalidOnly(models: List<FormModel>): List<FormModel> =
        models.filter { !it.usable }

    /** 厚度分档：薄 / 中 / 厚，档界取经验区间三分；非法厚度归入残档。 */
    fun thicknessBand(model: FormModel): String = when {
        !model.usable -> "残"
        model.input.thicknessMm < 1.5 -> "薄"
        model.input.thicknessMm <= 4.0 -> "中"
        else -> "厚"
    }

    /** 含水率分档：偏干 / 适中 / 偏湿，档界对应纤维膨胀的作坊经验分界。 */
    fun moistureBand(model: FormModel): String = when {
        !model.usable -> "存疑"
        model.input.moistureRatio < 0.35 -> "偏干"
        model.input.moistureRatio <= 0.60 -> "适中"
        else -> "偏湿"
    }

    /** 成革率分档：低 / 平 / 高，阈值对应基准成革率上下浮动两成。 */
    fun yieldBand(model: FormModel): String = when {
        !model.usable -> "无档"
        model.yieldRatio < FormConstants.BASE_YIELD * 0.8 -> "低"
        model.yieldRatio <= FormConstants.BASE_YIELD * 1.2 -> "平"
        else -> "高"
    }

    /** 两张皮是否形制等价：入参三值逐一相等即视为同一样本，用于幂等与去重比对。 */
    fun sameShape(a: FormModel, b: FormModel): Boolean =
        a.input.areaSquareMeter == b.input.areaSquareMeter &&
            a.input.thicknessMm == b.input.thicknessMm &&
            a.input.moistureRatio == b.input.moistureRatio &&
            a.code == b.code

    /** 成革量排序键：可用样本按成革量从大到小，残缺样本沉底。 */
    fun finishedDescending(models: List<FormModel>): List<FormModel> =
        models.sortedWith(
            compareByDescending<FormModel> { if (it.usable) it.finishedEstimateKg else Double.NEGATIVE_INFINITY }
                .thenBy { it.input.areaSquareMeter }
        )
}
