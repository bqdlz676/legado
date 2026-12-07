package io.legado.app.core.host.gritgradestep

/**
 * 磨刃分阶宿主（gritgradestep）。
 * 边界归属口径（写死，不得临场改）：四条分界目数 220/600/1500/3000
 * 一律归入较粗一阶——即上界闭区间归左档。理由：边界目数的磨石切削能力
 * 偏粗，按粗阶登记更稳妥，避免同一块石在两阶之间漂移导致跳阶漏磨。
 */
object GritgradestepHost {

    // 四条分界目数集合：用于判定是否恰好踩边界，测试与归属锁定都依赖它。
    private val boundaries = listOf(
        STEP_BOUND_PEEL,
        STEP_BOUND_COARSE,
        STEP_BOUND_MEDIUM,
        STEP_BOUND_FINE,
        STEP_BOUND_STROP
    )

    // 脏值判定：NaN 与无穷大不参与区间比较，直接落 INVALID。
    private fun isDirty(x: Double): Boolean = x.isNaN() || x.isInfinite()

    // 是否恰好踩在分界目数上；浮点相等用 ==，入参由登记侧取整目数。
    private fun hitBoundary(grit: Double): Boolean = boundaries.contains(grit)

    /**
     * 按目数落阶。
     * 越界方向：低于 40 或高于 5000 判无效；3000 以上未超上限但超出五阶，
     * 同样落 INVALID 并注明超出荡刀上界。
     */
    fun classify(grit: Double): StepResult {
        // 脏值先拦：不拿 NaN 做区间比较，结果确定为无效档。
        if (isDirty(grit)) {
            return StepResult(StepTier.INVALID, grit, false, "目数为 NaN 或无穷大，无法落阶")
        }
        // 法定区间外：粒度失控或已入抛光范畴，不属五阶。
        if (grit < STEP_GRIT_MIN || grit > STEP_GRIT_MAX) {
            return StepResult(StepTier.INVALID, grit, false, "目数越出合法区间，落无效档")
        }
        // 踩边界标记先算好，归属判断再按闭区间左归口径落档。
        val boundary = hitBoundary(grit)
        // 去皮档：60 目以下（含 40 下限以上），只做整形去皮，不碰刃口精磨。
        if (grit < STEP_BOUND_PEEL) {
            return StepResult(StepTier.PEEL, grit, boundary, "极低目数，去皮整形阶")
        }
        // 粗磨档：[60, 220]，220 归本档（较粗一阶）。
        if (grit <= STEP_BOUND_COARSE) {
            return StepResult(StepTier.COARSE, grit, boundary, "粗磨阶，建立刃口几何")
        }
        // 中磨档：(220, 600]，600 归本档。
        if (grit <= STEP_BOUND_MEDIUM) {
            return StepResult(StepTier.MEDIUM, grit, boundary, "中磨阶，消除粗磨划痕")
        }
        // 细磨档：(600, 1500]，1500 归本档。
        if (grit <= STEP_BOUND_FINE) {
            return StepResult(StepTier.FINE, grit, boundary, "细磨阶，细化刃口基面")
        }
        // 荡刀档：(1500, 3000]，3000 归本档。
        if (grit <= STEP_BOUND_STROP) {
            return StepResult(StepTier.STROP, grit, boundary, "荡刀阶，收敛刃口去毛刺")
        }
        // 3000 以上、5000 以下：超出五阶覆盖范围，记无效而非另开一档。
        return StepResult(StepTier.INVALID, grit, boundary, "高于荡刀上界，超出五阶口径")
    }

    // 取下一阶：阶序从粗到细推进；荡刀之后与无效档返回 null，不虚构阶位。
    fun nextTier(tier: StepTier): StepTier? {
        val nextOrder = tier.order + 1
        if (tier == StepTier.INVALID || tier.order < 0) return null
        return StepTier.entries.firstOrNull { it.order == nextOrder }
    }

    /**
     * 给出从起始阶到目标阶应走完的阶序列。
     * 适用条件：起始与目标均为有效档；方向反了（由细到粗）返回空表，
     * 不自动倒序，避免把回炉修整误记成正常磨刃序列。
     */
    fun sequenceRequired(from: StepTier, to: StepTier): List<StepTier> {
        // 两档任一无效：序列无意义，返回空表。
        if (from == StepTier.INVALID || to == StepTier.INVALID) return emptyList()
        // 目标粗于起始：不是递进磨刃，返回空表由上层判定为回炉。
        if (to.order < from.order) return emptyList()
        // 同阶：序列只含自身一步。
        if (to.order == from.order) return listOf(from)
        // 按 order 连续取档，保证不跳阶；跳阶由 missingStages 另行提示。
        return StepTier.entries.filter {
            it.order in from.order..to.order
        }
    }

    // 常规磨刃应走的完整链：粗磨 → 中磨 → 细磨 → 荡刀；
    // 去皮属前置整形，不列入刃口链，避免把整形石算进精磨工序。
    fun standardChain(): List<StepTier> =
        listOf(StepTier.COARSE, StepTier.MEDIUM, StepTier.FINE, StepTier.STROP)

    /**
     * 比对实际走过的阶，找出标准链里缺了哪些阶。
     * 适用条件：实际序列里的 INVALID 档直接忽略；重复经过同一阶不影响判定。
     */
    fun missingStages(actual: List<StepTier>): List<StepTier> {
        val covered = actual.filter { it != StepTier.INVALID }.toSet()
        return standardChain().filter { it !in covered }
    }

    // 阶序是否连续递进：相邻两档 order 必须 +1，不允许跳阶；
    // 无效档出现在序列中即判不连续，交上层回炉重排。
    fun isContinuous(sequence: List<StepTier>): Boolean {
        if (sequence.any { it == StepTier.INVALID }) return false
        return sequence.zipWithNext().all { (a, b) -> b.order == a.order + 1 }
    }

    // 各阶目数区间：返回闭区间下界与上界；INVALID 档给 0 到 0 占位。
    fun gritRange(tier: StepTier): Pair<Double, Double> = when (tier) {
        StepTier.PEEL -> STEP_GRIT_MIN to STEP_BOUND_PEEL
        StepTier.COARSE -> STEP_BOUND_PEEL to STEP_BOUND_COARSE
        StepTier.MEDIUM -> STEP_BOUND_COARSE to STEP_BOUND_MEDIUM
        StepTier.FINE -> STEP_BOUND_MEDIUM to STEP_BOUND_FINE
        StepTier.STROP -> STEP_BOUND_FINE to STEP_BOUND_STROP
        StepTier.INVALID -> 0.0 to 0.0
    }

    // 各阶单次允许磨去量：按阶序逐级收敛；INVALID 回 0，不参与去料估算。
    fun allowanceOf(tier: StepTier): Double = when (tier) {
        StepTier.PEEL -> ALLOWANCE_PEEL_MM
        StepTier.COARSE -> ALLOWANCE_COARSE_MM
        StepTier.MEDIUM -> ALLOWANCE_MEDIUM_MM
        StepTier.FINE -> ALLOWANCE_FINE_MM
        StepTier.STROP -> ALLOWANCE_STROP_MM
        StepTier.INVALID -> 0.0
    }

    // 阶位对照：order 小者偏粗；返回负/零/正供排序复用。
    fun compareTier(a: StepTier, b: StepTier): Int = a.order.compareTo(b.order)

    // 是否更粗：a 的阶位 order 小于 b；INVALID 不参与粗细比较。
    fun isCoarser(a: StepTier, b: StepTier): Boolean {
        if (a == StepTier.INVALID || b == StepTier.INVALID) return false
        return a.order < b.order
    }

    // 排到目标阶的工序计划：从粗磨起步，展开标准链到目标阶，附缺阶与连续性。
    fun planTo(target: StepTier): StepPlan {
        if (target == StepTier.INVALID) {
            return StepPlan(emptyList(), standardChain(), continuous = false)
        }
        val stages = sequenceRequired(StepTier.COARSE, target)
        val missing = missingStages(stages)
        return StepPlan(
            stages = stages,
            missing = missing,
            continuous = isContinuous(stages)
        )
    }

    // 序列相邻跳转清单：相邻两档 order 差大于 1 记为跳阶；
    // 无效档相邻直接标记跳阶，交上层重排。
    fun transitions(sequence: List<StepTier>): List<StepTransition> {
        if (sequence.size < 2) return emptyList()
        return sequence.zipWithNext().map { (a, b) ->
            val jumped = a == StepTier.INVALID || b == StepTier.INVALID ||
                b.order != a.order + 1
            StepTransition(from = a, to = b, jumped = jumped)
        }
    }

    // 档位说明文案：取枚举 label，INVALID 注明不可用。
    fun describe(tier: StepTier): String =
        if (tier == StepTier.INVALID) "无效档，不进入磨刃序列" else tier.label

    // 序列累计允许去料量：逐阶加总单次 allowance；含 INVALID 时该阶计 0。
    fun totalAllowance(sequence: List<StepTier>): Double =
        sequence.sumOf { allowanceOf(it) }

    // 两档阶差：order 之差绝对值；任一无效回 -1 标明不可比。
    fun orderGap(a: StepTier, b: StepTier): Int {
        if (a == StepTier.INVALID || b == StepTier.INVALID) return -1
        return kotlin.math.abs(a.order - b.order)
    }

    // 各阶参考目数：登记侧缺目数时按基准目数提示；INVALID 回 0。
    fun referenceGrit(tier: StepTier): Double = when (tier) {
        StepTier.PEEL -> REFERENCE_GRIT_PEEL
        StepTier.COARSE -> REFERENCE_GRIT_COARSE
        StepTier.MEDIUM -> REFERENCE_GRIT_MEDIUM
        StepTier.FINE -> REFERENCE_GRIT_FINE
        StepTier.STROP -> REFERENCE_GRIT_STROP
        StepTier.INVALID -> 0.0
    }

    // 档位档案组装：区间、标签、去料量一次打包，展示层直接取用。
    fun tierInfo(tier: StepTier): TierInfo {
        val range = gritRange(tier)
        return TierInfo(
            tier = tier,
            label = tier.label,
            lower = range.first,
            upper = range.second,
            allowanceMm = allowanceOf(tier)
        )
    }

    // 上一阶（更粗）：order 减 1；粗磨之前与无效档返回 null。
    fun previousTier(tier: StepTier): StepTier? {
        if (tier == StepTier.INVALID || tier.order <= 0) return null
        return StepTier.entries.firstOrNull { it.order == tier.order - 1 }
    }

    // 是否正好是标准链：粗→中→细→荡刀四档齐全且顺序连续。
    fun isStandardChain(sequence: List<StepTier>): Boolean =
        sequence == standardChain()

    // 档位区间文案：下界到上界，无效档标注无区间。
    fun describeRange(tier: StepTier): String {
        if (tier == StepTier.INVALID) return "无有效区间"
        val range = gritRange(tier)
        return "${range.first}–${range.second} 目"
    }
}
