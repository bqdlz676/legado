package io.legado.app.core.host.scraperblank

// Host 层：识别缺陷类型 → 按固定口径归并 → 返回确定对象。
// 约定：任何残缺输入都不抛异常、不返回 null；归并值一定落在经验区间内。

/** 兜底主机；无外部状态，同入参重复归并结果一致（幂等）。 */
class BlankHost {

    /** 识别主缺陷类型，纯转发 BlankMath.classify，便于测试打桩。 */
    fun classify(input: BlankInput): BlankCase = BlankMath.classify(input)

    /**
     * 归并单条输入。
     * 步骤：定类型 → 三项分别走 safe 归并 → 校验归并结果可折算 → 打包。
     * 即使归并后仍不可折算（理论上常数兜底已覆盖），也返回零值对象而不是异常。
     */
    fun resolve(input: BlankInput): BlankModel {
        val case = classify(input)
        val areaSafe = BlankMath.safeArea(input.areaSquareMeter)
        val thickSafe = BlankMath.safeThick(input.thicknessMm)
        val moistSafe = BlankMath.safeMoist(input.moistureRatio)
        val resolvable = BlankMath.isResolvable(areaSafe, thickSafe, moistSafe)
        val note = if (case == BlankCase.NORMAL) {
            "形制正常，三项均可直接折算。"
        } else {
            case.action + if (resolvable) "归并值已落入经验区间。" else "归并值仍存疑，按存疑样本留档。"
        }
        return BlankModel.resolved(input, case, areaSafe, thickSafe, moistSafe, note)
    }

    /** 批量归并：保持入参顺序，残缺样本同样带类型保留。 */
    fun batchResolve(inputs: List<BlankInput>): List<BlankModel> =
        inputs.map { resolve(it) }

    /** 只取兜底样本。 */
    fun defectiveOnly(models: List<BlankModel>): List<BlankModel> =
        models.filter { it.defective }

    /** 只取正常样本。 */
    fun normalOnly(models: List<BlankModel>): List<BlankModel> =
        models.filter { !it.defective }

    /**
     * 幂等核对：同一入参归并两次，类型与三项归并值必须逐值相等。
     * 为什么在 Host 提供：兜底口径必须可复现，重复归并不得漂移出第二套默认值。
     */
    fun isIdempotent(input: BlankInput): Boolean {
        val first = resolve(input)
        val second = resolve(input)
        return first.case == second.case &&
            first.areaSafe == second.areaSafe &&
            first.thickSafe == second.thickSafe &&
            first.moistSafe == second.moistSafe
    }

    /** 六类兜底的目录文案：类型名 + 归并动作，供空态页与留档对照复用。 */
    fun caseLegend(): List<Pair<BlankCase, String>> =
        BlankCase.values().filter { it != BlankCase.NORMAL }.map { it to it.action }

    /** 两条结果是否同型：类型与归并值逐一相等，用于去重与比对。 */
    fun sameResolution(a: BlankModel, b: BlankModel): Boolean =
        a.case == b.case &&
            a.areaSafe == b.areaSafe &&
            a.thickSafe == b.thickSafe &&
            a.moistSafe == b.moistSafe

    /** 显式判定：空皮张——面积为零且厚度含水率不构成全缺。 */
    fun isEmptyHide(input: BlankInput): Boolean =
        classify(input) == BlankCase.EMPTY_HIDE

    /** 显式判定：零厚度——厚度为零且面积非零。 */
    fun isZeroThickness(input: BlankInput): Boolean =
        classify(input) == BlankCase.ZERO_THICKNESS

    /** 显式判定：负含水率——含水率小于零。 */
    fun isNegativeMoisture(input: BlankInput): Boolean =
        classify(input) == BlankCase.NEG_MOISTURE

    /** 显式判定：参数全缺——三项均非有限。 */
    fun isAllNaN(input: BlankInput): Boolean =
        classify(input) == BlankCase.ALL_NAN

    /** 显式判定：极巨皮张——面积超过经验上限。 */
    fun isOversize(input: BlankInput): Boolean =
        classify(input) == BlankCase.OVERSIZE

    /** 显式判定：极微皮张——面积低于经验下限且非零非缺。 */
    fun isUndersize(input: BlankInput): Boolean =
        classify(input) == BlankCase.UNDERSIZE

    /** 类型固定文案：与枚举 action 对齐，供留档表直接引用。 */
    fun describe(case: BlankCase): String = "${case.code} ${case.title}：${case.action}"

    /** 按类型筛样本：只取指定兜底类型，供分类复盘。 */
    fun defectiveByCase(models: List<BlankModel>, case: BlankCase): List<BlankModel> =
        models.filter { it.case == case }

    /** 批量幂等审计：逐条归并两次比对，全一致返回 true；空批视为通过。 */
    fun batchIdempotent(inputs: List<BlankInput>): Boolean =
        inputs.all { isIdempotent(it) }

    /** 归并摘要：把一条结果压成四元组（类型、面积、厚度、含水率），供索引留档。 */
    fun resolutionTuple(model: BlankModel): Quadruple = Quadruple(
        model.case.title,
        model.areaSafe,
        model.thickSafe,
        model.moistSafe
    )

    /** 归并成功率：可折算样本占比；空批回落 0.0，不做除零。 */
    fun resolveRatio(models: List<BlankModel>): Double {
        if (models.isEmpty()) return 0.0
        val ok = models.count { BlankMath.isResolvable(it.areaSafe, it.thickSafe, it.moistSafe) }
        return ok.toDouble() / models.size
    }
}

/** 归并摘要四元组：不可变值对象，避免在调用方暴露整份 Model。 */
data class Quadruple(
    val caseTitle: String,
    val areaSafe: Double,
    val thickSafe: Double,
    val moistSafe: Double
)
