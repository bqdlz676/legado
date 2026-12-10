package io.legado.app.core.host.skeinbreakblank

/**
 * 六种兜底场景的归一入口。
 *
 * 设计原则：每个分支都走同一套收口函数，先把非法值夹到工程区间，再按场景
 * 覆盖个别字段。这样二阶影响是一致的——不管从哪个场景进来，出口字段都
 * 满足同一组不变量：计数非负、比例在区间内、周长为正、目标长非负。
 */
object SkeinBreakHost {

    /**
     * 主入口：按场景归一入参，返回确定的 [SkeinBreakDossier]。
     * 任何分支都不抛异常、不返回 null。
     */
    fun settle(kase: SkeinBreakCase, model: SkeinBreakModel): SkeinBreakDossier {
        return when (kase) {
            SkeinBreakCase.EMPTY_REEL -> settleEmptyReel(model)
            SkeinBreakCase.ZERO_SHELL_RATE -> settleZeroRate(model)
            SkeinBreakCase.NEGATIVE_COCOON -> settleNegativeCount(model)
            SkeinBreakCase.ALL_NAN -> settleAllNan(model)
            SkeinBreakCase.OVERSIZED -> settleOversized(model)
            SkeinBreakCase.TINY -> settleTiny(model)
        }
    }

    /**
     * 自动识别场景并兜底：上层拿不到场景标注时，按入参特征推断。
     * 推断顺序固定：全 NaN 优先，再负计数，再空车，再零比例，最后按越界方向
     * 分极巨与极微；顺序前置是为了避免一个字段同时触发多条规则时口径漂移。
     */
    fun settleAuto(model: SkeinBreakModel): SkeinBreakDossier {
        val kase = detect(model)
        return settle(kase, model)
    }

    /** 按特征推断场景枚举；全部合法时回退空丝车作为中性兜底。 */
    fun detect(model: SkeinBreakModel): SkeinBreakCase {
        if (model.allNonFinite()) return SkeinBreakCase.ALL_NAN
        if (model.countNegative()) return SkeinBreakCase.NEGATIVE_COCOON
        if (model.count == 0) return SkeinBreakCase.EMPTY_REEL
        if (model.shellRate == 0.0) return SkeinBreakCase.ZERO_SHELL_RATE
        if (model.countOversized() || model.rateBroken() ||
            model.circumferenceBroken() || model.targetBroken()
        ) {
            return if (isOversized(model)) SkeinBreakCase.OVERSIZED else SkeinBreakCase.TINY
        }
        return SkeinBreakCase.EMPTY_REEL
    }

    /** 空丝车：计数记 0，其余字段按常规收口，允许有周长与目标长。 */
    private fun settleEmptyReel(model: SkeinBreakModel): SkeinBreakDossier =
        SkeinBreakDossier.of(
            SkeinBreakCase.EMPTY_REEL,
            count = 0,
            rate = clampRate(model.shellRate),
            circumference = clampCircumference(model.circumference),
            target = clampTarget(model.targetLength),
            replaced = listOf("count"),
            note = "空丝车：计数按 0 处置，其余参数已收口"
        )

    /** 零茧层率：比例记 0，不按非数值回退默认比例。 */
    private fun settleZeroRate(model: SkeinBreakModel): SkeinBreakDossier =
        SkeinBreakDossier.of(
            SkeinBreakCase.ZERO_SHELL_RATE,
            count = clampCount(model.count),
            rate = 0.0,
            circumference = clampCircumference(model.circumference),
            target = clampTarget(model.targetLength),
            replaced = listOf("shellRate"),
            note = "零茧层率：比例固定为 0，茧层不可缫"
        )

    /** 负茧数：负计数收口到 0，比例等其余字段照常收口。 */
    private fun settleNegativeCount(model: SkeinBreakModel): SkeinBreakDossier =
        SkeinBreakDossier.of(
            SkeinBreakCase.NEGATIVE_COCOON,
            count = 0,
            rate = clampRate(model.shellRate),
            circumference = clampCircumference(model.circumference),
            target = clampTarget(model.targetLength),
            replaced = listOf("count"),
            note = "负茧数：计数已夹到下界 0"
        )

    /** 参数全 NaN：整组回退默认常量，目标长记 0；不保留任何 NaN 出口。 */
    private fun settleAllNan(model: SkeinBreakModel): SkeinBreakDossier =
        SkeinBreakDossier.of(
            SkeinBreakCase.ALL_NAN,
            count = clampCount(model.count),
            rate = SkeinBreakModel.DEFAULT_RATE,
            circumference = SkeinBreakModel.DEFAULT_CIRCUMFERENCE,
            target = 0.0,
            replaced = listOf("shellRate", "circumference", "targetLength"),
            note = "参数全 NaN：已回退工艺默认常量"
        )

    /** 极巨：所有超出上限的字段夹到上限；目标长不允许负向越界。 */
    private fun settleOversized(model: SkeinBreakModel): SkeinBreakDossier =
        SkeinBreakDossier.of(
            SkeinBreakCase.OVERSIZED,
            count = SkeinBreakModel.COUNT_MAX,
            rate = SkeinBreakModel.RATE_MAX,
            circumference = SkeinBreakModel.CIRCUMFERENCE_MAX,
            target = SkeinBreakModel.TARGET_MAX,
            replaced = listOf("count", "shellRate", "circumference", "targetLength"),
            note = "极巨：各字段已夹到工程上限"
        )

    /** 极微：所有低于下限的字段夹到下限；比例下界为 0，计数下界为 0。 */
    private fun settleTiny(model: SkeinBreakModel): SkeinBreakDossier =
        SkeinBreakDossier.of(
            SkeinBreakCase.TINY,
            count = 0,
            rate = SkeinBreakModel.RATE_MIN,
            circumference = SkeinBreakModel.CIRCUMFERENCE_MIN,
            target = 0.0,
            replaced = listOf("count", "shellRate", "circumference", "targetLength"),
            note = "极微：各字段已夹到工程下限"
        )

    /** 判断越界方向是否以超上限为主；任一字段超上限即归极巨。 */
    private fun isOversized(model: SkeinBreakModel): Boolean =
        model.countOversized() ||
            model.shellRate > SkeinBreakModel.RATE_MAX ||
            model.circumference > SkeinBreakModel.CIRCUMFERENCE_MAX ||
            model.targetLength > SkeinBreakModel.TARGET_MAX

    /** 计数收口：负与超上限分别夹到 0 与 COUNT_MAX。 */
    private fun clampCount(count: Int): Int =
        when {
            count < 0 -> 0
            count > SkeinBreakModel.COUNT_MAX -> SkeinBreakModel.COUNT_MAX
            else -> count
        }

    /** 比例收口：非数值回退默认值，再夹进 [0.0, 1.0]。 */
    private fun clampRate(rate: Double): Double {
        if (rate.isNaN() || rate.isInfinite()) return SkeinBreakModel.DEFAULT_RATE
        if (rate < SkeinBreakModel.RATE_MIN) return SkeinBreakModel.RATE_MIN
        if (rate > SkeinBreakModel.RATE_MAX) return SkeinBreakModel.RATE_MAX
        return rate
    }

    /** 周长收口：非数值回退默认周长，再夹进工程上下界，保证出口为正。 */
    private fun clampCircumference(circumference: Double): Double {
        if (circumference.isNaN() || circumference.isInfinite()) {
            return SkeinBreakModel.DEFAULT_CIRCUMFERENCE
        }
        if (circumference < SkeinBreakModel.CIRCUMFERENCE_MIN) {
            return SkeinBreakModel.CIRCUMFERENCE_MIN
        }
        if (circumference > SkeinBreakModel.CIRCUMFERENCE_MAX) {
            return SkeinBreakModel.CIRCUMFERENCE_MAX
        }
        return circumference
    }

    /** 目标长收口：非数值记 0，负值记 0，超上限夹到上限。 */
    private fun clampTarget(target: Double): Double {
        if (target.isNaN() || target.isInfinite()) return 0.0
        if (target < 0.0) return 0.0
        if (target > SkeinBreakModel.TARGET_MAX) return SkeinBreakModel.TARGET_MAX
        return target
    }

    /**
     * 出口不变量校验：返回被破坏的不变量清单，空清单表示可安全落库。
     * 为什么单独给：兜底分支多，靠人工核对容易漏；集中断言后新增分支只需
     * 过这一组不变量。
     */
    fun invariants(dossier: SkeinBreakDossier): List<String> {
        val broken = mutableListOf<String>()
        if (dossier.recoveredCount < 0) broken.add("计数为负")
        if (dossier.recoveredCount > SkeinBreakModel.COUNT_MAX) broken.add("计数超上限")
        if (dossier.recoveredRate < SkeinBreakModel.RATE_MIN ||
            dossier.recoveredRate > SkeinBreakModel.RATE_MAX
        ) broken.add("比例越界")
        if (dossier.recoveredCircumference <= 0.0) broken.add("周长非正")
        if (dossier.recoveredTarget < 0.0) broken.add("目标长为负")
        return broken
    }

    /** 场景对应的被改写字段名清单；与各分支 replaced 口径一致。 */
    fun replacementsFor(kase: SkeinBreakCase): List<String> = when (kase) {
        SkeinBreakCase.EMPTY_REEL -> listOf(SkeinBreakModel.FIELD_COUNT)
        SkeinBreakCase.ZERO_SHELL_RATE -> listOf(SkeinBreakModel.FIELD_RATE)
        SkeinBreakCase.NEGATIVE_COCOON -> listOf(SkeinBreakModel.FIELD_COUNT)
        SkeinBreakCase.ALL_NAN -> listOf(
            SkeinBreakModel.FIELD_RATE,
            SkeinBreakModel.FIELD_CIRCUMFERENCE,
            SkeinBreakModel.FIELD_TARGET
        )
        SkeinBreakCase.OVERSIZED -> allFields()
        SkeinBreakCase.TINY -> allFields()
    }

    /** 四个可兜底字段的完整清单。 */
    private fun allFields(): List<String> = listOf(
        SkeinBreakModel.FIELD_COUNT,
        SkeinBreakModel.FIELD_RATE,
        SkeinBreakModel.FIELD_CIRCUMFERENCE,
        SkeinBreakModel.FIELD_TARGET
    )

    /** 默认模型兜底入口：不依赖调用方传入入参，直接回退合法空态。 */
    fun settleDefault(): SkeinBreakDossier =
        settle(SkeinBreakCase.EMPTY_REEL, SkeinBreakModel.default())

    /** 六种场景逐一兜底：同一份入参在六场景下的结果并列返回，供对照审计。 */
    fun settleAllCases(model: SkeinBreakModel): List<SkeinBreakDossier> =
        SkeinBreakCase.values().map { settle(it, model) }

    /** 场景 code 与处置说明的对照表，供设置页整表渲染。 */
    fun caseTable(): List<Pair<String, String>> =
        SkeinBreakCase.values().map { it.code to it.name }
}
