package io.legado.app.core.host.sealfaceblank

/**
 * 印面兜底统计件：累计兜底次数、六类分流与最近一次修复尺度快照。
 * 为什么用 data class：统计件只做值携带，equals/hashCode 交给编译器，禁止手写。
 * 空态用 NaN 作为缺省修复边长哨兵，而不是 null，保证字段永不悬空。
 */
data class SealfaceBlankStats(
    val totalRepair: Int,
    val fallbackCount: Int,
    val validCount: Int,
    val emptyFaceCount: Int,
    val zeroPlinthCount: Int,
    val negativeCharsCount: Int,
    val allNanCount: Int,
    val oversizeCount: Int,
    val undersizeCount: Int,
    val lastKind: BlankKind?,
    val lastRepairedSideMm: Double,
    val lastRepairedChars: Int
) {

    /** 兜底率：走了异常修复的比例，分母为总次数；totalRepair 为 0 时返回 0，避免除零。 */
    fun fallbackRate(): Double {
        if (totalRepair <= 0) return 0.0
        return fallbackCount.toDouble() / totalRepair.toDouble()
    }

    /** 合规直通率：与兜底率互补，口径同为 totalRepair 作分母。 */
    fun validRate(): Double {
        if (totalRepair <= 0) return 0.0
        return validCount.toDouble() / totalRepair.toDouble()
    }

    /** 单类计数查询：供看板按兜底类别取数。 */
    fun kindCount(kind: BlankKind): Int {
        return when (kind) {
            BlankKind.NONE -> validCount
            BlankKind.EMPTY_FACE -> emptyFaceCount
            BlankKind.ZERO_PLINTH -> zeroPlinthCount
            BlankKind.NEGATIVE_CHARS -> negativeCharsCount
            BlankKind.ALL_NAN -> allNanCount
            BlankKind.OVERSIZE -> oversizeCount
            BlankKind.UNDERSIZE -> undersizeCount
        }
    }

    /** 是否已有最近类别记录：空统计时类别缺省，调用方据此决定是否展示分流看板。 */
    fun hasLastKind(): Boolean = lastKind != null

    /** 快照自身：统计件不可变，对外返回当前值副本。 */
    fun snapshot(): SealfaceBlankStats = this

    companion object {

        /** 空统计：零计数，修复边长用 NaN 哨兵，类别缺省。 */
        val Empty = SealfaceBlankStats(
            totalRepair = 0,
            fallbackCount = 0,
            validCount = 0,
            emptyFaceCount = 0,
            zeroPlinthCount = 0,
            negativeCharsCount = 0,
            allNanCount = 0,
            oversizeCount = 0,
            undersizeCount = 0,
            lastKind = null,
            lastRepairedSideMm = Double.NaN,
            lastRepairedChars = 0
        )

        /**
         * 按一次兜底结论累计出新统计。
         * 为什么返回新对象而不是就地改：保持统计件值语义，回放与比对时不会串改历史。
         */
        fun record(prev: SealfaceBlankStats, fallback: BlankFallback): SealfaceBlankStats {
            val counters = split(prev, fallback.kind)
            return SealfaceBlankStats(
                totalRepair = prev.totalRepair + 1,
                fallbackCount = prev.fallbackCount + if (fallback.valid) 0 else 1,
                validCount = prev.validCount + if (fallback.valid) 1 else 0,
                emptyFaceCount = counters.first,
                zeroPlinthCount = counters.second,
                negativeCharsCount = counters.third,
                allNanCount = counters.fourth,
                oversizeCount = counters.fifth,
                undersizeCount = counters.sixth,
                lastKind = fallback.kind,
                lastRepairedSideMm = fallback.repairedSideMm,
                lastRepairedChars = fallback.repairedChars
            )
        }

        /** 六类分流内部载体：按类别序次携带六个累计桶。 */
        private data class Split(
            val first: Int,
            val second: Int,
            val third: Int,
            val fourth: Int,
            val fifth: Int,
            val sixth: Int
        )

        /** 把本次类别累加到对应桶，其余桶沿用旧值；NONE 不进异常桶。 */
        private fun split(prev: SealfaceBlankStats, kind: BlankKind): Split {
            return when (kind) {
                BlankKind.EMPTY_FACE -> Split(prev.emptyFaceCount + 1, prev.zeroPlinthCount,
                    prev.negativeCharsCount, prev.allNanCount, prev.oversizeCount, prev.undersizeCount)
                BlankKind.ZERO_PLINTH -> Split(prev.emptyFaceCount, prev.zeroPlinthCount + 1,
                    prev.negativeCharsCount, prev.allNanCount, prev.oversizeCount, prev.undersizeCount)
                BlankKind.NEGATIVE_CHARS -> Split(prev.emptyFaceCount, prev.zeroPlinthCount,
                    prev.negativeCharsCount + 1, prev.allNanCount, prev.oversizeCount, prev.undersizeCount)
                BlankKind.ALL_NAN -> Split(prev.emptyFaceCount, prev.zeroPlinthCount,
                    prev.negativeCharsCount, prev.allNanCount + 1, prev.oversizeCount, prev.undersizeCount)
                BlankKind.OVERSIZE -> Split(prev.emptyFaceCount, prev.zeroPlinthCount,
                    prev.negativeCharsCount, prev.allNanCount, prev.oversizeCount + 1, prev.undersizeCount)
                BlankKind.UNDERSIZE -> Split(prev.emptyFaceCount, prev.zeroPlinthCount,
                    prev.negativeCharsCount, prev.allNanCount, prev.oversizeCount, prev.undersizeCount + 1)
                BlankKind.NONE -> Split(prev.emptyFaceCount, prev.zeroPlinthCount,
                    prev.negativeCharsCount, prev.allNanCount, prev.oversizeCount, prev.undersizeCount)
            }
        }
    }
}
