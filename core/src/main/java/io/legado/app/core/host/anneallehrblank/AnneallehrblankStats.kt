package io.legado.app.core.host.anneallehrblank

/**
 * 六种兜底包的只读累计计数。
 * 缺陷按六桶归集，与正常路径分账；兜底归一化次数单独累计，
 * 便于观测上游入参质量是否需要在壳层先做清洗。
 */
class AnneallehrblankStats {

    /** 进入 Host 的总调用次数。 */
    var eventTotal: Int = 0
        private set

    /** 六种缺陷都未命中、直接放行的次数。 */
    var okCount: Int = 0
        private set

    /** 经过兜底归一化的次数；含全部六类缺陷。 */
    var fallbackAppliedCount: Int = 0
        private set

    /** 空料坯次数。 */
    var emptyParisonCount: Int = 0
        private set

    /** 零壁厚次数。 */
    var zeroWallCount: Int = 0
        private set

    /** 负料团重次数。 */
    var negativeMassCount: Int = 0
        private set

    /** 参数全 NaN 次数。 */
    var allNanCount: Int = 0
        private set

    /** 极巨超限次数。 */
    var hugeCount: Int = 0
        private set

    /** 极微不足次数。 */
    var tinyCount: Int = 0
        private set

    /** 字段换兜底默认值的累计次数（按字段计，不按条目计）。 */
    var fieldFallbackCount: Int = 0
        private set

    /** 字段钳到下限的累计次数。 */
    var clampMinCount: Int = 0
        private set

    /** 字段钳到上限的累计次数。 */
    var clampMaxCount: Int = 0
        private set

    /** 缺陷处置指引被取出的次数；观测指引接口是否被接线侧消费。 */
    var guideServedCount: Int = 0
        private set

    /**
     * 登记一次调用；总次数含成功与缺陷条目，作为成功率分母。
     * 为什么总次数与成功数分列：分母必须含全部调用，单列成功数会把残误排除在调度质量之外。
     */
    fun recordEvent() {
        eventTotal += 1
    }

    /** 登记一条结果；按缺陷分桶、累计兜底标记，并逐字段归集归一化状态。 */
    fun record(result: BlankResult) {
        tallyField(result.massState)
        tallyField(result.wallState)
        tallyField(result.diamState)
        if (result.valid) {
            okCount += 1
            return
        }
        if (result.fallbackApplied) fallbackAppliedCount += 1
        when (result.code) {
            BlankDefect.EMPTY_PARISON.code -> emptyParisonCount += 1
            BlankDefect.ZERO_WALL.code -> zeroWallCount += 1
            BlankDefect.NEGATIVE_MASS.code -> negativeMassCount += 1
            BlankDefect.ALL_NAN.code -> allNanCount += 1
            BlankDefect.HUGE.code -> hugeCount += 1
            BlankDefect.TINY.code -> tinyCount += 1
            else -> Unit
        }
    }

    /** 单字段状态分桶；OK 不计入任何兜底桶。 */
    private fun tallyField(state: FieldState) {
        when (state) {
            FieldState.FALLBACK -> fieldFallbackCount += 1
            FieldState.CLAMP_MIN -> clampMinCount += 1
            FieldState.CLAMP_MAX -> clampMaxCount += 1
            FieldState.OK -> Unit
        }
    }

    /** 登记一次指引取出；guide 接口每次调用计一笔。 */
    fun recordGuide() {
        guideServedCount += 1
    }

    /**
     * 快照成只读 Map；键名固定，接线侧按键取数。
     * 为什么转成 Map 快照：内部可变计数不外露，接线侧读数期间不会被后续登记改动。
     */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "okCount" to okCount,
        "fallbackAppliedCount" to fallbackAppliedCount,
        "emptyParisonCount" to emptyParisonCount,
        "zeroWallCount" to zeroWallCount,
        "negativeMassCount" to negativeMassCount,
        "allNanCount" to allNanCount,
        "hugeCount" to hugeCount,
        "tinyCount" to tinyCount,
        "fieldFallbackCount" to fieldFallbackCount,
        "clampMinCount" to clampMinCount,
        "clampMaxCount" to clampMaxCount,
        "guideServedCount" to guideServedCount
    )

    companion object {
        /** 空统计件；供测试与未接线路径使用，全部归零。 */
        val Empty: AnneallehrblankStats
            get() = AnneallehrblankStats()
    }
}
