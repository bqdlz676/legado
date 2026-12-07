package io.legado.app.core.host.springwblank

import kotlin.math.isFinite
import kotlin.math.isNaN

/**
 * 退化输入兜底 Host。
 *
 * 职责：识别空序列、单点、恒水位、全 NaN、极旱、极汛六种输入，
 * 每种都返回字段完整的确定对象；不允许 null，不允许崩溃。
 * 判定顺序在枚举里写死，先判结构性退化（空、缺测、单点、常量），
 * 再判水文极值，避免极值规则覆盖结构规则。
 */
object BlankHost {

    /** 恒水位容差：极差小于该值视为常量，吸收浮点抖动 */
    private const val EPS = 1e-9

    /**
     * 主入口：对一段水位序列做退化判定。
     *
     * @param levels 水位序列（米），允许 NaN 表示缺测
     * @param droughtFloor 极旱上限，默认 1.0 米
     * @param floodCeiling 极汛下限，默认 10.0 米
     */
    fun classify(
        levels: List<Double>,
        droughtFloor: Double = BlankReport.DEFAULT_DROUGHT_FLOOR,
        floodCeiling: Double = BlankReport.DEFAULT_FLOOD_CEILING
    ): BlankReport {
        val thresholds = BlankThresholds(droughtFloor, floodCeiling)

        if (levels.isEmpty()) {
            return BlankReport(
                kind = BlankKind.EMPTY,
                level = DiagnosticLevel.DEGRADED,
                sampleCount = 0,
                finiteCount = 0,
                nanCount = 0,
                minLevel = 0.0,
                maxLevel = 0.0,
                meanLevel = 0.0,
                rangeM = 0.0,
                normalized = 0.0,
                safeMode = true,
                thresholdsValid = thresholds.isValid(),
                messageCode = BlankKind.EMPTY.code,
                note = "序列为空，按空态兜底展示",
                reasons = listOf("样本数为零")
            )
        }

        val finite = levels.filter { it.isFinite() && !it.isNaN() }
        val nanCount = levels.size - finite.size

        if (finite.isEmpty()) {
            return BlankReport(
                kind = BlankKind.ALL_NAN,
                level = DiagnosticLevel.DEGRADED,
                sampleCount = levels.size,
                finiteCount = 0,
                nanCount = nanCount,
                minLevel = 0.0,
                maxLevel = 0.0,
                meanLevel = 0.0,
                rangeM = 0.0,
                normalized = 0.0,
                safeMode = true,
                thresholdsValid = thresholds.isValid(),
                messageCode = BlankKind.ALL_NAN.code,
                note = "水位全部缺测，按全 NaN 兜底",
                reasons = listOf("全部样本为缺测值", "有效样本数为零")
            )
        }

        val min = finite.min()
        val max = finite.max()
        val mean = finite.sum() / finite.size
        val range = max - min

        val kind = when {
            finite.size == 1 -> BlankKind.SINGLETON
            range <= EPS -> BlankKind.CONSTANT
            thresholds.isValid() && max <= thresholds.droughtFloor -> BlankKind.EXTREME_DROUGHT
            thresholds.isValid() && min >= thresholds.floodCeiling -> BlankKind.EXTREME_FLOOD
            else -> BlankKind.NORMAL
        }

        val normalized = if (thresholds.isValid()) {
            ((mean - thresholds.droughtFloor) / thresholds.span()).coerceIn(0.0, 1.0)
        } else {
            0.0
        }

        val reasons = buildReasons(levels.size, finite.size, nanCount, range, thresholds, kind)
        val level = levelFor(kind)

        return BlankReport(
            kind = kind,
            level = level,
            sampleCount = levels.size,
            finiteCount = finite.size,
            nanCount = nanCount,
            minLevel = min,
            maxLevel = max,
            meanLevel = mean,
            rangeM = range,
            normalized = normalized,
            safeMode = kind != BlankKind.NORMAL,
            thresholdsValid = thresholds.isValid(),
            messageCode = kind.code,
            note = noteFor(kind),
            reasons = reasons
        )
    }

    /** 级别映射：单点、恒水位数值可用但形态不足，列为观察；其余退化态为降级 */
    private fun levelFor(kind: BlankKind): DiagnosticLevel {
        return when (kind) {
            BlankKind.NORMAL -> DiagnosticLevel.NORMAL
            BlankKind.SINGLETON, BlankKind.CONSTANT -> DiagnosticLevel.WATCH
            else -> DiagnosticLevel.DEGRADED
        }
    }

    /** 汇总判定依据：样本规模、缺测、极差、阈值状态与命中规则，逐条入档 */
    private fun buildReasons(
        total: Int,
        finite: Int,
        nanCount: Int,
        range: Double,
        thresholds: BlankThresholds,
        kind: BlankKind
    ): List<String> {
        val reasons = ArrayList<String>()
        reasons.add("样本总数 $total")
        reasons.add("有效样本 $finite")
        reasons.add("缺测样本 $nanCount")
        reasons.add("水位极差 $range 米")
        reasons.add(if (thresholds.isValid()) "极值阈值有效" else "极值阈值非法，已关闭极值判定")
        reasons.add("命中类型 ${kind.cn}")
        return reasons
    }

    /** 各退化类型的固定提示语，文案与类型一一对应，便于界面统一取用 */
    private fun noteFor(kind: BlankKind): String {
        return when (kind) {
            BlankKind.EMPTY -> "序列为空，按空态兜底展示"
            BlankKind.SINGLETON -> "仅一个有效样本，不估计周期与振幅"
            BlankKind.CONSTANT -> "水位恒定，无波动形态可分析"
            BlankKind.ALL_NAN -> "水位全部缺测，按全 NaN 兜底"
            BlankKind.EXTREME_DROUGHT -> "水位处于极旱区间，按枯水保守展示"
            BlankKind.EXTREME_FLOOD -> "水位处于极汛区间，按汛情保守展示"
            BlankKind.NORMAL -> "序列正常，可进入常规形态分析"
        }
    }
}
