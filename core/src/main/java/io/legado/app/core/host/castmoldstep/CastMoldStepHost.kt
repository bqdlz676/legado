package io.legado.app.core.host.castmoldstep

/**
 * 范铸分阶宿主：按壁厚把釜坯归入五道工序（制范 / 熔铁 / 浇铸 / 清砂 / 开刃磨口）。
 *
 * 为什么用四档边界切五阶：相邻工序的壁厚负荷不同，边界值必须有唯一归属，
 * 否则同一件坯件会在两阶重复挂牌。本单把边界值一律归入高阶。
 * 归属理由：壁厚达到某阶下限时，即已承担该阶的工艺负荷
 * （例如壁厚到 2.0mm 便要按熔铁阶的范腔余量配型），故边界算高阶，
 * 低阶区间为半开区间 [下限, 上限)。
 * 适用条件：壁厚为非负有限实数；越界返回错误码模型，不抛异常。
 */
object CastMoldStepHost {

    /** 已成功入阶。 */
    const val CODE_OK = 0

    /** 错误码：壁厚为 NaN 或无穷大。 */
    const val CODE_NON_FINITE = 1

    /** 错误码：壁厚为负，铸坯不可能出现负壁厚。 */
    const val CODE_NEGATIVE = 2

    /** 错误码：壁厚超出本注记覆盖的经验上限。 */
    const val CODE_OUT_OF_RANGE = 3

    /** 制范阶上限（不含）：薄壁造型阶段。 */
    const val BOUNDARY_1 = 2.0

    /** 熔铁阶上限（不含）：铁水配比与范腔预热阶段。 */
    const val BOUNDARY_2 = 5.0

    /** 浇铸阶上限（不含）：浇口与充型阶段。 */
    const val BOUNDARY_3 = 10.0

    /** 清砂阶上限（不含）：脱范后清砂修整阶段。 */
    const val BOUNDARY_4 = 15.0

    /** 壁厚经验上限：超过视为厚壁残件，不按常规五阶排产。 */
    const val MAX_THICKNESS = 200.0

    /** 阶次 1：制范。 */
    const val STEP_MOLDING = 1

    /** 阶次 2：熔铁。 */
    const val STEP_SMELTING = 2

    /** 阶次 3：浇铸。 */
    const val STEP_CASTING = 3

    /** 阶次 4：清砂。 */
    const val STEP_CLEANING = 4

    /** 阶次 5：开刃磨口。 */
    const val STEP_GRINDING = 5

    /** 制范阶段负荷系数：造型工序工时占比偏低。 */
    private const val LOAD_MOLDING = 0.6

    /** 熔铁阶段负荷系数：配比与预热需专人盯守。 */
    private const val LOAD_SMELTING = 0.8

    /** 浇铸阶段负荷系数：充型窗口短，现场负荷最高。 */
    private const val LOAD_CASTING = 1.0

    /** 清砂阶段负荷系数：脱范清理属后处理，负荷中等。 */
    private const val LOAD_CLEANING = 0.7

    /** 磨口阶段负荷系数：精修工序负荷偏高。 */
    private const val LOAD_GRINDING = 0.9

    /**
     * 按壁厚落阶。判定顺序：有限性 → 负号 → 上限 → 区间归属；
     * 任一前置不通过即返回错误模型，区间字段落零值占位。
     */
    fun classify(thickness: Double): CastMoldStepModel {
        val check = validate(thickness)
        if (check != CODE_OK) {
            return CastMoldStepModel(
                wallThickness = thickness,
                stepId = 0,
                stepName = "未入阶",
                lowerBound = 0.0,
                upperBound = 0.0,
                workload = 0.0,
                errorCode = check,
                message = messageOf(check)
            )
        }
        return when {
            thickness < BOUNDARY_1 -> stage(
                STEP_MOLDING, "制范", 0.0, BOUNDARY_1, LOAD_MOLDING, thickness
            )
            thickness < BOUNDARY_2 -> stage(
                STEP_SMELTING, "熔铁", BOUNDARY_1, BOUNDARY_2, LOAD_SMELTING, thickness
            )
            thickness < BOUNDARY_3 -> stage(
                STEP_CASTING, "浇铸", BOUNDARY_2, BOUNDARY_3, LOAD_CASTING, thickness
            )
            thickness < BOUNDARY_4 -> stage(
                STEP_CLEANING, "清砂", BOUNDARY_3, BOUNDARY_4, LOAD_CLEANING, thickness
            )
            else -> stage(
                STEP_GRINDING, "开刃磨口", BOUNDARY_4, MAX_THICKNESS, LOAD_GRINDING, thickness
            )
        }
    }

    /** 校验壁厚：先排除非有限，再排除负值，最后卡上限。 */
    private fun validate(t: Double): Int {
        if (t.isNaN() || t.isInfinite()) return CODE_NON_FINITE
        if (t < 0.0) return CODE_NEGATIVE
        if (t > MAX_THICKNESS) return CODE_OUT_OF_RANGE
        return CODE_OK
    }

    /** 装配某一阶模型；末阶上限以经验上限作语义占位，注释已说明。 */
    private fun stage(
        id: Int,
        name: String,
        lower: Double,
        upper: Double,
        load: Double,
        thickness: Double
    ): CastMoldStepModel = CastMoldStepModel(
        wallThickness = thickness,
        stepId = id,
        stepName = name,
        lowerBound = lower,
        upperBound = upper,
        workload = load,
        errorCode = CODE_OK,
        message = "壁厚 ${fmt(thickness)}mm 归入「$name」阶，区间 [$lower, $upper)"
    )

    /** 两坯件谁的工序更靠后；未入阶一律视为最前，不参与靠后比较。 */
    fun isLater(first: CastMoldStepModel, second: CastMoldStepModel): Boolean {
        val a = if (first.isClassified) first.stepId else 0
        val b = if (second.isClassified) second.stepId else 0
        return a > b
    }

    /** 阶次负荷系数对照；未入阶返回 0。 */
    fun workloadOf(stepId: Int): Double = when (stepId) {
        STEP_MOLDING -> LOAD_MOLDING
        STEP_SMELTING -> LOAD_SMELTING
        STEP_CASTING -> LOAD_CASTING
        STEP_CLEANING -> LOAD_CLEANING
        STEP_GRINDING -> LOAD_GRINDING
        else -> 0.0
    }

    /** 四档边界表：阶次 → 阶名 → 上限值，供测试与界面逐档对照。 */
    fun boundaryTable(): List<Triple<Int, String, Double>> = listOf(
        Triple(STEP_MOLDING, "制范", BOUNDARY_1),
        Triple(STEP_SMELTING, "熔铁", BOUNDARY_2),
        Triple(STEP_CASTING, "浇铸", BOUNDARY_3),
        Triple(STEP_CLEANING, "清砂", BOUNDARY_4)
    )

    /** 错误码到人读注记的映射，保证越界可追溯。 */
    private fun messageOf(code: Int): String = when (code) {
        CODE_NON_FINITE -> "壁厚为 NaN 或无穷大，无法落阶"
        CODE_NEGATIVE -> "壁厚为负，铸坯不存在负壁厚"
        CODE_OUT_OF_RANGE -> "壁厚超过 ${fmt(MAX_THICKNESS)}mm 经验上限"
        else -> "未知分阶错误"
    }

    /** 数值注记格式化：两位小数，NaN / Inf 单独兜住。 */
    private fun fmt(v: Double): String = when {
        v.isNaN() -> "NaN"
        v.isInfinite() -> "Inf"
        else -> "%.2f".format(v)
    }

    /** 五阶固定次序：供统计分布按工序顺序排列，避免按字典序乱排。 */
    fun orderedStepIds(): List<Int> = listOf(
        STEP_MOLDING, STEP_SMELTING, STEP_CASTING, STEP_CLEANING, STEP_GRINDING
    )

    /** 阶次到工序名的对照；未入阶返回空串。 */
    fun stepNameOf(stepId: Int): String = when (stepId) {
        STEP_MOLDING -> "制范"
        STEP_SMELTING -> "熔铁"
        STEP_CASTING -> "浇铸"
        STEP_CLEANING -> "清砂"
        STEP_GRINDING -> "开刃磨口"
        else -> ""
    }

    /** 阶次壁厚中点：排产对标基准；未入阶返回 0。 */
    fun midpointOf(stepId: Int): Double = when (stepId) {
        STEP_MOLDING -> BOUNDARY_1 / 2.0
        STEP_SMELTING -> (BOUNDARY_1 + BOUNDARY_2) / 2.0
        STEP_CASTING -> (BOUNDARY_2 + BOUNDARY_3) / 2.0
        STEP_CLEANING -> (BOUNDARY_3 + BOUNDARY_4) / 2.0
        STEP_GRINDING -> (BOUNDARY_4 + MAX_THICKNESS) / 2.0
        else -> 0.0
    }

    /** 阶次区间文本：与模型 rangeText 同口径，供工序牌直接落字。 */
    fun rangeTextOf(stepId: Int): String = when (stepId) {
        STEP_MOLDING -> "[0, $BOUNDARY_1)"
        STEP_SMELTING -> "[$BOUNDARY_1, $BOUNDARY_2)"
        STEP_CASTING -> "[$BOUNDARY_2, $BOUNDARY_3)"
        STEP_CLEANING -> "[$BOUNDARY_3, $BOUNDARY_4)"
        STEP_GRINDING -> "[$BOUNDARY_4, $MAX_THICKNESS]"
        else -> "未入阶"
    }

    /** 按壁厚比较两坯件厚薄：壁厚大者居后；未入阶按零厚处理。 */
    fun compareByThickness(
        first: CastMoldStepModel,
        second: CastMoldStepModel
    ): Int = first.wallThickness.compareTo(second.wallThickness)

    /** 五阶摘要清单：阶次、名、负荷系数，供界面与测试逐档核对。 */
    fun stageSummaries(): List<Triple<Int, String, Double>> = listOf(
        Triple(STEP_MOLDING, "制范", LOAD_MOLDING),
        Triple(STEP_SMELTING, "熔铁", LOAD_SMELTING),
        Triple(STEP_CASTING, "浇铸", LOAD_CASTING),
        Triple(STEP_CLEANING, "清砂", LOAD_CLEANING),
        Triple(STEP_GRINDING, "开刃磨口", LOAD_GRINDING)
    )
}
