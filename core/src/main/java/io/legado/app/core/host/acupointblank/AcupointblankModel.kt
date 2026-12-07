package io.legado.app.core.host.acupointblank

// 空态归类：六类兜底输入加正常一类；每一类都有确定出口，不允许 null 与崩溃
enum class BlankKind(val label: String) {
    NORMAL("正常"),
    EMPTY_SEQUENCE("空序列"),
    SINGLE_READING("单候"),
    ZERO_DOSE("零剂量"),
    ALL_NAN("全 NaN"),
    EXTREME_HUGE("极巨"),
    EXTREME_TINY("极微"),
}

// 单值标记：清洗时逐值打标，便于注记回溯哪个值被兜底处理
enum class ValueFlag(val label: String) {
    NORMAL("正常"),
    NAN("非数值"),
    HUGE("极巨"),
    TINY("极微"),
    ZERO("零值"),
}

// 剂量兜底原因：OK 为原样保留；其余三类各记一种回退出处，不把原因混进数值
enum class DoseReason(val label: String) {
    OK("原样保留"),
    NON_FINITE("非有限回退"),
    ZERO_DOSE_FALLBACK("零剂量回退"),
    ALL_NAN_FALLBACK("全 NaN 回退"),
}

// 原始样本：values 为数值序列，dose 为剂量；宿主只做归类与清洗，不做医学判读
data class BlankSample(val values: List<Double>, val dose: Double)

data class BlankSpec(val sample: BlankSample)

// 错误码：六类都能归，错误码仅留占位，供未来扩类时分支
enum class BlankError {
    OK,
    UNCLASSIFIABLE,
}

// 清洗条目：original 为入参原值，cleaned 为清洗后值，flag 为处置标记
data class CleanEntry(
    val original: Double,
    val cleaned: Double,
    val flag: ValueFlag,
)

// 剂量报告：raw 为原值，finite 记是否有限，reason 记兜底出处
data class DoseReport(
    val raw: Double,
    val finite: Boolean,
    val reason: DoseReason,
)

// 兜底状态：kind 记归类；entries 逐值留档；计数按标记各留一份；doseReport 记剂量口径
// 所有字段恒有值，非法输入回退到默认口径，不出 null
data class BlankState(
    val kind: BlankKind,
    val sampleSize: Int,
    val normalized: List<Double>,
    val entries: List<CleanEntry>,
    val nanCount: Int,
    val hugeCount: Int,
    val tinyCount: Int,
    val zeroCount: Int,
    val finiteCount: Int,
    val nonFiniteCount: Int,
    val normalizedMin: Double,
    val normalizedMax: Double,
    val normalizedRange: Double,
    val distinctCount: Int,
    val entryCount: Int,
    val doseReport: DoseReport,
    val fallbackDose: Double,
    val error: BlankError,
)

data class BlankResult(val state: BlankState, val error: BlankError)

sealed class AcupointblankAction {
    data class Inspect(val spec: BlankSpec) : AcupointblankAction()
    data object Reset : AcupointblankAction()
}
