package io.legado.app.core.host.yarrowstalkform

/**
 * 蓍策成卦（form）的执行层：逐变校验、三变成爻、老阴老阳计数。
 * 为什么按变次串行扣减：归奇余数决定下一变可用策数，顺序错了余策得数就不可复算，
 * 所以必须沿记录先后顺序推演，而不能并行汇总。
 * 适用条件：入参可为任意整数与列表；非法情况返回错误码对象，内部不抛运行时异常。
 */
class YarrowstalkFormHost {

    /**
     * 主入口：对一组蓍策记录做校验与统计。
     * 返回值恒为非空 FormOutcome；遇到第一条失真记录即定格错误码并保留此前已得进度。
     * 为什么校验与归扣收口在本方法：可用策数只随本方法内的归奇逐步扣减，外部不就地改记录，
     * 保证同一序列重算的余策得数可复算，失真帧也带回此前累计的归奇明细。
     */
    fun evaluate(input: FormInput): FormOutcome {
        // 根数非正直接定格：后续揲策算式都以正策数为前提，前提不成立不必继续推演。
        if (input.totalStalks <= 0) {
            return emptyOutcome(FormErrorCode.STALK_NON_POSITIVE)
        }
        // 空序列定格：没有变次就没有爻，按空态错误返回而不是给全零假结果。
        if (input.records.isEmpty()) {
            return emptyOutcome(FormErrorCode.RECORD_EMPTY)
        }

        val remainders = mutableListOf<Int>()
        var available = input.totalStalks

        for ((index, record) in input.records.withIndex()) {
            // 分二校验：左右两堆必须分完当前可用策数，否则记录自相矛盾。
            if (!splitBalanced(record, available)) {
                return FormOutcome(
                    errorCode = FormErrorCode.DIVIDE_MISMATCH,
                    perChangeRemainders = remainders,
                    oldYangCount = 0,
                    oldYinCount = 0,
                    yaoDistribution = emptyMap(),
                    yaoList = emptyList()
                )
            }
            // 挂一校验：古籍口径只挂一策，越界值说明录入失真。
            if (record.hung < 0 || record.hung > 1) {
                return FormOutcome(
                    errorCode = FormErrorCode.HANG_OUT_OF_RANGE,
                    perChangeRemainders = remainders,
                    oldYangCount = 0,
                    oldYinCount = 0,
                    yaoDistribution = emptyMap(),
                    yaoList = emptyList()
                )
            }
            // 归奇校验按变次分档，区间口径统一走 remainderAllowed。
            if (!remainderAllowed(index, record.remainder)) {
                return FormOutcome(
                    errorCode = FormErrorCode.REMAINDER_OUT_OF_RANGE,
                    perChangeRemainders = remainders,
                    oldYangCount = 0,
                    oldYinCount = 0,
                    yaoDistribution = emptyMap(),
                    yaoList = emptyList()
                )
            }

            remainders.add(record.remainder)
            available -= record.remainder
            // 策数提前耗尽：累计归奇超过初始根数，记录与根数不自洽，定格返回。
            if (available < 0) {
                return FormOutcome(
                    errorCode = FormErrorCode.STALK_DEPLETED,
                    perChangeRemainders = remainders,
                    oldYangCount = 0,
                    oldYinCount = 0,
                    yaoDistribution = emptyMap(),
                    yaoList = emptyList()
                )
            }
        }

        val yaoList = buildYaoList(input.totalStalks, remainders)
        val oldYang = yaoList.count { it.kind == YaoKind.OLD_YANG }
        val oldYin = yaoList.count { it.kind == YaoKind.OLD_YIN }
        val distribution = yaoList.groupingBy { it.resultingCount }.eachCount()

        return FormOutcome(
            errorCode = FormErrorCode.OK,
            perChangeRemainders = remainders,
            oldYangCount = oldYang,
            oldYinCount = oldYin,
            yaoDistribution = distribution,
            yaoList = yaoList
        )
    }

    /**
     * 三变一组切爻：每组归奇之和从初始根数扣除，余策除以四得爻数。
     * 不足三变的尾组不计入爻明细，避免把残缺变次硬算成一爻造成误统。
     */
    private fun buildYaoList(totalStalks: Int, remainders: List<Int>): List<FormYao> {
        val result = mutableListOf<FormYao>()
        val groupCount = remainders.size / 3
        for (group in 0 until groupCount) {
            val r1 = remainders[group * 3]
            val r2 = remainders[group * 3 + 1]
            val r3 = remainders[group * 3 + 2]
            val remaining = totalStalks - (r1 + r2 + r3)
            val count = if (remaining >= 0) remaining / 4 else 0
            val position = group + 1
            result.add(FormYao(position = position, resultingCount = count, kind = kindOf(count)))
        }
        return result
    }

    /** 得数到爻象的固定映射：九老阳、六老阴、七少阳、八少阴，其余归未知。 */
    private fun kindOf(count: Int): YaoKind = when (count) {
        9 -> YaoKind.OLD_YANG
        6 -> YaoKind.OLD_YIN
        7 -> YaoKind.YOUNG_YANG
        8 -> YaoKind.YOUNG_YIN
        else -> YaoKind.UNKNOWN
    }

    /**
     * 归奇是否落在本变次允许区间：初变五四九档，余变四四八档。
     * 单独抽出为私有判定，便于校验分支与区间口径共用同一处规则。
     */
    private fun remainderAllowed(changeIndex: Int, remainder: Int): Boolean {
        val allowed = if (changeIndex == 0) {
            FormConvention.FIRST_CHANGE_REMAINDERS
        } else {
            FormConvention.LATER_CHANGE_REMAINDERS
        }
        return remainder in allowed
    }

    /**
     * 分二是否自洽：左右两堆必须分完当前可用策数。
     * 挂一不进入分二和校验，因为挂一策是分二之后从堆中取出悬挂，不改变分二总量。
     */
    private fun splitBalanced(record: ChangeRecord, available: Int): Boolean {
        return record.left >= 0 && record.right >= 0 && record.left + record.right == available
    }

    /** 错误码到人话说明：报告层可直接取用，每条说明对应一条校验分支。 */
    fun describeError(code: FormErrorCode): String = when (code) {
        FormErrorCode.OK -> "校验通过"
        FormErrorCode.STALK_NON_POSITIVE -> "蓍策根数必须大于零"
        FormErrorCode.RECORD_EMPTY -> "归奇序列为空，无法成爻"
        FormErrorCode.DIVIDE_MISMATCH -> "分二左右之和与可用策数不符"
        FormErrorCode.HANG_OUT_OF_RANGE -> "挂一策数只允许零或一"
        FormErrorCode.REMAINDER_OUT_OF_RANGE -> "归奇余数不在本变次允许区间"
        FormErrorCode.STALK_DEPLETED -> "累计归奇超过初始根数，策数耗尽"
    }

    /**
     * 按三变一组切分归奇序列：不足一组的尾段丢弃，不成爻。
     * 返回的每组余数与爻位一一对应，供明细追溯与统计复用。
     */
    fun remainderGroups(totalStalks: Int, remainders: List<Int>): List<YaoGroup> {
        val groups = mutableListOf<YaoGroup>()
        val groupCount = remainders.size / FormConvention.CHANGES_PER_YAO
        for (group in 0 until groupCount) {
            val triple = remainders.subList(group * 3, group * 3 + 3)
            val remaining = totalStalks - triple.sum()
            val count = if (remaining >= 0) remaining / 4 else 0
            groups.add(
                YaoGroup(
                    position = group + 1,
                    remainders = triple,
                    resultingCount = count,
                    kind = kindOf(count)
                )
            )
        }
        return groups
    }

    /** 错误态统一构造：列表与计数全空，保证调用方拿到非空确定对象。 */
    private fun emptyOutcome(code: FormErrorCode): FormOutcome = FormOutcome(
        errorCode = code,
        perChangeRemainders = emptyList(),
        oldYangCount = 0,
        oldYinCount = 0,
        yaoDistribution = emptyMap(),
        yaoList = emptyList()
    )
}
