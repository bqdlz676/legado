package io.legado.app.core.host.helmetstep

/**
 * helmetstep 计算宿主：把 [0,1] 评分切到防护五阶，边界与等值归属写死。
 * 适用条件：评分落在 [0,1]；NaN 与越界值返回失败对象，全程不抛异常。
 */
object HelmetStepHost {

    /** 主入口：先查 NaN 再查越界，合法评分按左闭右开区间落阶，锁子上界 1.0 闭入。 */
    fun classify(score: Double): HelmetStepResult {
        // 第一道闸：NaN 与任何区间比较都为假，必须先拦，避免静默落进最低阶。
        if (score.isNaN()) {
            return HelmetStepResult.Fail(HelmetStepFailure(HelmetStepErrorCode.E_NAN_SCORE, score))
        }
        // 第二道闸：评分越出 [0,1] 记 E_RANGE；区间外不做外推归阶。
        if (score < 0.0 || score > 1.0) {
            return HelmetStepResult.Fail(HelmetStepFailure(HelmetStepErrorCode.E_RANGE, score))
        }
        // 区间内落阶：阈值 0.20/0.40/0.60/0.80 写死，依次向下比较，命中即定阶。
        val tier = resolveTier(score)
        // 边界命中：压在本阶下界，或锁子阶压在上界 1.0；用于事后核对等值归属。
        val onBoundary = score == tier.lower || (tier === HelmetStepTier.CHAIN && score == 1.0)
        // 距本阶上界余量：锁子上界闭入，余量可为零；其余阶上界不含，余量为正。
        val gapToUpper = tier.upper - score
        // 距下一阶下界：最高阶无下一阶，返回 -1.0 作哨兵，上层据此判尾阶。
        val next = nextTier(tier)
        val gapToNext = if (next == null) -1.0 else next.lower - score
        return HelmetStepResult.Ok(
            HelmetStepOutcome(
                tier = tier,
                label = tier.label,
                score = score,
                onBoundary = onBoundary,
                gapToUpper = gapToUpper,
                gapToNext = gapToNext,
                isBottom = tier.index == 0,
                isTop = tier.index == HelmetStepTier.CHAIN.index
            )
        )
    }

    /** 落阶解析：左闭右开逐级比较；等值边界归入右侧高阶，0.20 落札、0.40 落鱼鳞，依此类推。 */
    private fun resolveTier(score: Double): HelmetStepTier {
        return when {
            score < HelmetStepTier.LAMELLAR.lower -> HelmetStepTier.HIDE
            score < HelmetStepTier.SCALE.lower -> HelmetStepTier.LAMELLAR
            score < HelmetStepTier.MOUNTAIN.lower -> HelmetStepTier.SCALE
            score < HelmetStepTier.CHAIN.lower -> HelmetStepTier.MOUNTAIN
            else -> HelmetStepTier.CHAIN
        }
    }

    /** 取相邻高阶：按阶序编号向后取；尾阶返回 null，由调用方走哨兵分支。 */
    fun nextTier(tier: HelmetStepTier): HelmetStepTier? {
        val all = HelmetStepTier.values()
        return all.getOrNull(tier.index + 1)
    }

    /** 取相邻低阶：按阶序编号向前取；首阶返回 null，用于阶位升降的边界判断。 */
    fun prevTier(tier: HelmetStepTier): HelmetStepTier? {
        val all = HelmetStepTier.values()
        return all.getOrNull(tier.index - 1)
    }

    /** 全部阶位：按阶序编号返回，供分布表初始化与展示遍历。 */
    fun allTiers(): List<HelmetStepTier> {
        return HelmetStepTier.values().toList()
    }

    /** 阶距：两阶编号之差的绝对值；同阶为零，跨阶越大阶距越远，仅作记记排序参考。 */
    fun stepDistance(a: HelmetStepTier, b: HelmetStepTier): Int {
        val diff = a.index - b.index
        return if (diff < 0) -diff else diff
    }

    /** 阶界清单：返回四道下界切点与其归属高阶；与 resolveTier 的阈值口径一一对应，便于核对。 */
    fun boundaryCutPoints(): List<StepCutPoint> {
        return listOf(
            StepCutPoint(HelmetStepTier.LAMELLAR.lower, HelmetStepTier.LAMELLAR),
            StepCutPoint(HelmetStepTier.SCALE.lower, HelmetStepTier.SCALE),
            StepCutPoint(HelmetStepTier.MOUNTAIN.lower, HelmetStepTier.MOUNTAIN),
            StepCutPoint(HelmetStepTier.CHAIN.lower, HelmetStepTier.CHAIN)
        )
    }

    /** 评分合法性预判：非 NaN 且落在 [0,1]；供上层在批量入口先筛一轮，不改变落阶口径。 */
    fun isValidScore(score: Double): Boolean {
        return !score.isNaN() && score >= 0.0 && score <= 1.0
    }

    /** 距前一阶下界：首阶无前阶，返回 -1.0 哨兵；与 gapToNext 成对，便于双向看余量。 */
    fun gapToPrev(outcome: HelmetStepOutcome): Double {
        val prev = prevTier(outcome.tier)
        return if (prev == null) -1.0 else outcome.score - prev.upper
    }

    /** 是否首阶：编号为零即皮阶；用于边界展示与前阶空指针防护。 */
    fun isBottomTier(tier: HelmetStepTier): Boolean {
        return tier.index == 0
    }

    /** 是否尾阶：编号等于锁子编号即尾阶；用于边界展示与后阶空指针防护。 */
    fun isTopTier(tier: HelmetStepTier): Boolean {
        return tier.index == HelmetStepTier.CHAIN.index
    }

    /** 确定性描述串：阶位中文名加评分，供记记留痕；不含随机量，重复调用一致。 */
    fun describe(outcome: HelmetStepOutcome): String {
        return outcome.label + "@" + outcome.score
    }

    /** 按编号取阶：越界编号返回 null，供上层做查表式阶位映射。 */
    fun tierAt(index: Int): HelmetStepTier? {
        return HelmetStepHost.allTiers().getOrNull(index)
    }

    /** 首阶固定为皮阶；集中取首阶，避免枚举编号散落各处。 */
    fun firstTier(): HelmetStepTier {
        return HelmetStepTier.HIDE
    }

    /** 尾阶固定为锁子阶；集中取尾阶，与首阶成对。 */
    fun lastTier(): HelmetStepTier {
        return HelmetStepTier.CHAIN
    }
}
