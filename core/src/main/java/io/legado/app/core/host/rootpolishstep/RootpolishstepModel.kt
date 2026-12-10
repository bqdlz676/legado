package io.legado.app.core.host.rootpolishstep

/**
 * 凿刻分阶输入：只取根径一项定级。
 * 为什么分阶只看根径：五阶工序由根材粗细决定先后，长与瘤在形制包折算，
 * 这里保持单一判据，避免一个尺寸同时进两套定级口径。
 */
data class RootpolishstepInput(
    val diameterMm: Double
)

/**
 * 分阶结果。stageIndex 从 0 到 4；code 非零时定级字段给 -1 占位，
 * 调用方先看 code，不把占位值当真阶名。
 */
data class RootpolishstepResult(
    val code: Int,
    val stageIndex: Int,
    val stageName: String,
    val lowerBoundMm: Double,
    val upperBoundMm: Double,
    val boundaryHit: Boolean,
    val oversized: Boolean,
    val diameterMm: Double,
    val estimateMinutes: Double = 0.0
) {
    val isValid: Boolean
        get() = code == RootpolishstepCode.OK
}

/** 单阶工序档案：工具、下料余量、基准工时、验收要点，供排单与质检对照。 */
data class RootpolishstepDetail(
    val stageIndex: Int,
    val stageName: String,
    val tools: List<String>,
    val allowanceMm: Double,
    val baseMinutes: Double,
    val acceptance: String
)

/** 工序计划单项：某一阶要带的工具与预估工时，排单时按项派工。 */
data class RootpolishstepPlanItem(
    val stageIndex: Int,
    val stageName: String,
    val tools: List<String>,
    val estimateMinutes: Double
)

/** 整件工序计划：从当前所在阶一路排到上蜡，不含已经越过的前置阶。 */
data class RootpolishstepPlan(
    val startIndex: Int,
    val items: List<RootpolishstepPlanItem>
)

/** 错误码登记：2001 非有限，2002 非正。 */
object RootpolishstepCode {
    const val OK = 0
    const val ERR_NON_FINITE = 2001
    const val ERR_NON_POSITIVE = 2002
}

/**
 * 五阶工序与四档根径边界。
 * 边界归属写死：20 / 40 / 70 / 100 四个值一律归高阶。
 * 理由：根径达到某档下限，即具备进入该阶加工的材料条件；若边界归低阶，
 * 同一件会在两阶之间反复横跳，定级不可复算。
 */
object RootpolishstepStage {
    const val STAGE_SELECT = 0
    const val STAGE_PEEL = 1
    const val STAGE_SHAPE = 2
    const val STAGE_CHISEL = 3
    const val STAGE_WAX = 4

    /** 四档边界，与五阶一一对应；第 0 档下限记 0，末档上限记无穷。 */
    val BOUNDARIES = doubleArrayOf(20.0, 40.0, 70.0, 100.0)

    val NAMES = listOf("选根", "去皮", "定形", "细凿", "上蜡")

    /** 超过此径视为极巨料，定级仍走上蜡阶，但打 oversized 标记供单独复核。 */
    const val OVERSIZE_MM = 500.0

    /** 各阶工具清单：与工序动作一一对应，不跨阶混用凿型。 */
    private val TOOLS = listOf(
        listOf("量径尺", "记号笔"),
        listOf("平凿", "刮刀"),
        listOf("圆凿", "扁凿"),
        listOf("斜凿", "三角凿", "锉"),
        listOf("毛刷", "软布", "蜂蜡")
    )

    /** 各阶下料余量：粗阶留得多，细阶修得薄，上蜡只收表层。 */
    private val ALLOWANCE = listOf(2.0, 1.5, 3.0, 1.0, 0.5)

    /** 各阶基准工时（分钟）：定形与细凿是主工，选根上蜡是辅助工。 */
    private val BASE_MINUTES = listOf(15.0, 30.0, 60.0, 90.0, 20.0)

    /** 各阶验收要点：质检按这条核对，不凭手感放行。 */
    private val ACCEPTANCE = listOf(
        "根径根长量测登记完整",
        "皮壳去净无糙面",
        "外轮廓随形落位",
        "肌理起伏层次分明",
        "蜡层均匀无积蜡"
    )

    /** 按边界表查阶：边界值不满足"小于边界"，自然落到下一阶，即归高阶。 */
    fun indexOf(diameterMm: Double): Int {
        BOUNDARIES.forEachIndexed { index, bound ->
            if (diameterMm < bound) return index
        }
        return NAMES.size - 1
    }

    /** 该阶的闭开区间描述：[lower, upper)，末阶上界开放；阶号越界返回零区间，守卫口径与 detailOf 对齐。 */
    fun boundsOf(index: Int): Pair<Double, Double> {
        if (index < 0 || index >= NAMES.size) return 0.0 to 0.0
        val lower = if (index == 0) 0.0 else BOUNDARIES[index - 1]
        val upper = if (index < BOUNDARIES.size) BOUNDARIES[index] else Double.POSITIVE_INFINITY
        return lower to upper
    }

    /** 取某阶工序档案；阶号越界返回 null，由 Host 兜底成默认档。 */
    fun detailOf(index: Int): RootpolishstepDetail? {
        if (index < 0 || index >= NAMES.size) return null
        return RootpolishstepDetail(
            stageIndex = index,
            stageName = NAMES[index],
            tools = TOOLS[index],
            allowanceMm = ALLOWANCE[index],
            baseMinutes = BASE_MINUTES[index],
            acceptance = ACCEPTANCE[index]
        )
    }

    /** 工序流转顺序：从选根到上蜡单向推进，不允许跨阶跳工。 */
    fun flowOrder(): List<String> = NAMES

    /** 某阶工具件数；阶号越界返回 0，供排单清点刀路。 */
    fun toolCount(index: Int): Int = detailOf(index)?.tools?.size ?: 0

    /** 是否首阶（选根）：首阶没有前置工序，流转校验从这里起步。 */
    fun isFirstStage(index: Int): Boolean = index == STAGE_SELECT

    /** 是否末阶（上蜡）：末阶之后不再推进，计划到此收尾。 */
    fun isLastStage(index: Int): Boolean = index == NAMES.size - 1

    /** 阶号是否在五阶合法区间内，越界值不进流转表。 */
    fun validIndex(index: Int): Boolean = index in NAMES.indices
}
