package io.legado.app.core.host.watermillform

import kotlin.math.PI
import kotlin.math.sqrt

/**
 * 水轮形制宿主：纯函数推算，无平台依赖、无随机、无系统钟；时间一律由入参带入。
 * 二阶影响：推算结果只供工艺注记展示，不反写输入参数，也不触发跨包状态。
 */
class WatermillformHost(private val nowMs: Long) {

    private var state: FormState = FormState.Idle
    private var lastStats: FormStats = FormStats.Empty

    /** 当前状态只读出口；外部拿不到可变引用，避免绕开校验改数值。 */
    fun state(): FormState = state

    /** 最近一次统计快照；空态返回 FormStats.Empty，不造 null。 */
    fun stats(): FormStats = lastStats.snapshot()

    /** 动作入口：Evaluate 走推算，Inspect 回看，Reset 回空态；分支两条语句以上必须带花括号。 */
    fun apply(action: FormAction): FormState {
        when (action) {
            is FormAction.Evaluate -> {
                evaluate(action.spec.diameterM, action.spec.headM, action.spec.flowM3s)
            }
            FormAction.Inspect -> {
                // 回看不改状态，只把当前状态再交出去，保证动作幂等。
            }
            FormAction.Reset -> reset()
        }
        return state
    }

    /** 重置：状态回 Idle，统计回 Empty；幂等，重复调用结果一致。 */
    fun reset() {
        state = FormState.Idle
        lastStats = FormStats.Empty
    }

    /**
     * 主入口：轮径 / 水头 / 流量 → 转速、功率、日磨面量。
     * 越界与非数值一律返回 Rejected 错误码；任何除法前先保证除数大于零，杜绝除零。
     */
    fun evaluate(diameterM: Double, headM: Double, flowM3s: Double): FormResult {
        val spec = WheelSpec(diameterM, headM, flowM3s)

        val nanCode = checkNotFinite(spec)
        if (nanCode != FormCode.Ok) {
            val reason = "参数含 NaN 或无穷，拒绝参与推算"
            state = FormState.Failed(nanCode, reason)
            lastStats = FormStats.Empty
            return FormResult.Rejected(nanCode, reason)
        }

        val rangeCode = checkRange(spec)
        if (rangeCode != FormCode.Ok) {
            val reason = describe(rangeCode)
            state = FormState.Failed(rangeCode, reason)
            lastStats = FormStats.Empty
            return FormResult.Rejected(rangeCode, reason)
        }

        val computed = compute(spec)
        lastStats = FormStats.fromComputed(computed)
        state = if (isMarginalHead(spec.headM)) {
            FormState.Degraded(computed)
        } else {
            FormState.Ready(computed)
        }
        return FormResult.Success(computed)
    }

    /** 批量推算：逐条走同一校验与公式；失败条目保留 Rejected，不拖累其余条目。 */
    fun evaluateAll(specs: List<WheelSpec>): List<FormResult> {
        val results = ArrayList<FormResult>(specs.size)
        var merged = FormStats.Empty
        for (spec in specs) {
            val result = evaluate(spec.diameterM, spec.headM, spec.flowM3s)
            results.add(result)
            if (result is FormResult.Success) {
                merged = FormStats.merge(merged, FormStats.fromComputed(result.computed))
            }
        }
        lastStats = merged
        return results
    }

    /** 对照两条已算结果：按日磨面量高下排序，返回 1 左高 / -1 右高 / 0 持平；非法条目记 0。 */
    fun compareDaily(left: WheelComputed, right: WheelComputed): Int {
        return when {
            left.dailyFlourKg > right.dailyFlourKg -> 1
            left.dailyFlourKg < right.dailyFlourKg -> -1
            else -> 0
        }
    }

    /** 非数值排查：NaN 与正负无穷都判 NaNDetected；适用条件是入参可能来自网络或文本换算。 */
    private fun checkNotFinite(spec: WheelSpec): FormCode {
        if (spec.diameterM.isNaN() || spec.diameterM.isInfinite()) return FormCode.NaNDetected
        if (spec.headM.isNaN() || spec.headM.isInfinite()) return FormCode.NaNDetected
        if (spec.flowM3s.isNaN() || spec.flowM3s.isInfinite()) return FormCode.NaNDetected
        return FormCode.Ok
    }

    /**
     * 取值排查：先判非正（除零与反向水力无意义），再判上下界。
     * 顺序不能反：负数若先撞界会被笼统归入 OutOfBounds，丢失具体是哪一项非法。
     */
    private fun checkRange(spec: WheelSpec): FormCode {
        if (spec.diameterM <= 0.0) return FormCode.DiameterInvalid
        if (spec.headM <= 0.0) return FormCode.HeadInvalid
        if (spec.flowM3s <= 0.0) return FormCode.FlowInvalid
        if (spec.diameterM < FormBound.DIAMETER_MIN || spec.diameterM > FormBound.DIAMETER_MAX) {
            return FormCode.OutOfBounds
        }
        if (spec.headM < FormBound.HEAD_MIN || spec.headM > FormBound.HEAD_MAX) {
            return FormCode.OutOfBounds
        }
        if (spec.flowM3s < FormBound.FLOW_MIN || spec.flowM3s > FormBound.FLOW_MAX) {
            return FormCode.OutOfBounds
        }
        return FormCode.Ok
    }

    /** 错误码到人话：理由只用于注记展示，不参与分支判断。 */
    private fun describe(code: FormCode): String = when (code) {
        FormCode.DiameterInvalid -> "轮径必须为正数"
        FormCode.HeadInvalid -> "水头必须为正数"
        FormCode.FlowInvalid -> "流量必须为正数"
        FormCode.OutOfBounds -> "参数超出常规模型上下界"
        FormCode.NaNDetected -> "参数非有限数值"
        FormCode.Ok -> "参数有效"
    }

    /**
     * 推算本体：
     * 1) 射流近似水速 v = sqrt(2 g h η)；
     * 2) 轮缘线速即 v，折角速度 ω = v / r，rpm = ω·60/(2π)，半径 r = D/2，已由校验保证 >0；
     * 3) 水力可用能 P0 = ρ g Q h，水轮出力 P = P0·η，折损 = P0 − P；
     * 4) 转矩 T = P / ω，ω 非正记 0，杜绝除零；
     * 5) 日磨面量 = P/1000 × 每日时辰 × 每千瓦时出粉系数。
     * 适用条件：旧式冲击式水轮，水头与流量都在常规模型内；超出此域请走 Rejected。
     */
    private fun compute(spec: WheelSpec): WheelComputed {
        val radius = spec.diameterM / 2.0
        val jetSpeed = sqrt(2.0 * GRAVITY * spec.headM * WHEEL_EFFICIENCY)
        val angularVelocity = if (radius > 0.0) jetSpeed / radius else 0.0
        val rpm = angularVelocity * 60.0 / (2.0 * PI)
        val hydraulicPower = WATER_DENSITY * GRAVITY * spec.flowM3s * spec.headM
        val powerWatts = hydraulicPower * WHEEL_EFFICIENCY
        val lossWatts = hydraulicPower * HYDRAULIC_LOSS_RATIO
        val torqueNm = if (angularVelocity > 0.0) powerWatts / angularVelocity else 0.0
        val headPressureKpa = WATER_DENSITY * GRAVITY * spec.headM / 1000.0
        val dailyFlourKg = powerWatts / 1000.0 * DAILY_HOURS * FLOUR_KG_PER_KWH
        val profile = classifyProfile(spec.headM, spec.flowM3s)
        return WheelComputed(
            spec = spec,
            rpm = rpm,
            rimSpeedMps = jetSpeed,
            powerWatts = powerWatts,
            lossWatts = lossWatts,
            torqueNm = torqueNm,
            headPressureKpa = headPressureKpa,
            dailyFlourKg = dailyFlourKg,
            profile = profile
        )
    }

    /** 水力可用能：出力与折损之和；单独列出便于核对效率拆分是否对得上。 */
    fun availablePower(computed: WheelComputed): Double {
        return computed.powerWatts + computed.lossWatts
    }

    /** 工况分级到注记名：只给展示用中文，不参与公式分支。 */
    fun profileLabel(profile: FormProfile): String = when (profile) {
        FormProfile.HighHead -> "高水头"
        FormProfile.LowHead -> "低水头"
        FormProfile.HighFlow -> "大流量"
        FormProfile.Balanced -> "均衡"
    }

    /** 水头贴边带宽内判 Degraded：水太薄，转速与出力都贴边，结果只可参考。 */
    private fun isMarginalHead(headM: Double): Boolean {
        val slack = FormBound.HEAD_MIN * FormBound.MARGINAL_HEAD_SLACK
        return headM <= FormBound.HEAD_MIN + slack
    }

    /**
     * 工况分级：低水头先判，再高水头，再大流量，余下归均衡。
     * 阈值取上下界的两成与七成：只做注记，不改动推算结果。
     */
    private fun classifyProfile(headM: Double, flowM3s: Double): FormProfile {
        val headLow = FormBound.HEAD_MIN + FormBound.PROFILE_LOW_POS * (FormBound.HEAD_MAX - FormBound.HEAD_MIN)
        val headHigh = FormBound.HEAD_MIN + FormBound.PROFILE_HIGH_POS * (FormBound.HEAD_MAX - FormBound.HEAD_MIN)
        val flowHigh = FormBound.FLOW_MIN + FormBound.PROFILE_HIGH_POS * (FormBound.FLOW_MAX - FormBound.FLOW_MIN)
        return when {
            headM <= headLow -> FormProfile.LowHead
            headM >= headHigh -> FormProfile.HighHead
            flowM3s >= flowHigh -> FormProfile.HighFlow
            else -> FormProfile.Balanced
        }
    }
}
