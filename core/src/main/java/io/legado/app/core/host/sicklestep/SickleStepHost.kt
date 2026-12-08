package io.legado.app.core.host.sicklestep


/**
 * 耕作强度落阶主持者：把 0–100 的强度指数归入五阶之一。
 * 落阶判定只依赖枚举内写死的区间，等值归属固定为高阶，禁止在调用方临时切档。
 */
class SickleStepHost {

    /**
     * 落阶主入口。
     * 校验顺序：先排非有限值，再排负，再排超上限；通过后按阶别顺序匹配区间。
     * 失实返回 level=null 的确定结果，错误码与中文注记随结果带出。
     */
    fun classify(intensity: Double): SickleStepResult {
        when {
            !intensity.isFinite() -> return SickleStepResult(null, intensity, "指数非有限值", SickleStepError.ERR_NAN)
            intensity < SickleStepBoundary.MIN -> return SickleStepResult(null, intensity, "强度为负", SickleStepError.ERR_LOW)
            intensity > SickleStepBoundary.MAX -> return SickleStepResult(null, intensity, "强度超出上限", SickleStepError.ERR_HIGH)
            else -> {
                val level = SickleStepLevel.values().firstOrNull { it.accepts(intensity) }
                return if (level == null) {
                    // 区间已覆盖 0–100，理论上不到此分支；保留兜底以防枚举被改漏。
                    SickleStepResult(null, intensity, "未落阶", SickleStepError.ERR_NAN)
                } else {
                    SickleStepResult(level, intensity, level.label, SickleStepError.OK)
                }
            }
        }
    }

    /** 批量落阶：逐条独立判定，单条失实不影响其余记录。 */
    fun classifyAll(intensities: List<Double>): List<SickleStepResult> {
        return intensities.map { classify(it) }
    }

    /** 五阶边界表，按阶别顺序输出 [lower, upper)，破土上端闭区间另注。 */
    fun boundaries(): List<Triple<String, Double, Double>> {
        return SickleStepLevel.values().map { Triple(it.label, it.lower, it.upper) }
    }

    /** 阶别序号到阶别的反查；越界序号返回 null。 */
    fun levelAt(stepIndex: Int): SickleStepLevel? {
        return SickleStepLevel.values().firstOrNull { it.stepIndex == stepIndex }
    }

    /** 阶别农事注记：简述该阶对应的耕作动作，供清单与地图注记引用。 */
    fun describe(level: SickleStepLevel): String = when (level) {
        SickleStepLevel.SHALLOW_RAKE -> "浅耙表土，疏理碎根，不宜深下犁铧。"
        SickleStepLevel.MID_HOE -> "中耕破板结，保墒提温，锄草为主。"
        SickleStepLevel.DEEP_TURN -> "深翻耕作层，翻埋残茬，熟化土壤。"
        SickleStepLevel.HEAVY_PLOW -> "重犁深耕，阻力增大，需壮畜或机力。"
        SickleStepLevel.BREAK_SOIL -> "破土开荒，硬土板结，落阶最高一档。"
    }

    /** 校验指数是否在量程内，供上层预检使用；不落阶只判合法。 */
    fun isValid(intensity: Double): Boolean {
        return intensity.isFinite() && intensity >= SickleStepBoundary.MIN && intensity <= SickleStepBoundary.MAX
    }

    /** 阶别区间中点：用于在档内取代表强度，破土中点同样按闭区间算。 */
    fun midpoint(level: SickleStepLevel): Double {
        return (level.lower + level.upper) / 2.0
    }

    /** 上一阶别；已是破土返回 null，不向阶外扩。 */
    fun nextLevel(level: SickleStepLevel): SickleStepLevel? {
        return levelAt(level.stepIndex + 1)
    }

    /** 下一阶别；已是浅耙返回 null。 */
    fun prevLevel(level: SickleStepLevel): SickleStepLevel? {
        return levelAt(level.stepIndex - 1)
    }

    /** 区间注记文本：左闭右开，破土上端标注闭区间。 */
    fun rangeText(level: SickleStepLevel): String {
        return if (level == SickleStepLevel.BREAK_SOIL) {
            "[${level.lower}, ${level.upper}]"
        } else {
            "[${level.lower}, ${level.upper})"
        }
    }

    /** 两阶次序比较：a 早于 b 返回负，同级返回 0，晚于返回正。 */
    fun compare(a: SickleStepLevel, b: SickleStepLevel): Int {
        return a.stepIndex.compareTo(b.stepIndex)
    }

    /** 阶别劳力系数：取自枚举 effort，供畜力 / 机力安排估算。 */
    fun effortOf(level: SickleStepLevel): Double {
        return level.effort
    }

    /** 阶别劳力注记：按系数高低给一句农事提示。 */
    fun effortNote(level: SickleStepLevel): SickleStepEffort {
        val hint = when {
            level.effort >= 2.5 -> "付出较重，须壮畜或机力牵引"
            level.effort >= 1.9 -> "付出中等，注意轮换畜力"
            else -> "付出较轻，可连续作业"
        }
        return SickleStepEffort(level, level.effort, hint)
    }

    /** 全部阶界值：含上下限与四道内界，供刻度与边界测试复用。 */
    fun boundaryValues(): List<Double> {
        return listOf(
            SickleStepBoundary.MIN,
            SickleStepBoundary.B1,
            SickleStepBoundary.B2,
            SickleStepBoundary.B3,
            SickleStepBoundary.B4,
            SickleStepBoundary.MAX
        )
    }

    /** 判断指数是否落在任一道阶界上；NaN 不算边界。 */
    fun isBoundary(intensity: Double): Boolean {
        if (!intensity.isFinite()) return false
        return boundaryValues().any { it == intensity }
    }

    /** 指数夹回量程：NaN 回落到下限，越界截断到 0–100。 */
    fun coerceIntensity(intensity: Double): Double {
        if (!intensity.isFinite()) return SickleStepBoundary.MIN
        return intensity.coerceIn(SickleStepBoundary.MIN, SickleStepBoundary.MAX)
    }

    /** 落阶结果的次序序号；失实返回 -1，排到有效记录之前。 */
    fun orderIndex(result: SickleStepResult): Int {
        return result.level?.stepIndex ?: -1
    }

    /** 五阶全表，按次序排列，供下拉选项与刻度条一次性取用。 */
    fun allLevels(): List<SickleStepLevel> {
        return SickleStepLevel.values().toList()
    }

    /** 序号反查阶名注记；越界序号返回 null。 */
    fun labelAt(stepIndex: Int): String? {
        return levelAt(stepIndex)?.label
    }

    /** 先夹回量程再落阶：用于界面滑动条等可能送出越界值的入口。 */
    fun coercedClassify(intensity: Double): SickleStepResult {
        return classify(coerceIntensity(intensity))
    }

    /** 阶别劳力系数由低到高是否单调；自检枚举排工口径用。 */
    fun effortMonotonic(): Boolean {
        val efforts = SickleStepLevel.values().map { it.effort }
        return efforts == efforts.sorted()
    }
}
