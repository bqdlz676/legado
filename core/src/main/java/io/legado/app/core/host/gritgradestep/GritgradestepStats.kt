package io.legado.app.core.host.gritgradestep

/**
 * 磨刃分阶汇总统计（gritgradestep）。
 * 统计口径：全部六档都计入计数表，无效档单列；汇总只读数不重算判定，
 * 保证 Host 落阶结果与 Stats 计数永远同口径。
 */
object GritgradestepStats {

    // 生成六档齐全的计数表；空输入各档为 0，遍历不会缺档。
    fun tally(results: List<StepResult>): StepTally {
        // 先把六档清零，再逐件累加，避免 map 缺档导致上层 NPE。
        val base = StepTier.entries.associateWith { 0 }.toMutableMap()
        results.forEach { r ->
            base[r.tier] = (base[r.tier] ?: 0) + 1
        }
        return StepTally(counts = base, total = results.size)
    }

    // 某一档的件数：档不存在时回 0，不抛异常。
    fun countOf(results: List<StepResult>, tier: StepTier): Int =
        results.count { it.tier == tier }

    // 无效档件数：脏值与越界合计，供登记侧排查输入质量。
    fun invalidCount(results: List<StepResult>): Int =
        countOf(results, StepTier.INVALID)

    // 占比：某一档件数 / 总件数；空表记 0，不除零。
    fun shareOf(results: List<StepTier>, tier: StepTier): Double {
        if (results.isEmpty()) return 0.0
        return results.count { it == tier }.toDouble() / results.size
    }

    // 主导阶：件数最多的有效档；并列时按 order 较细者优先；全空回 INVALID。
    fun dominantTier(results: List<StepResult>): StepTier {
        val valid = results.filter { it.tier != StepTier.INVALID }
        if (valid.isEmpty()) return StepTier.INVALID
        // 分组计数后取件数最多；同件数时 order 大（更细）的排前。
        return valid.groupBy { it.tier }
            .entries
            .sortedWith(
                compareByDescending<Map.Entry<StepTier, List<StepResult>>> { it.value.size }
                    .thenByDescending { it.key.order }
            )
            .first()
            .key
    }

    // 边界命中件数：恰好踩四条分界目数的件，用于复核归属口径是否被改动。
    fun boundaryHitCount(results: List<StepResult>): Int =
        results.count { it.boundaryHit }

    // 阶序覆盖度：标准链四档中被走过的比例；空表记 0。
    fun chainCoverage(results: List<StepResult>): Double {
        val covered = results.map { it.tier }.toSet()
        val chain = GritgradestepHost.standardChain()
        if (chain.isEmpty()) return 0.0
        val hit = chain.count { it in covered }
        return hit.toDouble() / chain.size
    }

    // 序列完整度汇总：给定一批序列（每条是一阶列表），返回缺阶序列条数；
    // 适用条件：上层按工序分组后逐条传入，缺阶条数用于安排回炉。
    fun incompleteSequenceCount(sequences: List<List<StepTier>>): Int =
        sequences.count { GritgradestepHost.missingStages(it).isNotEmpty() }

    // 平均落阶序位：有效档 order 的均值；无有效档回 -1，标明不可比。
    fun averageOrder(results: List<StepResult>): Double {
        val valid = results.filter { it.tier != StepTier.INVALID }
        if (valid.isEmpty()) return -1.0
        return valid.map { it.tier.order }.average()
    }

    // 粗磨家族件数：去皮与粗磨合计，代表开料阶段占用。
    fun coarseFamilyCount(results: List<StepResult>): Int =
        results.count { it.tier == StepTier.PEEL || it.tier == StepTier.COARSE }

    // 细磨家族件数：细磨与荡刀合计，代表精修阶段占用。
    fun fineFamilyCount(results: List<StepResult>): Int =
        results.count { it.tier == StepTier.FINE || it.tier == StepTier.STROP }

    // 无效档占比：脏值与越界占总件数比例；空表回 0。
    fun invalidShare(results: List<StepResult>): Double {
        if (results.isEmpty()) return 0.0
        return invalidCount(results).toDouble() / results.size
    }

    // 平均目数：有效件目数均值；无有效件回 -1，不拿脏值算均值。
    fun averageGrit(results: List<StepResult>): Double {
        val valid = results.filter { it.tier != StepTier.INVALID && it.grit.isFinite() }
        if (valid.isEmpty()) return -1.0
        return valid.map { it.grit }.average()
    }

    // 档位标签清单：按出现顺序去重，供工序表展示。
    fun tierLabelList(results: List<StepResult>): List<String> =
        results.map { it.tier.label }.distinct()

    // 跳阶跳转条数：一批序列中被标记 jumped 的相邻段计数。
    fun jumpedTransitionCount(sequences: List<List<StepTier>>): Int =
        sequences.sumOf { seq ->
            GritgradestepHost.transitions(seq).count { it.jumped }
        }

    // 序列累计去料量：各序列 allowance 合计，单位毫米。
    fun totalAllowanceAcross(sequences: List<List<StepTier>>): Double =
        sequences.sumOf { GritgradestepHost.totalAllowance(it) }

    // 主导阶是否为精修档：dominantTier 落在细磨或荡刀返回 true。
    fun dominantIsFine(results: List<StepResult>): Boolean {
        val dominant = dominantTier(results)
        return dominant == StepTier.FINE || dominant == StepTier.STROP
    }

    // 阶位跨度：最粗与最细有效档的 order 差；不足两档回 0。
    fun orderSpan(results: List<StepResult>): Int {
        val valid = results.filter { it.tier != StepTier.INVALID }
        if (valid.size <= 1) return 0
        val orders = valid.map { it.tier.order }
        return (orders.maxOrNull() ?: 0) - (orders.minOrNull() ?: 0)
    }

    // 粗精比：粗磨家族件数 / 细磨家族件数；细磨为 0 时回 -1 标明不可比。
    fun coarseToFineRatio(results: List<StepResult>): Double {
        val coarse = coarseFamilyCount(results)
        val fine = fineFamilyCount(results)
        if (fine == 0) return -1.0
        return coarse.toDouble() / fine
    }

    // 档位档案清单：五档加无效档全量输出，供工序配置页渲染。
    fun allTierInfos(): List<TierInfo> =
        StepTier.entries.map { GritgradestepHost.tierInfo(it) }

    // 无效结果清单：单独抽出脏值与越界件，交登记侧回溯原始记录。
    fun invalidResults(results: List<StepResult>): List<StepResult> =
        results.filter { it.tier == StepTier.INVALID }

    // 阶序标签链：按 order 排好的有效档标签，粗到细展示用。
    fun orderedLabels(results: List<StepResult>): List<String> =
        results.filter { it.tier != StepTier.INVALID }
            .distinctBy { it.tier }
            .sortedBy { it.tier.order }
            .map { it.tier.label }

    // 参考目数齐全度：标准链四档是否都能给出参考目数（恒为真，留作扩展闸口）。
    fun referenceGritComplete(): Boolean =
        StepTier.entries.filter { it != StepTier.INVALID }
            .all { GritgradestepHost.referenceGrit(it) > 0.0 }
}
