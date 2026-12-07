package io.legado.app.core.host.passcheckblank

// 宿主件：六种兜底各有固定工厂，外加统一 guard 按口径分流；回执恒为非空确定对象。
// 适用条件：纯 JVM 口径，无 IO、无线程、无系统钟；任何边界输入不抛异常、不返 null。

object PasscheckBlankHost {

    // 极微下限（斤/砖）：低于此值视为录入微小到不可信，收口为 UNDER_LIMIT。
    const val MIN_POSITIVE: Double = 1.0e-9

    // 单砖重上限：超过即极巨，收口为 OVER_LIMIT，不做部分保留。
    const val MAX_WEIGHT: Double = 500.0

    // 砖数上限：与重量上限同档收口，防极巨批次顶到浮点溢出区。
    const val MAX_COUNT: Double = 100_000.0

    // 驮马数上限：分母侧同样收口，避免不可信极大值。
    const val MAX_HORSES: Double = 100_000.0

    // 折马基准（斤/匹）：与形制包同口径，仅作量级折算常量，分母不会为 0。
    const val TEA_PER_HORSE: Double = 100.0

    // 规格快照：下限、上限与折马基准交给上层落注记，测试可逐字对账。
    fun spec(): BlankSpec = BlankSpec(
        minPositive = MIN_POSITIVE,
        maxWeight = MAX_WEIGHT,
        maxCount = MAX_COUNT,
        maxHorses = MAX_HORSES,
        teaPerHorse = TEA_PER_HORSE,
    )

    // 兜底工厂一：空茶砖，砖重为 0，三项数值回 0，空态 EMPTY。
    fun emptyBrick(): BlankResult = fixed(
        kind = BlankKind.EMPTY_BRICK,
        mark = BlankMark.EMPTY,
        code = BlankCode.EMPTY_BRICK,
        note = "空茶砖兜底",
    )

    // 兜底工厂二：零砖数，有砖重无砖块，总量为 0，与空砖分种留痕。
    fun zeroCount(): BlankResult = fixed(
        kind = BlankKind.ZERO_COUNT,
        mark = BlankMark.EMPTY,
        code = BlankCode.ZERO_COUNT,
        note = "零砖数兜底",
    )

    // 兜底工厂三：负驮马，无商贸意义，整批复核，状态 INVALID。
    fun negativeHorse(): BlankResult = fixed(
        kind = BlankKind.NEGATIVE_HORSE,
        mark = BlankMark.INVALID,
        code = BlankCode.NEGATIVE_HORSE,
        note = "负驮马兜底",
    )

    // 兜底工厂四：参数全 NaN，非有限值无法参与乘除，状态 INVALID。
    fun allNan(): BlankResult = fixed(
        kind = BlankKind.ALL_NAN,
        mark = BlankMark.INVALID,
        code = BlankCode.ALL_NAN,
        note = "参数全 NaN 兜底",
    )

    // 兜底工厂五：极巨超上限，收口为 CLAMPED，数值回 0 待核。
    fun overLimit(): BlankResult = fixed(
        kind = BlankKind.OVER_LIMIT,
        mark = BlankMark.CLAMPED,
        code = BlankCode.OVER_LIMIT,
        note = "极巨超上限兜底",
    )

    // 兜底工厂六：极微低于下限，收口为 CLAMPED，数值回 0 待核。
    fun underLimit(): BlankResult = fixed(
        kind = BlankKind.UNDER_LIMIT,
        mark = BlankMark.CLAMPED,
        code = BlankCode.UNDER_LIMIT,
        note = "极微低于下限兜底",
    )

    // 统一分流：按有限性 → 负马 → 极巨 → 空砖 → 零数 → 极微的顺序收口，
    // 顺序写死避免一种输入同时命中两类兜底；正常分支才进入三项纯算。
    fun guard(input: BlankInput): BlankResult {
        // 第一步收口非有限值：NaN 与无穷大都在此拦下，对应“参数全 NaN”兜底。
        if (!input.brickWeight.isFinite() || !input.brickCount.isFinite() || !input.horseCount.isFinite()) {
            return allNan()
        }
        // 负驮马单独成种；负重量 / 负砖数归入极微口径，一并在下方收口。
        if (input.horseCount < 0.0) {
            return negativeHorse()
        }
        // 极巨：任一维度超上限即整批复核，不截断保留部分数值。
        if (input.brickWeight > MAX_WEIGHT || input.brickCount > MAX_COUNT || input.horseCount > MAX_HORSES) {
            return overLimit()
        }
        // 空茶砖：砖重为 0，总量无从构成。
        if (input.brickWeight == 0.0) {
            return emptyBrick()
        }
        // 零砖数：砖重为正但砖块为 0，与空砖分开留痕。
        if (input.brickCount == 0.0) {
            return zeroCount()
        }
        // 极微：砖重低于下限，或重量 / 砖数为负，均按不可信微小口径收口。
        if (input.brickWeight < MIN_POSITIVE || input.brickWeight < 0.0 || input.brickCount < 0.0) {
            return underLimit()
        }
        // 正常核算：总量 = 砖重 × 砖数；驮载比马数为 0 回 0，不除零。
        val tea = input.brickWeight * input.brickCount
        val ratio = if (input.horseCount > 0.0) tea / input.horseCount else 0.0
        val equivalent = tea / TEA_PER_HORSE
        return BlankResult(
            kind = BlankKind.PLAIN,
            tea = tea,
            ratio = ratio,
            equivalent = equivalent,
            mark = BlankMark.PLAIN,
            code = BlankCode.OK,
            note = "兜底口径外的正常批次",
        )
    }

    // 种类中文标签：固定六种称法，新增种类只扩枚举与本映射。
    fun kindLabel(kind: BlankKind): String = when (kind) {
        BlankKind.EMPTY_BRICK -> "空茶砖"
        BlankKind.ZERO_COUNT -> "零砖数"
        BlankKind.NEGATIVE_HORSE -> "负驮马"
        BlankKind.ALL_NAN -> "全 NaN"
        BlankKind.OVER_LIMIT -> "极巨"
        BlankKind.UNDER_LIMIT -> "极微"
        BlankKind.PLAIN -> "正常"
    }

    // 描述串：种类标签加三项数值，固定两位小数，供注记横向对账。
    fun describe(result: BlankResult): String {
        val tea = "%.2f".format(result.tea)
        val ratio = "%.2f".format(result.ratio)
        val eq = "%.2f".format(result.equivalent)
        return "${kindLabel(result.kind)}｜茶量 $tea｜驮载 $ratio｜折马 $eq｜${result.note}"
    }

    // 兜底回执工厂：六种共用零值结构，状态位与码值由各工厂传入，避免重复模板。
    private fun fixed(kind: BlankKind, mark: BlankMark, code: Int, note: String): BlankResult =
        BlankResult(kind, 0.0, 0.0, 0.0, mark, code, note)

    // 六种兜底种类直取：固定列表，供上层遍历分桶，不硬编码枚举序值。
    fun fallbackKinds(): List<BlankKind> = listOf(
        BlankKind.EMPTY_BRICK,
        BlankKind.ZERO_COUNT,
        BlankKind.NEGATIVE_HORSE,
        BlankKind.ALL_NAN,
        BlankKind.OVER_LIMIT,
        BlankKind.UNDER_LIMIT,
    )

    // 是否兜底种类：PLAIN 哨兵不算兜底；上层按此分流展示口径。
    fun isFallback(kind: BlankKind): Boolean = kind != BlankKind.PLAIN

    // 种类到错误码映射：与工厂码值同源，供画像件按种类反查码值。
    fun codeOf(kind: BlankKind): Int = when (kind) {
        BlankKind.EMPTY_BRICK -> BlankCode.EMPTY_BRICK
        BlankKind.ZERO_COUNT -> BlankCode.ZERO_COUNT
        BlankKind.NEGATIVE_HORSE -> BlankCode.NEGATIVE_HORSE
        BlankKind.ALL_NAN -> BlankCode.ALL_NAN
        BlankKind.OVER_LIMIT -> BlankCode.OVER_LIMIT
        BlankKind.UNDER_LIMIT -> BlankCode.UNDER_LIMIT
        BlankKind.PLAIN -> BlankCode.OK
    }

    // 安全总量：砖重 × 砖数；入参非有限时回 0，不产生 NaN 外溢。
    fun safeTea(weight: Double, count: Double): Double =
        if (weight.isFinite() && count.isFinite()) weight * count else 0.0

    // 安全驮载比：马数大于 0 才除；马数为 0 或非有限回 0，禁止除零。
    fun safeRatio(tea: Double, horses: Double): Double =
        if (horses > 0.0 && horses.isFinite()) tea / horses else 0.0

    // 安全折马：总量除以常量基准；总量非有限时回 0。
    fun safeEquivalent(tea: Double): Double = if (tea.isFinite()) tea / TEA_PER_HORSE else 0.0

    // 只判种类：与 guard 同口径分流，但不出数值回执，供上层先筛边界类型。
    fun routeKind(input: BlankInput): BlankKind = guard(input).kind

    // 种类描述：标签加错误码，固定格式落注记。
    fun describeKind(kind: BlankKind): String = "${kindLabel(kind)}｜码 ${codeOf(kind)}"

    // 种类总数：六种兜底加 PLAIN 哨兵，供上层固定遍历边界，不硬编码数字。
    fun kindCount(): Int = BlankKind.values().size
}
