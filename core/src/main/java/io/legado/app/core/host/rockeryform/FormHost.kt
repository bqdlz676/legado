package io.legado.app.core.host.rockeryform

import kotlin.math.floor
import kotlin.math.isFinite

/**
 * 园景形态测算门面。
 * 设计取向：先校验后测算，任一入参越界就带着错误码返回确定结果，不抛异常、不返回 null；
 * 测算函数全部纯函数，同一份输入两次调用结果一致，便于单测做幂等断言。
 */
class FormHost {

    /**
     * 校验入参合法性，按 石数 → 水面 → 廊长 的顺序返回首个错误码；全部通过返回 OK。
     * 为什么按这个顺序：石数是整数口径最硬，先排掉结构错误；水面与廊长是浮点，再排 NaN、Inf 与负值。
     */
    fun validate(input: FormInput): Int {
        if (input.stones < 0) {
            return FormCode.BAD_STONES
        }
        if (!input.water.isFinite() || input.water < 0.0) {
            return FormCode.BAD_WATER
        }
        if (!input.corridorLength.isFinite() || input.corridorLength < 0.0) {
            return FormCode.BAD_CORRIDOR
        }
        return FormCode.OK
    }

    /** 主入口：测算一份园景形态。越界时三个结果字段回落到 0，错误码与中文缘由写进结果。 */
    fun evaluate(input: FormInput): FormResult {
        val code = validate(input)
        if (code != FormCode.OK) {
            return FormResult(0.0, 0.0, 0L, code, messageOf(code))
        }
        val density = densityRatio(input.stones, input.water, input.corridorLength)
        val facets = visibleFacets(input.stones, input.water, input.corridorLength)
        val capacity = stayCapacity(input.stones, input.water, input.corridorLength)
        return FormResult(density, facets, capacity, FormCode.OK, "ok")
    }

    /** 重载入口：调用方不想拼 FormInput 时直接传三个原始量。 */
    fun evaluate(stones: Int, water: Double, corridorLength: Double): FormResult {
        return evaluate(FormInput(stones, water, corridorLength))
    }

    /** 批量测算：逐条独立校验，非法条目带错误码进结果列表，整体不抛异常。 */
    fun evaluateAll(inputs: List<FormInput>): List<FormResult> {
        return inputs.map { evaluate(it) }
    }

    /**
     * 疏密比：石数除以疏朗单位（水面加廊长），分母保底 DENSITY_DENOM_FLOOR。
     * 适用条件：水面、廊长均为非负有限值（validate 已保证）。
     * 为什么加保底：空园（水与廊都为 0）时若直接除会得到除零或无穷，加保底后密度等于石数，语义仍是“石多则密”。
     */
    internal fun densityRatio(stones: Int, water: Double, corridorLength: Double): Double {
        val denom = water + corridorLength + FormConstants.DENSITY_DENOM_FLOOR
        return stones.toDouble() / denom
    }

    /**
     * 可见界面：每石 FACETS_PER_STONE 个界面，按水面占疏朗总量的比例反射加成，再按廊长逐米遮挡折减。
     * 适用条件：入参已通过校验；结果截到 FACETS_FLOOR 以上，避免廊过长时出现负界面。
     * 为什么用水面占比加成而不是直接乘水面：水面绝对量随口径浮动，占比口径在不同园子之间才可比较。
     */
    internal fun visibleFacets(stones: Int, water: Double, corridorLength: Double): Double {
        val space = water + corridorLength + FormConstants.DENSITY_DENOM_FLOOR
        val waterShare = if (space > 0.0) water / space else 0.0
        val base = stones * FormConstants.FACETS_PER_STONE
        val reflected = base * (1.0 + FormConstants.WATER_REFLECT * waterShare)
        val shrouded = corridorLength * FormConstants.CORRIDOR_SHROUD_PER_M
        val raw = reflected - shrouded
        return if (raw < FormConstants.FACETS_FLOOR) FormConstants.FACETS_FLOOR else raw
    }

    /**
     * 停留容量：石间、水际、廊下三类驻足点分别按各自人均系数累加，再向下取整。
     * 适用条件：入参已通过校验；向下取整是因为容量只能按整人计，小数部分不足一人不得计入。
     * 为什么分三类系数：三类驻足点的人均占地不同，混在一个系数里会高估廊下、低估水际容量。
     */
    internal fun stayCapacity(stones: Int, water: Double, corridorLength: Double): Long {
        val breakdown = capacityBreakdown(stones, water, corridorLength)
        return breakdown.total
    }

    /** 容量分解：返回三类驻足点的原始贡献与取整合计，供界面与对账使用。 */
    fun capacityBreakdown(stones: Int, water: Double, corridorLength: Double): CapacityBreakdown {
        val byStone = stones * FormConstants.PER_STONE_STAY
        val byWater = water * FormConstants.PER_WATER_STAY
        val byCorridor = corridorLength * FormConstants.PER_CORRIDOR_STAY
        return CapacityBreakdown(byStone, byWater, byCorridor, floor(byStone + byWater + byCorridor).toLong())
    }

    /**
     * 疏密比落档：按 DensityBand 阈值判定。
     * 等值归属写死：达到拥塞下界归拥塞，达到适中下界但未到拥塞归适中，其余疏朗；无效结果返回 null。
     */
    fun bandOf(result: FormResult): DensityBand? {
        if (!result.isValid) {
            return null
        }
        return bandOfDensity(result.densityRatio)
    }

    /** 内部落档：纯密度比到档位的映射，阈值与枚举一致。 */
    internal fun bandOfDensity(density: Double): DensityBand {
        return when {
            density >= FormConstants.CROWD_LOWER -> DensityBand.CROWDED
            density >= FormConstants.BALANCED_LOWER -> DensityBand.BALANCED
            else -> DensityBand.OPEN
        }
    }

    /** 档位快照：无效结果给 null 档位与缘由；有效结果带落档区间文案。 */
    fun snapshot(input: FormInput): FormBandSnapshot {
        val result = evaluate(input)
        if (!result.isValid) {
            return FormBandSnapshot(null, 0.0, result.message)
        }
        val band = bandOfDensity(result.densityRatio)
        return FormBandSnapshot(band, result.densityRatio, "密度比 ${result.densityRatio} 落 ${band.rangeText}")
    }

    /**
     * 两景对比：差值以 a 减 b；denserId 记密度更高一景的标识，持平记 "tie"。
     * 适用条件：两景均有效；任一无效时差值回落 0，不抛异常。
     */
    fun compare(a: FormInput, b: FormInput, idA: String, idB: String): FormCompare {
        val ra = evaluate(a)
        val rb = evaluate(b)
        if (!ra.isValid || !rb.isValid) {
            return FormCompare(0.0, 0.0, 0L, "invalid")
        }
        val densityDelta = ra.densityRatio - rb.densityRatio
        val facetsDelta = ra.visibleFacets - rb.visibleFacets
        val capacityDelta = ra.stayCapacity - rb.stayCapacity
        val denser = when {
            densityDelta > 0.0 -> idA
            densityDelta < 0.0 -> idB
            else -> "tie"
        }
        return FormCompare(densityDelta, facetsDelta, capacityDelta, denser)
    }

    /**
     * 一句话形态描述：按疏密档位与停留容量拼中文口径，供界面列表直接展示。
     * 适用条件：结果无效时直接回错误缘由，不拼档位文案。
     */
    fun describe(input: FormInput): String {
        val result = evaluate(input)
        if (!result.isValid) {
            return result.message
        }
        val band = bandOfDensity(result.densityRatio)
        return band.label + "｜密度比 " + result.densityRatio + "｜容量 " + result.stayCapacity + " 人"
    }

    /** 错误码到中文缘由的映射，集中一处避免散落文案口径不一致。 */
    internal fun messageOf(code: Int): String {
        return when (code) {
            FormCode.BAD_STONES -> "叠石数不能为负"
            FormCode.BAD_WATER -> "水面必须是非负有限值"
            FormCode.BAD_CORRIDOR -> "廊长必须是非负有限值"
            else -> "未知错误"
        }
    }
}
