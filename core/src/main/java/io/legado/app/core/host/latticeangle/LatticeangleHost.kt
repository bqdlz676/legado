package io.legado.app.core.host.latticeangle

import kotlin.math.max
import kotlin.math.min

/**
 * 菱格压印 · 角度测算状态机迁移器（纯 JVM 整数，可单测）。
 *
 * 迁移要点（对应派单主题：菱角与边长 → 对角线长、是否过扁、建议角）：
 * - 余弦按 0..180 度千分比整数查表，不引入任何浮点；
 * - 由余弦定理：短对角² = 2·边²·(1 - cos)，长对角² = 2·边²·(1 + cos)，配整数开方取整；
 * - 短对角线 < 边长判过扁；过扁建议角回正到 60 度；0 / 180 度为退化形态落 Degraded；
 * - 边长为 0 落 [AngleStage.Empty]，边长为负或角度越界落 [AngleStage.Failed]。
 */
class LatticeangleHost {

    /** 当前测算快照（不可变，外部只读）。 */
    var state: AngleLayout = AngleLayout(
        edge = 0,
        angle = 0,
        acute = 0,
        diagShort = 0,
        diagLong = 0,
        flat = false,
        suggestAngle = 0,
        nowMs = 0L,
    )
        private set

    /** 宿主显式状态。 */
    var stage: AngleStage = AngleStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串哨兵，不做 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: AngleVerdict = AngleVerdict.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: LatticeangleStats = LatticeangleStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: AngleEvent): AngleLayout {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is AngleEvent.Measure -> onMeasure(event.edge, event.angle, event.nowMs)
            is AngleEvent.Fault -> onFault(event.reason, event.nowMs)
            AngleEvent.Reset -> onReset()
        }
        return state
    }

    private fun onMeasure(edge: Int, angle: Int, nowMs: Long) {
        if (edge == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, measureCount = stats.measureCount + 1)
            stage = AngleStage.Empty
            lastMark = AngleVerdict.INVALID
            reason = ""
            publish(0, angle, 0, 0, 0, flat = false, suggest = 0, nowMs)
            return
        }
        if (edge < 0 || angle < 0 || angle > 180) {
            stats = stats.copy(failedCount = stats.failedCount + 1, measureCount = stats.measureCount + 1)
            stage = AngleStage.Failed
            lastMark = AngleVerdict.INVALID
            reason = "edge or angle out of range"
            publish(edge, angle, 0, 0, 0, flat = false, suggest = 0, nowMs)
            return
        }
        val cosA = COS_PERMILLE[angle]
        val twice = 2L * edge * edge
        val qShort = twice * (1000 - cosA) / 1000
        val qLong = twice * (1000 + cosA) / 1000
        val rawShort = isqrt(qShort)
        val rawLong = isqrt(qLong)
        val diagShort = min(rawShort, rawLong)
        val diagLong = max(rawShort, rawLong)
        val flat = diagShort < edge
        val degenerate = angle == 0 || angle == 180
        val acute = if (angle <= 90) angle else 180 - angle
        val suggest = if (flat) SUGGEST_NORMAL else angle
        stats = stats.copy(
            measureCount = stats.measureCount + 1,
            flatCount = stats.flatCount + if (flat) 1 else 0,
        )
        stage = when {
            degenerate -> AngleStage.Degraded
            flat -> AngleStage.Degraded
            else -> AngleStage.Ready
        }
        lastMark = when {
            degenerate -> AngleVerdict.DEGRADED
            flat -> AngleVerdict.FLAT
            else -> AngleVerdict.PLAIN
        }
        reason = ""
        publish(edge, angle, acute, diagShort, diagLong, flat, suggest, nowMs)
    }

    private fun onFault(reason: String, nowMs: Long) {
        stats = stats.copy(failedCount = stats.failedCount + 1)
        stage = AngleStage.Failed
        lastMark = AngleVerdict.INVALID
        this.reason = reason
        publish(0, 0, 0, 0, 0, flat = false, suggest = 0, nowMs)
    }

    private fun onReset() {
        stage = AngleStage.Empty
        lastMark = AngleVerdict.PLAIN
        reason = ""
        publish(0, 0, 0, 0, 0, flat = false, suggest = 0, nowMs = 0L)
    }

    private fun publish(
        edge: Int,
        angle: Int,
        acute: Int,
        diagShort: Int,
        diagLong: Int,
        flat: Boolean,
        suggest: Int,
        nowMs: Long,
    ) {
        state = AngleLayout(
            edge = edge,
            angle = angle,
            acute = acute,
            diagShort = diagShort,
            diagLong = diagLong,
            flat = flat,
            suggestAngle = suggest,
            nowMs = nowMs,
        )
    }

    /** 整数向下开方（牛顿迭代，纯整数运算）。 */
    private fun isqrt(n: Long): Int {
        if (n <= 0L) return 0
        var x = n
        var y = (x + 1L) / 2L
        while (y < x) {
            x = y
            y = (x + n / x) / 2L
        }
        return x.toInt()
    }

    private companion object {
        /** 过扁时回正的标准角（度）。 */
        const val SUGGEST_NORMAL = 60

        /** cos(a°) × 1000 四舍五入查表，下标即角度 0..180。 */
        val COS_PERMILLE: IntArray = intArrayOf(
            1000, 1000, 999, 999, 998, 996, 995, 993, 990, 988,
            985, 982, 978, 974, 970, 966, 961, 956, 951, 946,
            940, 934, 927, 921, 914, 906, 899, 891, 883, 875,
            866, 857, 848, 839, 829, 819, 809, 799, 788, 777,
            766, 755, 743, 731, 719, 707, 695, 682, 669, 656,
            643, 629, 616, 602, 588, 574, 559, 545, 530, 515,
            500, 485, 469, 454, 438, 423, 407, 391, 375, 358,
            342, 326, 309, 292, 276, 259, 242, 225, 208, 191,
            174, 156, 139, 122, 105, 87, 70, 52, 35, 17,
            0, -17, -35, -52, -70, -87, -105, -122, -139, -156,
            -174, -191, -208, -225, -242, -259, -276, -292, -309, -326,
            -342, -358, -375, -391, -407, -423, -438, -454, -469, -485,
            -500, -515, -530, -545, -559, -574, -588, -602, -616, -629,
            -643, -656, -669, -682, -695, -707, -719, -731, -743, -755,
            -766, -777, -788, -799, -809, -819, -829, -839, -848, -857,
            -866, -875, -883, -891, -899, -906, -914, -921, -927, -934,
            -940, -946, -951, -956, -961, -966, -970, -974, -978, -982,
            -985, -988, -990, -993, -995, -996, -998, -999, -999, -1000,
            -1000,
        )
    }
}
