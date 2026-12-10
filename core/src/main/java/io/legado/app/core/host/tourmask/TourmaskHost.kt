package io.legado.app.core.host.tourmask

/** 屏尺寸合法下界（像素）。 */
private const val MIN_SCREEN = 1

/** 屏尺寸合法上界（像素），超限钳位防异常大坐标。 */
private const val MAX_SCREEN = 4096

/** 挖孔圆角半径上界（像素）。 */
private const val MAX_RADIUS = 24

/**
 * 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。
 *
 * @param state 迁移后的遮罩快照
 * @param mark 判定标记；INVALID / REJECTED 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class TourmaskResult(
    val state: TourmaskState,
    val mark: TourmaskMark,
    val reason: String?,
)

/**
 * 新手引导遮罩挖孔状态机（纯 JVM，无渲染、无系统时钟、无 IO）。
 *
 * 迁移口径：
 * - 屏尺寸非正、目标宽高为负：整帧驳回，不进快照，计 invalid；目标坐标为负不驳回，走钳位入屏内。
 * - 目标越出屏界：坐标先钳到屏内，宽高按剩余屏宽高收窄，计 clamped。
 * - 钳位后宽或高为 0：挖孔退化，进入 Failed。
 * - 四块遮罩带 = 屏矩形减去挖孔矩形；贴边方向对应带宽高为 0。
 * - 圆角半径取挖孔短边一半，封顶 [0, 24]。
 */
class TourmaskHost {

    private var screenW: Int = 0
    private var screenH: Int = 0
    private var target: TourmaskRect? = null
    private var top: TourmaskBand = TourmaskBand(0, 0, 0, 0)
    private var bottom: TourmaskBand = TourmaskBand(0, 0, 0, 0)
    private var left: TourmaskBand = TourmaskBand(0, 0, 0, 0)
    private var right: TourmaskBand = TourmaskBand(0, 0, 0, 0)
    private var cornerRadius: Int = 0
    private var clamped: Boolean = false
    private var degenerate: Boolean = false
    private var hasInvalid: Boolean = false
    private val recorder = TourmaskStatsRecorder()

    /** 投递一个遮罩事件，返回迁移回执。 */
    fun accept(event: TourmaskEvent): TourmaskResult {
        recorder.recordEvent()
        return when (event) {
            is TourmaskEvent.Frame -> onFrame(event.target, event.screenW, event.screenH)
            is TourmaskEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): TourmaskStats = recorder.snapshot()

    /** 当前遮罩只读快照。 */
    fun state(): TourmaskState = TourmaskState(
        screenW,
        screenH,
        target,
        top,
        bottom,
        left,
        right,
        cornerRadius,
        clamped,
    )

    /** 当前宿主显式状态。 */
    fun stage(): TourmaskStage = refreshStage()

    private fun onFrame(raw: TourmaskRect, rawScreenW: Int, rawScreenH: Int): TourmaskResult {
        if (rawScreenW < MIN_SCREEN || rawScreenH < MIN_SCREEN ||
            raw.width < 0 || raw.height < 0 || raw.x < 0 || raw.y < 0
        ) {
            recorder.recordInvalid()
            hasInvalid = true
            return TourmaskResult(state(), TourmaskMark.INVALID, "目标宽高为负或屏尺寸非正，帧未采纳")
        }
        val screenW = rawScreenW.coerceAtMost(MAX_SCREEN)
        val screenH = rawScreenH.coerceAtMost(MAX_SCREEN)
        var cx = raw.x.coerceIn(0, screenW)
        var cy = raw.y.coerceIn(0, screenH)
        var cw = raw.width.coerceAtLeast(0)
        var ch = raw.height.coerceAtLeast(0)
        if (cx + cw > screenW) {
            cw = screenW - cx
        }
        if (cy + ch > screenH) {
            ch = screenH - cy
        }
        val wasClamped = cx != raw.x || cy != raw.y || cw != raw.width || ch != raw.height
        if (wasClamped) {
            recorder.recordClamped()
        }
        this.screenW = screenW
        this.screenH = screenH
        this.target = TourmaskRect(cx, cy, cw, ch)
        this.clamped = wasClamped
        this.degenerate = cw == 0 || ch == 0
        top = TourmaskBand(0, 0, screenW, cy)
        bottom = TourmaskBand(0, cy + ch, screenW, screenH - cy - ch)
        left = TourmaskBand(0, cy, cx, ch)
        right = TourmaskBand(cx + cw, cy, screenW - cx - cw, ch)
        cornerRadius = if (degenerate) 0 else minOf(MAX_RADIUS, minOf(cw, ch) / 2)
        val bandCount = listOf(top, bottom, left, right).count { it.width > 0 && it.height > 0 }
        recorder.recordBands(bandCount)
        if (cornerRadius > 0) {
            recorder.recordRounded()
        }
        val mark = if (wasClamped) TourmaskMark.CLAMPED else TourmaskMark.OK
        return TourmaskResult(state(), mark, null)
    }

    private fun onReset(): TourmaskResult {
        screenW = 0
        screenH = 0
        target = null
        top = TourmaskBand(0, 0, 0, 0)
        bottom = TourmaskBand(0, 0, 0, 0)
        left = TourmaskBand(0, 0, 0, 0)
        right = TourmaskBand(0, 0, 0, 0)
        cornerRadius = 0
        clamped = false
        degenerate = false
        hasInvalid = false
        return TourmaskResult(state(), TourmaskMark.OK, null)
    }

    private fun refreshStage(): TourmaskStage = when {
        target == null -> TourmaskStage.Empty
        degenerate -> TourmaskStage.Failed
        clamped || hasInvalid -> TourmaskStage.Degraded
        else -> TourmaskStage.Ready
    }
}
