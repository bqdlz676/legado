package io.legado.app.core.host.tuftstep

/**
 * tuftstep 包：绒密分阶。
 * 按绒高把毯样切成五阶：疏绒、中绒、密绒、满绒、堆绒，给出四档边界与落阶判定。
 * 纯函数计算，越界输入用错误码表达，不抛异常；错误结果给确定兜底阶位。
 */

/** 分阶输入：绒高，单位毫米。 */
data class TuftStepInput(val heightMm: Double)

/**
 * 落阶结果。
 * tier：阶位编号 1..5，与 [TuftStepTier] 一一对应。
 * tierName：阶位中文名，供渲染层直接取档名。
 * lowerBound / upperBound：本阶的下界与上界（毫米），便于界面绘制阶梯刻度。
 * marginToUpper：距上一档边界的余量，毫米；余量越小越接近升档，供界面提示临界。
 * intervalText：区间文字描述，例如 (5.0, 10.0]，与左开右闭口径一致。
 * blurb：该阶工艺特征一句说明，供档名旁附注展示。
 * isAdjacent：是否落在任一边界临界带宽内，临界样本需复核绒高测量稳定性。
 * errorCode：0 有效；其余见 [TuftStepCode]。
 */
data class TuftStepResult(
    val tier: Int,
    val tierName: String,
    val lowerBound: Double,
    val upperBound: Double,
    val marginToUpper: Double,
    val intervalText: String,
    val blurb: String,
    val isAdjacent: Boolean,
    val errorCode: Int
)

/**
 * 五阶枚举。
 * 阶位号从 1 起，与绒高由低到高的工艺顺序一致；label 为对外展示名。
 * blurb 为该阶工艺特征的一句说明，供渲染层取档名时一并展示。
 */
enum class TuftStepTier(val tier: Int, val label: String, val blurb: String) {
    SPARSE(1, "疏绒", "绒簇稀疏，薄毯质地"),
    MEDIUM(2, "中绒", "绒簇适中，日常毯面"),
    DENSE(3, "密绒", "绒簇紧实，耐磨毯面"),
    FULL(4, "满绒", "绒面饱满，厚实质感"),
    PLUSH(5, "堆绒", "绒堆高耸，长毛质地");

    companion object {
        /** 按阶位号反查枚举；查不到返回 null 由上层兜底。 */
        fun byTier(tier: Int): TuftStepTier? = values().firstOrNull { it.tier == tier }
    }
}

/** 错误码常量：Host 与测试同一口径判定。 */
object TuftStepCode {
    /** 有效。 */
    const val OK = 0
    /** 有效别名：兼容历史调用名 ERR_OK。 */
    const val ERR_OK = OK
    /** 绒高为 NaN，无法比较落阶。 */
    const val ERR_NAN = 1
    /** 绒高非正（零或负），绒簇不存在或方向非法。 */
    const val ERR_NON_POSITIVE = 2
    /** 绒高超出可固结上限，视为采样失真。 */
    const val ERR_OUT_OF_RANGE = 3
}

/**
 * 分阶边界常量：四档边界把正区间切成五段。
 * 区间口径为左开右闭：(下界, 上界]；恰在边界值上归低阶，理由见 Host 注释。
 */
object TuftStepSpec {
    /** 第一档边界：疏绒与中绒之间。 */
    const val BOUND_1 = 5.0

    /** 第二档边界：中绒与密绒之间。 */
    const val BOUND_2 = 10.0

    /** 第三档边界：密绒与满绒之间。 */
    const val BOUND_3 = 18.0

    /** 第四档边界：满绒与堆绒之间。 */
    const val BOUND_4 = 28.0

    /** 绒高上限：毫米，超过判越界。 */
    const val MAX_HEIGHT_MM = 60.0

    /** 临界带宽：毫米，距边界该带宽内视为贴近升档线，用于临界样本统计。 */
    const val ADJACENT_BAND_MM = 0.5

    /** 错误兜底阶位：0 表示未入阶，与有效阶位 1..5 区分。 */
    const val FALLBACK_TIER = 0

    /** 错误兜底档名。 */
    const val FALLBACK_NAME = "未入阶"

    /** 错误兜底区间文字。 */
    const val FALLBACK_INTERVAL = "无"
}

/**
 * 批量分布：五阶各自计数、占比与主阶。
 * counts 顺序固定为疏绒到堆绒；percentages 为各阶占有效样本的比例，和为 1。
 * adjacentCount：贴近任一边界（带宽内）的有效样本条数，提示临界待复核。
 */
data class TuftStepDistribution(
    val validCount: Int,
    val errorCount: Int,
    val counts: List<Int>,
    val percentages: List<Double>,
    val dominantTier: Int,
    val dominantLabel: String,
    val runnerUpTier: Int,
    val adjacentCount: Int,
    val adjacentRatio: Double,
    val meanMarginToUpper: Double,
    val validRatio: Double
)
