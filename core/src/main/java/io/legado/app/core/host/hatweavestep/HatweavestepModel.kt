package io.legado.app.core.host.hatweavestep

/**
 * 编笠分阶（hatweavestep）数据模型。
 * 把一道斗笠编作拆成五个工艺阶：劈篾→编骨架→夹叶→缝边→上油，
 * 按篾宽落阶。阶号越大工艺越细；边界归属在本模型写死，Host 只做判定。
 */

/** 五阶工序：index 即落阶号，label 为工序名，desc 说明该阶对篾宽的要求。 */
enum class StepStage(val index: Int, val label: String, val desc: String) {
    SPLIT(1, "劈篾", "粗篾下料，篾条最宽，只要求开出直条"),
    FRAME(2, "编骨架", "搭放射主骨，篾宽中等，需承重与定型"),
    LEAF(3, "夹叶", "两面夹入箬叶/绸叶，篾宽收窄以贴合叶面"),
    EDGE(4, "缝边", "收口锁边，篾条细韧，沿檐口密缝"),
    OIL(5, "上油", "表面涂油前的细整理，篾最薄最窄");

    companion object {
        /** 按阶号取阶；越界返回 null 由 Host 兜住，避免枚举越界抛异常。 */
        fun byIndex(index: Int): StepStage? = values().firstOrNull { it.index == index }
    }
}

/** 输入：待判篾宽（mm）。 */
data class StepInput(val widthMm: Double)

/** 输出：落阶结果；非法入参 ok=false，stageIndex 退回 0，不抛异常、不返回 null。 */
data class StepResult(
    val ok: Boolean,
    val errorCode: Int,
    val errorMessage: String,
    val widthMm: Double,
    val stageIndex: Int,
    val stageLabel: String,
    val bandLabel: String,
    val boundaryHit: Boolean
)

/** 单档区间注记：阶号、档名与篾宽区间文字，供工艺卡逐档抄写。 */
data class StepBand(
    val stageIndex: Int,
    val label: String,
    val interval: String,
    val note: String
)

/** 四档边界与五档区间的对照查表：与 Host 判定同源，避免注释和代码各说各话。 */
object StepBandTable {

    /** 按由粗到细列出五档，interval 标明区间开闭，note 复述归属理由。 */
    fun bands(): List<StepBand> {
        return listOf(
            StepBand(1, "劈篾", "w > 8.0", "宽于上边界留粗阶"),
            StepBand(2, "编骨架", "5.0 < w ≤ 8.0", "等于 8.0 归本高阶"),
            StepBand(3, "夹叶", "3.0 < w ≤ 5.0", "等于 5.0 归本高阶"),
            StepBand(4, "缝边", "1.5 < w ≤ 3.0", "等于 3.0 归本高阶"),
            StepBand(5, "上油", "w ≤ 1.5", "等于 1.5 归本高阶")
        )
    }

    /** 边界总数：恒为四，供测试核对档位划分没有漂移。 */
    fun boundaryCount(): Int = 4
}

/** 单批判定注记：总数、合法数、非法数与各阶计数，供工序排产一览。 */
data class StepBatchReport(
    val total: Int,
    val valid: Int,
    val invalid: Int,
    val stages: List<Int>
)

/** 篾宽边界（mm）与错误码。四道边界把正篾宽切成五档。 */
object StepLimits {
    // 边界值自上而下：8.0 / 5.0 / 3.0 / 1.5。
    // 归属口径（写死）：边界值一律归高阶（编号更大、篾更细的一档）。
    // 理由：篾宽恰好压在上边界，说明已达到下一道细工序的最粗规格，
    // 按"达标即升入细阶"处理，避免同一根篾在两道工序间归属悬空；
    // 故判定用"宽于边界才留粗阶，等于边界即进细阶"的右闭区间。
    const val B1: Double = 8.0
    const val B2: Double = 5.0
    const val B3: Double = 3.0
    const val B4: Double = 1.5

    // 篾宽合法区间：低于 0.1 mm 已不可手编，高于 30 mm 不成篾而成竹片。
    const val WIDTH_MIN: Double = 0.1
    const val WIDTH_MAX: Double = 30.0

    const val CODE_OK: Int = 0
    const val CODE_NOT_FINITE: Int = 1
    const val CODE_OUT_OF_RANGE: Int = 2
}
