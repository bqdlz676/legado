package io.legado.app.core.host.grindstonestep

// 落阶错误码：越界回传 code，不抛异常；调用方按 code 分支。
// 适用条件：本包只做墨色五阶注记，不接取色器、不读平台资源。
enum class StepErrorCode(val code: Int, val reason: String) {
    OK(0, "浓度落在 0 到 1，可落阶"),
    NON_FINITE(1, "浓度含 NaN 或无穷大，无法落阶"),
    OUT_OF_RANGE(2, "浓度不在 0 到 1 区间，五阶口径不覆盖"),
    ;

    companion object {
        // 按 code 反查枚举：报表与测试还原文案用，避免两处文案漂移。
        fun byCode(code: Int): StepErrorCode = entries.firstOrNull { it.code == code } ?: OK
    }
}

// 墨色五阶：由深到浅依次为焦、浓、重、淡、清。
// 边界口径写死：除焦阶上闭外，其余各阶均为左闭右开；
// 0.85 归焦，0.65 归浓，0.45 归重，0.25 归淡。为什么左闭右开：相邻阶在边界上只能归属一方，
// 取靠深一阶，与传统墨法“界上从深”的读法一致，避免边界值两阶同计。
enum class InkStep(
    val order: Int,
    val label: String,
    val lower: Double,
    val upper: Double,
    val closedUpper: Boolean
) {
    JIAO(0, "焦", 0.85, 1.0, true),
    NONG(1, "浓", 0.65, 0.85, false),
    ZHONG(2, "重", 0.45, 0.65, false),
    DAN(3, "淡", 0.25, 0.45, false),
    QING(4, "清", 0.0, 0.25, false),
    ;

    // 判定单值是否落本阶：焦阶含上界 1.0，其余阶上界开区间。
    fun contains(value: Double): Boolean {
        return if (closedUpper) value >= lower && value <= upper else value >= lower && value < upper
    }

    // 区间文案：供清单展示，闭开括号与归属口径一致。
    fun intervalText(): String {
        val right = if (closedUpper) "]" else ")"
        return "[$lower, $upper$right"
    }

    // 深一阶：焦阶已在最深端，返回自身；用于走笔方向推演不越界。
    fun deeper(): InkStep = if (order == 0) this else byOrder(order - 1) ?: this

    // 浅一阶：清阶已在最浅端，返回自身；用于由浓转淡的推演。
    fun lighter(): InkStep = if (order == entries.size - 1) this else byOrder(order + 1) ?: this

    // 是否比另一阶深：order 越小越深，与枚举排列方向一致。
    fun isDeeperThan(other: InkStep): Boolean = order < other.order

    companion object {
        // 按序号反查阶；越序返 null，由调用方兜底。
        fun byOrder(order: Int): InkStep? = entries.firstOrNull { it.order == order }

        // 由深到浅排序的阶表：统计分布时固定此顺序。
        fun ordered(): List<InkStep> = entries.sortedBy { it.order }

        // 阶别中文名单：按由深到浅顺序输出，供报表表头固定列序。
        fun labelsInOrder(): List<String> = ordered().map { it.label }

        // 全部边界值：落阶判定与测试等值断言共用，避免边界值两处抄写。
        fun boundaries(): List<Double> = listOf(JIAO.lower, NONG.lower, ZHONG.lower, DAN.lower, QING.lower)
    }
}

// 落阶出口：ok 为真时 step 可信；ok 为假时 step 记 null，浓度原值仍带在字段里供排查。
data class StepOutcome(
    val ok: Boolean,
    val code: Int,
    val reason: String,
    val concentration: Double,
    val step: InkStep?
)

// 阶别注记：含序号、label 与区间文案，供报表行内展示。
data class StepNote(
    val order: Int,
    val label: String,
    val interval: String
)

// 判定常量：浓度有效区间；阶边界集中在此处维护。
object StepConstants {
    // 浓度有效下界：0 记最清淡阶。
    const val MIN_CONCENTRATION = 0.0
    // 浓度有效上界：1 记最焦阶。
    const val MAX_CONCENTRATION = 1.0
    // 焦阶下边界：恰等于此值归焦。
    const val BOUNDARY_JIAO = 0.85
    // 浓阶下边界：恰等于此值归浓。
    const val BOUNDARY_NONG = 0.65
    // 重阶下边界：恰等于此值归重。
    const val BOUNDARY_ZHONG = 0.45
    // 淡阶下边界：恰等于此值归淡。
    const val BOUNDARY_DAN = 0.25
    // 阶别总数：五阶固定，统计分桶长度以此为准。
    const val STEP_COUNT = 5
    // 焦阶区间中点：供样例展示与测试取中位值。
    const val MID_JIAO = 0.925
    // 浓阶区间中点。
    const val MID_NONG = 0.75
    // 重阶区间中点。
    const val MID_ZHONG = 0.55
    // 淡阶区间中点。
    const val MID_DAN = 0.35
    // 清阶区间中点。
    const val MID_QING = 0.125
}
