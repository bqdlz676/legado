package io.legado.app.core.host.brickteastep

// 宿主件：只出判定回执与注记，不持可变全局；同额输入两次落阶一致，便于对账复算。
// 适用条件：纯 JVM 口径，无 IO、无线程、无系统钟；外部数据一律由上层入参带入。

object BrickteaStepHost {

    // 小市上限（两）：低于或等于此额落小市；临界值归属见 classify 注释。
    const val SMALL_MAX: Double = 100.0

    // 常市上限（两）：越过小市线、不越此线落常市。
    const val NORMAL_MAX: Double = 1_000.0

    // 大市上限（两）：越过常市线、不越此线落大市；再上为官市。
    const val GRAND_MAX: Double = 10_000.0

    // 交易额上限（两）：超过视为录入极巨，夹入官市并标 CLAMPED，不直接判废。
    const val MAX_AMOUNT: Double = 1.0e12

    // 规格快照：四道边界交给上层落注记，测试可逐字对账，不靠猜内部数值。
    fun spec(): StepSpec = StepSpec(
        smallMax = SMALL_MAX,
        normalMax = NORMAL_MAX,
        grandMax = GRAND_MAX,
        maxAmount = MAX_AMOUNT,
    )

    // 五档区间表：下界不含、上界含；零市单列“额不大于零”的口径。
    fun bands(): List<StepBand> = listOf(
        StepBand(MarketStep.ZERO, 0.0, 0.0, "零市"),
        StepBand(MarketStep.SMALL, 0.0, SMALL_MAX, "小市"),
        StepBand(MarketStep.NORMAL, SMALL_MAX, NORMAL_MAX, "常市"),
        StepBand(MarketStep.GRAND, NORMAL_MAX, GRAND_MAX, "大市"),
        StepBand(MarketStep.OFFICIAL, GRAND_MAX, MAX_AMOUNT, "官市"),
    )

    // 按阶位取档位；表内五档一一对应，缺档回零市档兜底，不返回 null。
    fun bandOf(step: MarketStep): StepBand = bands().firstOrNull { it.step == step }
        ?: StepBand(MarketStep.ZERO, 0.0, 0.0, "零市")

    // 阶位序值：枚举序值即深浅，上层可用序值比较而不另维护排序表。
    fun tierIndex(step: MarketStep): Int = step.ordinal

    // 阶位中文标签：固定五称，新增阶位只扩枚举与本映射。
    fun labelOf(step: MarketStep): String = bandOf(step).label

    // 主判定：先收口非有限与负值，再按边界落阶；超幅夹入官市并留钳制痕。
    fun classify(amount: Double): StepVerdict {
        // NaN / 无穷大无法与边界比较，第一步收口为非法，不抛异常。
        if (!amount.isFinite()) {
            return invalid(StepCode.NOT_FINITE, "交易额非有限值")
        }
        // 负额无商贸意义，整批复核；零额走零市空态，不与负额混计。
        if (amount < 0.0) {
            return invalid(StepCode.NEGATIVE, "交易额为负")
        }
        // 极巨入参夹入官市：保留可展示的最高阶位，标 CLAMPED 提示额数待核。
        if (amount > MAX_AMOUNT) {
            val band = bandOf(MarketStep.OFFICIAL)
            return StepVerdict(MarketStep.OFFICIAL, amount, band, StepMark.CLAMPED, StepCode.OVER_LIMIT, "超幅夹入官市")
        }
        // 边界归属写死为“归低阶”：恰等于档位线的交易额不升入上一阶。
        // 理由：互市升格以“越过门槛”为准，临界批次尚未越线，归入低一阶可避免
        // 同一临界额被高阶与低阶重复统计；若后续口径改为归高阶，只改下列比较符。
        val step = when {
            amount <= 0.0 -> MarketStep.ZERO
            amount <= SMALL_MAX -> MarketStep.SMALL
            amount <= NORMAL_MAX -> MarketStep.NORMAL
            amount <= GRAND_MAX -> MarketStep.GRAND
            else -> MarketStep.OFFICIAL
        }
        val band = bandOf(step)
        val note = if (step == MarketStep.ZERO) "零额空态" else "层级判定成立"
        return StepVerdict(step, amount, band, StepMark.PLAIN, StepCode.OK, note)
    }

    // 两批阶位对比：按序值定高低；同阶记 SAME，不掺交易额差值口径。
    fun compare(left: StepVerdict, right: StepVerdict): StepCompareDir {
        val l = tierIndex(left.step)
        val r = tierIndex(right.step)
        return when {
            l < r -> StepCompareDir.LOWER
            l > r -> StepCompareDir.HIGHER
            else -> StepCompareDir.SAME
        }
    }

    // 是否官市：只看阶位；大市顶格不算官市，避免层级口径过宽。
    fun isOfficial(verdict: StepVerdict): Boolean = verdict.step == MarketStep.OFFICIAL

    // 区间文案：把各档边界写成固定注记，供层级陈列对照。
    fun rangeText(step: MarketStep): String = when (step) {
        MarketStep.ZERO -> "额 ≤ 0"
        MarketStep.SMALL -> "(0, ${SMALL_MAX.toInt()}]"
        MarketStep.NORMAL -> "(${SMALL_MAX.toInt()}, ${NORMAL_MAX.toInt()}]"
        MarketStep.GRAND -> "(${NORMAL_MAX.toInt()}, ${GRAND_MAX.toInt()}]"
        MarketStep.OFFICIAL -> "> ${GRAND_MAX.toInt()}"
    }

    // 描述串：阶位标签与原额并列，固定两位小数，供注记横向对账。
    fun describe(verdict: StepVerdict): String {
        val amt = "%.2f".format(verdict.amount)
        return "${labelOf(verdict.step)}｜额 $amt 两｜${rangeText(verdict.step)}｜${verdict.note}"
    }

    // 码值到注记文案的固定映射：非法分支统一走这里，避免各处自撰措辞。
    private fun noteFor(code: Int): String = when (code) {
        StepCode.NOT_FINITE -> "交易额非有限值"
        StepCode.NEGATIVE -> "交易额为负"
        StepCode.OVER_LIMIT -> "超幅夹入官市"
        else -> "未判明"
    }

    // 非法回执工厂：阶位回零市，状态位 INVALID；上层不得把零市当作真实落阶。
    private fun invalid(code: Int, note: String): StepVerdict {
        val band = bandOf(MarketStep.ZERO)
        return StepVerdict(
            step = MarketStep.ZERO,
            amount = 0.0,
            band = band,
            mark = StepMark.INVALID,
            code = code,
            note = note,
        )
    }

    // 注记直取：回执自带文案原样外抛，不在宿主件内改写，保证留痕一致。
    fun noteOf(verdict: StepVerdict): String = verdict.note

    // 码值注记暴露给画像件与测试：与内部映射同源，不另造一份文案表。
    fun codeNote(code: Int): String = noteFor(code)

    // 边界表：三道内边界逐行列名、值与归属；归属文案固定“归低阶”，与 classify 口径一致。
    fun boundaryRows(): List<BoundaryRow> = listOf(
        BoundaryRow("小市上限", SMALL_MAX, "归小市"),
        BoundaryRow("常市上限", NORMAL_MAX, "归常市"),
        BoundaryRow("大市上限", GRAND_MAX, "归大市"),
    )

    // 各阶下界（不含）：零市下界记 0，供区间表与注记共用同一口径。
    fun minAmountFor(step: MarketStep): Double = when (step) {
        MarketStep.ZERO -> 0.0
        MarketStep.SMALL -> 0.0
        MarketStep.NORMAL -> SMALL_MAX
        MarketStep.GRAND -> NORMAL_MAX
        MarketStep.OFFICIAL -> GRAND_MAX
    }

    // 各阶上界（含）：官市上界记极巨上限，供陈列区间使用。
    fun maxAmountFor(step: MarketStep): Double = when (step) {
        MarketStep.ZERO -> 0.0
        MarketStep.SMALL -> SMALL_MAX
        MarketStep.NORMAL -> NORMAL_MAX
        MarketStep.GRAND -> GRAND_MAX
        MarketStep.OFFICIAL -> MAX_AMOUNT
    }

    // 是否恰落内边界：三道边界值之一判等；浮点等值只用于常量边界，不用于任意入参。
    fun isBoundary(amount: Double): Boolean =
        amount == SMALL_MAX || amount == NORMAL_MAX || amount == GRAND_MAX

    // 距下一阶边界的缺口：已到官市或非法口径回 0；缺口为正表示再涨多少升格。
    fun gapToNext(amount: Double): Double {
        val step = classify(amount).step
        return when (step) {
            MarketStep.ZERO -> SMALL_MAX - amount
            MarketStep.SMALL -> SMALL_MAX - amount
            MarketStep.NORMAL -> NORMAL_MAX - amount
            MarketStep.GRAND -> GRAND_MAX - amount
            MarketStep.OFFICIAL -> 0.0
        }
    }

    // 升一阶：官市已在顶格，再升仍留官市，不产生越界阶位。
    fun escalate(step: MarketStep): MarketStep =
        if (step == MarketStep.OFFICIAL) MarketStep.OFFICIAL else MarketStep.values()[step.ordinal + 1]

    // 降一阶：零市已在底格，再降仍留零市，不产生负序阶位。
    fun deescalate(step: MarketStep): MarketStep =
        if (step == MarketStep.ZERO) MarketStep.ZERO else MarketStep.values()[step.ordinal - 1]

    // 阶位占比：批数 / 落阶总数；总数为 0 回 0，避免除零。
    fun tierShare(count: Int, total: Int): Double =
        if (total > 0) count.toDouble() / total.toDouble() else 0.0

    // 单项校验：只给码值，不出回执；供上层先筛非法额再决定是否落阶。
    fun validate(amount: Double): Int {
        if (!amount.isFinite()) {
            return StepCode.NOT_FINITE
        }
        if (amount < 0.0) {
            return StepCode.NEGATIVE
        }
        if (amount > MAX_AMOUNT) {
            return StepCode.OVER_LIMIT
        }
        return StepCode.OK
    }

    // 档位描述：阶位标签加区间文案，供档位卡片并列陈列。
    fun describeBand(band: StepBand): String =
        "${band.label}｜${rangeText(band.step)}"
}
