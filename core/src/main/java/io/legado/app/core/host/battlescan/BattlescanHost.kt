package io.legado.app.core.host.battlescan

import kotlin.math.hypot
import kotlin.math.max

/**
 * 战场态势扫描宿主（纯 JVM，无 IO / 协程 / 日志 / 随机 / 系统时钟）。
 *
 * 规则口径：
 * - 交战只在异侧单位之间成立；距离为欧氏距离，任一单位射程覆盖该距离即接敌。
 * - 交战对按距离升序排出接敌顺序；同距按左翼标识、右翼标识依次排序。
 * - 空批次、单侧无单位、无交战对均落 [BattlescanState.Empty]，链路正常。
 * - 标识空 / 重复、射程为负、坐标非有限值判非法，落 [BattlescanState.Failed]，不静默兜底。
 * - 交战对超过上限的部分记入 [BattlescanState.Degraded.clipped]，发出表按上限截断。
 */
sealed interface BattlescanState {

    /** 正常出交战表，未触发截断。 */
    data class Ready(
        val engagements: List<Engagement>,
        val pairCount: Int,
    ) : BattlescanState

    /** 出表正常，但交战对超出上限；[clipped] 为被截掉的对数，[pairCount] 为全量对数。 */
    data class Degraded(
        val engagements: List<Engagement>,
        val clipped: Int,
        val pairCount: Int,
    ) : BattlescanState

    /** 批次为空、单侧无单位或无交战对，链路正常。 */
    data object Empty : BattlescanState

    /** 入参非法：携带可读原因，等待下一次扫描恢复。 */
    data class Failed(
        val reason: String,
    ) : BattlescanState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [BattlescanState] 一一对应。 */
enum class BattlescanStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 扫描宿主：一次 [scan] 调用迁移一次状态；统计只读累计，不参与交战判定。
 */
class BattlescanHost {

    private var stats: BattlescanStats = BattlescanStats.Empty

    private var state: BattlescanState = BattlescanState.Empty

    /**
     * 扫描 [units]，调用时刻 [nowMs] 由外部传入。返回迁移后的状态；非法入参不抛异常，落 Failed。
     */
    fun scan(units: List<ScanUnit>, nowMs: Long): BattlescanState {
        stats = stats.bumpProbe(nowMs)
        val invalid = validate(units)
        if (invalid != null) {
            state = BattlescanState.Failed(invalid)
            stats = stats.bumpMiss()
            return state
        }
        if (units.isEmpty()) {
            state = BattlescanState.Empty
            stats = stats.bumpMiss()
            return state
        }
        val left = units.filter { it.side == UnitSide.Left }
        val right = units.filter { it.side == UnitSide.Right }
        if (left.isEmpty() || right.isEmpty()) {
            state = BattlescanState.Empty
            stats = stats.bumpMiss()
            return state
        }
        val pairs = mutableListOf<Engagement>()
        for (l in left) {
            for (r in right) {
                val distance = hypot(l.x - r.x, l.y - r.y)
                if (distance <= l.range || distance <= r.range) {
                    pairs.add(Engagement(l.id, r.id, distance, max(l.range, r.range)))
                }
            }
        }
        if (pairs.isEmpty()) {
            state = BattlescanState.Empty
            stats = stats.bumpMiss()
            return state
        }
        pairs.sortWith(compareBy({ it.distance }, { it.leftId }, { it.rightId }))
        val clipped = max(0, pairs.size - MAX_PAIRS)
        val kept = if (pairs.size > MAX_PAIRS) pairs.subList(0, MAX_PAIRS) else pairs
        state = if (clipped > 0) {
            BattlescanState.Degraded(kept.toList(), clipped, pairs.size)
        } else {
            BattlescanState.Ready(kept.toList(), pairs.size)
        }
        stats = stats.bumpHit(kept.size)
        return state
    }

    /** 当前状态只读副本：外部拿不到可变引用，状态迁移只经 scan 收口一处。 */
    fun state(): BattlescanState = state

    /** 当前宿主显式状态：由内部状态映射出枚举供壳层分流，外部不直接改写状态机。 */
    fun stage(): BattlescanStage = when (state) {
        is BattlescanState.Ready -> BattlescanStage.Ready
        is BattlescanState.Degraded -> BattlescanStage.Degraded
        is BattlescanState.Empty -> BattlescanStage.Empty
        is BattlescanState.Failed -> BattlescanStage.Failed
    }

    /** 当前累计统计只读快照：计数字段不可变，调用方拿到副本不会反向改动宿主累计。 */
    fun stats(): BattlescanStats = stats

    private fun validate(units: List<ScanUnit>): String? {
        val seen = mutableSetOf<String>()
        for (u in units) {
            if (u.id.isBlank()) return "unit id must not be blank"
            if (!seen.add(u.id)) return "duplicate unit id: ${u.id}"
            if (u.range < 0.0) return "unit ${u.id} range negative: ${u.range}"
            if (!u.x.isFinite() || !u.y.isFinite() || !u.range.isFinite()) {
                return "unit ${u.id} coordinate or range not finite"
            }
        }
        return null
    }

    companion object {
        private const val MAX_PAIRS = 32
    }
}
