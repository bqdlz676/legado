package io.legado.app.core.host.steelyardform

/**
 * 杆秤器形核算 Host：输入器形与刻度，输出量程、最小分度值、相对误差。
 *
 * 设计原则：
 * 1. 所有越界在本层收口为错误码，不向调用方抛异常；
 * 2. 浮点比较先判 NaN/无穷，再判符号与区间，避免 NaN 参与比较吞掉分支；
 * 3. 校验顺序按“先浮点合法性、再几何符号、最后刻度符号”排列，
 *    这样错误码指向最先失效的那一项，回源时不会误判。
 */
class SteelyardFormHost {

    /** 主入口：核算一杆秤的量程与误差。
     *  适用条件：armLength>0、poisePosition∈(0,1]、divisions>0、divisionValue>0；
     *  不满足时返回对应错误码对象，量测字段回落零值。 */
    fun evaluate(input: SteelyardFormInput): SteelyardFormResult {
        // 第一步：浮点合法性先行。NaN 与无穷大无法参与量程比较，
        // 若放到后面的符号判断里会被静默当成“非正”，错误码就会失真。
        val nanCode = checkFinite(input)
        if (nanCode != SteelyardFormCode.OK) {
            return SteelyardFormResult.error(nanCode, input)
        }

        // 第二步：臂长符号校验。臂长是杠杆的几何基础，为零或负时后续力矩算式无意义。
        if (input.armLength <= 0.0) {
            return SteelyardFormResult.error(SteelyardFormCode.ERR_ARM_NONPOSITIVE, input)
        }

        // 第三步：砣位区间校验。砣位是行程占比，必须落在 (0,1]：
        // 等于 0 表示砣没有滑动空间，大于 1 表示滑出秤尾。
        if (input.poisePosition <= 0.0 || input.poisePosition > 1.0) {
            return SteelyardFormResult.error(SteelyardFormCode.ERR_POISE_OUT_OF_RANGE, input)
        }

        // 第四步：分度格数校验。格数是整数刻度线的计数，必须为正整数。
        if (input.divisions <= 0) {
            return SteelyardFormResult.error(SteelyardFormCode.ERR_DIVISIONS_INVALID, input)
        }

        // 第五步：每格标称值校验。标称值为零或负时，最小分度值没有物理意义。
        if (input.divisionValue <= 0.0) {
            return SteelyardFormResult.error(SteelyardFormCode.ERR_DIVISION_VALUE_NONPOSITIVE, input)
        }

        // 全部通过：进入量测核算。
        val minDivision = computeMinDivision(input)
        val rangeMax = computeRangeMax(input, minDivision)
        val relativeError = computeRelativeError(input, minDivision, rangeMax)

        return SteelyardFormResult.success(input, rangeMax, minDivision, relativeError)
    }

    /** 批量核算：逐条走同一校验链路，单条出错不影响其余条目。
     *  为什么批量方法留在 Host 层：注记链路常常一次提交一批秤具，
     *  批内隔离错误是调用方最常用的形态，下沉到核心层可避免重复包装。 */
    fun evaluateAll(inputs: List<SteelyardFormInput>): List<SteelyardFormResult> {
        return inputs.map { evaluate(it) }
    }

    /** 浮点合法性检查：三个双精度字段都必须有限；divisions 是整数，天然有限。 */
    private fun checkFinite(input: SteelyardFormInput): SteelyardFormCode {
        if (!input.armLength.isFinite()) return SteelyardFormCode.ERR_NAN
        if (!input.poisePosition.isFinite()) return SteelyardFormCode.ERR_NAN
        if (!input.divisionValue.isFinite()) return SteelyardFormCode.ERR_NAN
        return SteelyardFormCode.OK
    }

    /** 最小分度值：一格即秤杆上可读的最小刻度，直接取每格标称值。
     *  适用条件：divisionValue 已校验为正数。 */
    private fun computeMinDivision(input: SteelyardFormInput): Double {
        return input.divisionValue
    }

    /** 量程上限：满刻度格数 × 每格标称值，再乘砣位行程比例。
     *  为什么乘砣位：砣只能在占臂长 poisePosition 的段内滑动，
     *  行程越短，能平衡的最大载重越小；这是杠杆力矩平衡的几何约束。
     *  适用条件：divisions、divisionValue、poisePosition 均已校验为正。 */
    private fun computeRangeMax(input: SteelyardFormInput, minDivision: Double): Double {
        val fullScale = minDivision * input.divisions
        return fullScale * input.poisePosition
    }

    /** 相对误差：由分度相对误差与几何灵敏度误差合成。
     *  分度相对误差 = 一格占满量程的比例，量程越大读数越细；
     *  几何灵敏度误差 = (1 - 砣位) × 系数，砣位越短杠杆比越小，估读越粗。
     *  合成后截断到 [0,1]，杜绝浮点噪声把误差推到 100% 以上。 */
    private fun computeRelativeError(
        input: SteelyardFormInput,
        minDivision: Double,
        rangeMax: Double
    ): Double {
        val divisionError = if (rangeMax > 0.0) minDivision / rangeMax else 0.0
        val geometryError = (1.0 - input.poisePosition) * SteelyardFormConstants.GEOMETRY_SENSITIVITY_COEF
        val raw = divisionError + geometryError
        return raw.coerceIn(0.0, SteelyardFormConstants.RELATIVE_ERROR_CAP)
    }

    /** 器具灵敏度评级：按相对误差分三档，供注记层做标签。
     *  档位阈值写死在此处：0.01 以内为细，0.05 以内为中，其余为粗。 */
    fun gradeOf(result: SteelyardFormResult): String {
        if (!result.ok) return "不可用"
        return when {
            result.relativeError <= 0.01 -> "细"
            result.relativeError <= 0.05 -> "中"
            else -> "粗"
        }
    }

    /** 幂等性自检：同一输入核算两次，结果的量测字段与错误码必须一致。
     *  适用条件：纯函数链路，不依赖外部状态；测试层用它回归核算稳定性。 */
    fun sameInputTwice(input: SteelyardFormInput): Boolean {
        val first = evaluate(input)
        val second = evaluate(input)
        return first.ok == second.ok &&
            first.code == second.code &&
            first.rangeMax == second.rangeMax &&
            first.minDivision == second.minDivision &&
            first.relativeError == second.relativeError
    }
}
