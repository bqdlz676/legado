package io.legado.app.core.host.claymodelstep

/**
 * 模塑分阶域模型：按泥料含水率把坯件归入五道工序阶段。
 * 为什么单独成层：阶段边界与归属口径属于工艺事实，集中在 Model 写死，
 * Host 只做判定与回执，避免边界值在调用方被二次解释。
 * 适用条件：口径只覆盖陶俑塑造成型段，不接窑内气氛与烧成曲线。
 */

/** 含水率合法区间：高于上限视为泥水分离，低于下限视为不可塑干土。 */
object ClaystepBounds {
    const val MOISTURE_MIN = 0.0
    const val MOISTURE_MAX = 60.0

    // 四道边界把含水率切成五阶；边界为闭上界、下界半开，归属规则在 Host 注释中写死。
    const val EDGE_LIANI = 26.0
    const val EDGE_SUXING = 22.0
    const val EDGE_HEMO = 18.0
    const val EDGE_XIUPI = 14.0
}

/** 错误码：0 成功；201 非有限值；202 含水率越界。 */
object ClaystepCode {
    const val OK = 0
    const val ERR_NON_FINITE = 201
    const val ERR_OUT_OF_RANGE = 202
}

/**
 * 五道工序阶段：序号从 1 起，与作坊工序流转顺序一致。
 * label 为工序中文名，note 说明该阶泥料手感状态，供注记文案取用。
 */
enum class ClaystepStage(val index: Int, val label: String, val note: String) {
    LIANI(1, "制泥", "泥料偏湿，尚需陈腐练泥"),
    SUXING(2, "塑形", "泥性柔韧，可堆塑出形"),
    HEMO(3, "合模", "湿度收敛，可对模接合"),
    XIUPI(4, "修坯", "坯体略干，可刮削修整"),
    RUYAO(5, "入窑", "坯体近干，待烧装窑");
}

/** 单次落阶结果：非法时 stage 回落 null 以外的确定空态，stageIndex 记 0。 */
data class ClaystepResult(
    val errorCode: Int,
    val stageIndex: Int,
    val stageLabel: String,
    val moisture: Double,
    val boundaryHit: Boolean,
    val note: String
)

/**
 * 阶段区间描述：下界含、上界不含；制泥阶无上界，入窑阶下界为合法区间起点。
 * 为什么把区间显式建成数据：归属口径需要可被统计与测试逐段对照，
 * 写死在枚举判断里不利于复核边界值落在哪一阶。
 */
data class StageRange(
    val stage: ClaystepStage,
    val lower: Double,
    val upper: Double,
    val lowerInclusive: Boolean
)

/** 阶段区间登记表：与 Host 的 when 分支一一对应，调整边界时先改这里。 */
object ClaystepRegistry {

    /** 返回五阶区间表，顺序与工序流转一致，便于自上而下查表落阶。 */
    fun ranges(): List<StageRange> = listOf(
        StageRange(ClaystepStage.LIANI, ClaystepBounds.EDGE_LIANI, Double.POSITIVE_INFINITY, true),
        StageRange(ClaystepStage.SUXING, ClaystepBounds.EDGE_SUXING, ClaystepBounds.EDGE_LIANI, true),
        StageRange(ClaystepStage.HEMO, ClaystepBounds.EDGE_HEMO, ClaystepBounds.EDGE_SUXING, true),
        StageRange(ClaystepStage.XIUPI, ClaystepBounds.EDGE_XIUPI, ClaystepBounds.EDGE_HEMO, true),
        StageRange(ClaystepStage.RUYAO, ClaystepBounds.MOISTURE_MIN, ClaystepBounds.EDGE_XIUPI, true)
    )

    /** 按阶段序号查区间；序号非法时回落空值，由调用方按空态处理。 */
    fun rangeOf(index: Int): StageRange? = ranges().firstOrNull { it.stage.index == index }

    /** 按阶段序号取中文名；序号非法回落空串，避免报表出现无名阶段。 */
    fun labelOf(index: Int): String = rangeOf(index)?.stage?.label ?: ""
}

/** 一批含水率记录的快照，供 Stats 做分阶分布汇总。 */
data class ClaystepSnapshot(
    val moisture: Double,
    val result: ClaystepResult
)
