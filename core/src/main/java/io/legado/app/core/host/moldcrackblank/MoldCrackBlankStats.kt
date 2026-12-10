package io.legado.app.core.host.moldcrackblank

/**
 * 兜底分类统计：按七档计数一批录入，输出合法与非法分布。
 *
 * 口径说明：
 * - 统计直接复用 Host 的落档结果，不在此另写一套判定；
 * - 空列表返回全零台账，字段不为 null；
 * - 非法档合计 = 总数 − 合法数，便于台账一眼看出退回比例。
 */
class MoldCrackBlankStats {

    private val host = MoldCrackBlankHost()

    /**
     * 分类台账。
     * 各档计数值非负整数；[total] 为录入总笔数。
     */
    data class BlankTally(
        /** 合法档笔数 */
        val valid: Int,
        /** 空墨锭笔数 */
        val empty: Int,
        /** 零锭宽笔数 */
        val zeroWidth: Int,
        /** 负锭长笔数 */
        val negativeLength: Int,
        /** 全 NaN 笔数 */
        val allNan: Int,
        /** 极巨笔数 */
        val oversize: Int,
        /** 极微笔数 */
        val undersize: Int,
        /** 录入总笔数 */
        val total: Int
    ) {
        /** 非法档合计：总数减合法数，避免各档相加时漏计 */
        val illegalCount: Int
            get() = total - valid
    }

    /**
     * 汇总一批录入。
     * 适用条件：列表可为空；每笔都经 Host 落档，不抛异常。
     */
    fun tally(inputs: List<BlankStickInput>): BlankTally {
        val outcomes = host.resolveAll(inputs)
        return tallyOutcomes(outcomes)
    }

    /**
     * 由已落档结果直接计台账。
     * 为什么提供这个入口：链路后半段可能已经持有 [BlankOutcome]，
     * 不必再回退到原始输入重判一遍。
     */
    fun tallyOutcomes(outcomes: List<BlankOutcome>): BlankTally {
        var valid = 0
        var empty = 0
        var zeroWidth = 0
        var negativeLength = 0
        var allNan = 0
        var oversize = 0
        var undersize = 0
        for (outcome in outcomes) {
            when (outcome.status) {
                BlankStatus.VALID -> valid += 1
                BlankStatus.EMPTY -> empty += 1
                BlankStatus.ZERO_WIDTH -> zeroWidth += 1
                BlankStatus.NEGATIVE_LENGTH -> negativeLength += 1
                BlankStatus.ALL_NAN -> allNan += 1
                BlankStatus.OVERSIZE -> oversize += 1
                BlankStatus.UNDERSIZE -> undersize += 1
            }
        }
        return BlankTally(
            valid = valid,
            empty = empty,
            zeroWidth = zeroWidth,
            negativeLength = negativeLength,
            allNan = allNan,
            oversize = oversize,
            undersize = undersize,
            total = outcomes.size
        )
    }

    /**
     * 非法录入占比（0–1）。
     * 分母为总笔数；空批返回 0.0，杜绝除零。
     */
    fun illegalRatio(tally: BlankTally): Double {
        if (tally.total <= 0) {
            return 0.0
        }
        return tally.illegalCount.toDouble() / tally.total
    }

    /** 合法录入占比（0–1）；与非法占比互补，空批为 0.0 */
    fun legalRatio(tally: BlankTally): Double {
        if (tally.total <= 0) {
            return 0.0
        }
        return tally.valid.toDouble() / tally.total
    }

    /**
     * 指定异常档笔数；合法档传入时返回合法计数。
     * 缺档返回 0，上层不必再判空键。
     */
    fun countOf(tally: BlankTally, status: BlankStatus): Int = when (status) {
        BlankStatus.VALID -> tally.valid
        BlankStatus.EMPTY -> tally.empty
        BlankStatus.ZERO_WIDTH -> tally.zeroWidth
        BlankStatus.NEGATIVE_LENGTH -> tally.negativeLength
        BlankStatus.ALL_NAN -> tally.allNan
        BlankStatus.OVERSIZE -> tally.oversize
        BlankStatus.UNDERSIZE -> tally.undersize
    }

    /**
     * 出现最多的异常档；无异常返回 null 之外的确定兜底为 UNDERSIZE。
     * 为什么给默认档：台账要标出主要退回类型，不空悬；无异常时调用方应先看 valid。
     */
    fun dominantIllegal(tally: BlankTally): BlankStatus {
        val illegal = listOf(
            BlankStatus.EMPTY to tally.empty,
            BlankStatus.ZERO_WIDTH to tally.zeroWidth,
            BlankStatus.NEGATIVE_LENGTH to tally.negativeLength,
            BlankStatus.ALL_NAN to tally.allNan,
            BlankStatus.OVERSIZE to tally.oversize,
            BlankStatus.UNDERSIZE to tally.undersize
        )
        return illegal.maxByOrNull { it.second }?.first ?: BlankStatus.UNDERSIZE
    }

    /** 七档计数的映射表：键为状态，值为笔数，缺档补零 */
    fun tallyByStatus(tally: BlankTally): Map<BlankStatus, Int> =
        BlankStatus.values().associateWith { countOf(tally, it) }

    /**
     * 指定状态的占比（0–1）。
     * 分母为总笔数；空批返回 0.0，不做除零。
     */
    fun ratioOf(tally: BlankTally, status: BlankStatus): Double {
        if (tally.total <= 0) {
            return 0.0
        }
        return countOf(tally, status).toDouble() / tally.total
    }

    /** 从结果清单中筛出合法锭；顺序与原清单一致 */
    fun legalOutcomes(outcomes: List<BlankOutcome>): List<BlankOutcome> =
        outcomes.filter { it.isValid() }

    /** 从结果清单中筛出异常锭；与 [legalOutcomes] 互补 */
    fun illegalOutcomes(outcomes: List<BlankOutcome>): List<BlankOutcome> =
        outcomes.filter { it.isIllegal() }

    /** 合法笔数快捷取法 */
    fun validCount(tally: BlankTally): Int = tally.valid

    /** 合法笔数别名，与 [validCount] 同义，照顾不同调用习惯 */
    fun legalCount(tally: BlankTally): Int = tally.valid

    /** 空结果清单：批量入口的默认空槽位，避免调用方自行造空表 */
    fun emptyOutcomes(): List<BlankOutcome> = emptyList()

    /** 台账是否为空批；空批时所有占比与分布均返回零值 */
    fun isEmptyBatch(tally: BlankTally): Boolean = tally.total == 0

    /** 台账是否含异常锭；无异常时整条批次可直接进核算链路 */
    fun hasIllegal(tally: BlankTally): Boolean = tally.illegalCount > 0

    /** 整批是否全部合法；全部合法时可批量进入形制核算链路 */
    fun isValidBatch(tally: BlankTally): Boolean = tally.illegalCount == 0

    /** 异常笔数别名，与台账 illegalCount 同义，照顾不同调用习惯 */
    fun illegalTotal(tally: BlankTally): Int = tally.illegalCount

    /** 录入总笔数直取，等价于台账 total 字段 */
    fun totalCount(tally: BlankTally): Int = tally.total

    /** 合法与非法笔数之和应等于总数，供自检核对台账无漏计 */
    fun countComplement(tally: BlankTally): Int = tally.valid + tally.illegalCount

    /** 台账是否只有合法锭、没有任何异常档；与 [isValidBatch] 同义直取 */
    fun allValid(tally: BlankTally): Boolean = tally.valid == tally.total && tally.total > 0

    /** 主要异常档中文名；无异常时返回合法档文案 */
    fun dominantIllegalLabel(tally: BlankTally): String =
        if (tally.illegalCount == 0) BlankStatus.VALID.label else dominantIllegal(tally).label

    /** 有命中的异常档清单：按枚举顺序排列，供逐档回看 */
    fun illegalStatuses(tally: BlankTally): List<BlankStatus> =
        BlankStatus.values().filter { it.isIllegal() && countOf(tally, it) > 0 }

    /** 有命中的异常档个数：区分“一种异常”还是“多种异常并存” */
    fun illegalStatusCount(tally: BlankTally): Int = illegalStatuses(tally).size

    /** 合法锭占比与非法锭占比之和恒为 1.0，供自检调用 */
    fun ratioComplement(tally: BlankTally): Double =
        legalRatio(tally) + illegalRatio(tally)

    /** 全零台账：空批与初始化共用，保证字段齐全 */
    fun emptyTally(): BlankTally = BlankTally(
        valid = 0,
        empty = 0,
        zeroWidth = 0,
        negativeLength = 0,
        allNan = 0,
        oversize = 0,
        undersize = 0,
        total = 0
    )
}
