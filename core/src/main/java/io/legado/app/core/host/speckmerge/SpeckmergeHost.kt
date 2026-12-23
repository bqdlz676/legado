package io.legado.app.core.host.speckmerge

/**
 * 斑纹压印·粘连合并宿主（纯 JVM，可单测；全程整数，除法前先判零）。
 *
 * 判定口径：
 * - 先判时刻、半径、坐标、批容量合法性，非法落 Failed，不抛异常；
 * - 两斑粘连当且仅当中心距严格小于半径和；用平方比较 dist² < (r₁+r₂)²，不开方；
 * - 逐对累计需合并对数；粘连对并入同一连通分量，分量数即合并后斑数；
 * - 批内无粘连为 Ready，有粘连为 Degraded。
 */
class SpeckmergeHost {

    /** 单批斑点数上限。 */
    private val maxSpots: Int = 64

    /** 单斑半径上限。 */
    private val maxRadius: Int = 64

    /** 坐标单边绝对值上限。 */
    private val maxCoord: Int = 256

    /** 当前入批斑点；未入批为空表。 */
    private var batch: List<SpeckSpot> = emptyList()

    /** 初始占位面孔：未入批。 */
    var state: SpeckmergeFace = emptyFace()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SpeckmergeStage = SpeckmergeStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SpeckmergeMark = SpeckmergeMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SpeckmergeStats = SpeckmergeStats.Empty
        private set

    /** 是否完成过至少一次合法入批。 */
    private var joinedOnce: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: SpeckmergeEvent): SpeckmergeFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SpeckmergeEvent.Join -> onJoin(event.spots, event.nowMs)
            SpeckmergeEvent.Reset -> onReset()
        }
    }

    /** 一批斑点入批，装配对应面孔。 */
    fun join(spots: List<SpeckSpot>, nowMs: Long): SpeckmergeFace {
        if (nowMs < 0L) {
            return markInvalid("negative-time", "join time is negative")
        }
        if (spots.size > maxSpots) {
            return markInvalid("batch-overflow", "batch size must be 1..64")
        }
        for (s in spots) {
            if (s.radius < 0 || s.radius > maxRadius) {
                return markInvalid("radius-illegal", "radius must be 0..64")
            }
            if (s.x < -maxCoord || s.x > maxCoord || s.y < -maxCoord || s.y > maxCoord) {
                return markInvalid("coord-out-of-range", "coordinate must be -256..256")
            }
        }

        if (spots.isEmpty()) {
            state = emptyFace()
            lastMark = SpeckmergeMark.EMPTY
            lastHint = "empty-batch"
            stage = SpeckmergeStage.Empty
            reason = ""
            return state
        }
        joinedOnce = true
        batch = spots.toList()

        val parent = IntArray(spots.size) { it }
        var stuckPairs = 0

        var i = 0
        while (i < spots.size) {
            var j = i + 1
            while (j < spots.size) {
                if (pairStuck(spots[i], spots[j])) {
                    stuckPairs++
                    union(parent, i, j)
                }
                j++
            }
            i++
        }

        val components = countComponents(parent)
        val stuck = stuckPairs > 0
        val face = SpeckmergeFace(
            spotCount = spots.size,
            stuckPairCount = stuckPairs,
            mergedSpotCount = components,
            copyKey = if (stuck) "speckmerge.fused" else "speckmerge.separate",
            prompt = "${spots.size} 斑，粘连 $stuckPairs 对，合并后 $components 斑",
        )
        state = face

        if (stuck) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = SpeckmergeMark.DEGRADED
            lastHint = "fused"
        } else {
            stats = stats.copy(finishedCount = stats.finishedCount + 1)
            lastMark = SpeckmergeMark.READY
            lastHint = ""
        }
        refreshStage()
        return state
    }

    /** 两斑是否粘连：中心距严格小于半径和；平方整数比较，乘积走 Long。 */
    fun pairStuck(a: SpeckSpot, b: SpeckSpot): Boolean {
        val dx = a.x.toLong() - b.x.toLong()
        val dy = a.y.toLong() - b.y.toLong()
        val dist2 = dx * dx + dy * dy
        val radiusSum = a.radius.toLong() + b.radius.toLong()
        val sum2 = radiusSum * radiusSum
        return dist2 < sum2
    }

    /** 取指定序号斑点；越界返回占位零斑，不抛异常。 */
    fun spotAt(index: Int): SpeckSpot {
        if (index < 0 || index >= batch.size) return SpeckSpot(0, 0, 0)
        return batch[index]
    }

    private fun onJoin(spots: List<SpeckSpot>, nowMs: Long): SpeckmergeFace =
        join(spots, nowMs)

    private fun union(parent: IntArray, a: Int, b: Int) {
        val ra = find(parent, a)
        val rb = find(parent, b)
        if (ra != rb) parent[ra] = rb
    }

    private fun find(parent: IntArray, i: Int): Int {
        var p = i
        while (parent[p] != p) {
            parent[p] = parent[parent[p]]
            p = parent[p]
        }
        return p
    }

    private fun countComponents(parent: IntArray): Int {
        var roots = 0
        var k = 0
        while (k < parent.size) {
            if (find(parent, k) == k) roots++
            k++
        }
        return roots
    }

    private fun markInvalid(hint: String, cause: String): SpeckmergeFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = SpeckmergeMark.INVALID
        lastHint = hint
        stage = SpeckmergeStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): SpeckmergeFace {
        state = emptyFace()
        batch = emptyList()
        joinedOnce = false
        stage = SpeckmergeStage.Empty
        reason = ""
        lastMark = SpeckmergeMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == SpeckmergeStage.Failed) return
        stage = when {
            stats.clampedCount > 0 -> SpeckmergeStage.Degraded
            !joinedOnce -> SpeckmergeStage.Empty
            else -> SpeckmergeStage.Ready
        }
    }

    private fun emptyFace(): SpeckmergeFace = SpeckmergeFace(
        spotCount = 0,
        stuckPairCount = 0,
        mergedSpotCount = 0,
        copyKey = "",
        prompt = "",
    )
}
