package io.legado.app.core.host.colonnadeform

import kotlin.math.ceil
import kotlin.math.isFinite
import kotlin.math.isNaN

/**
 * 廊院形制折算宿主：纯函数实现，同一输入多次调用结果一致，内部不持有可变状态。
 * 适用条件：调用方拿到结果后先判 [FormResult.code]，非 OK 时不得把折算数值当真值使用。
 */
class ColonnadeFormHost {

    /**
     * 主入口：校验并折算形制三元组。
     * 校验顺序为先排浮点非法值，再依次校柱距、开间、台基高；任一环节越界即回零返回错误码。
     */
    fun analyze(input: FormInput): FormResult {
        // 浮点合法性排查：NaN 与无穷大不参与乘除，先归为非法输入，避免污染后续折算
        val nanCode = detectNonFinite(input.baySpacing, input.platformHeight)
        if (nanCode != null) {
            return zeroResult(nanCode, "浮点入参非有限值，无法参与形制折算")
        }
        // 柱距区间校验：柱距必须为正且落在廊庑尺度闭区间内
        if (!isSpacingValid(input.baySpacing)) {
            return zeroResult(
                FormCode.ERR_SPACING,
                "柱距 ${input.baySpacing} 不在 $MIN_SPACING–$MAX_SPACING 米区间"
            )
        }
        // 开间数校验：必须是正整数且不超跨间上限，Int 类型本身已排除小数与非数
        if (!isBaysValid(input.bayCount)) {
            return zeroResult(
                FormCode.ERR_BAYS,
                "开间数 ${input.bayCount} 不在 $MIN_BAYS–$MAX_BAYS 区间"
            )
        }
        // 台基高校验：允许平地零高，不允许负值与超高城台
        if (!isHeightValid(input.platformHeight)) {
            return zeroResult(
                FormCode.ERR_HEIGHT,
                "台基高 ${input.platformHeight} 不在 $MIN_HEIGHT–$MAX_HEIGHT 米区间"
            )
        }
        // 通长折算：柱距沿开间逐跨累加，故通长等于柱距乘开间数
        val totalLength = input.baySpacing * input.bayCount
        // 柱网比：开间密度等于跨间数除以柱距；柱距已校验为正，除零不可能发生
        val gridRatio = input.bayCount / input.baySpacing
        // 台阶步数：高度按每步阶高折算并向上取整，保证踏步不露高；零高对应零步
        val stepCount = riseToSteps(input.platformHeight)
        return FormResult(
            totalLength = totalLength,
            bayCount = input.bayCount,
            gridRatio = gridRatio,
            stepCount = stepCount,
            code = FormCode.OK,
            message = "形制折算完成"
        )
    }

    /** 便捷重载：原始三元组直接入参，避免调用方先拼装输入对象 */
    fun analyzeRaw(baySpacing: Double, bayCount: Int, platformHeight: Double): FormResult =
        analyze(FormInput(baySpacing, bayCount, platformHeight))

    /** 浮点排查：任一值为 NaN 或无穷大即返回非法码；全部有限返回 null */
    private fun detectNonFinite(spacing: Double, height: Double): FormCode? {
        if (spacing.isNaN() || !spacing.isFinite()) return FormCode.ERR_NAN_INPUT
        if (height.isNaN() || !height.isFinite()) return FormCode.ERR_NAN_INPUT
        return null
    }

    /** 柱距合法判断：闭区间 [MIN_SPACING, MAX_SPACING]，两端值均视为合法 */
    internal fun isSpacingValid(spacing: Double): Boolean =
        spacing >= MIN_SPACING && spacing <= MAX_SPACING

    /** 开间合法判断：闭区间 [MIN_BAYS, MAX_BAYS] */
    internal fun isBaysValid(bays: Int): Boolean =
        bays in MIN_BAYS..MAX_BAYS

    /** 台基高合法判断：闭区间 [MIN_HEIGHT, MAX_HEIGHT]，零高合法 */
    internal fun isHeightValid(height: Double): Boolean =
        height >= MIN_HEIGHT && height <= MAX_HEIGHT

    /** 高度折步：零高出零步；其余按阶高向上取整，步数至少为一步 */
    internal fun riseToSteps(height: Double): Int {
        if (height <= 0.0) return 0
        val raw = ceil(height / STEP_RISE).toInt()
        return if (raw < 1) 1 else raw
    }

    /** 柱头数量：跨间数加一，两端各收一根柱头；开间非法时按下限一跨兜底 */
    fun columnCount(bays: Int): Int =
        if (bays < MIN_BAYS) MIN_BAYS + 1 else bays + 1

    /** 每百米跨间密度：柱网比乘一百，便于横向比较疏密 */
    fun densityPerHundredMeters(ratio: Double): Double = ratio * 100.0

    /** 柱网疏密判读：低密度为疏朗，高密度为密集，中间为适中；仅对合法结果调用 */
    fun ratioLabel(result: FormResult): String = densityBandOf(result).label

    /** 密度分档：按柱网比阈值归入疏朗、适中、密集三档；非法结果归适中兜底 */
    fun densityBandOf(result: FormResult): DensityBand = when {
        result.code != FormCode.OK -> DensityBand.MID
        result.gridRatio < RATIO_SPARSE -> DensityBand.SPARSE
        result.gridRatio > RATIO_DENSE -> DensityBand.DENSE
        else -> DensityBand.MID
    }

    /** 长度分档：按通长归入短、中、长三档；非法结果不计档，返回 null */
    fun lengthBandOf(result: FormResult): LengthBand? = when {
        result.code != FormCode.OK -> null
        result.totalLength < 10.0 -> LengthBand.SHORT
        result.totalLength <= 30.0 -> LengthBand.MID
        else -> LengthBand.LONG
    }

    /** 步数分档：零步为无阶，一至两步为单阶，三步及以上为多阶 */
    fun stepBandOf(result: FormResult): StepBand = when {
        result.stepCount == 0 -> StepBand.NO_STEP
        result.stepCount <= 2 -> StepBand.FEW_STEP
        else -> StepBand.MANY_STEP
    }

    /**
     * 字段诊断：逐字段给出越界条目，浮点非法单列一条；合法输入返回空列表。
     * 适用条件：诊断只描述问题，不修改原始入参，供排查界面逐条展示。
     */
    fun diagnose(input: FormInput): List<FormDiagnosis> {
        val issues = mutableListOf<FormDiagnosis>()
        // 先查浮点非法：NaN 与无穷大在区间比较之前拦截，避免误判为越界
        if (input.baySpacing.isNaN() || !input.baySpacing.isFinite()) {
            issues.add(FormDiagnosis("柱距", "柱距非有限值", FormCode.ERR_NAN_INPUT))
        } else if (!isSpacingValid(input.baySpacing)) {
            issues.add(FormDiagnosis("柱距", "柱距越出 $MIN_SPACING–$MAX_SPACING 米", FormCode.ERR_SPACING))
        }
        if (!isBaysValid(input.bayCount)) {
            issues.add(FormDiagnosis("开间数", "开间越出 $MIN_BAYS–$MAX_BAYS 跨", FormCode.ERR_BAYS))
        }
        if (input.platformHeight.isNaN() || !input.platformHeight.isFinite()) {
            issues.add(FormDiagnosis("台基高", "台基高非有限值", FormCode.ERR_NAN_INPUT))
        } else if (!isHeightValid(input.platformHeight)) {
            issues.add(FormDiagnosis("台基高", "台基高越出 $MIN_HEIGHT–$MAX_HEIGHT 米", FormCode.ERR_HEIGHT))
        }
        return issues
    }

    /**
     * 合法建议：把越界字段夹持到最近边界，浮点非法取默认区间中值。
     * 适用条件：建议值仅作注记参考，不替代错误码判定；adjusted 标记是否发生过夹持。
     */
    fun suggestValid(input: FormInput): FormAdvice {
        // 柱距夹持：非数取默认三米，越界贴最近边界
        val spacing = when {
            input.baySpacing.isNaN() || !input.baySpacing.isFinite() -> DEFAULT_SPACING_ADVICE
            input.baySpacing < MIN_SPACING -> MIN_SPACING
            input.baySpacing > MAX_SPACING -> MAX_SPACING
            else -> input.baySpacing
        }
        // 开间夹持：越界贴最近跨间边界
        val bays = when {
            input.bayCount < MIN_BAYS -> MIN_BAYS
            input.bayCount > MAX_BAYS -> MAX_BAYS
            else -> input.bayCount
        }
        // 高度夹持：非数取默认零点二米，越界贴最近高度边界
        val height = when {
            input.platformHeight.isNaN() || !input.platformHeight.isFinite() -> DEFAULT_HEIGHT_ADVICE
            input.platformHeight < MIN_HEIGHT -> MIN_HEIGHT
            input.platformHeight > MAX_HEIGHT -> MAX_HEIGHT
            else -> input.platformHeight
        }
        val adjusted = spacing != input.baySpacing || bays != input.bayCount || height != input.platformHeight
        return FormAdvice(spacing, bays, height, adjusted)
    }

    /** 取值区间一览：三个入参的合法范围与单位，供文档与校验提示复用 */
    fun ranges(): List<FormRange> = listOf(
        FormRange("柱距", MIN_SPACING, MAX_SPACING, "米"),
        FormRange("开间数", MIN_BAYS.toDouble(), MAX_BAYS.toDouble(), "跨"),
        FormRange("台基高", MIN_HEIGHT, MAX_HEIGHT, "米")
    )

    /** 两条形制按通长排序比较：长者在前；非法结果通长回零，自然排后 */
    fun compareByLength(a: FormResult, b: FormResult): Int =
        b.totalLength.compareTo(a.totalLength)

    /** 非法结果统一兜底：数值字段回零，保证调用方拿到确定对象而非 null */
    private fun zeroResult(code: FormCode, message: String): FormResult =
        FormResult(0.0, 0, 0.0, 0, code, message)

    /** 判读结果是否可用：仅 OK 码下折算数值可被采信 */
    fun isUsable(result: FormResult): Boolean = result.code == FormCode.OK

    /** 人读摘要：把形制结果拼成一行说明，供注记与排查使用 */
    fun describe(result: FormResult): String = when (result.code) {
        FormCode.OK -> "通长 ${result.totalLength} 米，柱网比 ${result.gridRatio}，踏步 ${result.stepCount} 步"
        else -> "形制未成立：${result.message}"
    }

    /** 建议柱距中值：非数兜底取三米常规跨距 */
    private companion object {
        const val DEFAULT_SPACING_ADVICE = 3.0
        const val DEFAULT_HEIGHT_ADVICE = 0.2
    }
}
