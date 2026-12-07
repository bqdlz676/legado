package io.legado.app.core.host.rootcrackblank

/**
 * 六种兜底 Host：任一非法输入都换成确定对象继续走流程。
 * 硬约束：不返回 null，不抛异常；备案值与夹取结果都落在量程内。
 */
class RootcrackblankHost {

    /** 按场景枚举出确定兜底结果，同一场景多次调用结果完全一致。 */
    fun resolve(scenario: RootcrackblankScenario): RootcrackblankResult = when (scenario) {
        RootcrackblankScenario.EMPTY_MATERIAL -> RootcrackblankResult(
            scenario = scenario,
            code = scenario.code,
            message = "空根材：无可用参数，取备案基准",
            safeDiameterMm = RootcrackblankConst.FALLBACK_DIAMETER,
            safeLengthMm = RootcrackblankConst.FALLBACK_LENGTH,
            safeKnotCount = RootcrackblankConst.FALLBACK_KNOT,
            degraded = true
        )

        RootcrackblankScenario.ZERO_DIAMETER -> RootcrackblankResult(
            scenario = scenario,
            code = scenario.code,
            message = "零根径：径值不成立，径夹到下限",
            safeDiameterMm = RootcrackblankConst.DIAMETER_MIN,
            safeLengthMm = RootcrackblankConst.FALLBACK_LENGTH,
            safeKnotCount = RootcrackblankConst.FALLBACK_KNOT,
            degraded = true
        )

        RootcrackblankScenario.NEGATIVE_LENGTH -> RootcrackblankResult(
            scenario = scenario,
            code = scenario.code,
            message = "负根长：长向反算，长夹到下限",
            safeDiameterMm = RootcrackblankConst.FALLBACK_DIAMETER,
            safeLengthMm = RootcrackblankConst.LENGTH_MIN,
            safeKnotCount = RootcrackblankConst.FALLBACK_KNOT,
            degraded = true
        )

        RootcrackblankScenario.ALL_NAN -> RootcrackblankResult(
            scenario = scenario,
            code = scenario.code,
            message = "参数全 NaN：无量纲，整套取备案基准",
            safeDiameterMm = RootcrackblankConst.FALLBACK_DIAMETER,
            safeLengthMm = RootcrackblankConst.FALLBACK_LENGTH,
            safeKnotCount = RootcrackblankConst.FALLBACK_KNOT,
            degraded = true
        )

        RootcrackblankScenario.OVERSIZE -> RootcrackblankResult(
            scenario = scenario,
            code = scenario.code,
            message = "极巨超上限：径长夹到上限待复核",
            safeDiameterMm = RootcrackblankConst.DIAMETER_MAX,
            safeLengthMm = RootcrackblankConst.LENGTH_MAX,
            safeKnotCount = RootcrackblankConst.FALLBACK_KNOT,
            degraded = true
        )

        RootcrackblankScenario.UNDERSIZE -> RootcrackblankResult(
            scenario = scenario,
            code = scenario.code,
            message = "极微低于下限：径长夹到下限",
            safeDiameterMm = RootcrackblankConst.DIAMETER_MIN,
            safeLengthMm = RootcrackblankConst.LENGTH_MIN,
            safeKnotCount = RootcrackblankConst.FALLBACK_KNOT,
            degraded = true
        )
    }

    /**
     * 原始入参归类：把脏数据判到六种场景之一。
     * 判定顺序固定：先全 NaN，再径非法，再长非法，再超上限，再低于下限；
     * 顺序写死是为了同一份脏数据在批次复算时落到同一码。
     */
    fun resolveRaw(diameterMm: Double, lengthMm: Double, knotCount: Int): RootcrackblankResult {
        val knots = if (knotCount < 0) RootcrackblankConst.FALLBACK_KNOT else knotCount

        if (diameterMm.isNaN() && lengthMm.isNaN()) {
            return resolve(RootcrackblankScenario.ALL_NAN).copy(safeKnotCount = knots)
        }
        if (!diameterMm.isFinite() || diameterMm <= 0.0) {
            return resolve(RootcrackblankScenario.ZERO_DIAMETER).copy(safeKnotCount = knots)
        }
        if (!lengthMm.isFinite() || lengthMm < 0.0) {
            return resolve(RootcrackblankScenario.NEGATIVE_LENGTH).copy(safeKnotCount = knots)
        }
        if (diameterMm > RootcrackblankConst.DIAMETER_MAX || lengthMm > RootcrackblankConst.LENGTH_MAX) {
            return resolve(RootcrackblankScenario.OVERSIZE).copy(
                safeDiameterMm = RootcrackblankClamp.diameter(diameterMm),
                safeLengthMm = RootcrackblankClamp.length(lengthMm),
                safeKnotCount = knots
            )
        }
        if (diameterMm < RootcrackblankConst.DIAMETER_MIN || lengthMm < RootcrackblankConst.LENGTH_MIN) {
            return resolve(RootcrackblankScenario.UNDERSIZE).copy(
                safeDiameterMm = RootcrackblankClamp.diameter(diameterMm),
                safeLengthMm = RootcrackblankClamp.length(lengthMm),
                safeKnotCount = knots
            )
        }
        // 原始参数本身合法：包一层空场景结果，degraded 置假，表示无需兜底。
        return RootcrackblankResult(
            scenario = RootcrackblankScenario.EMPTY_MATERIAL,
            code = RootcrackblankScenario.EMPTY_MATERIAL.code,
            message = "参数合法，未触发兜底",
            safeDiameterMm = diameterMm,
            safeLengthMm = lengthMm,
            safeKnotCount = knots,
            degraded = false
        )
    }

    /**
     * 带审计的归类：结果与原值/备案值对照同时返回。
     * 为什么留审计：兜底件事后要能回查换值原因，只存备案值会丢掉原始脏数据。
     */
    fun auditRaw(diameterMm: Double, lengthMm: Double, knotCount: Int): Pair<RootcrackblankResult, RootcrackblankAudit> {
        val result = resolveRaw(diameterMm, lengthMm, knotCount)
        val audit = RootcrackblankAudit(
            scenario = result.scenario,
            originalDiameterMm = diameterMm,
            originalLengthMm = lengthMm,
            safeDiameterMm = result.safeDiameterMm,
            safeLengthMm = result.safeLengthMm,
            action = if (result.degraded) "clamp-or-fallback" else "passthrough"
        )
        return result to audit
    }

    /** 校验备案值是否全在量程闭区间内；越界即兜底规则失效，需要人工介入。 */
    fun validateSafe(result: RootcrackblankResult): Boolean =
        result.safeDiameterMm >= RootcrackblankConst.DIAMETER_MIN &&
            result.safeDiameterMm <= RootcrackblankConst.DIAMETER_MAX &&
            result.safeLengthMm >= RootcrackblankConst.LENGTH_MIN &&
            result.safeLengthMm <= RootcrackblankConst.LENGTH_MAX

    /** 场景修复提示目录：供空态页直接展示下一步补录动作。 */
    fun recoveryCatalog(): Map<RootcrackblankScenario, String> =
        RootcrackblankScenario.values().associateWith { it.recoveryHint }

    /** 兜底政策快照：版本、场景数、量程区间一次取齐，避免多处各读常量。 */
    fun policyDescription(): RootcrackblankPolicy = RootcrackblankPolicy(
        version = RootcrackblankConst.POLICY_VERSION,
        scenarioCount = RootcrackblankScenario.values().size,
        diameterRange = RootcrackblankConst.DIAMETER_MIN..RootcrackblankConst.DIAMETER_MAX,
        lengthRange = RootcrackblankConst.LENGTH_MIN..RootcrackblankConst.LENGTH_MAX
    )

    /** 批量审计：逐件归类并保留审计记录，原始脏数据不被静默丢弃。 */
    fun auditTrail(rows: List<Triple<Double, Double, Int>>): List<RootcrackblankAudit> =
        rows.map { row -> auditRaw(row.first, row.second, row.third).second }

    /** 按错误码反查场景；未登记码返回 null，调用方按未知兜底处理。 */
    fun scenarioByCode(code: Int): RootcrackblankScenario? =
        RootcrackblankScenario.values().firstOrNull { it.code == code }

    /** 备案常量说明：供空态页写明基准径长，避免用户把备案值当成实勘尺寸。 */
    fun fallbackDescription(): String =
        "备案基准径 ${RootcrackblankConst.FALLBACK_DIAMETER}mm，长 ${RootcrackblankConst.FALLBACK_LENGTH}mm，瘤数 ${RootcrackblankConst.FALLBACK_KNOT}"

    /** 备案常量自检：下限小于上限、备案值落在量程内，不满足说明政策配置有误。 */
    fun constantsSanityOk(): Boolean =
        RootcrackblankConst.DIAMETER_MIN < RootcrackblankConst.DIAMETER_MAX &&
            RootcrackblankConst.LENGTH_MIN < RootcrackblankConst.LENGTH_MAX &&
            RootcrackblankConst.FALLBACK_DIAMETER in RootcrackblankConst.DIAMETER_MIN..RootcrackblankConst.DIAMETER_MAX &&
            RootcrackblankConst.FALLBACK_LENGTH in RootcrackblankConst.LENGTH_MIN..RootcrackblankConst.LENGTH_MAX

    /** 节瘤数归一：负数归零，非负原样；瘤数不做上限截断，超上限交形制包校验。 */
    fun safeKnotCount(knotCount: Int): Int = if (knotCount < 0) RootcrackblankConst.FALLBACK_KNOT else knotCount

    /** 全部兜底错误码清单：供巡检确认六类场景都有码可归。 */
    fun scenarioCodes(): List<Int> = RootcrackblankScenario.values().map { it.code }

    /** 是否真正触发兜底：合法直通件 degraded 为假，不计入备案件台账。 */
    fun isDegrading(result: RootcrackblankResult): Boolean = result.degraded

    /** 场景说明全表：标签到修复提示的映射，供空态页逐条列出。 */
    fun describeAll(): Map<String, String> =
        RootcrackblankCatalog.ORDER.associate { it.label to it.recoveryHint }

    /** 提示完整性自检：六类场景提示齐全才允许上线兜底页。 */
    fun hintsComplete(): Boolean = RootcrackblankCatalog.hintsComplete()

    /** 按错误码取场景标签；未知码返回"未知兜底"，不抛异常。 */
    fun labelOfCode(code: Int): String = scenarioByCode(code)?.label ?: "未知兜底"

    /** 六种场景全量遍历，供空态巡检与批量回归对账。 */
    fun allScenarios(): List<RootcrackblankResult> =
        RootcrackblankScenario.values().map { resolve(it) }
}
