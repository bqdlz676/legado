package io.legado.app.core.host.waterdropblank

// 空态兜底主机：纯函数集合，不抛异常、不返 null；同类入参两次调用出口逐字一致（幂等）。
object WaterdropblankHost {

    // 恒零注记：六类空态共用，字段全零且标红。
    private val ZERO_MEASURE = BlankMeasure()

    // 拼接稳定键：类别 key 前缀固定，不含时间、随机数或对象地址，保证可复现比对。
    private fun makeKey(kind: BlankKind): String = "blank:" + kind.key

    // 空墨锭：三边皆零，无墨可磨。
    fun emptyCake(): BlankOutcome {
        return BlankOutcome(
            BlankKind.EMPTY_CAKE,
            BlankKind.EMPTY_CAKE.code,
            "墨锭三边皆零，按空墨锭兜底",
            ZERO_MEASURE,
            makeKey(BlankKind.EMPTY_CAKE)
        )
    }

    // 零水量：砚面无水，无法成墨液。
    fun zeroWater(): BlankOutcome {
        return BlankOutcome(
            BlankKind.ZERO_WATER,
            BlankKind.ZERO_WATER.code,
            "水量为零，按零水量兜底",
            ZERO_MEASURE,
            makeKey(BlankKind.ZERO_WATER)
        )
    }

    // 负圈数：圈数无负向物理意义。
    fun negativeLaps(laps: Double): BlankOutcome {
        return BlankOutcome(
            BlankKind.NEGATIVE_LAPS,
            BlankKind.NEGATIVE_LAPS.code,
            "圈数为 $laps，按负圈数兜底",
            ZERO_MEASURE,
            makeKey(BlankKind.NEGATIVE_LAPS)
        )
    }

    // 尺寸全 NaN：三边非有限，无法构成外形。
    fun nanDim(): BlankOutcome {
        return BlankOutcome(
            BlankKind.NAN_DIM,
            BlankKind.NAN_DIM.code,
            "长宽厚含 NaN，按尺寸全 NaN 兜底",
            ZERO_MEASURE,
            makeKey(BlankKind.NAN_DIM)
        )
    }

    // 极巨入参：任一项超上限，视为录入异常而非真实巨物。
    fun huge(): BlankOutcome {
        return BlankOutcome(
            BlankKind.HUGE,
            BlankKind.HUGE.code,
            "任一项超上限，按极巨入参兜底",
            ZERO_MEASURE,
            makeKey(BlankKind.HUGE)
        )
    }

    // 极微入参：尺寸小于最小可磨值但非零，视为残屑。
    fun tiny(): BlankOutcome {
        return BlankOutcome(
            BlankKind.TINY,
            BlankKind.TINY.code,
            "尺寸小于最小可磨值，按极微入参兜底",
            ZERO_MEASURE,
            makeKey(BlankKind.TINY)
        )
    }

    // 是否含非有限值：NaN 与无穷大都先于区间比较拦截。
    private fun hasNonFinite(input: BlankInput): Boolean {
        val dims = listOf(input.lengthMm, input.widthMm, input.thicknessMm)
        val rest = listOf(input.laps, input.waterMl)
        return (dims + rest).any { !it.isFinite() }
    }

    // 三边是否皆零：空墨锭判定口径，恰等于 0 才算空。
    private fun isEmptyCake(input: BlankInput): Boolean {
        return input.lengthMm == BlankConstants.ZERO_TOLERANCE &&
            input.widthMm == BlankConstants.ZERO_TOLERANCE &&
            input.thicknessMm == BlankConstants.ZERO_TOLERANCE
    }

    // 是否极巨：尺寸、圈数、水量任一超上限。
    private fun isHuge(input: BlankInput): Boolean {
        return input.lengthMm > BlankConstants.MAX_DIM_MM ||
            input.widthMm > BlankConstants.MAX_DIM_MM ||
            input.thicknessMm > BlankConstants.MAX_DIM_MM ||
            input.laps > BlankConstants.MAX_LAP ||
            input.waterMl > BlankConstants.MAX_WATER_ML
    }

    // 是否极微：任一边为正数但小于最小可磨尺寸。
    private fun isTiny(input: BlankInput): Boolean {
        val dims = listOf(input.lengthMm, input.widthMm, input.thicknessMm)
        return dims.any { it > BlankConstants.ZERO_TOLERANCE && it < BlankConstants.MIN_DIM_MM }
    }

    // 主分类入口：优先级写死为 NaN 到 空锭 到 负圈 到 零水 到 极巨 到 极微；
    // 为什么固定优先级：同一条入参可能同时踩两类边界，固定顺序保证同类输入永远落同一类别。
    fun classify(input: BlankInput): BlankOutcome {
        if (hasNonFinite(input)) return nanDim()
        if (isEmptyCake(input)) return emptyCake()
        if (input.laps < BlankConstants.ZERO_TOLERANCE) return negativeLaps(input.laps)
        if (input.waterMl == BlankConstants.ZERO_TOLERANCE) return zeroWater()
        if (isHuge(input)) return huge()
        if (isTiny(input)) return tiny()
        return emptyCake()
    }

    // 同类判定：比较 code 与稳定键，供批次去重与测试断言。
    fun sameKind(left: BlankOutcome, right: BlankOutcome): Boolean {
        return left.kind == right.kind && left.determinismKey == right.determinismKey
    }

    // 注记文案：类别加原因，供清单展示；不返 null。
    fun describe(outcome: BlankOutcome): String {
        return "空态[${outcome.kind.label}]：${outcome.reason}"
    }

    // 兜底注记是否恒零：六条量全零且标红，供验收核对空态不携带估算值。
    fun measureIsZero(outcome: BlankOutcome): Boolean {
        val m = outcome.measure
        return m.concentration == 0.0 &&
            m.writableChars == 0.0 &&
            m.evaporationRatio == 0.0 &&
            m.flagged
    }

    // 批量分类：逐条 classify，保留原顺序；空表返空表，不抛异常。
    fun classifyAll(inputs: List<BlankInput>): List<BlankOutcome> {
        return inputs.map { classify(it) }
    }

    // 类别匹配：入参分类后是否属于指定类别；供按类别筛选手头注记。
    fun matchesKind(input: BlankInput, kind: BlankKind): Boolean {
        return classify(input).kind == kind
    }

    // 按类别取工厂出口：供报表按 code 直接复现兜底对象，不重复写分支。
    fun factoryFor(kind: BlankKind): BlankOutcome {
        return when (kind) {
            BlankKind.EMPTY_CAKE -> emptyCake()
            BlankKind.ZERO_WATER -> zeroWater()
            BlankKind.NEGATIVE_LAPS -> negativeLaps(BlankConstants.ZERO_TOLERANCE - 1.0)
            BlankKind.NAN_DIM -> nanDim()
            BlankKind.HUGE -> huge()
            BlankKind.TINY -> tiny()
        }
    }

    // 批量注记：逐条 describe，空表返空表。
    fun describeAll(outcomes: List<BlankOutcome>): List<String> {
        return outcomes.map { describe(it) }
    }

    // 公开有限性判断：供统计层筛除非有限入参，口径与分类入口一致。
    fun containsNonFinite(input: BlankInput): Boolean = hasNonFinite(input)

    // 类别清单：由深到浅无关，按 code 升序输出六种空态，供表头固定列序。
    fun allKinds(): List<BlankKind> = BlankKind.entries.sortedBy { it.code }

    // 类别原因模板：按类别取固定文案，供报表不重复拼字符串。
    fun reasonOf(kind: BlankKind): String = BlankReasons.templateOf(kind)

    // 类别错误码：按类别取 code，供出口回填与测试断言。
    fun codeOf(kind: BlankKind): Int = kind.code

    // 类别判定：code 是否属于六种空态之一；非法 code 记假。
    fun isKnownCode(code: Int): Boolean = BlankKind.entries.any { it.code == code }
}
