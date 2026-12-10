package io.legado.app.core.host.censerform

/**
 * 炉形口径宿主：接收炉体几何参数，产出通风比、燃速修正与散香半径。
 * 职责边界：校验入参 → 调用纯几何公式 → 回写统计；不持有平台状态，不抛业务异常。
 */
class CenserFormHost {

    private var stats = CenserFormStats()

    /**
     * 计算炉形三项指标。
     * 校验顺序为容积 → 孔径 → 孔数：先判几何基准，再判开孔，最后判计数，
     * 首个越界码胜出，避免多个错误互相覆盖。
     */
    fun compute(input: CenserFormInput): CenserFormOutput {
        val volume = input.volume
        val diameter = input.holeDiameter
        val holes = input.holeCount

        val volumeFault = !CenserFormMath.isValidMeasure(volume)
        val diaFault = !CenserFormMath.isValidMeasure(diameter)
        val holesFault = holes < 0

        val code = when {
            volumeFault -> CenserFormError.ERR_VOLUME
            diaFault -> CenserFormError.ERR_DIA
            holesFault -> CenserFormError.ERR_HOLES
            else -> CenserFormError.OK
        }

        if (code != CenserFormError.OK) {
            // 越界分支：数值列取安全缺省，保证返回对象字段全部有限、可被上层读取。
            val fallback = CenserFormOutput(
                ventilationRatio = 0.0,
                burnSpeedFactor = CenserFormConst.BURN_BASE,
                spreadRadius = CenserFormConst.RADIUS_FLOOR,
                section = 0.0,
                holeArea = 0.0,
                totalArea = 0.0,
                ventBand = VentBand.WEAK,
                burnBand = BurnBand.SLOW,
                issues = listOf(CenserFormMath.describe(code)),
                errorCode = code
            )
            stats = stats.record(fallback)
            return fallback
        }

        // 合法分支：先算等效截面与开孔总面积，再依次推通风比、燃速修正、散香半径。
        val section = CenserFormMath.effectiveSection(volume)
        val holeArea = CenserFormMath.singleHoleArea(diameter)
        val totalArea = holeArea * holes

        val ratio = CenserFormMath.ventilationRatio(totalArea, section)
        val factor = CenserFormMath.burnSpeedFactor(ratio)
        val radius = CenserFormMath.spreadRadius(volume, factor, ratio)

        // 溢出兜底：公式合法但量级超出安全档时，降级为错误码，数值回安全缺省。
        val overflow = !ratio.isFinite() || !radius.isFinite() ||
                ratio > CenserFormConst.HUGE || radius > CenserFormConst.HUGE

        val output = if (overflow) {
            CenserFormOutput(
                ventilationRatio = 0.0,
                burnSpeedFactor = CenserFormConst.BURN_BASE,
                spreadRadius = CenserFormConst.RADIUS_FLOOR,
                section = section,
                holeArea = holeArea,
                totalArea = totalArea,
                ventBand = VentBand.MODERATE,
                burnBand = BurnBand.STEADY,
                issues = listOf(CenserFormMath.describe(CenserFormError.ERR_OVERFLOW)),
                errorCode = CenserFormError.ERR_OVERFLOW
            )
        } else {
            CenserFormOutput(
                ventilationRatio = ratio,
                burnSpeedFactor = factor,
                spreadRadius = radius,
                section = section,
                holeArea = holeArea,
                totalArea = totalArea,
                ventBand = CenserFormMath.classifyVent(ratio),
                burnBand = CenserFormMath.classifyBurn(factor),
                issues = emptyList(),
                errorCode = CenserFormError.OK
            )
        }

        stats = stats.record(output)
        return output
    }

    /** 以单条入参便捷计算，等价于构造 Input 后调用 compute。 */
    fun compute(volume: Double, holeDiameter: Double, holeCount: Int): CenserFormOutput {
        return compute(CenserFormInput(volume, holeDiameter, holeCount))
    }

    /**
     * 批量计算：逐条复用单条口径，不共享中间状态。
     * 为什么保留批量入口：列表导入旧档时逐条调用会重复进出统计，批量一次入栈更稳。
     */
    fun computeBatch(inputs: List<CenserFormInput>): List<CenserFormOutput> {
        return inputs.map { compute(it) }
    }

    /**
     * 预检入参是否可进几何公式；返回命中的错误码列表，空表表示通过。
     * 适用条件：上层只想先判合法性、暂不取指标时调用，避免触发统计写入。
     */
    fun inspect(input: CenserFormInput): List<CenserFormError> {
        val faults = mutableListOf<CenserFormError>()
        if (!CenserFormMath.isValidMeasure(input.volume)) faults.add(CenserFormError.ERR_VOLUME)
        if (!CenserFormMath.isValidMeasure(input.holeDiameter)) faults.add(CenserFormError.ERR_DIA)
        if (input.holeCount < 0) faults.add(CenserFormError.ERR_HOLES)
        return faults
    }

    /** 读取当前统计的不可变快照，供外部读取；不会随后续调用继续变动。 */
    fun snapshot(): CenserFormStats = stats

    /** 重置统计，清空调用计数与极值；几何口径不变，只清运行记录。 */
    fun reset() {
        stats = CenserFormStats()
    }
}
