package io.legado.app.core.host.inkstickform

import kotlin.math.floor

/**
 * 墨锭形制核算 Host：由长、宽、厚推算体积、底面积、锭重、烟料用量、出墨量与可磨次数。
 *
 * 设计口径：
 * - 所有非法入参以 [FormResult.Fail] 返回错误码，不抛异常、不返回 null；
 * - 所有除法与比例折算先校验分母非零，杜绝除零产生 Inf/NaN 回灌结果；
 * - 本类只做纯函数推算，不依赖平台组件，结果可逐笔复算。
 */
class InkstickFormHost {

    /**
     * 核算入口：接收模型对象，返回封装结果。
     * 适用条件：模型字段可能为任意 Double，包括 NaN、无穷大、零、负值；
     * 本函数按 有限性 → 区间 → 几何折算 的顺序逐层把关。
     */
    fun calculate(model: InkstickFormModel): FormResult {
        if (!model.isFinite()) {
            return FormResult.Fail(
                FormErrorCode.NOT_FINITE,
                "尺寸存在 NaN 或无穷大，无法折算形制"
            )
        }
        val belowSide = firstSideOutOfBounds(model, below = true)
        if (belowSide != null) {
            return FormResult.Fail(
                FormErrorCode.BELOW_MIN,
                "${belowSide.label}低于工艺下限 0.1 cm，按碎料兜底"
            )
        }
        val aboveSide = firstSideOutOfBounds(model, below = false)
        if (aboveSide != null) {
            return FormResult.Fail(
                FormErrorCode.ABOVE_MAX,
                "${aboveSide.label}超过工艺上限 30.0 cm，疑似录入串档"
            )
        }
        val volume = model.length * model.width * model.thickness
        if (!volume.isFinite() || volume <= 0.0) {
            return FormResult.Fail(FormErrorCode.NOT_FINITE, "体积折算异常，结果非正有限值")
        }
        return FormResult.Ok(derive(model, volume))
    }

    /**
     * 便捷入口：直接传三个尺寸，内部组装模型后走同一套校验。
     * 为什么保留数值重载：调用方多为工序表单直填，省去手动构造模型的样板。
     */
    fun calculate(length: Double, width: Double, thickness: Double): FormResult =
        calculate(InkstickFormModel(length, width, thickness))

    /**
     * 派生工艺数值：体积 → 底面积 → 锭重 → 烟料 → 出墨 → 可磨次数。
     * 仅在体积已通过校验后调用；各折算系数见 companion 注释。
     */
    private fun derive(model: InkstickFormModel, volumeCm3: Double): FormSuccess {
        val baseArea = model.length * model.width
        // 锭重 = 体积 × 表观密度；密度为正常量，体积入口已校验为正有限值
        val stickWeight = volumeCm3 * APPARENT_DENSITY_G_PER_CM3
        val sootMass = stickWeight * SOOT_RATIO
        val inkYield = stickWeight * YIELD_ML_PER_GRAM
        val rounds = grindRounds(stickWeight)
        return FormSuccess(
            volumeCm3 = volumeCm3,
            baseAreaCm2 = baseArea,
            stickWeightGram = stickWeight,
            sootMassGram = sootMass,
            inkYieldMl = inkYield,
            grindRounds = rounds
        )
    }

    /**
     * 定位第一边越界的尺寸。
     * @param below true 查低于下限的边，false 查超过上限的边
     * @return 命中的边；三边都合法时返回 null
     */
    private fun firstSideOutOfBounds(model: InkstickFormModel, below: Boolean): DimSide? {
        for (side in DimSide.values()) {
            val value = model.sideValue(side)
            val hit = if (below) value < InkstickFormModel.MIN_DIM else value > InkstickFormModel.MAX_DIM
            if (hit) {
                return side
            }
        }
        return null
    }

    /**
     * 一锭可磨次数：锭重除以每次研墨耗墨量，向下取整。
     * 为什么先判锭重：锭重为零（理论上入口已拦）时分母口径不成立，
     * 此处返回 0 兜底，保证可磨次数是非负整数。
     */
    private fun grindRounds(stickWeightGram: Double): Int {
        if (stickWeightGram <= 0.0) {
            return 0
        }
        val raw = stickWeightGram / PER_GRIND_GRAM
        return floor(raw).toInt().coerceAtLeast(0)
    }

    /**
     * 判定单笔形制是否合法，供上层过滤入列统计。
     * 为什么单独提供布尔判定：批处理需要先筛合法锭再汇总，
     * 重复走一次 [calculate] 即可，避免在 Host 内缓存中间状态。
     */
    fun isValid(model: InkstickFormModel): Boolean = calculate(model) is FormResult.Ok

    /**
     * 估算单锭重量（g），供台账先看重量再决定是否细算。
     * 适用条件：仅对已通过校验的体积调用；非法体积不走此口径。
     */
    fun estimateWeight(volumeCm3: Double): Double = volumeCm3 * APPARENT_DENSITY_G_PER_CM3

    /**
     * 边到细分错误码的映射：失败时按边给出码，便于台账分类统计是哪一边录错。
     * 为什么映射放在 Host：错误码语义与工艺口径绑定，不放进通用枚举。
     */
    fun sideErrorCode(side: DimSide): FormErrorCode = when (side) {
        DimSide.LENGTH -> FormErrorCode.INVALID_LENGTH
        DimSide.WIDTH -> FormErrorCode.INVALID_WIDTH
        DimSide.THICKNESS -> FormErrorCode.INVALID_THICKNESS
    }

    /**
     * 烟料松散体积（cm³）：烟料质量除以烟料松装密度，供备料框容积参考。
     * 分母为松装密度常量，先判非正；质量为零或密度异常时返回 0.0 兜底。
     */
    fun sootVolumeCm3(sootMassGram: Double): Double {
        if (sootMassGram <= 0.0 || SOOT_BULK_DENSITY <= 0.0) {
            return 0.0
        }
        return sootMassGram / SOOT_BULK_DENSITY
    }

    companion object {
        /**
         * 锭坯表观密度（g/cm³）：油烟锭偏密实、松烟锭偏轻，取区间中值 0.92。
         * 适用条件：仅作工序注记的估算口径；实测重量以秤量为准，本系数不替代秤重。
         */
        const val APPARENT_DENSITY_G_PER_CM3 = 0.92

        /**
         * 烟料在墨坯中的质量占比：取上品墨常见区间的下限 0.32，
         * 其余为胶料、朱砂、香料与填料。取下限是为了保守估算烟耗，不夸大烟料用量。
         */
        const val SOOT_RATIO = 0.32

        /**
         * 单位锭重出墨率（ml/g）：按中等研磨浓度、墨条缓慢损耗估算为 0.18 ml/g。
         * 适用条件：出墨量是注记参考值；研磨速度、加水多少都会改变实际墨汁容量。
         */
        const val YIELD_ML_PER_GRAM = 0.18

        /**
         * 每次研墨耗墨量（g/次）：按一次研墨书写约耗墨条 1.5 g 估算。
         * 可磨次数 = 锭重 / 此值；系数为注记口径，随用墨浓淡浮动。
         */
        const val PER_GRIND_GRAM = 1.5

        /**
         * 烟料松装密度（g/cm³）：烟炱颗粒疏松，取 0.45 估算松散体积。
         * 仅用于备料框容积参考；压制成锭后的密实度由表观密度另算。
         */
        const val SOOT_BULK_DENSITY = 0.45
    }
}
