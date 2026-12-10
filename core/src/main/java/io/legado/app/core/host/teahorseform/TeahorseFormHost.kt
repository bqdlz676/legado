package io.legado.app.core.host.teahorseform

// 宿主件：只出回执与注记，不持可变全局；同序列输入两次核算结果一致，便于对账复算。
// 适用条件：纯 JVM 口径，无 IO、无线程、无系统钟；时间与外部数据一律由上层入参带入。

object TeahorseFormHost {

    // 一匹中等马折茶基准（斤/匹）：历史茶马比价因时因地浮动，本注记取整百口径，仅作量级折算。
    const val TEA_PER_HORSE: Double = 100.0

    // 单砖重上限（斤）：茶砖不可能过重，超过即视为录入越界，不做夹取只标非法。
    const val MAX_BRICK_WEIGHT: Double = 500.0

    // 砖数上限：防止极巨批次把总量顶到浮点溢出区，越界判非法而非截断。
    const val MAX_BRICK_COUNT: Int = 100_000

    // 驮马数上限：与砖数同档收口，避免分母侧出现不可信的极大值。
    const val MAX_HORSE_COUNT: Int = 100_000

    // 轻驮档上限（斤/马）：低于此值视为有余力分载；取值为常见驮马常态负重的下限参照。
    const val LIGHT_RATIO: Double = 60.0

    // 重驮档下限（斤/马）：高于此值视为负重偏沉；再高过超载线即判超载。
    const val HEAVY_RATIO: Double = 100.0

    // 超载线（斤/马）：超过即建议增派马匹；口径为单马承受上限的保守值，留安全余量。
    const val OVER_RATIO: Double = 150.0

    // 规格快照：把常量口径交给上层落注记，测试可逐字对账，不靠猜内部数值。
    fun spec(): FormSpec = FormSpec(
        teaPerHorse = TEA_PER_HORSE,
        maxBrickWeight = MAX_BRICK_WEIGHT,
        maxBrickCount = MAX_BRICK_COUNT,
        maxHorseCount = MAX_HORSE_COUNT,
    )

    // 单项校验：先于核算收口非法入参；返回错误码，OK 表示可进入核算路径。
    fun validateCode(input: FormInput): Int {
        val w = input.brickWeight
        // 非有限值（NaN / 无穷大）参与乘除会污染整条链路，必须在第一步拦下。
        if (!w.isFinite()) {
            return FormCode.NOT_FINITE
        }
        // 负砖重无商贸意义；负砖数、负马数同理，分别给码便于上层定位错录项。
        if (w < 0.0) {
            return FormCode.NEGATIVE_BRICK
        }
        if (input.brickCount < 0) {
            return FormCode.NEGATIVE_COUNT
        }
        if (input.horseCount < 0) {
            return FormCode.NEGATIVE_HORSE
        }
        // 驮马数为零：缺参推定，总量仍可算、驮载比回零，单列码值与负马数区分。
        if (input.horseCount == 0) {
            return FormCode.ZERO_HORSE
        }
        // 空砖与零砖数属于空态而非非法，单列码值，便于和真错录区分开。
        if (w == 0.0) {
            return FormCode.EMPTY_BRICK
        }
        if (input.brickCount == 0) {
            return FormCode.ZERO_COUNT
        }
        // 任一维度超幅即整批复核，不截断保留部分数值，避免高估交易量。
        if (w > MAX_BRICK_WEIGHT) {
            return FormCode.OVER_LIMIT
        }
        if (input.brickCount > MAX_BRICK_COUNT) {
            return FormCode.OVER_LIMIT
        }
        if (input.horseCount > MAX_HORSE_COUNT) {
            return FormCode.OVER_LIMIT
        }
        return FormCode.OK
    }

    // 总茶量：单砖重 × 砖数；Int 先转 Double 再乘，避免整型乘法与整数除法口径错位。
    fun totalTeaOf(weight: Double, count: Int): Double = weight * count.toDouble()

    // 驮载比：马数为 0 时不可除，回 0；调用方需先看状态位，不把 0 当作真实驮载比。
    fun loadRatioOf(tea: Double, horses: Int): Double =
        if (horses > 0) tea / horses.toDouble() else 0.0

    // 马匹当量：总量折马，分母为常量不会除零；当量可非整匹，保留小数供注记取整。
    fun equivalentOf(tea: Double): Double = tea / TEA_PER_HORSE

    // 轻重落档：边界值归入上一档的下沿还是下一档的上沿在此写死——比值等于档位线时归低档，
    // 理由是“达到承重线才算升档”，临界批次不被重复计入高档统计。
    fun loadBand(ratio: Double): LoadBand = when {
        ratio <= 0.0 -> LoadBand.BALANCED
        ratio < LIGHT_RATIO -> LoadBand.LIGHT
        ratio < HEAVY_RATIO -> LoadBand.BALANCED
        ratio < OVER_RATIO -> LoadBand.HEAVY
        else -> LoadBand.OVER
    }

    // 主核算：按校验码分流；空态与非法态数值回 0，合法态才进入三项纯算。
    fun assess(input: FormInput): FormResult {
        val code = validateCode(input)
        // 状态位分派：空砖/零砖属空量兜底走 EMPTY；马数为零属缺参推定走 ASSUMED；其余非法入参走 INVALID。
        val mark = when (code) {
            FormCode.EMPTY_BRICK, FormCode.ZERO_COUNT -> FormMark.EMPTY
            FormCode.ZERO_HORSE -> FormMark.ASSUMED
            FormCode.OK -> FormMark.PLAIN
            else -> FormMark.INVALID
        }
        // 空砖、零砖与其余非法码三项归零；ZERO_HORSE 总量仍成立、仅驮载比回零，走核算路径。
        if (code != FormCode.OK && code != FormCode.ZERO_HORSE) {
            return invalid(code, noteFor(code), mark)
        }
        val totalTea = totalTeaOf(input.brickWeight, input.brickCount)
        val loadPerHorse = loadRatioOf(totalTea, input.horseCount)
        val horseEquivalent = equivalentOf(totalTea)
        val band = loadBand(loadPerHorse)
        val note = if (code == FormCode.ZERO_HORSE) "驮马数为零，驮载比回零推定" else "形制核算成立"
        return FormResult(totalTea, loadPerHorse, horseEquivalent, input.horseCount, band, mark, code, note)
    }

    // 驮队注记：超载批次给出建议增派马匹数；Spare 按缺口折算向上取整，只作调度参考。
    fun convoyNote(result: FormResult): ConvoyNote {
        val overLaden = result.band == LoadBand.OVER
        val spare = if (overLaden) spareHorses(result.loadPerHorse) else 0
        return ConvoyNote(
            horseCount = result.horseCount,
            spareHorses = spare,
            overLaden = overLaden,
            band = result.band,
        )
    }

    // 缺口马匹：超载量除以单马可承受余量，向上取整；比值为 0 时不产生增派建议。
    private fun spareHorses(loadPerHorse: Double): Int {
        val gap = loadPerHorse - OVER_RATIO
        if (gap <= 0.0) {
            return 0
        }
        val need = gap / HEAVY_RATIO
        return kotlin.math.ceil(need).toInt()
    }

    // 块均茶量：总量除以砖数；砖数为 0 时回 0，避免空批次触发除零。
    fun averagePerBrick(totalTea: Double, count: Int): Double =
        if (count > 0) totalTea / count.toDouble() else 0.0

    // 批均台账：由一次核算结果派生块均重；砖数为 0 的空态块均重记 0 留痕。
    fun tally(result: FormResult, count: Int): BatchTally = BatchTally(
        brickCount = count,
        totalTea = result.totalTea,
        averagePerBrick = averagePerBrick(result.totalTea, count),
    )

    // 整匹折马：当量向下取整为整匹数；零头不足一匹记入注记，不四舍五入高估成交。
    fun wholeHorses(equivalent: Double): Long = kotlin.math.floor(equivalent).toLong()

    // 两批对比：按总茶量定方向，茶量相等记 TIED；驮载比与当量不参与本对比，口径单一。
    fun compareResults(left: FormResult, right: FormResult): CompareDir = when {
        left.totalTea > right.totalTea -> CompareDir.LEFT_HEAVIER
        left.totalTea < right.totalTea -> CompareDir.RIGHT_HEAVIER
        else -> CompareDir.TIED
    }

    // 是否超载：只看档位是否 OVER；重驮但未越线不算超载，避免调度口径过严。
    fun isOverLaden(result: FormResult): Boolean = result.band == LoadBand.OVER

    // 注记直取：回执自带文案原样外抛，不在宿主件内改写措辞，保证留痕与回执一致。
    fun noteOf(result: FormResult): String = result.note

    // 档位区间注记：把各档驮载区间写成固定文案，供层级陈列对照。
    fun bandRangeText(band: LoadBand): String = when (band) {
        LoadBand.LIGHT -> "0–${LIGHT_RATIO.toInt()} 斤/马"
        LoadBand.BALANCED -> "${LIGHT_RATIO.toInt()}–${HEAVY_RATIO.toInt()} 斤/马"
        LoadBand.HEAVY -> "${HEAVY_RATIO.toInt()}–${OVER_RATIO.toInt()} 斤/马"
        LoadBand.OVER -> "超 ${OVER_RATIO.toInt()} 斤/马"
    }

    // 档名中文注记：固定五档标签，供回执落纸；新增档位只扩枚举与本映射。
    fun bandLabel(band: LoadBand): String = when (band) {
        LoadBand.LIGHT -> "轻驮"
        LoadBand.BALANCED -> "平驮"
        LoadBand.HEAVY -> "重驮"
        LoadBand.OVER -> "超载"
    }

    // 描述串：只拼本包数值，不引平台格式器；固定两位小数，便于注记横向对账。
    fun describe(result: FormResult): String {
        val tea = "%.2f".format(result.totalTea)
        val ratio = "%.2f".format(result.loadPerHorse)
        val eq = "%.2f".format(result.horseEquivalent)
        return "茶量 $tea 斤｜驮载 $ratio 斤/马｜折马 $eq 匹｜${bandLabel(result.band)}｜${result.note}"
    }

    // 码值到注记文案的固定映射：非法分支统一走这里，避免各处自撰措辞造成口径不一。
    private fun noteFor(code: Int): String = when (code) {
        FormCode.EMPTY_BRICK -> "空茶砖"
        FormCode.ZERO_COUNT -> "零砖数"
        FormCode.ZERO_HORSE -> "驮马数为零"
        FormCode.NEGATIVE_BRICK -> "砖重为负"
        FormCode.NEGATIVE_COUNT -> "砖数为负"
        FormCode.NEGATIVE_HORSE -> "驮马数为负"
        FormCode.NOT_FINITE -> "砖重非有限值"
        FormCode.OVER_LIMIT -> "入参超上限"
        else -> "未判明"
    }

    // 非法/空态回执工厂：三项数值一律回 0，状态位由调用方按口径传入；上层不得把 0 值当作真实核算结果。
    private fun invalid(code: Int, note: String, mark: FormMark): FormResult = FormResult(
        totalTea = 0.0,
        loadPerHorse = 0.0,
        horseEquivalent = 0.0,
        horseCount = 0,
        band = LoadBand.BALANCED,
        mark = mark,
        code = code,
        note = note,
    )
}
