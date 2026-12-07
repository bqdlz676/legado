package io.legado.app.core.scrollletter.axis

/**
 * 卷轴到端回弹 · 过冲量随时间衰减（纯 JVM，时间由入参注入，不读系统钟）。
 * 为什么单列：回弹是到端后的独立相位；衰减窗口与行程曲线解耦，便于单独压测
 * 「未到端 / 衰减中 / 已落定」三段边界。
 */

/** 卷轴相位：展开中 / 回弹中 / 已落定，三态互斥。 */
enum class AxisStage {
    /** 展开中：尚未到端，回弹量恒为 0。 */
    ROLLING,

    /** 回弹中：已到端，过冲量在衰减窗口内回落。 */
    REBOUNDING,

    /** 已落定：回弹窗口结束，行程贴死总行程。 */
    SETTLED,
}

/**
 * 回弹衰减纯函数集合；不读钟、不随机，同输入两次结果逐位一致。
 */
object ScrollAxisRebound {

    /**
     * 计算到端后某一时刻的剩余回弹量（格）。
     * @param afterEndMs 到端之后经过的毫秒数；负值按未到端处理（不产生回弹）。
     * @param reboundDurationMs 衰减窗口（毫秒）；非正由门面闸拦截。
     * @param overshootCells 总回弹量（格）。
     * @return 剩余回弹量（格，非负）；窗口结束后为 0。
     */
    fun remaining(afterEndMs: Long, reboundDurationMs: Long, overshootCells: Float): Float {
        // 未到端：没有过冲，剩余回弹即满量由门面按 ROLLING 清零，这里返回满量供门面核对。
        if (afterEndMs <= 0L) return overshootCells
        // 窗口结束：过冲全部收回，不得残留负回弹。
        if (afterEndMs >= reboundDurationMs) return 0f
        val ratio = 1f - afterEndMs.toFloat() / reboundDurationMs.toFloat()
        return overshootCells * ratio.coerceIn(0f, 1f)
    }

    /**
     * 判定回弹相位。
     * @param afterEndMs 到端后经过毫秒数；负值表示尚未到端。
     * @param reboundDurationMs 衰减窗口（毫秒）。
     */
    fun stage(afterEndMs: Long, reboundDurationMs: Long): AxisStage = when {
        afterEndMs < 0L -> AxisStage.ROLLING
        afterEndMs >= reboundDurationMs -> AxisStage.SETTLED
        else -> AxisStage.REBOUNDING
    }
}
