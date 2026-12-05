package io.legado.app.core.a2.unit2

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.isFinite

/**
 * 单位换算内核（核心件）。
 *
 * 口径：先折到量纲基准单位（米 / 克 / 升），再折到目标单位；同量纲方可互算；
 * 年代未明且涉及古制，系数按通行教材推定记 ASSUMED；负量纲与越界结果钳制收口；
 * 未收录单位、量纲互算、非有限输入判 INVALID。纯计算，无 IO 无线程。
 */
object UnitConverter2 {

    /**
     * 通用换算入口。
     *
     * @param value 待换算数值
     * @param from 源单位规范名或别名
     * @param to 目标单位规范名或别名
     * @param era 年代口径；默认未注明
     * @param precision 修约档位
     * @return 换算回执
     */
    fun convert(
        value: Double,
        from: String,
        to: String,
        era: Era2 = Era2.UNKNOWN,
        precision: Precision2 = Precision2.NORMAL,
    ): ConvResult2 {
        if (value.isNaN() || !value.isFinite()) {
            return ConvResult2(0.0, UnitKind2.LENGTH, from, to, UnitMark2.INVALID, null, "输入数值非有限数")
        }
        val fromDef = UnitTable2.lookup(from)
            ?: return ConvResult2(0.0, UnitKind2.LENGTH, from, to, UnitMark2.INVALID, null, "源单位「$from」未收录")
        val toDef = UnitTable2.lookup(to)
            ?: return ConvResult2(0.0, fromDef.kind, from, to, UnitMark2.INVALID, null, "目标单位「$to」未收录")
        if (fromDef.kind != toDef.kind) {
            return ConvResult2(0.0, fromDef.kind, from, to, UnitMark2.INVALID, null, "长度 / 重量 / 容量两类量纲不可互算")
        }
        if (value < 0.0) {
            return ConvResult2(0.0, fromDef.kind, from, to, UnitMark2.CLAMPED, null, "换算量纲为负，钳到 0")
        }

        val base = value * fromDef.factorToBase
        var result = base / toDef.factorToBase
        if (!result.isFinite()) {
            result = if (result < 0) -Double.MAX_VALUE else Double.MAX_VALUE
            return ConvResult2(result, fromDef.kind, from, to, UnitMark2.CLAMPED, null, "换算结果越界，钳到有限取值边界")
        }
        result = roundHalfUp(result, precision.decimals)

        val involvesAncient = fromDef.era == Era2.ANCIENT || toDef.era == Era2.ANCIENT
        val mixedEra = fromDef.era != toDef.era
        val mark: UnitMark2
        var assumedEra: Era2? = null
        when {
            era == Era2.UNKNOWN && involvesAncient -> {
                mark = UnitMark2.ASSUMED
                assumedEra = Era2.ANCIENT
            }
            mixedEra -> {
                mark = UnitMark2.ASSUMED
                assumedEra = era
            }
            else -> mark = UnitMark2.PLAIN
        }
        val note = when (mark) {
            UnitMark2.PLAIN -> "同制现代单位正常换算"
            UnitMark2.ASSUMED -> "年代未明或古今混算，系数按通行教材口径推定"
            UnitMark2.CLAMPED -> "越界或负量纲已钳制收口"
            UnitMark2.INVALID -> "换算失败"
        }
        return ConvResult2(result, fromDef.kind, from, to, mark, assumedEra, note)
    }

    /** 按档位小数位四舍五入（HALF_UP），避免浮点尾差串入回执。 */
    private fun roundHalfUp(value: Double, decimals: Int): Double =
        BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP).toDouble()
}
