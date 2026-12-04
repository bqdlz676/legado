package io.legado.app.core.a2.astro2

/**
 * 星历画像只读快照。
 *
 * 为什么用不可变快照：计数在换算链路里持续累加，直接暴露可变字段会让上层读到半更新状态；
 * 取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param calls 换算查询总次数（儒略日 / 定气 / 月相 / 真太阳时合计）
 * @param assumed 残缺或越界兜底落定次数（待复核）
 * @param clamped 越界值被截到合法区间次数
 * @param invalid 输入不可信（NaN / Inf / 年份越界等）次数
 * @param wrapped 周期 / 圆周越界经归一或回绕次数
 * @param termDistribution 归一后节气序号 → 命中次数；无查询为空
 */
data class Astro2Stats(
    val calls: Long,
    val assumed: Long,
    val clamped: Long,
    val invalid: Long,
    val wrapped: Long,
    val termDistribution: Map<Int, Long>,
) {

    companion object {
        /** 空基线：计数归零、分布为空，避免下游对 null 快照拆字段。 */
        val Empty: Astro2Stats = Astro2Stats(0, 0, 0, 0, 0, emptyMap())
    }
}

/**
 * 可变累加器：四类换算结果就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与落分布，档位 / 相位 / 时差判定归 Calendar 与 Phases。
 */
class Astro2StatsRecorder {

    private var calls = 0L
    private var assumed = 0L
    private var clamped = 0L
    private var invalid = 0L
    private var wrapped = 0L
    private val termDistribution = LinkedHashMap<Int, Long>()

    /** 上报一次儒略日换算；年月日落定痕迹分别进对应槽。 */
    fun recordJulian(r: JulianResult) {
        calls++
        assumed += r.assumed.toLong()
        clamped += r.clamped.toLong()
        invalid += r.invalid.toLong()
    }

    /** 上报一次定气裁决；按节气序号记分布。 */
    fun recordTerm(t: SolarTerm) {
        calls++
        assumed += t.assumed.toLong()
        wrapped += t.wrapped.toLong()
        invalid += t.invalid.toLong()
        if (t.index >= 0) {
            termDistribution[t.index] = (termDistribution[t.index] ?: 0L) + 1L
        }
    }

    /** 上报一次月相裁决。 */
    fun recordMoon(m: MoonPhase) {
        calls++
        assumed += m.assumed.toLong()
        wrapped += m.wrapped.toLong()
        invalid += m.invalid.toLong()
    }

    /** 上报一次真太阳时换算。 */
    fun recordSolarTime(s: SolarTimeResult) {
        calls++
        assumed += s.assumed.toLong()
        wrapped += s.wrapped.toLong()
        invalid += s.invalid.toLong()
    }

    /** 取当前计数只读快照；分布拷贝出去，避免内部 map 被外部改写。 */
    fun snapshot(): Astro2Stats = Astro2Stats(
        calls = calls,
        assumed = assumed,
        clamped = clamped,
        invalid = invalid,
        wrapped = wrapped,
        termDistribution = termDistribution.toMap(),
    )
}

/** 布尔痕迹转计数：true 记 1，false 记 0，保持累加口径统一。 */
private fun Boolean.toLong(): Long = if (this) 1L else 0L
