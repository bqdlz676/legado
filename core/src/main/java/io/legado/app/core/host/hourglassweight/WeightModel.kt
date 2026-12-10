package io.legado.app.core.host.hourglassweight

/**
 * 双权重排序模型：按计时精度与连续时长双权重给漏壶排序，只做器物注记。
 * 精度用误差秒刻画（越小越好），时长用连续运行小时刻画（越大越好）。
 */

/** 权重方案：两套可切，权重系数在枚举内登记，禁止散落在打分函数里。 */
enum class WeightScheme(
    /** 精度段权重。 */
    val precisionWeight: Double,

    /** 时长段权重。 */
    val durationWeight: Double
) {
    /** 均衡方案：两段各占一半，适用于没有明确偏好的常规排序。 */
    BALANCED(0.5, 0.5),

    /** 精度优先：精度占七成、时长三成，适用于授时准确性优先的选壶场景。 */
    PRECISION_FIRST(0.7, 0.3)
}

/** 方案中文名：注记展示用，与枚举一一对应，避免在界面层再写一次 when。 */
fun WeightScheme.label(): String = when (this) {
    WeightScheme.BALANCED -> "均衡"
    WeightScheme.PRECISION_FIRST -> "精度优先"
}

/** 排序结论错误码；非法条目剔除到 dropped，不抛异常。 */
enum class WeightCode {
    /** 至少一条有效记录，排序成立。 */
    OK,

    /** 输入为空：没有任何记录参与排序。 */
    EMPTY,

    /** 全部记录非法：有效表为空，结论只给 dropped 清单。 */
    ALL_INVALID
}

/** 待排漏壶记录。 */
data class WeightRecord(
    /** 器物标识，非空才参与排序。 */
    val id: String,

    /** 计时误差（秒），越小越准；须为非负有限值。 */
    val accuracyError: Double,

    /** 连续运行时长（小时），越长越稳；须为非负有限值。 */
    val durationHours: Double
)

/** 被剔除条目：带上剔除原因，便于回查，不静默丢弃。 */
data class DroppedRecord(
    val id: String,
    val reason: String
)

/** 单条排序结果：归一得分、总分与两段贡献分解全部入档。 */
data class WeightEntry(
    val id: String,
    /** 精度归一得分 0..1，误差越小越高。 */
    val precisionScore: Double,
    /** 时长归一得分 0..1，时长越长越高。 */
    val durationScore: Double,
    /** 加权总分 0..1。 */
    val composite: Double,
    /** 精度段在总分中的占比 0..1。 */
    val precisionShare: Double,
    /** 时长段在总分中的占比 0..1。 */
    val durationShare: Double,
    val scheme: WeightScheme
)

/** 本组归一化极值区间：入档便于复核归一基准，全部相等时上下界重合。 */
data class WeightNormalRange(
    val minError: Double,
    val maxError: Double,
    val minDuration: Double,
    val maxDuration: Double
)

/** 排序结论：全量条目、TopK、剔除清单与方案权重。 */
data class WeightConclusion(
    val code: WeightCode,
    val scheme: WeightScheme,
    val entries: List<WeightEntry>,
    val topK: List<WeightEntry>,
    val dropped: List<DroppedRecord>,
    val precisionWeight: Double,
    val durationWeight: Double
)

/** 校验与归一工具：分母为零的退化情形统一回退常数，禁止除零。 */
object WeightGuard {

    /** 记录合法：标识非空白，误差与时长均为非负有限值。 */
    fun isValid(record: WeightRecord): Boolean =
        record.id.isNotBlank() &&
            record.accuracyError.isFinite() && record.accuracyError >= 0.0 &&
            record.durationHours.isFinite() && record.durationHours >= 0.0

    /** 精度归一：误差越小得分越高；本组误差全相等时回退满分 1，避免同档被压成零分。 */
    fun normalizePrecision(error: Double, minErr: Double, maxErr: Double): Double = when {
        maxErr == minErr -> 1.0
        else -> (maxErr - error) / (maxErr - minErr)
    }

    /** 时长归一：时长越长得分越高；本组时长全相等时回退满分 1。 */
    fun normalizeDuration(duration: Double, minDur: Double, maxDur: Double): Double = when {
        maxDur == minDur -> 1.0
        else -> (duration - minDur) / (maxDur - minDur)
    }

    /** 份额分解：总分大于 0 时按段贡献折算占比；总分 0 时两段记 0，避免 0/0。 */
    fun shares(precisionPart: Double, durationPart: Double, composite: Double): Pair<Double, Double> =
        when {
            composite > 0.0 -> precisionPart / composite to durationPart / composite
            else -> 0.0 to 0.0
        }
}
