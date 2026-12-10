package io.legado.app.core.host.winchform

import kotlin.math.PI
import kotlin.math.min

/**
 * 辘轳形制宿主：由卷筒直径、摇柄半径、井深推算提水工艺派生量。
 * 分层理由：Model 管口径与数据结构，Host 管校验顺序、几何推算与兜底，Stats 只做分布聚合。
 * 兜底口径：越界一律返回带错误码的确定对象，不抛异常；除零前先判分母为零。
 */
class WinchformHost {

    /**
     * 形制推算主入口：三项入参以米计，返回确定的 FormResult。
     * 校验顺序：先排非有限值，再排非正与负值，最后核上下限；任一环节不过即兜底返回。
     */
    fun compute(drumDiameter: Double, crankRadius: Double, wellDepth: Double): FormResult {
        val input = FormInput(drumDiameter, crankRadius, wellDepth)
        val code = validate(input)
        if (code != 0) {
            return fallback(input, code)
        }
        // 卷筒周长：圆周长公式，直径决定每转能卷上多长的绳
        val circumference = PI * drumDiameter
        // 每转卷绳长与周长相等：摇柄整转，卷筒同步整转
        val ropePerTurn = circumference
        // 提水转数：井深按每转卷绳长折算；周长为零已在非正校验中拦截，此处不再除零
        val turns = wellDepth / ropePerTurn
        // 绳长需求：有效提程加系留余量，余量用于缠卷筒与系桶把
        val ropeLengthNeeded = wellDepth + WinchformConstants.ROPE_MARGIN_M
        // 每转提水量：满桶容量按各转分摊，提程越长每转分得越少；深度为零已拦截
        val volumePerTurn = WinchformConstants.BUCKET_CAPACITY_L * ropePerTurn / wellDepth
        // 出力比：摇柄半径比卷筒半径，即力矩臂比；比值越大同样桶重越省力
        val leverage = crankRadius / (drumDiameter / 2.0)
        // 单转耗时：标准半径下取基准秒数；摇柄越长手把每转走过弧长越大，耗时按半径比放大
        val turnSeconds = WinchformConstants.BASE_TURN_SECONDS *
            (crankRadius / WinchformConstants.REF_CRANK_RADIUS_M)
        val liftTime = turns * turnSeconds

        return FormResult(
            input = input,
            circumference = circumference,
            ropePerTurn = ropePerTurn,
            turns = turns,
            ropeLengthNeeded = ropeLengthNeeded,
            volumePerTurnL = volumePerTurn,
            bucketVolumeL = WinchformConstants.BUCKET_CAPACITY_L,
            liftTimeSeconds = liftTime,
            leverageRatio = leverage,
            errorCode = 0,
            message = "形制推算通过，出力比 %.2f".format(leverage)
        )
    }

    /**
     * 数据类入参便捷入口：解包后转交主推算逻辑，避免两处重复校验。
     */
    fun computeInput(input: FormInput): FormResult {
        return compute(input.drumDiameter, input.crankRadius, input.wellDepth)
    }

    /**
     * 批量推算：逐条计算后原样交回清单，Stats 再做聚合。
     * 为什么不在这里聚合：推算与统计分层，单条结果可独立用于注记条目。
     */
    fun computeAll(inputs: List<FormInput>): List<FormResult> {
        return inputs.map { computeInput(it) }
    }

    /**
     * 校验口径：返回错误码，0 表示通过。
     * 顺序理由：非有限值会污染所有大小比较，必须最先拦截；几何非正比除零风险，次之；
     * 井深只允许非负；最后核对上下限，区分"超上限"与"低于下限"两类残误。
     */
    fun validate(input: FormInput): Int {
        if (!input.drumDiameter.isFinite() ||
            !input.crankRadius.isFinite() ||
            !input.wellDepth.isFinite()
        ) {
            return 3001
        }
        if (input.drumDiameter <= 0.0) return 3002
        if (input.crankRadius <= 0.0) return 3003
        if (input.wellDepth < 0.0) return 3004
        val overMax = input.drumDiameter > WinchformConstants.MAX_DIAMETER_M ||
            input.crankRadius > WinchformConstants.MAX_CRANK_M ||
            input.wellDepth > WinchformConstants.MAX_DEPTH_M
        if (overMax) return 3005
        val belowMin = input.drumDiameter < WinchformConstants.MIN_POSITIVE_M ||
            input.crankRadius < WinchformConstants.MIN_POSITIVE_M ||
            input.wellDepth < WinchformConstants.MIN_POSITIVE_M
        if (belowMin) return 3006
        return 0
    }

    /**
     * 兜底构造：非法入参的派生量一律取 0.0，出力比取 0.0，错误码与说明带回。
     * 适用条件：所有校验失败路径统一走这里，保证字段类型非空、无 null 逃逸。
     */
    private fun fallback(input: FormInput, code: Int): FormResult {
        val reason = when (code) {
            3001 -> "参数含 NaN 或无穷，无法推算"
            3002 -> "卷筒直径非正，几何关系不成立"
            3003 -> "摇柄半径非正，出力比无意义"
            3004 -> "井深为负，按残误兜底"
            3005 -> "参数超出形制上限"
            3006 -> "参数低于正向下限，视为零尺寸残误"
            else -> "形制参数不可用"
        }
        return FormResult(
            input = input,
            circumference = 0.0,
            ropePerTurn = 0.0,
            turns = 0.0,
            ropeLengthNeeded = 0.0,
            volumePerTurnL = 0.0,
            bucketVolumeL = WinchformConstants.BUCKET_CAPACITY_L,
            liftTimeSeconds = 0.0,
            leverageRatio = 0.0,
            errorCode = code,
            message = reason
        )
    }

    /**
     * 卷筒周长：独立方法供注记页单独核对几何量；直径非正时返回 0.0，不抛异常。
     */
    fun circumferenceOf(drumDiameter: Double): Double {
        if (!drumDiameter.isFinite() || drumDiameter <= 0.0) return 0.0
        return PI * drumDiameter
    }

    /**
     * 提水转数：井深除以每转卷绳长；分母为零或非有限时返回 0.0，禁止除零。
     */
    fun turnsFor(wellDepth: Double, drumDiameter: Double): Double {
        val perTurn = circumferenceOf(drumDiameter)
        if (!wellDepth.isFinite() || wellDepth < 0.0 || perTurn <= 0.0) return 0.0
        return wellDepth / perTurn
    }

    /**
     * 单转耗时：按摇柄半径相对标准半径的比例放大基准秒数；半径非正时返回基准秒数兜底。
     */
    fun turnSecondsFor(crankRadius: Double): Double {
        if (!crankRadius.isFinite() || crankRadius <= 0.0) {
            return WinchformConstants.BASE_TURN_SECONDS
        }
        return WinchformConstants.BASE_TURN_SECONDS *
            (crankRadius / WinchformConstants.REF_CRANK_RADIUS_M)
    }

    /**
     * 出力比：摇柄半径比卷筒半径；直径非正时返回 0.0，避免除零得到无穷比。
     */
    fun leverageOf(crankRadius: Double, drumDiameter: Double): Double {
        if (!crankRadius.isFinite() || !drumDiameter.isFinite() || drumDiameter <= 0.0) return 0.0
        return crankRadius / (drumDiameter / 2.0)
    }

    /**
     * 形制是否可用：有限、非正校验通过且落在上下限内，供表单前置拦截。
     */
    fun isValid(input: FormInput): Boolean {
        return validate(input) == 0
    }

    /**
     * 出力比档位：按省力程度归为费力、适中、省力三档写法。
     * 阈值口径：以标准半径比 0.5 为适中参照，小于一半偏费力，大于两倍偏省力。
     */
    fun leverageBand(ratio: Double): String {
        if (!ratio.isFinite() || ratio <= 0.0) return "比值不明"
        return when {
            ratio < 0.25 -> "费力"
            ratio < 1.0 -> "适中"
            else -> "省力"
        }
    }

    /**
     * 两项形制对照：出力比高者更省力；任一则无效时记为持平，不抛异常。
     * 转数差仅作参考，排序以出力比为准。
     */
    fun compare(left: FormResult, right: FormResult): FormComparison {
        val leverageGap = left.leverageRatio - right.leverageRatio
        val turnsGap = left.turns - right.turns
        val betterId = when {
            !left.isOk || !right.isOk -> "tie"
            left.leverageRatio > right.leverageRatio -> "left"
            right.leverageRatio > left.leverageRatio -> "right"
            else -> "tie"
        }
        val note = when (betterId) {
            "left" -> "左则出力比高，摇转更省力"
            "right" -> "右则出力比高，摇转更省力"
            "tie" -> if (!left.isOk || !right.isOk) "含无效条目，无法对照省力程度" else "两则出力比持平"
            else -> "两则出力比持平"
        }
        return FormComparison(
            leftResult = left,
            rightResult = right,
            leverageGap = leverageGap,
            turnsGap = turnsGap,
            betterId = betterId,
            note = note
        )
    }

    /**
     * 极限转速参考：给定转数与摇柄半径，估算整程耗时；入参非法时返回 0.0。
     */
    fun estimateTime(turns: Double, crankRadius: Double): Double {
        if (!turns.isFinite() || turns < 0.0) return 0.0
        return turns * turnSecondsFor(crankRadius)
    }

    /**
     * 绳长余量写法：返回提程加余量的人读长度，非法条目注明问题类别。
     */
    fun describeRope(result: FormResult): String {
        if (!result.isOk) return "绳长未通过：${result.message}"
        return "需绳 %.2f 米（提程 %.2f 米加余量 %.2f 米）".format(
            result.ropeLengthNeeded,
            result.input.wellDepth,
            WinchformConstants.ROPE_MARGIN_M
        )
    }

    /**
     * 人读描述：拼出转数、耗时、每转提水量与出力档位，无效条目注明问题类别。
     */
    fun describe(result: FormResult): String {
        if (!result.isOk) return "形制未通过：${result.message}"
        val band = leverageBand(result.leverageRatio)
        return "%.1f 转，耗时 %.1f 秒，每转 %.2f 升，出力比 %.2f（$band）".format(
            result.turns,
            result.liftTimeSeconds,
            result.volumePerTurnL,
            result.leverageRatio
        )
    }

    /**
     * 取两则中较省力者：均无效返回 null 由调用方兜底；本方法只做比较不造对象。
     */
    fun pickBetter(left: FormResult, right: FormResult): FormResult? {
        if (!left.isOk && !right.isOk) return null
        if (!left.isOk) return right
        if (!right.isOk) return left
        return if (left.leverageRatio >= right.leverageRatio) left else right
    }

    /**
     * 安全直径：把任意入参夹到正向下限与上限之间，供兜底界面取中性参照值。
     */
    fun safeDiameter(raw: Double): Double {
        if (!raw.isFinite()) return WinchformConstants.MIN_POSITIVE_M
        return min(raw, WinchformConstants.MAX_DIAMETER_M).coerceAtLeast(
            WinchformConstants.MIN_POSITIVE_M
        )
    }
}
