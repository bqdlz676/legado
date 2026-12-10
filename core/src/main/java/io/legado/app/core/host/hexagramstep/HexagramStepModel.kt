package io.legado.app.core.host.hexagramstep

/**
 * 六十四卦切五阶（step）的数据模型：按爻位序把六位归入初、二、三、四、上五阶。
 * 为什么只做落阶判定：阶次是古籍文本的结构标签，统计层面只需确定每一爻落在哪一阶，
 * 不涉及卦象吉凶。适用条件：爻位序约定一为初爻、六为上爻。
 */

/** 五阶定义：下界上界写死在枚举内，等值归属见枚举注释。 */
enum class HexagramStage(
    /** 阶序号，从零起，便于做分布表键值。 */
    val index: Int,

    /** 阶名，沿用爻位古称。 */
    val title: String,

    /** 落入本阶的爻位下界（含）。 */
    val low: Int,

    /** 落入本阶的爻位上界（含）。 */
    val high: Int
) {
    /** 初阶：初爻一位。 */
    STAGE_CHU(0, "初阶", 1, 1),

    /** 二阶：二爻一位。 */
    STAGE_ER(1, "二阶", 2, 2),

    /** 三阶：三爻一位。 */
    STAGE_SAN(2, "三阶", 3, 3),

    /** 四阶：四爻、五爻并入；等值归属写死，五爻归本阶上界之内。 */
    STAGE_SI(3, "四阶", 4, 5),

    /** 上阶：上爻一位。 */
    STAGE_SHANG(4, "上阶", 6, 6);

    companion object {
        /** 非法位序的兜底枚举，落阶失败时返回，避免 null。 */
        val INVALID: HexagramStage = STAGE_CHU
    }
}

/** 阶边界行：用于报告每阶覆盖的位序区间与等值归属口径。 */
data class StageBoundary(
    /** 阶序号。 */
    val stageIndex: Int,

    /** 阶名。 */
    val title: String,

    /** 下界（含）。 */
    val lower: Int,

    /** 上界（含）。 */
    val upper: Int,

    /** 等值归属说明：边界位固定归入本阶，不跨到相邻阶。 */
    val equalAttribution: String
)

/** 单条落阶结果：爻位、所落阶、边界说明与是否有效。 */
data class StepPlacement(
    /** 爻位序。 */
    val position: Int,

    /** 落阶结果；非法位序时为 INVALID 兜底枚举。 */
    val stage: HexagramStage,

    /** 边界说明，标明该位是否贴阶边界。 */
    val boundaryNote: String,

    /** 位序是否在一至六的合法区间内。 */
    val isValid: Boolean
)

/** 阶位报告行：把枚举区间与等值归属拼成可直接出报告的一行文本。 */
data class StageReport(
    /** 阶序号。 */
    val stageIndex: Int,

    /** 阶名。 */
    val title: String,

    /** 区间文本，如“四至五位”。 */
    val rangeText: String,

    /** 归属口径说明。 */
    val attribution: String
)

/** 单阶覆盖行：阶号、阶名、爻数与占有效位序的份额，供报告逐阶列出。 */
data class StageCoverage(
    /** 阶序号。 */
    val stageIndex: Int,

    /** 阶名。 */
    val title: String,

    /** 落入本阶的爻数。 */
    val count: Int,

    /** 占有效位序的份额。 */
    val share: Double
)

/** 位序合法区间常量：初爻一、上爻六，越界判定以此为界。 */
object StepConvention {
    /** 最低合法爻位序。 */
    const val MIN_POSITION = 1

    /** 最高合法爻位序。 */
    const val MAX_POSITION = 6

    /** 固定阶数：六位切五阶，五爻并入四阶。 */
    const val STAGE_COUNT = 5
}

/** 整卦落阶出参：错误码加逐条落阶与各阶计数。 */
data class StepOutcome(
    /** 错误码：零为通过，一位序列为空，二位序越界。 */
    val errorCode: Int,

    /** 逐位落阶明细。 */
    val placements: List<StepPlacement>,

    /** 阶序号到爻数的分布表。 */
    val stageCounts: Map<Int, Int>
)
