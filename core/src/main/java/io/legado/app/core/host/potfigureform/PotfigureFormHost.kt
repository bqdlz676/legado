package io.legado.app.core.host.potfigureform

/**
 * 俑体形制主管：校验 → 推算耗泥量 / 分段模数 / 烧成收缩量 → 产出确定结果。
 * 口径：任何非法输入都返回带错误码的结果对象，不抛异常；除法与比较前先判有限性。
 * 为什么不在校验阶段抛异常：上游注记流可能批量灌入脏数据，一条脏记录不应中断整批。
 */
class PotfigureFormHost {

    /** 主入口：输入三项制坯参数，返回形制推算结果。 */
    fun measure(input: PotfigureFormInput): PotfigureFormResult {
        // 先查非有限值：NaN 与无穷无法参与区间比较与除法，直接归 ERR_NON_FINITE，避免污染后续推算。
        val finiteCode = validateFinite(input)
        if (finiteCode != PotfigureCode.OK) {
            return fail(finiteCode, "参数含 NaN 或无穷值")
        }
        // 俑高校验：低于下限不成形，高于上限超出本注记口径，两段同码便于调用方统一提示。
        val heightCode = validateHeight(input.heightCm)
        if (heightCode != PotfigureCode.OK) {
            return fail(heightCode, "俑高超出合法区间")
        }
        // 肩宽校验：肩宽为截面宽度，0 或负值会让体积代理量退化，必须先拦下。
        val shoulderCode = validateShoulder(input.shoulderCm)
        if (shoulderCode != PotfigureCode.OK) {
            return fail(shoulderCode, "肩宽超出合法区间")
        }
        // 泥料量校验：负泥料量在工艺上不存在，零泥料也无法成坯，一并归为泥料非法。
        val clayCode = validateClay(input.clayKg)
        if (clayCode != PotfigureCode.OK) {
            return fail(clayCode, "泥料量超出合法区间")
        }

        // 体积代理量：俑体近似椭柱体，肩宽取截面宽、高度取长轴，0.62 为塑形饱满系数，
        // 为什么用代理体积而非真实雕塑体积：注记场景只做用料估算，保留比例关系即可。
        val bodyVolumeCm3 = computeVolume(input.heightCm, input.shoulderCm)
        // 耗泥量：体积(cm³) ÷ 1000 折升，乘泥料密度 kg/L，再乘修坯损耗系数；
        // 损耗系数覆盖修坯刮削与接茬补齐，取值固定不随输入波动，保证同口径可复核。
        val consumptionKg = computeConsumption(bodyVolumeCm3)
        // 分段模数：按身高落入档位，档距在 Model 枚举中写死，逐档比较取首命中。
        val tier = resolveTier(input.heightCm)
        val modulus = tier.modulus
        // 烧成收缩：陶坯综合线收缩率取 0.085，含干燥失水与烧成坯化两段；
        // 收缩高度同步给出，便于制模时预留放大尺寸。
        val shrinkRatio = PotfigureBounds.LINEAR_SHRINKAGE_RATIO
        val shrinkHeightCm = input.heightCm * shrinkRatio
        // 备料是否充足：投入泥料量覆盖推算耗泥量才算够；不足时记缺口，不截断结果数值。
        val sufficient = input.clayKg >= consumptionKg
        val clayGapKg = if (sufficient) 0.0 else consumptionKg - input.clayKg
        val note = when {
            sufficient -> "泥料充足，按${tier.label}成型"
            else -> "泥料不足，缺口约${formatGap(clayGapKg)} kg"
        }
        return PotfigureFormResult(
            errorCode = PotfigureCode.OK,
            clayConsumptionKg = consumptionKg,
            segmentModulus = modulus,
            shrinkageRatio = shrinkRatio,
            shrinkHeightCm = shrinkHeightCm,
            volumeProxyCm3 = bodyVolumeCm3,
            clayGapKg = clayGapKg,
            sufficient = sufficient,
            note = note
        )
    }

    /** 便捷重载：直接传三项数值，内部组装为输入对象。 */
    fun measure(heightCm: Double, shoulderCm: Double, clayKg: Double): PotfigureFormResult {
        return measure(PotfigureFormInput(heightCm, shoulderCm, clayKg))
    }

    /** 批量推算：逐条 measure，单条非法不影响其余记录，返回与输入等长的结果表。 */
    fun measureAll(inputs: List<PotfigureFormInput>): List<PotfigureFormResult> {
        return inputs.map { measure(it) }
    }

    /** 用料档位：泥料不足（存在缺口）直接归重料档；充足时按耗泥量落入轻 / 中 / 重三档。 */
    fun demandBand(result: PotfigureFormResult): DemandBand {
        if (result.clayGapKg > 0.0) {
            return DemandBand.HEAVY
        }
        for (band in DemandBand.values()) {
            if (result.clayConsumptionKg <= band.upperKg) {
                return band
            }
        }
        return DemandBand.HEAVY
    }

    /** 结果拆解文案：把体积、耗泥、收缩三段数值拼成备注，供注记展示。 */
    fun describe(result: PotfigureFormResult): String {
        if (result.errorCode != PotfigureCode.OK) {
            return result.note
        }
        return "体积代理${formatGap(result.volumeProxyCm3)}cm³｜耗泥${formatGap(result.clayConsumptionKg)}kg｜收缩${formatGap(result.shrinkHeightCm)}cm"
    }

    /** 有限性校验：三项任一非有限即归非有限错误码。 */
    private fun validateFinite(input: PotfigureFormInput): Int {
        if (!input.heightCm.isFinite() || !input.shoulderCm.isFinite() || !input.clayKg.isFinite()) {
            return PotfigureCode.ERR_NON_FINITE
        }
        return PotfigureCode.OK
    }

    /** 俑高校验：区间外返回高度错误码。 */
    private fun validateHeight(heightCm: Double): Int {
        if (heightCm < PotfigureBounds.HEIGHT_MIN || heightCm > PotfigureBounds.HEIGHT_MAX) {
            return PotfigureCode.ERR_HEIGHT
        }
        return PotfigureCode.OK
    }

    /** 肩宽校验：区间外返回肩宽错误码。 */
    private fun validateShoulder(shoulderCm: Double): Int {
        if (shoulderCm < PotfigureBounds.SHOULDER_MIN || shoulderCm > PotfigureBounds.SHOULDER_MAX) {
            return PotfigureCode.ERR_SHOULDER
        }
        return PotfigureCode.OK
    }

    /** 泥料校验：区间外返回泥料错误码。 */
    private fun validateClay(clayKg: Double): Int {
        if (clayKg < PotfigureBounds.CLAY_MIN || clayKg > PotfigureBounds.CLAY_MAX) {
            return PotfigureCode.ERR_CLAY
        }
        return PotfigureCode.OK
    }

    /** 体积代理量：高 × 肩宽² × 饱满系数；肩宽为截面宽，平方后代表截面面积。 */
    private fun computeVolume(heightCm: Double, shoulderCm: Double): Double {
        return heightCm * shoulderCm * shoulderCm * PotfigureBounds.BODY_FILL_RATIO
    }

    /** 耗泥量：体积折升后乘密度与损耗系数；密度与损耗系数均为固定工艺常数。 */
    private fun computeConsumption(volumeCm3: Double): Double {
        return volumeCm3 / 1000.0 * PotfigureBounds.CLAY_DENSITY_KG_PER_L * PotfigureBounds.TRIM_LOSS_FACTOR
    }

    /** 按身高选档：枚举顺序由小到大，upper 为闭上界，首命中即返回。 */
    private fun resolveTier(heightCm: Double): SegmentTier {
        for (tier in SegmentTier.values()) {
            if (heightCm <= tier.upper) {
                return tier
            }
        }
        return SegmentTier.GIANT
    }

    /** 失败回执：数值字段回落为 0，错误码与说明原样保留，确保对象字段全部确定。 */
    private fun fail(code: Int, note: String): PotfigureFormResult {
        return PotfigureFormResult(
            errorCode = code,
            clayConsumptionKg = 0.0,
            segmentModulus = 0,
            shrinkageRatio = 0.0,
            shrinkHeightCm = 0.0,
            volumeProxyCm3 = 0.0,
            clayGapKg = 0.0,
            sufficient = false,
            note = note
        )
    }

    /** 数值格式化：保留两位小数，仅用于备注文案，不参与计算口径。 */
    private fun formatGap(value: Double): String {
        val safeValue = if (value.isFinite()) value else 0.0
        return String.format("%.2f", safeValue)
    }
}
