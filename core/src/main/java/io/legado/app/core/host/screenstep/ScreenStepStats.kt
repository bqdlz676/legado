package io.legado.app.core.host.screenstep

import kotlin.math.max
import kotlin.math.min

// 统计件：折叠历次落阶为不可变快照。data class 自带 copy/equals/hashCode，
// 按规程不手写；快照不可变，界面拿到后不会被后续记录改写。

/**
 * 遮蔽阶统计快照。
 * 五阶各计一次数，另记失败总数与失败分列；保留末次档位与透光率极值，
 * 供自检与界面概览使用，不保存历史序列。
 */
data class ScreenStepStats(
    // 全透次数
    val countTransparent: Int,
    // 半透次数
    val countSemi: Int,
    // 微遮次数
    val countSlight: Int,
    // 重遮次数
    val countHeavy: Int,
    // 不透次数
    val countOpaque: Int,
    // 失败总次数
    val failed: Int,
    // 脏值失败次数
    val errNan: Int,
    // 越界失败次数
    val errRange: Int,
    // 末次档位展示名；空态为空串
    val lastRankLabel: String,
    // 末次透光率；空态为 0
    val lastTransparency: Double,
    // 合法落阶次数
    val ranked: Int,
    // 透光率累计求和（求平均用）
    val transparencySum: Double,
    // 历史最低透光率；空态为 0
    val minTransparency: Double,
    // 历史最高透光率；空态为 0
    val maxTransparency: Double
) {

    /** 返回自身作为快照：data class 不可变，引用即快照。 */
    fun snapshot(): ScreenStepStats = this

    /** 平均透光率：累计和除以合法次数；无样本返回 0，不抛除零异常。 */
    fun averageTransparency(): Double {
        return if (ranked > 0) transparencySum / ranked else 0.0
    }

    /** 五阶命中总数（等于 ranked），便于界面直接核对分档求和。 */
    fun rankedTotal(): Int {
        return countTransparent + countSemi + countSlight + countHeavy + countOpaque
    }

    /** 失败率：失败次数 / 总记录数；无样本返回 0，不抛除零异常。 */
    fun failureRate(): Double {
        val total = ranked + failed
        return if (total > 0) failed.toDouble() / total else 0.0
    }

    companion object {
        // 空态基准：计数归零、末档为空串、极值为 0
        val Empty = ScreenStepStats(
            countTransparent = 0,
            countSemi = 0,
            countSlight = 0,
            countHeavy = 0,
            countOpaque = 0,
            failed = 0,
            errNan = 0,
            errRange = 0,
            lastRankLabel = "",
            lastTransparency = 0.0,
            ranked = 0,
            transparencySum = 0.0,
            minTransparency = 0.0,
            maxTransparency = 0.0
        )
    }
}

/**
 * 统计折叠器：逐条并入落阶结果。
 * 对外只暴露 snapshot()，调用方拿不到可变中间态。
 */
class ScreenStepStatsRecorder {

    // 当前累计位置
    private var current: ScreenStepStats = ScreenStepStats.Empty

    /** 并入一次合法落阶：按档位分列计数，更新极值与求和。 */
    fun recordRanked(result: ScreenStepResult) {
        val minT = if (current.ranked == 0) result.transparency else min(current.minTransparency, result.transparency)
        val maxT = if (current.ranked == 0) result.transparency else max(current.maxTransparency, result.transparency)
        current = when (result.rank) {
            ScreenStepRank.TRANSPARENT -> current.copy(
                countTransparent = current.countTransparent + 1,
                lastRankLabel = result.rank.label,
                lastTransparency = result.transparency,
                ranked = current.ranked + 1,
                transparencySum = current.transparencySum + result.transparency,
                minTransparency = minT,
                maxTransparency = maxT
            )
            ScreenStepRank.SEMI -> current.copy(
                countSemi = current.countSemi + 1,
                lastRankLabel = result.rank.label,
                lastTransparency = result.transparency,
                ranked = current.ranked + 1,
                transparencySum = current.transparencySum + result.transparency,
                minTransparency = minT,
                maxTransparency = maxT
            )
            ScreenStepRank.SLIGHT -> current.copy(
                countSlight = current.countSlight + 1,
                lastRankLabel = result.rank.label,
                lastTransparency = result.transparency,
                ranked = current.ranked + 1,
                transparencySum = current.transparencySum + result.transparency,
                minTransparency = minT,
                maxTransparency = maxT
            )
            ScreenStepRank.HEAVY -> current.copy(
                countHeavy = current.countHeavy + 1,
                lastRankLabel = result.rank.label,
                lastTransparency = result.transparency,
                ranked = current.ranked + 1,
                transparencySum = current.transparencySum + result.transparency,
                minTransparency = minT,
                maxTransparency = maxT
            )
            ScreenStepRank.OPAQUE -> current.copy(
                countOpaque = current.countOpaque + 1,
                lastRankLabel = result.rank.label,
                lastTransparency = result.transparency,
                ranked = current.ranked + 1,
                transparencySum = current.transparencySum + result.transparency,
                minTransparency = minT,
                maxTransparency = maxT
            )
        }
    }

    /** 并入一次失败：按错误码分列计数。 */
    fun recordFailed(err: ScreenStepErr) {
        current = when (err) {
            ScreenStepErr.TRANSPARENCY_NAN -> current.copy(failed = current.failed + 1, errNan = current.errNan + 1)
            ScreenStepErr.OUT_OF_RANGE -> current.copy(failed = current.failed + 1, errRange = current.errRange + 1)
            ScreenStepErr.OK -> current
        }
    }

    /** 读取当前快照。 */
    fun snapshot(): ScreenStepStats = current.snapshot()

    /** 复位到空态基准。 */
    fun reset() {
        current = ScreenStepStats.Empty
    }
}
