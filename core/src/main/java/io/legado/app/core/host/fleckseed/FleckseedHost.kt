package io.legado.app.core.host.fleckseed

/**
 * 金屑撒落迁移器（纯 JVM，可单测；全程整数，除法前先判零，乘法走 Long）。
 *
 * 判定口径：
 * - 先判时刻、总数、宽高合法性，非法落 Failed，不抛异常；
 * - 每片坐标由种子经线性同余（LCG）整数混叠推导，同种子同尺寸可复现；
 * - 原始坐标落在两倍宽高内，超出纸面单边即记回绕，并按模回绕到纸面内；
 * - 去重片数 = 不同 (x, y) 点位个数；回绕逾四分一或重复点位逾四分一判需重排。
 */
class FleckseedHost {

    /** 纸面单边最大尺寸（刻度）。 */
    private val maxDim: Int = 1024

    /** 金屑坐标扁平化存储；未撒屑时为空数组。 */
    private var xs: IntArray = IntArray(0)
    private var ys: IntArray = IntArray(0)
    private var wraps: BooleanArray = BooleanArray(0)

    private var paperWidth: Int = 0
    private var paperHeight: Int = 0

    /** 初始占位面孔：未撒屑。 */
    var state: FleckseedFace = emptyFace()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FleckseedStage = FleckseedStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FleckseedMark = FleckseedMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FleckseedStats = FleckseedStats.Empty
        private set

    /** 是否完成过至少一次合法撒屑。 */
    private var seededOnce: Boolean = false

    /** 事件入口：每条事件先累计 eventTotal，再按撒屑或 Reset 分发；
     *  计数与收口在同一处，避免漏计事件或把复位误当成一次撒屑结论。 */
    fun dispatch(event: FleckseedEvent): FleckseedFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FleckseedEvent.Seed -> seed(event.seed, event.total, event.width, event.height, event.nowMs)
            FleckseedEvent.Reset -> onReset()
        }
    }

    /** 一次撒屑，装配对应面孔。 */
    fun seed(seed: Long, total: Int, width: Int, height: Int, nowMs: Long): FleckseedFace {
        if (nowMs < 0L) {
            return markInvalid("negative-time", "seed time is negative")
        }
        if (total < 0) {
            return markInvalid("total-negative", "total must not be negative")
        }
        if (width <= 0 || width > maxDim || height <= 0 || height > maxDim) {
            return markInvalid("dim-out-of-range", "width and height must be 1..1024")
        }
        if (total == 0) {
            seededOnce = false
            stats = stats.copy(placeholderCount = stats.placeholderCount + 1)
            val face = FleckseedFace(
                seed = seed,
                total = 0,
                width = width,
                height = height,
                placedCount = 0,
                wrapCount = 0,
                dedupCount = 0,
                copyKey = "fleckseed.empty",
                prompt = "种子 $seed，纸面 ${width}×$height，尚无金屑",
            )
            state = face
            stage = FleckseedStage.Empty
            reason = ""
            lastMark = FleckseedMark.EMPTY
            lastHint = "total-zero"
            return state
        }
        seededOnce = true

        val coords = IntArray(total)
        val ysOut = IntArray(total)
        val wrapOut = BooleanArray(total)
        val seen = HashSet<Long>()
        var wrapCount = 0
        var dedup = 0
        var s = seed xor -7046029254386353131L
        val rangeX = width * 2
        val rangeY = height * 2

        for (i in 0 until total) {
            s = lcgNext(s)
            val rawX = ((s ushr 32).toInt() and 0xFFFF) % rangeX
            s = lcgNext(s)
            val rawY = ((s ushr 32).toInt() and 0xFFFF) % rangeY
            val x = rawX % width
            val y = rawY % height
            val wrapped = rawX >= width || rawY >= height
            coords[i] = x
            ysOut[i] = y
            wrapOut[i] = wrapped
            if (wrapped) wrapCount++
            val key = x.toLong() * height.toLong() + y.toLong()
            if (seen.add(key)) dedup++
        }

        xs = coords
        ys = ysOut
        wraps = wrapOut
        paperWidth = width
        paperHeight = height

        val reorderNeeded = wrapCount * 4 > total || dedup * 4 < total
        val face = FleckseedFace(
            seed = seed,
            total = total,
            width = width,
            height = height,
            placedCount = total,
            wrapCount = wrapCount,
            dedupCount = dedup,
            copyKey = if (reorderNeeded) "fleckseed.reorder" else "fleckseed.steady",
            prompt = "种子 $seed，撒落 $total 片，回绕 $wrapCount，去重 $dedup",
        )
        state = face

        if (reorderNeeded) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = FleckseedMark.DEGRADED
            lastHint = "reorder"
        } else {
            stats = stats.copy(finishedCount = stats.finishedCount + 1)
            lastMark = FleckseedMark.READY
            lastHint = ""
        }
        refreshStage()
        return state
    }

    /** 取第 index 片金屑落点；越界或未撒屑返回空白记录，不返 null。 */
    fun flakeAt(index: Int): Fleck {
        if (index < 0 || index >= xs.size) return Fleck(0, 0, false)
        return Fleck(xs[index], ys[index], wraps[index])
    }

    /** 线性同余下一步：常数取 Numerica LCG 套件，纯整数运算。 */
    private fun lcgNext(s: Long): Long {
        return s * 6364136223846793005L + 1442695040888963407L
    }

    private fun markInvalid(hint: String, cause: String): FleckseedFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = FleckseedMark.INVALID
        lastHint = hint
        stage = FleckseedStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): FleckseedFace {
        state = emptyFace()
        xs = IntArray(0)
        ys = IntArray(0)
        wraps = BooleanArray(0)
        paperWidth = 0
        paperHeight = 0
        seededOnce = false
        stage = FleckseedStage.Empty
        reason = ""
        lastMark = FleckseedMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == FleckseedStage.Failed) return
        stage = when {
            stats.clampedCount > 0 -> FleckseedStage.Degraded
            !seededOnce -> FleckseedStage.Empty
            else -> FleckseedStage.Ready
        }
    }

    private fun emptyFace(): FleckseedFace = FleckseedFace(
        seed = 0L,
        total = 0,
        width = 0,
        height = 0,
        placedCount = 0,
        wrapCount = 0,
        dedupCount = 0,
        copyKey = "",
        prompt = "",
    )
}
