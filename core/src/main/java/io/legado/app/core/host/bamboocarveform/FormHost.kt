package io.legado.app.core.host.bamboocarveform

import kotlin.math.max
import kotlin.math.min

// 竹段形制编排层：入口校验 → 合法性复核 → 派生计算。
// 所有越界与非法入参都返回错误码信封，不抛异常；除法只在直径为正之后发生。

/** 形制测算入口；无内部状态，重复调用同一入参结果一致（幂等）。 */
class FormHost {

    /** 主入口：测算一根竹段的可刻面周长、有效面积与估算节数。
     *  校验顺序按"先有限值、再正负号、最后区间"排列：
     *  NaN 参与区间比较会静默落档，必须最先拦截。 */
    fun analyze(input: FormInput): FormResult {
        val diameterCode = checkDiameter(input.outerDiameter)
        if (diameterCode != FormCode.OK) {
            return fail(diameterCode, diameterMessage(diameterCode), FormStatsCalculator.zero())
        }
        val wallCode = checkWall(input.wallThickness)
        if (wallCode != FormCode.OK) {
            return fail(wallCode, wallMessage(wallCode), FormStatsCalculator.zero())
        }
        val lengthCode = checkLength(input.segmentLength)
        if (lengthCode != FormCode.OK) {
            return fail(lengthCode, lengthMessage(lengthCode), FormStatsCalculator.zero())
        }
        if (FormStatsCalculator.innerDiameter(input.outerDiameter, input.wallThickness) <= 0.0) {
            return fail(
                FormCode.ERR_WALL_TOO_THICK,
                "壁厚不小于半径，内孔被封死，不可作空心刻料",
                FormStatsCalculator.zero()
            )
        }
        val stats = FormStatsCalculator.assemble(
            diameter = input.outerDiameter,
            wall = input.wallThickness,
            length = input.segmentLength
        )
        return FormResult(FormCode.OK, "形制测算通过", stats)
    }

    /** 外径校验：有限值 → 正数 → 区间。
     *  为什么区间下限单独成码：直径过小往往是测量把竹枝误录为竹段，
     *  与"非正数"的录入错误区分开，便于复盘两类来源。 */
    fun checkDiameter(value: Double): Int {
        if (!value.isFinite()) return FormCode.ERR_DIAMETER_NON_FINITE
        if (value <= 0.0) return FormCode.ERR_DIAMETER_NON_POSITIVE
        if (value < FormBound.DIA_MIN) return FormCode.ERR_DIA_UNDER_MIN
        if (value > FormBound.DIA_MAX) return FormCode.ERR_DIA_OVER_MAX
        return FormCode.OK
    }

    /** 壁厚校验：有限值 → 正数 → 区间。
     *  壁厚上限与外径上限解耦：壁厚单独超限先拦截，避免先算壁厚比再发现非法。 */
    fun checkWall(value: Double): Int {
        if (!value.isFinite()) return FormCode.ERR_WALL_NON_FINITE
        if (value <= 0.0) return FormCode.ERR_WALL_NON_POSITIVE
        if (value < FormBound.WALL_MIN) return FormCode.ERR_WALL_NON_POSITIVE
        if (value > FormBound.WALL_MAX) return FormCode.ERR_WALL_NON_POSITIVE
        return FormCode.OK
    }

    /** 总长校验：有限值 → 正数 → 区间。
     *  总长是面积与节数的共同输入，非法时不进入任何乘法，防止放大脏数据。 */
    fun checkLength(value: Double): Int {
        if (!value.isFinite()) return FormCode.ERR_LENGTH_NON_FINITE
        if (value <= 0.0) return FormCode.ERR_LENGTH_NON_POSITIVE
        if (value < FormBound.LEN_MIN) return FormCode.ERR_LEN_UNDER_MIN
        if (value > FormBound.LEN_MAX) return FormCode.ERR_LEN_OVER_MAX
        return FormCode.OK
    }

    /** 外径错误文案；码值与 checkDiameter 一一对应，不做合并归类。 */
    private fun diameterMessage(code: Int): String = when (code) {
        FormCode.ERR_DIAMETER_NON_FINITE -> "外径为 NaN 或无穷大，无法测算"
        FormCode.ERR_DIAMETER_NON_POSITIVE -> "外径必须为正数"
        FormCode.ERR_DIA_UNDER_MIN -> "外径低于可加工下限 ${FormBound.DIA_MIN} 毫米"
        FormCode.ERR_DIA_OVER_MAX -> "外径高于可加工上限 ${FormBound.DIA_MAX} 毫米"
        else -> "外径非法"
    }

    /** 壁厚错误文案；区间越界与非正数共用一类录入错误口径。 */
    private fun wallMessage(code: Int): String = when (code) {
        FormCode.ERR_WALL_NON_FINITE -> "壁厚为 NaN 或无穷大，无法测算"
        FormCode.ERR_WALL_NON_POSITIVE -> "壁厚必须落在 ${FormBound.WALL_MIN}–${FormBound.WALL_MAX} 毫米"
        else -> "壁厚非法"
    }

    /** 总长错误文案；区分过短与过长，便于排料时判断是短料接长还是长料截断。 */
    private fun lengthMessage(code: Int): String = when (code) {
        FormCode.ERR_LENGTH_NON_FINITE -> "总长为 NaN 或无穷大，无法测算"
        FormCode.ERR_LENGTH_NON_POSITIVE -> "总长必须为正数"
        FormCode.ERR_LEN_UNDER_MIN -> "总长低于可加工下限 ${FormBound.LEN_MIN} 毫米"
        FormCode.ERR_LEN_OVER_MAX -> "总长高于可加工上限 ${FormBound.LEN_MAX} 毫米"
        else -> "总长非法"
    }

    /** 统一失败信封：stats 回落零值，保证上层拿到非空对象。 */
    private fun fail(code: Int, message: String, stats: FormStats): FormResult =
        FormResult(code = code, message = message, stats = stats)

    /** 供测试与复盘使用的只读口径：判断一组入参是否可进入测算。 */
    fun isAcceptable(input: FormInput): Boolean = analyze(input).code == FormCode.OK

    /** 批次汇总：遍历整批竹段，统计通过/退回件数、平均面积与直径区间。
     *  为什么在 Host 汇总：每条仍走同一套校验口径，汇总不另立分支，
     *  避免局部统计绕过错误码判断；空批次返回全零汇总对象，不抛异常。 */
    fun summarize(inputs: List<FormInput>): FormBatchSummary {
        var accepted = 0
        var rejected = 0
        var areaSum = 0.0
        var minDia = Double.POSITIVE_INFINITY
        var maxDia = Double.NEGATIVE_INFINITY
        for (input in inputs) {
            val result = analyze(input)
            if (result.code == FormCode.OK) {
                accepted += 1
                areaSum += result.stats.usableArea
                minDia = min(minDia, input.outerDiameter)
                maxDia = max(maxDia, input.outerDiameter)
            } else {
                rejected += 1
            }
        }
        val averageArea = if (accepted == 0) 0.0 else areaSum / accepted
        val safeMin = if (minDia.isFinite()) minDia else 0.0
        val safeMax = if (maxDia.isFinite()) maxDia else 0.0
        return FormBatchSummary(
            total = inputs.size,
            accepted = accepted,
            rejected = rejected,
            averageArea = averageArea,
            minDiameter = safeMin,
            maxDiameter = safeMax
        )
    }

    /** 直径分档只读查询；直径非有限时回落中段，不抛异常。 */
    fun bandOf(input: FormInput): FormBand {
        if (input.outerDiameter.isFinite()) {
            return FormStatsCalculator.diameterBand(input.outerDiameter)
        }
        return FormBand.MIDDLE
    }

    /** 壁厚合理性只读查询：仅在测算通过且壁厚比落入合理区间时记为稳妥。 */
    fun soundWall(input: FormInput): Boolean {
        val result = analyze(input)
        return result.code == FormCode.OK && FormStatsCalculator.wallSound(result.stats.wallRatio)
    }

    /** 描述只读查询：通过则返回指标串，退回则返回错误原因。
     *  供界面与日志同源展示，不在此处重新格式化数值。 */
    fun describe(input: FormInput): String {
        val result = analyze(input)
        return if (result.code == FormCode.OK) FormStatsCalculator.describe(result.stats) else result.message
    }

    /** 按直径分档计数：三档初始化为零，退回件不计入任何档。
     *  供排料统计各档料有多少，分档口径与 bandOf 同源。 */
    fun countByBand(inputs: List<FormInput>): Map<FormBand, Int> {
        val counts = FormBand.values().associateWith { 0 }.toMutableMap()
        for (input in inputs) {
            if (analyze(input).code != FormCode.OK) continue
            val band = bandOf(input)
            counts[band] = (counts[band] ?: 0) + 1
        }
        return counts
    }

    /** 批次稳妥壁厚件数：壁厚比落在合理区间的通过件计数。
     *  供复盘有多少料适合留青题材，不改变单件利用率口径。 */
    fun countSoundWall(inputs: List<FormInput>): Int = inputs.count { soundWall(it) }
}
