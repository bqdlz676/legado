package io.legado.app.core.host.glazewashstep

/**
 * 施釉分阶注记：把工艺进度量划入五个烧制阶段。
 * 五阶依次为练泥 / 拉坯 / 修坯 / 施釉 / 入窑；四档边界值在本模型集中登记。
 * 本包只做笔洗烧制工艺注记，不外接制笔、砚墨、陶碗、陶瓮四包。
 */

/** 分阶判定错误码；越界返回错误码确定对象，不抛异常。 */
enum class StepErrorCode {
    /** 入参合法，落阶结果可采用。 */
    OK,

    /** 进度量为 NaN 或无穷大，浮点不可信。 */
    NON_FINITE,

    /** 进度量超出本注记模型的可判定量程。 */
    OUT_OF_RANGE
}

/**
 * 五个烧制阶段。
 * @param index 阶序，1 起编，便于批次统计按阶序排列
 * @param label 阶段中文工序名
 */
enum class GlazeStage(val index: Int, val label: String) {
    /** 练泥：坯料制备阶段，尚未成型。 */
    CLAY(1, "练泥"),

    /** 拉坯：器形初成，壁厚尚未修整。 */
    THROW(2, "拉坯"),

    /** 修坯：器壁修整定型，待上釉。 */
    TRIM(3, "修坯"),

    /** 施釉：釉层挂附阶段，釉厚在此阶形成。 */
    GLAZE(4, "施釉"),

    /** 入窑：釉层干透、待烧或已入窑烧成。 */
    KILN(5, "入窑");

    companion object {
        /** 按阶序反查阶段；非法阶序回退 CLAY，避免调用方拿到 null。 */
        fun byIndex(index: Int): GlazeStage = values().firstOrNull { it.index == index } ?: CLAY
    }
}

/** 四档边界与量程常量；边界归属规则在 Host 内写死，此处只登记数值。 */
object StepSpec {
    /** 第一档边界：练泥与拉坯的分界。 */
    const val BOUNDARY_1 = 0.0

    /** 第二档边界：拉坯与修坯的分界。 */
    const val BOUNDARY_2 = 60.0

    /** 第三档边界：修坯与施釉的分界。 */
    const val BOUNDARY_3 = 120.0

    /** 第四档边界：施釉与入窑的分界。 */
    const val BOUNDARY_4 = 180.0

    /** 量程下限：低于此值不属于本注记模型可判定的工艺进度。 */
    const val RANGE_MIN = -50.0

    /** 量程上限：高于此值已超出烧成后可记录范围。 */
    const val RANGE_MAX = 300.0
}

/**
 * 单条分阶判定结果。
 * @param stageIndex 落阶阶序（1–5）
 * @param stageLabel 落阶工序名
 * @param metric 输入的工艺进度量（无量纲厚度当量）
 * @param boundaryHit 输入值是否恰好压在四档边界之一上
 * @param errorCode 判定错误码；非 OK 时落阶结果仅供留痕
 * @param note 中文判语，说明落阶依据与边界归属理由
 */
data class GlazeStepResult(
    val stageIndex: Int,
    val stageLabel: String,
    val metric: Double,
    val boundaryHit: Boolean,
    val errorCode: StepErrorCode,
    val note: String
)

/** 工序流转注记：相邻阶段关系与阶序文案，供 Host 与 Stats 共用同一套流转口径。 */
object StageFlow {

    /** 阶序前后衔接：返回当前阶段的下一阶；入窑为末阶，无下一阶时回退入窑自身。 */
    fun nextOf(stage: GlazeStage): GlazeStage = when (stage) {
        GlazeStage.CLAY -> GlazeStage.THROW
        GlazeStage.THROW -> GlazeStage.TRIM
        GlazeStage.TRIM -> GlazeStage.GLAZE
        GlazeStage.GLAZE -> GlazeStage.KILN
        GlazeStage.KILN -> GlazeStage.KILN
    }

    /** 阶序文案列表，按 1–5 排列；批次出报告时按此顺序列阶。 */
    fun orderedLabels(): List<String> = GlazeStage.values().map { it.label }
}
