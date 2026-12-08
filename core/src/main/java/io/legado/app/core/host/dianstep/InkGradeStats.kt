package io.legado.app.core.host.dianstep

/**
 * 墨色五阶 · 只读快照。
 * 字段全为 val，构造后不可变；错误路径也产出字段齐全的快照，禁止 null 流出。
 */
data class InkGradeStats(
    val valid: Boolean,
    val errorCode: StepErrorCode,
    val grade: InkGrade,
    val label: String,
    val bandLow: Double,
    val bandHigh: Double,
    val bandWidth: Double,
    val concentration: Double,
    val positionInBand: Double,
    val marginToDenser: Double,
    val trend: GradeTrend,
    val bandPosition: BandPosition,
    val distanceToBoundary: Double,
    val denserLabel: String,
    val lighterLabel: String,
    val concentrationDelta: Double,
    val ordinal: Int,
    val bandCenter: Double,
    val nearBoundary: Boolean,
    val extreme: Boolean
) {

    companion object {

        /** 非法输入快照：阶位退清，边界归零，避免界面读到脏值。 */
        fun invalid(code: StepErrorCode): InkGradeStats = InkGradeStats(
            valid = false,
            errorCode = code,
            grade = InkGrade.QING,
            label = InkGrade.QING.label,
            bandLow = 0.0,
            bandHigh = 0.0,
            bandWidth = 0.0,
            concentration = 0.0,
            positionInBand = 0.0,
            marginToDenser = 0.0,
            trend = GradeTrend.SAME,
            bandPosition = BandPosition.LOW,
            distanceToBoundary = 0.0,
            denserLabel = "",
            lighterLabel = "",
            concentrationDelta = 0.0,
            ordinal = InkGrade.QING.ord,
            bandCenter = 0.0,
            nearBoundary = false,
            extreme = false
        )
    }

    /** 是否落在本阶下边界上；等值归属契约的可观测出口，供测试核对。 */
    fun onLowerBoundary(): Boolean = valid && concentration == bandLow

    /** 距更淡一阶的余量：当前值减下边界；与距浓阶余量成对给出，界面可同时标注上下空档。 */
    fun marginToLighter(): Double = if (valid) concentration - bandLow else 0.0

    /** 阶位序号：与 grade.ord 一致，供界面按序号画阶位条。 */
    fun gradeOrd(): Int = ordinal

    /** 是否处于阶内上段；供界面高亮靠近上一阶的样本。 */
    fun nearDenserSide(): Boolean = bandPosition == BandPosition.HIGH

    /** 浓度是否较上一帧回升；首帧差值 0 判否。 */
    fun rising(): Boolean = concentrationDelta > 0.0

    /** 是否贴界：贴界样本轻微波动就可能翻阶，界面需提示。 */
    fun atBoundaryEdge(): Boolean = nearBoundary

    /** 是否最浓焦阶。 */
    fun isTopGrade(): Boolean = valid && grade == InkGrade.JIAO

    /** 是否最淡清阶。 */
    fun isBottomGrade(): Boolean = valid && grade == InkGrade.QING

    /** 是否存在更浓邻阶；焦阶返回否。 */
    fun hasDenserNeighbor(): Boolean = valid && grade.hasDenser()

    /** 是否存在更淡邻阶；清阶返回否。 */
    fun hasLighterNeighbor(): Boolean = valid && grade.hasLighter()
}
