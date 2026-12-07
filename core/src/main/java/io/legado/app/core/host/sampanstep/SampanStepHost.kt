package io.legado.app.core.host.sampanstep

// 航速分档宿主：吃瞬时航速，吐五阶归属与区间边界。
// 适用条件：内河与近海漕运船型；竞速艇航速超出奔档上界仍归奔档，不另设超档。
class SampanStepHost {

    // 主入口：先挡脏值与负速，再按写死的下界落档；失败一律返回 Failure，不抛异常。
    fun classify(sample: SampanStepSample): SampanStepResult {
        val speed = sample.speed

        // NaN 前置拦截：NaN 与任何数比较都为 false，漏到 when 里会静默落到最低档。
        if (speed.isNaN()) {
            return SampanStepResult.Failure(SampanStepError.E_NAN, "航速为 NaN")
        }
        // 无穷大单独成码：它不是合法航速，不能按极大值归入奔档蒙混过关。
        if (speed.isInfinite()) {
            return SampanStepResult.Failure(SampanStepError.E_INF, "航速为无穷大")
        }
        // 负速属于上游里程方向错误，航速没有物理意义，先于分档挡下。
        if (speed < 0.0) {
            return SampanStepResult.Failure(SampanStepError.E_NEGATIVE, "航速为负")
        }

        val band = SampanStepBand.of(speed)
        val upper = upperBound(band)
        return SampanStepResult.Success(
            SampanStepSuccess(band = band, speed = speed, lower = band.lower, upper = upper)
        )
    }

    // 档上界：取相邻更高一档的下界；奔档为最高档，上界取正无穷。
    // 区间口径左闭右开 [lower, upper)，与枚举下界含的等值归属保持一致。
    private fun upperBound(band: SampanStepBand): Double {
        val order = SampanStepBand.values()
        val index = order.indexOf(band)
        return if (index + 1 < order.size) order[index + 1].lower else Double.POSITIVE_INFINITY
    }

    // 是否恰好踩在阶边界上：注记层据此给边界样本加描边，提示归属临界。
    fun isAtBoundary(speed: Double): Boolean {
        if (speed.isNaN() || speed.isInfinite() || speed < 0.0) return false
        for (band in SampanStepBand.values()) {
            if (speed == band.lower) return true
        }
        return false
    }

    // 两档之间是否相邻：航路图上用相邻档判断航速是缓变还是跳档。
    fun areAdjacent(first: SampanStepBand, second: SampanStepBand): Boolean {
        val order = SampanStepBand.values()
        return kotlin.math.abs(order.indexOf(first) - order.indexOf(second)) == 1
    }

    // 一句话描述：落档动作加速度区间，供侧栏摘要直接展示。
    fun describe(success: SampanStepSuccess): String {
        return "${success.band.motion} ${format(success.speed)} 节，区间 [${format(success.lower)}, ${formatUpper(success.upper)})"
    }

    private fun format(value: Double): String {
        return "%.2f".format(value)
    }

    private fun formatUpper(value: Double): String {
        return if (value.isInfinite()) "∞" else "%.2f".format(value)
    }

    // 下一档：奔档已是最高档，返回自身，避免航路图上越档取空。
    fun nextBand(band: SampanStepBand): SampanStepBand {
        val order = SampanStepBand.values()
        val index = order.indexOf(band)
        return if (index + 1 < order.size) order[index + 1] else band
    }

    // 上一档：泊档已是最低档，返回自身，靠岸方向不出现负档位。
    fun previousBand(band: SampanStepBand): SampanStepBand {
        val order = SampanStepBand.values()
        val index = order.indexOf(band)
        return if (index - 1 >= 0) order[index - 1] else band
    }

    // 两档相隔阶数：用于航路图判断航速是缓变还是跳档；同档相隔为零。
    fun stepsBetween(first: SampanStepBand, second: SampanStepBand): Int {
        val order = SampanStepBand.values()
        return kotlin.math.abs(order.indexOf(first) - order.indexOf(second))
    }

    // 是否超速：达到奔档下界即视为全速，注记层给全速样本加动效标记。
    fun isOverSpeed(speed: Double): Boolean {
        return !speed.isNaN() && !speed.isInfinite() && speed >= SampanStepBand.RUN.lower
    }

    // 档内速度富余度：当前速度高出本档下界的比例，越高说明越接近升入下一档。
    // 适用条件：成功落档样本；泊档下界为零，富余度直接取速度归一化值。
    fun headroom(success: SampanStepSuccess): Double {
        if (success.lower <= 0.0) {
            return if (success.speed <= 0.0) 0.0 else 1.0
        }
        return (success.speed - success.lower) / success.lower
    }

    // 区间文案：左闭右开口径落成可读字符串，供侧栏与图例直接展示。
    fun intervalText(band: SampanStepBand): String {
        val upper = upperBound(band)
        val upperText = if (upper.isInfinite()) "∞" else "%.1f".format(upper)
        return "[%.1f, %s)".format(band.lower, upperText)
    }

    // 容错落档：脏值返回 null 由调用方兜底，不抛异常；与主入口 Failure 口径互补。
    fun classifyOrNull(sample: SampanStepSample): SampanStepSuccess? {
        return when (val res = classify(sample)) {
            is SampanStepResult.Success -> res.value
            is SampanStepResult.Failure -> null
        }
    }

    companion object {
        // 五阶下界写死在此处备查；真正落档口径以枚举 of() 为准。
        const val BERTH_MIN = 0.0
        const val ROCK_MIN = 1.0
        const val ROW_MIN = 3.0
        const val FLY_MIN = 6.0
        const val RUN_MIN = 10.0
    }
}
