package io.legado.app.core.host.speckseed

/**
 * 斑纹压印·布点宿主（纯 JVM，可单测；全程整数，除法前先判零）。
 *
 * 判定口径：
 * - 先判时刻、斑数、模版宽高合法性，非法落 Failed，不抛异常；
 * - 每枚斑点由种子、序号经线性同余混叠推导 x/y，同种子同模版可复现；
 * - 与已落位斑点坐标重合时重抽一次；第二次仍重合则该斑作废，不计有效；
 * - 有效斑数 = 两次抽取内成功落位的斑点；有作废即降级。
 */
class SpeckseedHost {

    /** 单次布点斑数上限。 */
    private val maxCount: Int = 256

    /** 模版单边尺寸上限。 */
    private val maxDim: Int = 256

    /** 当前布点扁平化存储；未布点为空表。 */
    private var placed: List<SpeckPoint> = emptyList()

    private var templateWidth: Int = 0
    private var templateHeight: Int = 0

    /** 初始占位面孔：未布点。 */
    var state: SpeckseedFace = emptyFace()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SpeckseedStage = SpeckseedStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SpeckseedMark = SpeckseedMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SpeckseedStats = SpeckseedStats.Empty
        private set

    /** 是否完成过至少一次合法布点。 */
    private var seededOnce: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: SpeckseedEvent): SpeckseedFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SpeckseedEvent.Scatter -> onScatter(event.seed, event.count, event.width, event.height, event.nowMs)
            SpeckseedEvent.Reset -> onReset()
        }
    }

    /** 一次布点，装配对应面孔。 */
    fun scatter(seed: Long, count: Int, width: Int, height: Int, nowMs: Long): SpeckseedFace {
        if (nowMs < 0L) {
            return markInvalid("negative-time", "scatter time is negative")
        }
        if (count <= 0 || count > maxCount) {
            return markInvalid("count-out-of-range", "count must be 1..256")
        }
        if (width <= 0 || width > maxDim || height <= 0 || height > maxDim) {
            return markInvalid("dim-out-of-range", "width and height must be 1..256")
        }
        seededOnce = true

        var rng = seed xor -7046029254386353131L
        if (rng == 0L) rng = 0x2545F4914F6CDD1DL

        val bag = ArrayList<SpeckPoint>()
        var retryCount = 0
        var rejectedCount = 0

        repeat(count) {
            var x = nextInBound(rng, width)
            var y = nextInBound(rng, height)
            rng = lcg(rng)
            var retried = false
            if (collides(bag, x, y)) {
                retryCount++
                retried = true
                x = nextInBound(rng, width)
                y = nextInBound(rng, height)
                rng = lcg(rng)
                if (collides(bag, x, y)) {
                    rejectedCount++
                    return@repeat
                }
            }
            bag.add(SpeckPoint(x = x, y = y, retried = retried))
        }

        placed = bag
        templateWidth = width
        templateHeight = height

        val face = SpeckseedFace(
            seed = seed,
            requestedCount = count,
            width = width,
            height = height,
            validCount = bag.size,
            retryCount = retryCount,
            rejectedCount = rejectedCount,
            spots = bag.toList(),
            copyKey = if (rejectedCount > 0) "speckseed.sparse" else "speckseed.steady",
            prompt = "种子 $seed，请求 $count 斑，落位 ${bag.size}",
        )
        state = face

        if (rejectedCount > 0) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + rejectedCount)
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = SpeckseedMark.DEGRADED
            lastHint = "rejected"
        } else {
            stats = stats.copy(finishedCount = stats.finishedCount + 1)
            lastMark = SpeckseedMark.READY
            lastHint = ""
        }
        refreshStage()
        return state
    }

    /** 取指定序号斑点；越界返回占位零斑，不抛异常。 */
    fun spotAt(index: Int): SpeckPoint {
        if (index < 0 || index >= placed.size) return SpeckPoint(-1, -1, false)
        return placed[index]
    }

    private fun onScatter(seed: Long, count: Int, width: Int, height: Int, nowMs: Long): SpeckseedFace =
        scatter(seed, count, width, height, nowMs)

    /** 线性同余推进：同种子同序号序列稳定复现，不取系统钟。 */
    private fun lcg(rng: Long): Long =
        rng * 6364136223846793005L + 1442695040888963407L

    /** 在 [0, bound) 内取整数坐标；bound 已由调用方判正。 */
    private fun nextInBound(rng: Long, bound: Int): Int {
        val h = rng ushr 33
        return (h % bound.toLong()).toInt()
    }

    /** 与已落位斑点同坐标即重合。 */
    private fun collides(bag: List<SpeckPoint>, x: Int, y: Int): Boolean {
        var i = 0
        while (i < bag.size) {
            if (bag[i].x == x && bag[i].y == y) return true
            i++
        }
        return false
    }

    private fun markInvalid(hint: String, cause: String): SpeckseedFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = SpeckseedMark.INVALID
        lastHint = hint
        stage = SpeckseedStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): SpeckseedFace {
        state = emptyFace()
        placed = emptyList()
        templateWidth = 0
        templateHeight = 0
        seededOnce = false
        stage = SpeckseedStage.Empty
        reason = ""
        lastMark = SpeckseedMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == SpeckseedStage.Failed) return
        stage = when {
            stats.clampedCount > 0 -> SpeckseedStage.Degraded
            !seededOnce -> SpeckseedStage.Empty
            else -> SpeckseedStage.Ready
        }
    }

    private fun emptyFace(): SpeckseedFace = SpeckseedFace(
        seed = 0L,
        requestedCount = 0,
        width = 0,
        height = 0,
        validCount = 0,
        retryCount = 0,
        rejectedCount = 0,
        spots = emptyList(),
        copyKey = "",
        prompt = "",
    )
}
