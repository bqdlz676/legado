package io.legado.app.core.host.sealrot

/**
 * 落章倾斜角状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO、不碰平台类型）。
 *
 * 判定口径：
 * - 角度合法区间 [-15, 15]，越界落 Failed；宽高小于等于 0 落 Failed，大于上限夹紧。
 * - 三角函数取定点表（×1000，整数），外接框 bw = (w·cos + h·|sin|)/1000，
 *   bh = (w·|sin| + h·cos)/1000；除法前先判零，全程整数运算。
 * - 四角坐标按定点旋转公式展开；外接框任一维超出原印面即记 cropNeeded。
 */
class SealRotHost {

    /** 当前旋转装配结果（不可变，外部只读）。 */
    var state: RotResult = RotResult(
        angle = 0,
        bboxWidth = DEFAULT_W,
        bboxHeight = DEFAULT_H,
        corners = listOf(Corner(0, 0), Corner(0, 0), Corner(0, 0), Corner(0, 0)),
        cropNeeded = false,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: RotStage = RotStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RotMark = RotMark.PLAIN
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 最近一次事件携带的时间锚；Host 不读系统钟。 */
    var lastEventMs: Long = 0
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SealRotStats = SealRotStats.Empty
        private set

    private var width: Int = DEFAULT_W
    private var height: Int = DEFAULT_H
    private var angle: Int = 0
    private var configured: Boolean = false
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RotEvent): RotResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RotEvent.Rotate -> onRotate(event)
            is RotEvent.Rect -> onRect(event)
            is RotEvent.Reset -> onReset()
        }
    }

    private fun onRotate(e: RotEvent.Rotate): RotResult {
        if (stage == RotStage.Failed) {
            return reject()
        }
        if (e.angle < ANGLE_MIN || e.angle > ANGLE_MAX) {
            fail("invalid-angle")
            return state
        }
        angle = e.angle
        lastEventMs = e.nowMs
        applyResult()
        configured = true
        reasonCode = 0
        refreshStage()
        return state
    }

    private fun onRect(e: RotEvent.Rect): RotResult {
        if (stage == RotStage.Failed) {
            return reject()
        }
        if (e.width <= 0 || e.height <= 0) {
            fail("invalid-rect")
            return state
        }
        var clamped = false
        val wAdj = e.width.coerceIn(RECT_MIN, RECT_MAX)
        if (wAdj != e.width) {
            clamped = true
        }
        val hAdj = e.height.coerceIn(RECT_MIN, RECT_MAX)
        if (hAdj != e.height) {
            clamped = true
        }
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastHint = "rect-clamped"
        } else {
            lastHint = ""
        }
        width = wAdj
        height = hAdj
        lastEventMs = e.nowMs
        applyResult()
        if (clamped) {
            lastMark = RotMark.CLAMPED
        }
        configured = true
        reasonCode = 0
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return state
    }

    /** 定点旋转：查表取 cos 与带号 sin，展开外接框与四角坐标，全程整数。 */
    private fun applyResult() {
        val absAngle = if (angle < 0) -angle else angle
        val cos = COS[absAngle]
        val sinAbs = SIN[absAngle]
        val sin = if (angle < 0) -sinAbs else sinAbs
        val bw = if (FIXED == 0) 0 else (width * cos + height * sinAbs) / FIXED
        val bh = if (FIXED == 0) 0 else (width * sinAbs + height * cos) / FIXED
        val hw = width / 2
        val hh = height / 2
        val source = listOf(
            hw to hh,
            -hw to hh,
            -hw to -hh,
            hw to -hh,
        )
        val corners = source.map { (x, y) ->
            val rx = if (FIXED == 0) 0 else (x * cos - y * sin) / FIXED
            val ry = if (FIXED == 0) 0 else (x * sin + y * cos) / FIXED
            Corner(x = rx, y = ry)
        }
        val crop = bw > width || bh > height
        state = RotResult(angle = angle, bboxWidth = bw, bboxHeight = bh, corners = corners, cropNeeded = crop)
        lastMark = if (crop) RotMark.CROPPED else RotMark.PLAIN
        if (crop) {
            stats = stats.copy(croppedCount = stats.croppedCount + 1)
        }
        stats = stats.copy(rotatedCount = stats.rotatedCount + 1)
        stats = stats.copy(successCount = stats.successCount + 1)
    }

    private fun onReset(): RotResult {
        state = RotResult(
            angle = 0,
            bboxWidth = DEFAULT_W,
            bboxHeight = DEFAULT_H,
            corners = listOf(Corner(0, 0), Corner(0, 0), Corner(0, 0), Corner(0, 0)),
            cropNeeded = false,
        )
        width = DEFAULT_W
        height = DEFAULT_H
        angle = 0
        configured = false
        degraded = false
        stage = RotStage.Empty
        reasonCode = 0
        lastMark = RotMark.PLAIN
        lastHint = ""
        lastEventMs = 0
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == RotStage.Failed) {
            return
        }
        stage = when {
            !configured -> RotStage.Empty
            degraded -> RotStage.Degraded
            else -> RotStage.Ready
        }
    }

    private fun reject(): RotResult {
        lastMark = RotMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return state
    }

    private fun fail(hint: String) {
        reasonCode = CODE_INVALID_INPUT
        stage = RotStage.Failed
        lastMark = RotMark.INVALID
        lastHint = hint
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    companion object {
        const val ANGLE_MIN = -15
        const val ANGLE_MAX = 15
        const val RECT_MIN = 1
        const val RECT_MAX = 2000
        const val DEFAULT_W = 48
        const val DEFAULT_H = 48
        const val FIXED = 1000
        const val CODE_INVALID_INPUT = 1

        /** 余弦定点表（×1000），下标为角度绝对值 0..15。 */
        private val COS = intArrayOf(1000, 1000, 999, 999, 998, 996, 995, 993, 990, 988, 985, 982, 978, 974, 970, 966)

        /** 正弦定点表（×1000，非负），下标为角度绝对值 0..15。 */
        private val SIN = intArrayOf(0, 17, 35, 52, 70, 87, 105, 122, 139, 156, 174, 191, 208, 225, 242, 259)
    }
}
