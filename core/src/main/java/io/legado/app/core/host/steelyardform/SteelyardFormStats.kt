package io.legado.app.core.host.steelyardform

/**
 * 杆秤核算统计聚合：累计核算次数、通过/出错次数、错误码分布、
 * 相对误差极值与均值、量程分布摘要。
 *
 * 线程安全不在本层承诺：调用方在单线程注记链路里使用；
 * 若后续需要并发，应在外层加锁，而不是在本层堆同步原语。
 */
class SteelyardFormStats {

    private var total: Int = 0
    private var okCount: Int = 0
    private var errorCount: Int = 0
    private val errorCodeCount: MutableMap<Int, Int> = mutableMapOf()
    private var relErrorSum: Double = 0.0
    private var relErrorMin: Double = Double.POSITIVE_INFINITY
    private var relErrorMax: Double = Double.NEGATIVE_INFINITY
    private var rangeSum: Double = 0.0
    private var rangeCount: Int = 0

    /** 记录一条核算结果。
     *  为什么错误条目也计入 total：通过率是注记质量的核心指标，
     *  分母必须包含全部提交，不能只统计成功项。 */
    fun record(result: SteelyardFormResult) {
        total += 1
        if (result.ok) {
            okCount += 1
            relErrorSum += result.relativeError
            if (result.relativeError < relErrorMin) relErrorMin = result.relativeError
            if (result.relativeError > relErrorMax) relErrorMax = result.relativeError
            rangeSum += result.rangeMax
            rangeCount += 1
        } else {
            errorCount += 1
            val prior = errorCodeCount[result.code] ?: 0
            errorCodeCount[result.code] = prior + 1
        }
    }

    /** 批量记录：逐条委托 [record]，保持与单条一致的统计口径。 */
    fun recordAll(results: List<SteelyardFormResult>) {
        results.forEach { record(it) }
    }

    /** 通过率：通过条数 / 总条数；无记录时回落 0.0，避免除零。 */
    fun passRate(): Double {
        if (total == 0) return 0.0
        return okCount.toDouble() / total.toDouble()
    }

    /** 平均相对误差：只对通过条目取均值；无通过条目时回落 0.0。 */
    fun averageRelativeError(): Double {
        if (okCount == 0) return 0.0
        return relErrorSum / okCount.toDouble()
    }

    /** 平均量程：只对通过条目取均值；无通过条目时回落 0.0。 */
    fun averageRange(): Double {
        if (rangeCount == 0) return 0.0
        return rangeSum / rangeCount.toDouble()
    }

    /** 最小相对误差：无通过条目时回落 0.0，不向外暴露无穷大。 */
    fun minRelativeError(): Double {
        return if (okCount == 0) 0.0 else relErrorMin
    }

    /** 最大相对误差：无通过条目时回落 0.0。 */
    fun maxRelativeError(): Double {
        return if (okCount == 0) 0.0 else relErrorMax
    }

    /** 指定错误码出现次数；未出现回落 0。 */
    fun errorCountOf(code: Int): Int {
        return errorCodeCount[code] ?: 0
    }

    /** 当前错误码分布的不可变快照，防止外部回写内部 Map。 */
    fun errorDistribution(): Map<Int, Int> {
        return errorCodeCount.toMap()
    }

    /** 导出只读快照：测试与注记层比对时取快照，不持有本对象的可变状态。 */
    fun snapshot(): SteelyardFormStatsSnapshot {
        return SteelyardFormStatsSnapshot(
            total = total,
            okCount = okCount,
            errorCount = errorCount,
            passRate = passRate(),
            averageRelativeError = averageRelativeError(),
            minRelativeError = minRelativeError(),
            maxRelativeError = maxRelativeError(),
            averageRange = averageRange(),
            errorDistribution = errorCodeCount.toMap()
        )
    }

    /** 清空累计：用于一轮注记结束后重新开账，复位所有极值与合计。 */
    fun reset() {
        total = 0
        okCount = 0
        errorCount = 0
        errorCodeCount.clear()
        relErrorSum = 0.0
        relErrorMin = Double.POSITIVE_INFINITY
        relErrorMax = Double.NEGATIVE_INFINITY
        rangeSum = 0.0
        rangeCount = 0
    }

    /** 与另一统计对象合并：合计项相加，极值取两端，错误分布按码累加。
     *  适用条件：两份统计来自同一核算口径；合并后本对象被更新，另一对象不变。 */
    fun merge(other: SteelyardFormStats) {
        total += other.total
        okCount += other.okCount
        errorCount += other.errorCount
        relErrorSum += other.relErrorSum
        rangeSum += other.rangeSum
        rangeCount += other.rangeCount
        if (other.okCount > 0) {
            if (other.relErrorMin < relErrorMin) relErrorMin = other.relErrorMin
            if (other.relErrorMax > relErrorMax) relErrorMax = other.relErrorMax
        }
        other.errorCodeCount.forEach { (code, count) ->
            errorCodeCount[code] = (errorCodeCount[code] ?: 0) + count
        }
    }
}

/** 统计只读快照：字段全部为 val，导出后不可被回写。 */
data class SteelyardFormStatsSnapshot(
    val total: Int,
    val okCount: Int,
    val errorCount: Int,
    val passRate: Double,
    val averageRelativeError: Double,
    val minRelativeError: Double,
    val maxRelativeError: Double,
    val averageRange: Double,
    val errorDistribution: Map<Int, Int>
) {
    /** 是否为空账：总条数为零即空账，供空态界面判断。 */
    fun isEmpty(): Boolean = total == 0

    /** 出错最多的错误码；空账回落 0。 */
    fun topErrorCode(): Int {
        if (errorDistribution.isEmpty()) return 0
        return errorDistribution.entries.maxByOrNull { it.value }?.key ?: 0
    }
}
