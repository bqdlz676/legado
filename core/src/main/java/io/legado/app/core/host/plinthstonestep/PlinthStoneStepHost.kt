package io.legado.app.core.host.plinthstonestep

import kotlin.math.abs

/** 分阶结果密封类：Ok 携带阶位模型，Err 携带错误码与说明，两态均为确定对象。 */
sealed class StepResult {
    /** 落阶成功：携带阶位模型。 */
    data class Ok(val model: StepModel) : StepResult()

    /** 落阶失败：携带错误码与中文说明。 */
    data class Err(val code: StepErrorCode, val message: String) : StepResult()
}

/**
 * 间数分阶宿主：把开间数判定到五阶之一，并提供边界台账、相邻判定与标准拆分。
 * 边界归属写死在 when 分支：标准间数直落本阶；偶数间向下归并低阶；
 * 零与负数判非法，超过九间判越界。方法体内不抛异常。
 */
class PlinthStoneStepHost {

    /**
     * 落阶主入口。
     * @param bays 开间数，合法区间 1..9
     * @return 确定的 Ok 或 Err，永不为 null
     */
    fun classify(bays: Int): StepResult {
        // 非正间数：空牌坊或数据缺失，归 INVALID_BAYS，不进入阶位判定。
        if (bays < 1) {
            return StepResult.Err(
                StepErrorCode.INVALID_BAYS,
                "开间数 $bays 小于 1，无法落阶"
            )
        }

        // 超过九间：传统牌坊最高等级为九间，不再上探，归 OUT_OF_RANGE。
        if (bays > 9) {
            return StepResult.Err(
                StepErrorCode.OUT_OF_RANGE,
                "开间数 $bays 超过九间最高阶"
            )
        }

        // 阶边界写死：1、2 归一间阶；3、4 归三间阶；5、6 归五间阶；
        // 7、8 归七间阶；9 归九间阶。偶数间向下归并的取向在枚举注释中说明。
        val tier = when (bays) {
            1, 2 -> StepTier.ONE
            3, 4 -> StepTier.THREE
            5, 6 -> StepTier.FIVE
            7, 8 -> StepTier.SEVEN
            else -> StepTier.NINE
        }

        // 标准间数判定：与本阶标准间数相等即为标准，否则为偶数向下归并。
        val isStandard = bays == tier.standardBays
        val note = if (isStandard) {
            "标准间数 $bays，直落${tier.tierName}"
        } else {
            "非标准间数 $bays，向下归并至 ${tier.standardBays} 间阶"
        }

        return StepResult.Ok(
            StepModel(
                bays = bays,
                tier = tier,
                standardBays = tier.standardBays,
                isStandard = isStandard,
                lower = tier.lower,
                upper = tier.upper,
                note = note
            )
        )
    }

    /**
     * 批量落阶：逐条送入输入列表，返回与入参等长的结果列表；
     * 单条失败不影响其余条目，列表内每项都是确定对象。
     */
    fun classifyAll(inputs: List<StepInput>): List<StepResult> {
        return inputs.map { input -> classify(input.bays) }
    }

    /**
     * 边界台账导出：按阶序号升序返回五阶的归属区间快照，
     * 供上层做边界对照，避免在展示层重复硬编码区间。
     */
    fun boundaries(): List<StepBoundary> {
        return StepTier.values().map { tier ->
            StepBoundary(
                tier = tier,
                lower = tier.lower,
                upper = tier.upper,
                standardBays = tier.standardBays
            )
        }
    }

    /**
     * 相邻判定：两阶序号相差 1 视为相邻；同阶或隔阶都不算相邻。
     * 用于统计一批样本在阶位间的跃迁是否逐级发生。
     */
    fun adjacent(a: StepTier, b: StepTier): Boolean = abs(a.index - b.index) == 1

    /**
     * 标准 / 非标准拆分：把成功落阶结果分成两个列表，失败条目不进任一列表。
     * 返回 Pair 保持顺序：前者标准间数，后者归并间数。
     */
    fun splitStandard(results: List<StepResult>): Pair<List<StepModel>, List<StepModel>> {
        val standard = mutableListOf<StepModel>()
        val merged = mutableListOf<StepModel>()
        for (result in results) {
            if (result is StepResult.Ok) {
                if (result.model.isStandard) {
                    standard.add(result.model)
                } else {
                    merged.add(result.model)
                }
            }
        }
        return standard to merged
    }

    /**
     * 查表返回阶位：与 classify 同一套归属分支；越界输入返回 null，
     * 供上层在不落 Err 的前提下做存在性判断。
     */
    fun tierOf(bays: Int): StepTier? = when (bays) {
        1, 2 -> StepTier.ONE
        3, 4 -> StepTier.THREE
        5, 6 -> StepTier.FIVE
        7, 8 -> StepTier.SEVEN
        9 -> StepTier.NINE
        else -> null
    }

    /** 上一阶：按序号 +1 查找；顶阶无上一阶，返回 null。 */
    fun upperTier(tier: StepTier): StepTier? =
        StepTier.values().firstOrNull { it.index == tier.index + 1 }

    /** 下一阶：按序号 -1 查找；底阶无下一阶，返回 null。 */
    fun lowerTier(tier: StepTier): StepTier? =
        StepTier.values().firstOrNull { it.index == tier.index - 1 }

    /** 阶位描述文案：阶名加归属区间，与模型 note 口径保持一致。 */
    fun describe(tier: StepTier): String = "${tier.tierName}（${tier.rangeText()} 间）"

    /**
     * 归并说明生成器：标准间数写直落，偶数间写向下归并；
     * 抽出为独立函数，便于 classify 与上层复用同一套文案口径。
     */
    fun noteFor(bays: Int, tier: StepTier): String {
        return if (bays == tier.standardBays) {
            "标准间数 $bays，直落${tier.tierName}"
        } else {
            "非标准间数 $bays，向下归并至 ${tier.standardBays} 间阶"
        }
    }

    /** 标准间数清单：1/3/5/7/9，与五阶一一对应，供上层做标准值校验。 */
    fun standardBays(): List<Int> = StepTier.values().map { it.standardBays }

    /** 是否标准间数：命中标准清单即为标准，否则为需归并的偶数间。 */
    fun isStandardBay(bays: Int): Boolean = standardBays().contains(bays)

    /** 阶位升序序列：底阶到顶阶，便于顺序渲染阶位条。 */
    fun tierSequence(): List<StepTier> = StepTier.values().toList()

    /**
     * 相邻跃迁计数：统计样本序列中前后两条阶位相邻的跃迁对数。
     * 序列不足两条时返回 0；只看相邻是否接阶，不关心升降方向。
     */
    fun countAdjacentTransitions(models: List<StepModel>): Int {
        var count = 0
        for (i in 1 until models.size) {
            if (models[i - 1].tier.isAdjacentTo(models[i].tier)) {
                count += 1
            }
        }
        return count
    }
}
