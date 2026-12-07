package io.legado.app.core.host.kilnfirestep

// 模型层：火候五阶的枚举、入参与四态状态，纯数据不计算。
// 为什么把阶段枚举放模型层：Host 与 Stats 都按下标取阶段名，枚举集中定义避免两处抄字符串。

/**
 * 火候五阶：下标与升温顺序一致，落阶判定按下标归并。
 * 适用条件：常规氧化烧成路线；还原段按温度区间近似，实际气氛另由窑位记录。
 */
enum class KilnfireStage(
    val index: Int,
    val label: String
) {
    /** 低温段：水分蒸发与坯体预热。 */
    LOW(0, "低温"),

    /** 中温段：石英转型与釉料始熔前的缓升段。 */
    MID(1, "中温"),

    /** 高温段：釉面玻化、坯体烧结的主控段。 */
    HIGH(2, "高温"),

    /** 还原段：高温区间内气氛调整，本包按温度上界近似归属。 */
    REDUCTION(3, "还原"),

    /** 冷却段：越过最高温边界后降温出窑区间。 */
    COOLING(4, "冷却");

    companion object {
        /** 按下标反查阶段，越界回 COOLING 兜底，保证不会返回 null。 */
        fun at(index: Int): KilnfireStage = when (index) {
            0 -> LOW
            1 -> MID
            2 -> HIGH
            3 -> REDUCTION
            else -> COOLING
        }
    }
}

/** 错误码：边界与样本两类问题分开记，便于上层提示是图纸问题还是记录问题。 */
enum class KilnfireStepCode {
    /** 边界与样本均合法。 */
    READY,

    /** 边界列表为空或样本为空，归入空态。 */
    EMPTY,

    /** 边界含 NaN/无穷，无法参与比较。 */
    BAD_BOUNDARY,

    /** 边界顺序倒挂（后一个小于前一个），段无法切分。 */
    BAD_ORDER,

    /** 温度样本含 NaN/无穷，落阶无意义。 */
    BAD_SAMPLE
}

/**
 * 入参：四个温度边界依次为 低→中、中→高、高→还原、还原→冷却。
 * 列表长度必须为 4；默认边界由 Host 常量提供，调用方也可按窑型覆写。
 */
data class KilnfireStepSpec(
    val boundaries: List<Double>
)

/** 四态密封类：与其它包同构，穷尽分支即可覆盖兜底路径。 */
sealed class KilnfireStepState {

    /** 就绪：边界合法，样本落阶结果完整。 */
    data class Ready(val stats: KilnfireStepStats) : KilnfireStepState()

    /** 降级：边界相邻相等形成零时长段，仍可落阶但提示区间退化。 */
    data class Degraded(val stats: KilnfireStepStats, val note: String) : KilnfireStepState()

    /** 空态：没有边界或没有样本可判。 */
    object Empty : KilnfireStepState()

    /** 失败：边界或样本非法，code 标明类别。 */
    data class Failed(val code: KilnfireStepCode, val reason: String) : KilnfireStepState()
}
