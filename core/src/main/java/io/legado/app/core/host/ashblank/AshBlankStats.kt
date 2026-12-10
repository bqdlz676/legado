package io.legado.app.core.host.ashblank

/**
 * 兜底运行统计。
 * 累计调用与正常/兜底次数，按分类档、错误码、恢复力度分别计数；不可变累加。
 */
data class AshBlankStats(
    /** 累计 resolve 调用次数。 */
    val totalCalls: Long = 0,
    /** 命中正常档（无需兜底）的次数。 */
    val normalCalls: Long = 0,
    /** 触发兜底档的次数。 */
    val fallbackCalls: Long = 0,
    /** 按分类档计数，键为 AshBlankKind。 */
    val countByKind: Map<AshBlankKind, Long> = emptyMap(),
    /** 按错误码计数。 */
    val countByCode: Map<AshBlankError, Long> = emptyMap(),
    /** 按恢复力度计数，便于区分替换、钳制、抬升三类处置占比。 */
    val countByLevel: Map<RecoveryLevel, Long> = emptyMap(),
    /** 兜底快照容积之和，用于观察回退缺省的取用规模。 */
    val fallbackVolumeSum: Double = 0.0
) {

    /**
     * 并入一次兜底快照：正常档计入 normalCalls，其余计入 fallbackCalls。
     * 为什么正常与兜底分列：触发率分母需含全部调用，单列兜底会漏看正常占比。
     */
    fun record(snapshot: AshBlankSnapshot): AshBlankStats {
        val nextTotal = totalCalls + 1
        val isNormal = snapshot.kind == AshBlankKind.NORMAL
        val nextNormal = if (isNormal) normalCalls + 1 else normalCalls
        val nextFallback = if (isNormal) fallbackCalls else fallbackCalls + 1

        val kindKey = snapshot.kind
        val nextKind = countByKind +
                (kindKey to (countByKind[kindKey] ?: 0L) + 1L)

        val codeKey = snapshot.errorCode
        val nextCode = countByCode +
                (codeKey to (countByCode[codeKey] ?: 0L) + 1L)

        val levelKey = snapshot.level
        val nextLevel = countByLevel +
                (levelKey to (countByLevel[levelKey] ?: 0L) + 1L)

        val nextVolumeSum = if (!isNormal && snapshot.volume.isFinite()) {
            fallbackVolumeSum + snapshot.volume
        } else {
            fallbackVolumeSum
        }

        return copy(
            totalCalls = nextTotal,
            normalCalls = nextNormal,
            fallbackCalls = nextFallback,
            countByKind = nextKind,
            countByCode = nextCode,
            countByLevel = nextLevel,
            fallbackVolumeSum = nextVolumeSum
        )
    }

    /** 指定分类档次数；未出现过返回 0。按键回退 0，报表缺档不抛空键。 */
    fun countOf(kind: AshBlankKind): Long = countByKind[kind] ?: 0L

    /** 指定错误码次数；未出现过返回 0。按键回退 0，错误码分栏缺项不报错。 */
    fun countOf(code: AshBlankError): Long = countByCode[code] ?: 0L

    /** 指定恢复力度次数；未出现过返回 0。按键回退 0，力度分栏缺项不报错。 */
    fun countOf(level: RecoveryLevel): Long = countByLevel[level] ?: 0L

    /** 兜底触发率：兜底次数占总调用比例；零调用取 0。 */
    fun fallbackRate(): Double {
        if (totalCalls == 0L) return 0.0
        return fallbackCalls.toDouble() / totalCalls
    }

    /** 兜底快照平均容积；无兜底样本返回 0。 */
    fun averageFallbackVolume(): Double {
        if (fallbackCalls == 0L) return 0.0
        return fallbackVolumeSum / fallbackCalls
    }

    /** 是否全部输入都走了兜底；零调用视为否。 */
    fun allFallback(): Boolean = totalCalls > 0L && normalCalls == 0L
}
