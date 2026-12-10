package io.legado.app.core.host.silkreelform

import kotlin.math.ceil
import kotlin.math.floor

/**
 * 丝车形制推算入口。
 *
 * 为什么用纯对象 + 数据类：本包只做工艺注记换算，不持有设备状态，也不读外部
 * 数据源；纯函数便于单测幂等校验，同一份入参两次调用结果必须逐字段相等。
 *
 * 校验顺序刻意固定：先拦非数值，再拦整数枚数，再拦比例与周长，最后拦目标长。
 * 顺序不能换：若先做除法再判 NaN，非数值会把比较结果污染成 false，漏到下游。
 */
object SilkReelHost {

    /**
     * 主入口：由丝车形制入参推算可缫丝长、需茧量、圈数、净重与框装拆分。
     * 任何越界都返回带错误码的 [SilkReelStats]，不抛异常，也不返回 null。
     */
    fun calculate(model: SilkReelModel): SilkReelStats {
        val guard = validate(model)
        if (guard != null) return guard

        val singleLength = singleCocoonLength(model.shellRate)
        val usable = model.cocoonCount * singleLength
        val needed = cocoonsNeeded(model.targetLength, singleLength)
        val turns = usable / model.circumference
        val weight = estimateRawWeight(usable)
        val zhang = usable * SilkReelModel.ZHANG_PER_METER
        val chi = usable * SilkReelModel.CHI_PER_METER
        val frames = splitFrames(turns)
        val inputWeight = model.inputCocoonWeightGrams()
        val yieldRate = estimateYieldRate(model.cocoonCount, usable)
        val perFrame = model.fullFrameLengthMeter()
        val utilization = frameUtilization(usable, perFrame)
        val waste = inputWeight * SilkReelModel.REELING_LOSS_RATIO
        val targetFrames = framesByTarget(model.targetLength, perFrame)
        val warnings = collectWarnings(model, usable)

        return SilkReelStats(
            usableLength = usable,
            cocoonsNeeded = needed,
            reelTurns = turns,
            rawWeightGrams = weight,
            lengthZhang = zhang,
            lengthChi = chi,
            fullFrames = frames.first,
            remainderTurns = frames.second,
            cocoonInputWeightGrams = inputWeight,
            estimatedYieldRate = yieldRate,
            lengthPerFrame = perFrame,
            frameUtilization = utilization,
            wasteGrams = waste,
            targetFrames = targetFrames,
            errorCode = SilkReelStats.OK,
            warnings = warnings,
            note = "形制推算完成"
        )
    }

    /**
     * 入参逐道校验，返回非空即拦截结果。
     * 为什么集中成一个函数：校验顺序是本包的契约，散落在主流程里容易被后续
     * 修改打乱；集中后每一道闸只负责自己的错误码。
     */
    private fun validate(model: SilkReelModel): SilkReelStats? {
        if (model.hasNonFinite()) {
            return SilkReelStats.empty(
                SilkReelStats.ERR_NON_FINITE,
                "输入含 NaN 或无穷，已按空态兜底"
            )
        }
        if (model.cocoonCount < 0) {
            return SilkReelStats.empty(
                SilkReelStats.ERR_COUNT_NEGATIVE,
                "茧数为负，枚数不能小于零"
            )
        }
        if (model.cocoonCount > SilkReelModel.COUNT_MAX) {
            return SilkReelStats.empty(
                SilkReelStats.ERR_COUNT_OVERSIZED,
                "茧数超过单批上限，按极巨异常退回"
            )
        }
        if (!model.rateInRange()) {
            return SilkReelStats.empty(
                SilkReelStats.ERR_RATE_OUT_OF_RANGE,
                "茧层率应落在 0.0 至 1.0 之间"
            )
        }
        if (model.circumference <= 0.0) {
            // 周长为零在此前置拦截：后面圈数要除以周长，先拦才能保证禁除零。
            return SilkReelStats.empty(
                SilkReelStats.ERR_CIRCUMFERENCE,
                "丝车周长必须为正，零值已拦截以免除零"
            )
        }
        if (!model.circumferenceInRange()) {
            return SilkReelStats.empty(
                SilkReelStats.ERR_CIRCUMFERENCE,
                "丝车周长超出工程上下界"
            )
        }
        if (!model.targetInRange()) {
            return SilkReelStats.empty(
                SilkReelStats.ERR_TARGET,
                "目标缫丝长为负或超过上限"
            )
        }
        return null
    }

    /**
     * 单茧丝长 = 基准丝长 × 茧层率。
     * 为什么线性折减：茧层率衡量茧层占鲜茧的比重，茧层越厚可缫部分越多，
     * 在缺乏茧质分级数据时按线性折减是最保守的一阶近似；茧层率为 0 时单茧
     * 丝长为 0，属合法空产，不是异常。
     */
    private fun singleCocoonLength(shellRate: Double): Double =
        SilkReelModel.BASE_SINGLE_REEL_LENGTH_M * shellRate

    /**
     * 反推所需茧数：目标长除以单茧丝长，向上取整；不足一枚按一枚记。
     * 两种不反推的情形返回 0：目标长为 0（本轮没给目标），单茧丝长为 0
     * （零茧层率，任何茧都缫不出丝，除法无意义）。
     */
    private fun cocoonsNeeded(targetLength: Double, singleLength: Double): Int {
        if (targetLength <= 0.0 || singleLength <= 0.0) return 0
        val raw = targetLength / singleLength
        return ceil(raw).toInt()
    }

    /**
     * 生丝净重估算：旦数定义为 9000 米丝的克重，故克重 = 丝长 × 旦数 / 9000。
     * 为什么只做估算：实际重量受含水率与缫折影响，本注记只给口径一致的参考值。
     */
    private fun estimateRawWeight(lengthMeter: Double): Double =
        lengthMeter * SilkReelModel.DENIER / 9000.0

    /**
     * 框装拆分：整框数向下取整，余圈为不足一框的小数部分。
     * 向下取整而不是四舍五入：满一框才算一框，余圈留在下一框继续绕。
     */
    private fun splitFrames(turns: Double): Pair<Int, Double> {
        if (turns <= 0.0) return 0 to 0.0
        val full = floor(turns / SilkReelModel.FULL_FRAME_TURNS).toInt()
        val remainder = turns - full * SilkReelModel.FULL_FRAME_TURNS
        return full to remainder
    }

    /**
     * 工艺提示收集：空产、低茧层率、余圈过小等情形提示但不报错。
     * 提示与错误分离：错误阻断采用，提示只供车间参考，避免把工况当成故障。
     */
    private fun collectWarnings(model: SilkReelModel, usable: Double): List<String> {
        val out = mutableListOf<String>()
        if (model.cocoonCount == 0) out.add("空丝车：本批无茧投入")
        if (model.shellRate == 0.0) out.add("零茧层率：本批茧层不可缫")
        if (usable in 0.001..1.0) out.add("丝长不足一米，建议复核茧层率")
        return out
    }

    /**
     * 估算出丝率：可用丝长占满产理论丝长的比例。
     * 满产理论丝长 = 枚数 × 基准单茧丝长；枚数为 0 时出丝率记 0，不做除零。
     */
    private fun estimateYieldRate(count: Int, usable: Double): Double {
        val theoretical = count * SilkReelModel.BASE_SINGLE_REEL_LENGTH_M
        if (theoretical <= 0.0) return 0.0
        return usable / theoretical
    }

    /**
     * 丝框利用率：可绕丝长占一框满卷容量的比例。
     * 容量为零（周长非法）时记 0；合法路径下周长已被上层拦截为正。
     */
    private fun frameUtilization(usable: Double, perFrame: Double): Double {
        if (perFrame <= 0.0) return 0.0
        val ratio = usable / perFrame
        return if (ratio > 1.0) 1.0 else ratio
    }

    /**
     * 两批形制结果比较：按可缫丝长降序，返回 -1 / 0 / 1。
     * 为什么单独给：排序场景只需要次序，重复推算两次再比字段会浪费一次校验。
     */
    fun compareByLength(left: SilkReelStats, right: SilkReelStats): Int =
        when {
            left.usableLength > right.usableLength -> -1
            left.usableLength < right.usableLength -> 1
            else -> 0
        }

    /**
     * 目标长所需框数：目标长除以每框容量，向上取整；无目标或容量为零记 0。
     */
    private fun framesByTarget(targetLength: Double, perFrame: Double): Int {
        if (targetLength <= 0.0 || perFrame <= 0.0) return 0
        return ceil(targetLength / perFrame).toInt()
    }

    /**
     * 多批形制汇总：逐批推算并收集合法结果，非法批次跳过不入列。
     * 为什么过滤而不是整批失败：形制注记允许个别批次录入异常，汇总只收可用项。
     */
    fun summarizeAll(models: List<SilkReelModel>): List<SilkReelStats> =
        models.map { calculate(it) }.filter { it.isValid }

    /** 合法批次平均丝长；无合法批次记 0。 */
    fun averageUsable(results: List<SilkReelStats>): Double {
        val valid = results.filter { it.isValid }
        if (valid.isEmpty()) return 0.0
        return valid.map { it.usableLength }.average()
    }

    /** 丝长最长的合法批次；无合法批次返回 null。 */
    fun longestResult(results: List<SilkReelStats>): SilkReelStats? =
        results.filter { it.isValid }.maxByOrNull { it.usableLength }

    /** 提示条目拼成一行注记；无提示返回空串。 */
    fun warningSummary(stats: SilkReelStats): String =
        stats.warnings.joinToString("；")

    /** 丝长展示格式化：米、丈、尺三段拼成注记文案。 */
    fun describeLength(stats: SilkReelStats): String {
        if (!stats.isValid) return "无有效丝长"
        return "${stats.usableLength} 米（约 ${stats.lengthZhang} 丈 / ${stats.lengthChi} 尺）"
    }

    /**
     * 圈数取整预览：供界面展示满框圈数。
     * 为什么单独给：圈数本身保留小数便于校核，满框圈数取整后才是装车口径；
     * 两者分离避免展示层再做一次取整而口径不一。
     */
    fun fullTurnPreview(stats: SilkReelStats): Int =
        if (stats.isValid) ceil(stats.reelTurns).toInt() else 0
}
