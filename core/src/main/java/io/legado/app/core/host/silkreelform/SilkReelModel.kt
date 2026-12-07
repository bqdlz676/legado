package io.legado.app.core.host.silkreelform

/**
 * 丝车形制输入模型：记录一批茧在一台丝车上缫丝之前的工艺参数。
 *
 * 口径来源：缫丝工段的形制注记，只做参数换算，不接织机（绕开 loomshuttle /
 * heddle / beater / warp 等织机包）。所有数值在 Host 侧完成越界判定，模型本身
 * 只承载原始入参，不做抛异常式校验。
 *
 * @param cocoonCount 投入茧数，单位枚；0 表示空丝车，负值由 Host 判为非法。
 * @param shellRate 茧层率，按比例取值（0.0–1.0）；0.32 即茧层重量占鲜茧重量 32%。
 * @param circumference 丝车周长，单位米每圈；必须为正，零值会导致圈数除零，前置拦截。
 * @param targetLength 目标缫丝长，单位米；用于反推所需茧数，取 0 表示本轮不反推。
 */
data class SilkReelModel(
    val cocoonCount: Int,
    val shellRate: Double,
    val circumference: Double,
    val targetLength: Double = 0.0
) {

    companion object {
        /**
         * 基准单茧丝长，单位米每枚。
         * 为什么取 1500：茧层率为 1.0 时单茧茧层全部可缫的理论上限约一千五百米，
         * 实际单茧丝长随茧层率线性折减；该常数只用于本包内部换算，不对外承诺物理精度。
         */
        const val BASE_SINGLE_REEL_LENGTH_M = 1500.0

        /** 茧层率合法上界，比例口径即 1.0；下界固定为 0.0。 */
        const val RATE_MAX = 1.0

        /** 茧层率合法下界，比例口径即 0.0。 */
        const val RATE_MIN = 0.0

        /** 丝车周长合法上界（米）；超过此值视为录入极巨异常，而非真实丝车。 */
        const val CIRCUMFERENCE_MAX = 100.0

        /** 丝车周长合法下界（米）；工程上丝车周长不可能低于 0.1 米。 */
        const val CIRCUMFERENCE_MIN = 0.1

        /** 目标缫丝长合法上界（米）；超过视为录入极巨，避免反推茧数溢出。 */
        const val TARGET_LENGTH_MAX = 1_000_000.0

        /** 单批茧数上限（枚）；超过视为录入极巨。 */
        const val COUNT_MAX = 1_000_000

        /** 生丝纤度基准（旦）：常用 20 旦生丝，用于由丝长估算生丝重量。 */
        const val DENIER = 20.0

        /** 每框满卷圈数：一台丝车绕满一框的定型圈数，超出部分计入余圈。 */
        const val FULL_FRAME_TURNS = 400

        /** 米折市尺系数：1 米 = 3 市尺，旧制注记沿用市尺口径。 */
        const val CHI_PER_METER = 3.0

        /** 米折市丈系数：1 丈 = 10 尺，故 1 米 = 0.3 丈。 */
        const val ZHANG_PER_METER = 0.3

        /** 单粒鲜茧参考克重（克/枚），用于估算投茧总重。 */
        const val COCOON_WEIGHT_G = 0.5

        /** 缫折损耗基准：鲜茧到生丝的工艺折损参考比例，仅作估算口径。 */
        const val REELING_LOSS_RATIO = 0.15
    }

    /**
     * 输入是否含有非数值（NaN 或无穷）。
     * 为什么单独抽函数：Host 第一道闸就是过滤非数值，若散落在判断里，后续新增字段
     * 容易漏检；集中一处后加字段只需补一行。
     */
    fun hasNonFinite(): Boolean =
        shellRate.isNaN() || shellRate.isInfinite() ||
            circumference.isNaN() || circumference.isInfinite() ||
            targetLength.isNaN() || targetLength.isInfinite()

    /** 茧数是否落在合法闭区间内。 */
    fun countInRange(): Boolean = cocoonCount in 0..COUNT_MAX

    /** 茧层率是否落在合法闭区间内。 */
    fun rateInRange(): Boolean = shellRate in RATE_MIN..RATE_MAX

    /** 周长是否落在合法闭区间内。 */
    fun circumferenceInRange(): Boolean =
        circumference >= CIRCUMFERENCE_MIN && circumference <= CIRCUMFERENCE_MAX

    /** 目标长是否落在合法闭区间内。 */
    fun targetInRange(): Boolean =
        targetLength >= 0.0 && targetLength <= TARGET_LENGTH_MAX

    /** 比例口径的茧层率百分数，供展示层直接取用。 */
    fun shellRatePercent(): Double = shellRate * 100.0

    /** 是否空车：茧数为 0，本批不产生丝长。 */
    fun isEmptyBatch(): Boolean = cocoonCount == 0

    /** 投茧总重估算（克）：枚数乘单粒参考克重。 */
    fun inputCocoonWeightGrams(): Double = cocoonCount * COCOON_WEIGHT_G

    /** 周长折算每框满卷丝长（米）：周长按圈数累计。 */
    fun fullFrameLengthMeter(): Double = circumference * FULL_FRAME_TURNS

    /** 是否给出了目标长；零目标表示本轮不反推需茧量。 */
    fun isTargetGiven(): Boolean = targetLength > 0.0

    /** 形制入参注记文案，供日志对照推算前后取值。 */
    fun describe(): String =
        "茧 $cocoonCount · 层率 $shellRate · 周长 $circumference · 目标 $targetLength"
}
