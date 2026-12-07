package io.legado.app.core.host.springwblank

import kotlin.math.isFinite

/**
 * 六种退化输入类型加正常类型。
 *
 * 顺序即 Host 的判定优先级：空序列最先判，全 NaN 其次，再到单点、恒水位，
 * 最后才是极旱、极汛与正常。枚举顺序与判定顺序保持一致，便于核对。
 */
enum class BlankKind(val cn: String, val code: Int) {
    EMPTY("空序列", 1),
    SINGLETON("单点", 2),
    CONSTANT("恒水位", 3),
    ALL_NAN("全缺测", 4),
    EXTREME_DROUGHT("极旱", 5),
    EXTREME_FLOOD("极汛", 6),
    NORMAL("正常", 0)
}

/**
 * 诊断级别：正常可直接进入分析；观察表示有瑕疵但可继续；
 * 退化表示必须走保守兜底。级别与 kind 对应，由 Host 统一映射。
 */
enum class DiagnosticLevel {
    NORMAL,
    WATCH,
    DEGRADED
}

/**
 * 极值判定阈值：旱线下界与汛线上界。
 *
 * 两道阈值必须有限且旱线低于汛线，否则极值判定整体关闭，避免倒置阈值
 * 把正常序列误判成极旱或极汛。
 */
data class BlankThresholds(
    val droughtFloor: Double,
    val floodCeiling: Double
) {
    fun isValid(): Boolean {
        return droughtFloor.isFinite() && floodCeiling.isFinite() && droughtFloor < floodCeiling
    }

    /** 阈值跨度；非法时返回 0，调用方不得拿它做归一分母 */
    fun span(): Double {
        return if (isValid()) floodCeiling - droughtFloor else 0.0
    }

    companion object {
        /** 缺省阈值（米）：旱线 1.0，汛线 10.0 */
        val DEFAULT = BlankThresholds(1.0, 10.0)
    }
}

/**
 * 退化输入兜底报告。
 *
 * 设计约定：六种退化输入与正常输入都返回结构完整的对象，所有数值字段有
 * 确定兜底值，不出现 null、不抛异常。safeMode=true 表示该序列处于退化态，
 * 下游应走保守展示（不画周期、不做分级外推）。reasons 逐条记录判定依据，
 * 便于日志回溯为什么落到这个类型。
 */
data class BlankReport(
    val kind: BlankKind,
    val level: DiagnosticLevel,
    val sampleCount: Int,
    val finiteCount: Int,
    val nanCount: Int,
    val minLevel: Double,
    val maxLevel: Double,
    val meanLevel: Double,
    val rangeM: Double,
    val normalized: Double,
    val safeMode: Boolean,
    val thresholdsValid: Boolean,
    val messageCode: Int,
    val note: String,
    val reasons: List<String>
) {
    companion object {
        /** 极旱判定线（米）：有限水位最大值不超过该值视为极旱 */
        const val DEFAULT_DROUGHT_FLOOR = 1.0

        /** 极汛判定线（米）：有限水位最小值不低于该值视为极汛 */
        const val DEFAULT_FLOOD_CEILING = 10.0
    }
}
