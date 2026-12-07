package io.legado.app.core.host.clepsydraform

import kotlin.math.PI
import kotlin.math.sqrt

/**
 * 漏刻形制统计：只对一次形制结果做派生注记，不回算物理量、不改写输入。
 * 所有比值在分母为 0 时记 0，禁止除零；错误结果也产出确定报表。
 */

/** 泄空时长分档：用于器物注记里的快慢归类，阈值为抽象秒。 */
enum class DrainBand {
    /** 快速泄空：时长在 SHORT 阈值以内。 */
    SHORT,

    /** 中速泄空：长短两阈值之间。 */
    MEDIUM,

    /** 慢速泄空：超过 LONG 阈值。 */
    LONG,

    /** 不成立：错误结果或时长为 0。 */
    UNKNOWN
}

/** 形制派生报表：比值、分档、每刻水量与诊断条目全部入档。 */
data class FormStatReport(
    /** 孔口面积占壶身截面的比例，0..1；截面为 0 时记 0。 */
    val orificeFraction: Double,

    /** 每一道刻度对应的储水量，体积除以级数；级数非法时记 0。 */
    val volumePerGraduation: Double,

    /** 泄空时长分档结论。 */
    val band: DrainBand,

    /** 单位储水量的泄流强度：流量/体积，量纲为每抽象秒，用于横比不同壶型。 */
    val relativeIntensity: Double,

    /** 孔占比是否偏大：超过工艺上限给注记，不阻断结论。 */
    val orificeOversized: Boolean,

    /** 刻度是否过密：级数超过密级上限给注记。 */
    val divisionsDense: Boolean,

    /** 壶身内半径，由截面面积反推；截面为 0 时记 0。 */
    val vesselRadius: Double,

    /** 孔口与壶身的直径比：由面积比开方得到，用于工艺余量判断。 */
    val diameterRatio: Double,

    /** 每秒水位下降高度：流量除以壶身截面，量纲为长度每抽象秒。 */
    val heightDropPerSecond: Double,

    /** 工艺余量：1 减直径比；比值越大壶身调流余量越足。 */
    val craftMargin: Double,

    /** 诊断注记逐条列出，说明触发原因与适用条件。 */
    val diagnostics: List<String>
)

/** 统计阈值集中登记：分档与告警边界只在此处调整。 */
object FormStatBoundary {
    /** 短泄空时长上限（抽象秒）。 */
    const val SHORT_DRAIN: Double = 3600.0

    /** 长泄空时长下限（抽象秒）；介于两者之间为中速。 */
    const val LONG_DRAIN: Double = 28800.0

    /** 孔占比工艺告警上限：孔口过大则壶身调流能力弱。 */
    const val ORIFICE_FRACTION_LIMIT: Double = 0.25

    /** 刻度过密告警上限：超过此级数，单格间距低于实用读数分辨力。 */
    const val DENSE_DIVISIONS: Int = 512
}

class FormStats {

    /**
     * 生成派生报表。
     * 适用条件：result 来自 FormHost.evaluate；本函数不重新校验输入几何量。
     */
    fun report(result: FormResult): FormStatReport {
        // 错误结果直接出 UNKNOWN 报表，比值一律零值，诊断指向原始错误码。
        if (result.code != FormCode.OK) {
            return FormStatReport(
                orificeFraction = 0.0,
                volumePerGraduation = 0.0,
                band = DrainBand.UNKNOWN,
                relativeIntensity = 0.0,
                orificeOversized = false,
                divisionsDense = false,
                vesselRadius = 0.0,
                diameterRatio = 0.0,
                heightDropPerSecond = 0.0,
                craftMargin = 0.0,
                diagnostics = listOf("原始形制未通过校验：" + result.code.name)
            )
        }

        // 孔占比：孔面积/壶身截面；壶身截面为 0 时回退 0，避免除零。
        val fraction = safeRatio(result.orificeArea, result.vesselArea)

        // 每刻水量：总体积/级数；级数为 0 时回退 0。
        val perGrad = if (result.divisionCount > 0) {
            result.vesselVolume / result.divisionCount
        } else {
            0.0
        }

        // 泄流强度：流量/体积；体积为 0 时记 0，量纲归一后便于跨壶比较。
        val intensity = safeRatio(result.flowRate, result.vesselVolume)

        val band = classifyBand(result.fullDrainSeconds)
        val oversized = fraction > FormStatBoundary.ORIFICE_FRACTION_LIMIT
        val dense = result.divisionCount > FormStatBoundary.DENSE_DIVISIONS

        // 直径比由面积比开方得到：相似圆截面面积比等于直径平方比，故开方还原直径比。
        val diameterRatio = sqrt(safeRatio(result.orificeArea, result.vesselArea))
        // 半径由截面面积反推：面积 = πr²，截面为 0 时 safeRatio 已回退 0。
        val vesselRadius = sqrt(safeRatio(result.vesselArea, PI))
        // 水位下降速率：流量除以壶身截面，恒截面壶身上即每秒水位高度变化。
        val dropPerSecond = safeRatio(result.flowRate, result.vesselArea)
        val craftMargin = 1.0 - diameterRatio

        // 诊断条目按触发顺序追加；每条写清判据与含义，便于注记回溯。
        val diagnostics = ArrayList<String>()
        if (oversized) {
            diagnostics.add("孔口占比 $fraction 超过工艺上限 ${FormStatBoundary.ORIFICE_FRACTION_LIMIT}，调流余量偏小")
        }
        if (dense) {
            diagnostics.add("刻度级数 ${result.divisionCount} 超过密级上限 ${FormStatBoundary.DENSE_DIVISIONS}，单格可能低于读数分辨力")
        }
        if (band == DrainBand.LONG) {
            diagnostics.add("泄空偏慢：长水位下末段流量衰减更明显，注记时应给出恒压近似的偏差提示")
        }
        if (diagnostics.isEmpty()) {
            diagnostics.add("形制比例在常用工艺区间内，未触发告警")
        }

        return FormStatReport(
            orificeFraction = fraction,
            volumePerGraduation = perGrad,
            band = band,
            relativeIntensity = intensity,
            orificeOversized = oversized,
            divisionsDense = dense,
            vesselRadius = vesselRadius,
            diameterRatio = diameterRatio,
            heightDropPerSecond = dropPerSecond,
            craftMargin = craftMargin,
            diagnostics = diagnostics
        )
    }

    /** 批量汇总：把多份报表的告警条目合并，供器物清单注记使用。 */
    fun collectDiagnostics(reports: List<FormStatReport>): List<String> {
        val merged = ArrayList<String>()
        for (r in reports) {
            merged.addAll(r.diagnostics)
        }
        return merged
    }

    /** 泄空时长分档：非有限或非正记 UNKNOWN；阈值比较不含等号边界歧义。 */
    private fun classifyBand(seconds: Double): DrainBand = when {
        !seconds.isFinite() || seconds <= 0.0 -> DrainBand.UNKNOWN
        seconds <= FormStatBoundary.SHORT_DRAIN -> DrainBand.SHORT
        seconds < FormStatBoundary.LONG_DRAIN -> DrainBand.MEDIUM
        else -> DrainBand.LONG
    }

    /** 安全比值：分母不大于 0 或分子非有限时记 0，保证报表字段不出现 NaN。 */
    private fun safeRatio(numerator: Double, denominator: Double): Double = when {
        !numerator.isFinite() -> 0.0
        !denominator.isFinite() || denominator <= 0.0 -> 0.0
        else -> numerator / denominator
    }
}
