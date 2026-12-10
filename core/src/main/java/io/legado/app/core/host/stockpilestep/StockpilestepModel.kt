package io.legado.app.core.host.stockpilestep

/**
 * 库存水位五阶模型：只承载阶别、边界常量、阶别元数据与结果数据，不含判定行为。
 * 为什么边界单独提常量：等值归属是写死的口径，测试必须能直接引用同一组边界，
 * 避免 Host 与测试各写一套数字导致口径漂移。
 * 适用条件：库存与容量同量纲（千克），水位比 = 库存 / 容量。
 */

/** 五阶水位：空、薄、常、满、溢；溢表示超过仓容。 */
enum class StepLevel {
    EMPTY, // 空：几乎见底
    THIN, // 薄：低水位
    NORMAL, // 常：正常周转区间
    FULL, // 满：贴仓容上限，含恰好装满
    OVERFLOW // 溢：超出容量
}

/** 判定错误码：容量非法、非有限值、负库存分别成码，不抛异常。 */
enum class StepErrorCode {
    OK,
    BAD_CAPACITY, // 容量为零或负，无法算水位比
    NOT_FINITE, // 出现 NaN 或无穷大
    NEGATIVE_STOCK // 库存为负，账实不符
}

/** 阶边界（占容量比）：等值归属上一阶，边界值不回头算低阶。 */
object StepBand {
    /** 空/薄分界：恰为 0.05 归薄。 */
    const val EMPTY_MAX = 0.05
    /** 薄/常分界：恰为 0.35 归常。 */
    const val THIN_MAX = 0.35
    /** 常/满分界：恰为 0.70 归满。 */
    const val NORMAL_MAX = 0.70
    /** 满/溢分界：恰为 1.00 归满，超出才溢。 */
    const val FULL_MAX = 1.00
}

/** 阶别元数据：中文名、处置建议与区间上下界，供展示层直接取用。 */
data class StepLevelMeta(
    val level: StepLevel,
    val label: String,
    val action: String,
    val lowerBound: Double,
    val upperBound: Double
)

/** 阶别目录：五阶的元数据集中维护，判定与展示共用同一份口径。 */
object StepCatalog {

    /** 按阶别取元数据；新增阶别时只在此处补一条。 */
    fun metaOf(level: StepLevel): StepLevelMeta {
        return when (level) {
            StepLevel.EMPTY -> StepLevelMeta(level, "空", "优先补货", 0.0, StepBand.EMPTY_MAX)
            StepLevel.THIN -> StepLevelMeta(level, "薄", "安排补货", StepBand.EMPTY_MAX, StepBand.THIN_MAX)
            StepLevel.NORMAL -> StepLevelMeta(level, "常", "维持周转", StepBand.THIN_MAX, StepBand.NORMAL_MAX)
            StepLevel.FULL -> StepLevelMeta(level, "满", "暂缓进粮", StepBand.NORMAL_MAX, StepBand.FULL_MAX)
            StepLevel.OVERFLOW -> StepLevelMeta(level, "溢", "腾仓分流", StepBand.FULL_MAX, Double.POSITIVE_INFINITY)
        }
    }

    /** 全部阶别按枚举顺序列出，便于汇总层遍历计数。 */
    fun all(): List<StepLevel> {
        return StepLevel.values().toList()
    }
}

/** 输入：当前库存与仓容，同量纲。 */
data class StepInput(
    val stockKg: Double,
    val capacityKg: Double
)

/** 判定结果：阶别、水位比、所在区间上下界与等值归属说明。 */
data class StepResult(
    val level: StepLevel,
    val ratio: Double,
    val lowerBound: Double,
    val upperBound: Double,
    val equalityNote: String,
    val isValid: Boolean,
    val errorCode: StepErrorCode
)

/** 平稳判定阈值：水位比变化小于该值视为持平，避免浮点抖动误判涨跌。 */
const val STEADY_EPSILON = 1.0e-9

/** 水位走势：前后两期水位比的差额与涨跌方向，供补货/分流决策参考。 */
data class StepTrend(
    val previousRatio: Double,
    val currentRatio: Double,
    val delta: Double,
    val rising: Boolean,
    val falling: Boolean,
    val steady: Boolean,
    val isValid: Boolean
)
