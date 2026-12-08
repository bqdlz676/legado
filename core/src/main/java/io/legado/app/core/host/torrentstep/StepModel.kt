package io.legado.app.core.host.torrentstep

import kotlin.math.isFinite

/**
 * 水位五级分级：枯、低、常、高、汛。
 *
 * 顺序即严重程度序数：ordinal 越大水位越高，minGrade / maxGrade 直接按序数比较，
 * 不需要再写一张等级对照表。cn 字段供展示层直接取中文名，避免在界面层再拼映射。
 */
enum class WaterLevelGrade(val cn: String) {
    DRY("枯"),
    LOW("低"),
    NORMAL("常"),
    HIGH("高"),
    FLOOD("汛")
}

/**
 * 四级边界把水位轴切成五级。
 *
 * 区间归属写死在 Host 的判定函数里：恰等于边界值归入上一级（左开右闭的相邻段），
 * 例如 level == dryCeiling 判为 LOW 而不是 DRY。这样边界两侧口径唯一，
 * 不会出现“边界值算哪级”的歧义。
 */
data class StepBoundaries(
    val dryCeiling: Double,
    val lowCeiling: Double,
    val normalCeiling: Double,
    val highCeiling: Double
) {
    /** 边界必须严格递增且全部有限；任何一段退化为零宽区间都视为非法配置 */
    fun isValid(): Boolean {
        val allFinite = dryCeiling.isFinite() && lowCeiling.isFinite() &&
            normalCeiling.isFinite() && highCeiling.isFinite()
        return allFinite &&
            dryCeiling < lowCeiling &&
            lowCeiling < normalCeiling &&
            normalCeiling < highCeiling
    }

    /** 逐段返回非法原因，配置合法时列表为空；便于界面定位是哪道边界出问题 */
    fun diagnose(): List<String> {
        val reasons = ArrayList<String>()
        if (!dryCeiling.isFinite()) reasons.add("枯级边界非有限值")
        if (!lowCeiling.isFinite()) reasons.add("低级边界非有限值")
        if (!normalCeiling.isFinite()) reasons.add("常级边界非有限值")
        if (!highCeiling.isFinite()) reasons.add("汛级边界非有限值")
        if (dryCeiling >= lowCeiling) reasons.add("枯级边界未低于低级边界")
        if (lowCeiling >= normalCeiling) reasons.add("低级边界未低于常级边界")
        if (normalCeiling >= highCeiling) reasons.add("常级边界未低于汛级边界")
        return reasons
    }

    companion object {
        /** 默认边界（米）：枯 <2.0，低 [2.0,4.0)，常 [4.0,6.0)，高 [6.0,8.0)，汛 ≥8.0 */
        val DEFAULT = StepBoundaries(2.0, 4.0, 6.0, 8.0)

        /** 山区口径：整体水位偏低，四道边界同步下压 */
        val MOUNTAIN = StepBoundaries(1.5, 3.5, 5.5, 7.5)

        /** 平原口径：整体水位偏高，四道边界同步上抬 */
        val PLAIN = StepBoundaries(2.5, 4.5, 6.5, 8.5)
    }
}

/**
 * 单个水位样本的分级结论。
 *
 * valid=false 表示该水位缺测（NaN 或无穷），grade 仅作占位，不计入分级统计；
 * 占位取 NORMAL 而不是 null，保证下游遍历字段时不会碰空引用。
 */
data class StepSample(
    val index: Int,
    val level: Double,
    val grade: WaterLevelGrade,
    val valid: Boolean
)

/** 入参被剔除的具体原因，方便无效清单逐条解释，而不是只给一个“非法” */
enum class InvalidReason {
    BLANK_LEVEL,
    NON_FINITE_LEVEL
}

/** 一条无效样本及其原因 */
data class InvalidStepEntry(val index: Int, val reason: InvalidReason)

/**
 * 一次等级跃迁：样本 index 处由 from 变为 to。
 *
 * 记录跃迁两端而不是只记次数，下游可以画等级变化曲线，也能复核跃迁方向
 * （升一级 / 降一级 / 跨多级）。
 */
data class StepTransition(val index: Int, val from: WaterLevelGrade, val to: WaterLevelGrade)

/** 一段连续同级区间：从 startIndex 到 endIndex，共 count 个有效样本 */
data class StepRun(
    val grade: WaterLevelGrade,
    val startIndex: Int,
    val endIndex: Int,
    val count: Int
)

/**
 * 整段水位序列的分级报告。
 *
 * 设计约定：errorCode=0 成功；边界非法时返回错误码并保留空计数表，
 * 调用方先判错误码。counts 五个等级恒有键，缺测样本走 invalidEntries，
 * 不混入任何一级的计数。
 */
data class StepReport(
    val errorCode: Int,
    val errorMessage: String,
    val totalCount: Int,
    val validCount: Int,
    val invalidCount: Int,
    val samples: List<StepSample>,
    val counts: Map<WaterLevelGrade, Int>,
    val invalidIndices: List<Int>,
    val invalidEntries: List<InvalidStepEntry>,
    val transitions: List<StepTransition>,
    val runs: List<StepRun>,
    val transitionCount: Int,
    val dominant: WaterLevelGrade,
    val dominantPresent: Boolean,
    val minGrade: WaterLevelGrade,
    val maxGrade: WaterLevelGrade
) {
    companion object {
        const val OK = 0
        /** 边界配置非法：非严格递增或含非有限值 */
        const val ERR_BAD_BOUNDARIES = 1
    }
}
