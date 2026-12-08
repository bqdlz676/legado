package io.legado.app.core.host.bamboojarblank

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot

/**
 * 六种兜底宿主：把脏输入逐一映射到确定的 BlankResult。
 *
 * 判定优先级写死：空器形 → 全 NaN → 负高 → 零底径 → 极巨 → 极微。
 * 理由：缺字段是数据层问题，最先暴露；NaN 是数值层问题次之；
 * 负值、零值、越界再按几何失真程度依次排，避免一条脏数据命中多个故障无法分流。
 * 硬约束：任何分支都返回非 null 确定对象，计算路径上不抛异常、不除零。
 */
object BlankHost {

    /** 篾距修复默认值，厘米；兜底态给一个常用间距，便于上层继续排版。 */
    const val DEFAULT_SPACING = 0.5

    /** 主入口：可传入 null 输入，空输入按空器形兜底。 */
    fun resolve(input: BlankInput?): BlankResult {
        if (input == null) {
            return fallback(
                fault = BlankFault.EMPTY_FORM,
                note = "输入对象为空，按空器形兜底，全部参数修复为零"
            )
        }

        val present = listOfNotNull(
            input.topDiameter,
            input.bottomDiameter,
            input.height,
            input.stripSpacing
        )

        // 第一道：四个字段全缺，判空器形。
        if (present.isEmpty()) {
            return fallback(
                fault = BlankFault.EMPTY_FORM,
                note = "四个形制参数全缺，按空器形兜底"
            )
        }

        // 第二道：字段都在，但现存值全是 NaN，判全 NaN。
        if (present.all { it.isNaN() }) {
            return fallback(
                fault = BlankFault.ALL_NAN,
                note = "现存参数全部为 NaN，修复为零并转人工复核"
            )
        }

        val fault = faultOf(input)
        val repaired = repair(input)

        if (fault == BlankFault.NONE) {
            val area = safeLateralArea(repaired)
            return BlankResult(
                fault = fault,
                repairedTop = repaired.repairedTop,
                repairedBottom = repaired.repairedBottom,
                repairedHeight = repaired.repairedHeight,
                repairedSpacing = repaired.repairedSpacing,
                safeArea = area,
                note = "参数在工程区间内，几何量已按圆台估算",
                severity = BlankSeverity.NONE
            )
        }

        return BlankResult(
            fault = fault,
            repairedTop = repaired.repairedTop,
            repairedBottom = repaired.repairedBottom,
            repairedHeight = repaired.repairedHeight,
            repairedSpacing = repaired.repairedSpacing,
            safeArea = 0.0,
            note = "${fault.label}：${reasonOf(fault)}，几何量记零不算危险值",
            severity = severityOf(fault)
        )
    }

    /**
     * 严重度映射：越界为轻度，几何退化为中度，数据不可用为重度。
     * 理由：轻度改尺寸即可复用，中度要重新成形，重度必须回数据源补录。
     */
    private fun severityOf(fault: BlankFault): BlankSeverity = when (fault) {
        BlankFault.NONE -> BlankSeverity.NONE
        BlankFault.OVERSIZE, BlankFault.UNDERSIZE -> BlankSeverity.LIGHT
        BlankFault.ZERO_BOTTOM, BlankFault.NEG_HEIGHT -> BlankSeverity.MEDIUM
        BlankFault.EMPTY_FORM, BlankFault.ALL_NAN -> BlankSeverity.SEVERE
    }

    /** 故障严重度对外取用入口：供统计层与测试按故障类型反查级别。 */
    fun severityOfFault(fault: BlankFault): BlankSeverity = severityOf(fault)

    /** 故障分流：按优先级逐条比对，命中即返回。 */
    private fun faultOf(input: BlankInput): BlankFault {
        val h = input.height
        if (h != null && h.isFinite() && h < 0.0) return BlankFault.NEG_HEIGHT

        val b = input.bottomDiameter
        if (b != null && b == 0.0) return BlankFault.ZERO_BOTTOM

        if (oversize(input)) return BlankFault.OVERSIZE

        if (undersize(input)) return BlankFault.UNDERSIZE

        return BlankFault.NONE
    }

    /** 极巨判断：直径/高超上限，或篾距超上限；非有限值不在此判，已在前面拦下。 */
    private fun oversize(input: BlankInput): Boolean {
        val dims = listOfNotNull(input.topDiameter, input.bottomDiameter, input.height)
        val dimTooBig = dims.any { it.isFinite() && it > BlankBounds.MAX_DIM }
        val spacingTooBig = input.stripSpacing?.let {
            it.isFinite() && it > BlankBounds.MAX_SPACING
        } ?: false
        return dimTooBig || spacingTooBig
    }

    /** 极微判断：现存正值低于下限；零值已由零底径分支优先处理。 */
    private fun undersize(input: BlankInput): Boolean {
        val dims = listOfNotNull(input.topDiameter, input.bottomDiameter, input.height)
        val dimTooSmall = dims.any { it.isFinite() && it > 0.0 && it < BlankBounds.MIN_DIM }
        val spacingTooSmall = input.stripSpacing?.let {
            it.isFinite() && it > 0.0 && it < BlankBounds.MIN_SPACING
        } ?: false
        return dimTooSmall || spacingTooSmall
    }

    /**
     * 修复规则：null 补零，NaN 补零，负值取绝对值，篾距缺省补常用间距。
     * 修复只用于落盘追溯，不代表修复后参数即可直接成形。
     */
    private fun repair(input: BlankInput): Quad {
        val top = repairDim(input.topDiameter)
        val bottom = repairDim(input.bottomDiameter)
        val height = repairDim(input.height)
        val spacing = input.stripSpacing?.let {
            // 与 repairDim 同口径：非有限值（NaN/无穷）补零，避免无穷经 abs 原样留进修复值。
            if (it.isNaN() || it.isInfinite()) 0.0 else abs(it)
        } ?: DEFAULT_SPACING
        return Quad(top, bottom, height, spacing)
    }

    /** 直径/高修复：非有限值补零，负值取绝对值。 */
    private fun repairDim(v: Double?): Double {
        if (v == null) return 0.0
        if (v.isNaN() || v.isInfinite()) return 0.0
        return abs(v)
    }

    /** 兜底结果工厂：全部数值落零，篾距给默认值，保证对象字段确定。 */
    private fun fallback(fault: BlankFault, note: String): BlankResult = BlankResult(
        fault = fault,
        repairedTop = 0.0,
        repairedBottom = 0.0,
        repairedHeight = 0.0,
        repairedSpacing = DEFAULT_SPACING,
        safeArea = 0.0,
        note = note,
        severity = severityOf(fault)
    )

    /** 正常态下的安全侧面积：圆台侧面积，分母与开方均有正值护住。 */
    private fun safeLateralArea(q: Quad): Double {
        if (q.repairedHeight <= 0.0) return 0.0
        val topRadius = q.repairedTop / 2.0
        val bottomRadius = q.repairedBottom / 2.0
        val slant = hypot(q.repairedHeight, topRadius - bottomRadius)
        return PI * (topRadius + bottomRadius) * slant
    }

    /** 各故障类型的处置理由，随注记带出。 */
    private fun reasonOf(fault: BlankFault): String = when (fault) {
        BlankFault.NONE -> "形制成立"
        BlankFault.EMPTY_FORM -> "参数全缺"
        BlankFault.ZERO_BOTTOM -> "底径为零，无圈足"
        BlankFault.NEG_HEIGHT -> "高度方向为负"
        BlankFault.ALL_NAN -> "数值不可信"
        BlankFault.OVERSIZE -> "超出工程上限"
        BlankFault.UNDERSIZE -> "低于工程下限"
    }

    /** 修复值四元组，避免返回值挤在长参数表里。 */
    private data class Quad(
        val repairedTop: Double,
        val repairedBottom: Double,
        val repairedHeight: Double,
        val repairedSpacing: Double
    )
}
