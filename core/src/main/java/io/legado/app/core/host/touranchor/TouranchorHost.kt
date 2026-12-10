package io.legado.app.core.host.touranchor

/** 气泡与目标之间的留白间隙（像素）。 */
private const val GAP = 12

/** 尺寸合法下界（像素）。 */
private const val MIN_SIZE = 1

/** 尺寸合法上界（像素），超限钳位防异常大坐标。 */
private const val MAX_SIZE = 4096

/**
 * 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。
 *
 * @param state 迁移后的锚点快照
 * @param mark 判定标记；INVALID / REJECTED 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class TouranchorResult(
    val state: TouranchorState,
    val mark: TouranchorMark,
    val reason: String?,
)

/**
 * 新手引导气泡锚点状态机（纯 JVM，无渲染、无系统时钟、无 IO）。
 *
 * 迁移口径：
 * - 屏尺寸 / 气泡尺寸非正、目标坐标或宽高为负：整帧驳回，计 invalid，不置 target。
 * - 目标越出屏界：坐标与宽高按屏内钳位，计 clamped。
 * - 择位优先级：上 → 下 → 左 → 右；哪一方向留出间隙放得下气泡即选哪一方向。
 * - 四向都放不下：气泡退化为屏内居中，箭头仍指向目标中心，记 degraded。
 * - 气泡宽高同时超出屏宽屏高：无法落位，进入 Failed。
 */
class TouranchorHost {

    private var target: TouranchorRect? = null
    private var screenW: Int = 0
    private var screenH: Int = 0
    private var bubbleW: Int = 0
    private var bubbleH: Int = 0
    private var placement: TouranchorPlacement = TouranchorPlacement.Degraded
    private var bubbleX: Int = 0
    private var bubbleY: Int = 0
    private var arrowX: Int = 0
    private var arrowY: Int = 0
    private var degraded: Boolean = false
    private var failed: Boolean = false
    private var clamped: Boolean = false
    private var hasInvalid: Boolean = false
    private val recorder = TouranchorStatsRecorder()

    /** 投递一个锚点事件，返回迁移回执。 */
    fun accept(event: TouranchorEvent): TouranchorResult {
        recorder.recordEvent()
        return when (event) {
            is TouranchorEvent.Frame -> onFrame(event.target, event.bubbleW, event.bubbleH, event.screenW, event.screenH)
            is TouranchorEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): TouranchorStats = recorder.snapshot()

    /** 当前锚点只读快照。 */
    fun state(): TouranchorState = TouranchorState(
        target,
        screenW,
        screenH,
        bubbleW,
        bubbleH,
        placement,
        bubbleX,
        bubbleY,
        arrowX,
        arrowY,
        degraded,
    )

    /** 当前宿主显式状态。 */
    fun stage(): TouranchorStage = refreshStage()

    private fun onFrame(
        raw: TouranchorRect,
        rawBubbleW: Int,
        rawBubbleH: Int,
        rawScreenW: Int,
        rawScreenH: Int,
    ): TouranchorResult {
        if (rawScreenW < MIN_SIZE || rawScreenH < MIN_SIZE ||
            rawBubbleW < MIN_SIZE || rawBubbleH < MIN_SIZE ||
            raw.x < 0 || raw.y < 0 || raw.width < 0 || raw.height < 0
        ) {
            recorder.recordInvalid()
            hasInvalid = true
            return TouranchorResult(state(), TouranchorMark.INVALID, "尺寸为负或屏/气泡尺寸非正，帧未采纳")
        }
        val screenW = rawScreenW.coerceAtMost(MAX_SIZE)
        val screenH = rawScreenH.coerceAtMost(MAX_SIZE)
        val bubbleW = rawBubbleW.coerceAtMost(MAX_SIZE)
        val bubbleH = rawBubbleH.coerceAtMost(MAX_SIZE)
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
        this.bubbleW = bubbleW
        this.bubbleH = bubbleH
        this.target = TouranchorRect(cx, cy, cw, ch)
        this.clamped = wasClamped
        this.failed = bubbleW > screenW && bubbleH > screenH
        place(cx, cy, cw, ch)
        val mark = if (wasClamped) TouranchorMark.CLAMPED else TouranchorMark.OK
        return TouranchorResult(state(), mark, null)
    }

    private fun place(x: Int, y: Int, w: Int, h: Int) {
        degraded = false
        val centerX = x + w / 2
        val centerY = y + h / 2
        val fitTop = y - GAP - bubbleH >= 0
        val fitBottom = y + h + GAP + bubbleH <= screenH
        val fitLeft = x - GAP - bubbleW >= 0
        val fitRight = x + w + GAP + bubbleW <= screenW
        when {
            fitTop -> {
                placement = TouranchorPlacement.Top
                bubbleY = y - GAP - bubbleH
                bubbleX = centerX - bubbleW / 2
                recorder.recordTop()
            }
            fitBottom -> {
                placement = TouranchorPlacement.Bottom
                bubbleY = y + h + GAP
                bubbleX = centerX - bubbleW / 2
                recorder.recordBottom()
            }
            fitLeft -> {
                placement = TouranchorPlacement.Left
                bubbleX = x - GAP - bubbleW
                bubbleY = centerY - bubbleH / 2
                recorder.recordLeft()
            }
            fitRight -> {
                placement = TouranchorPlacement.Right
                bubbleX = x + w + GAP
                bubbleY = centerY - bubbleH / 2
                recorder.recordRight()
            }
            else -> {
                placement = TouranchorPlacement.Degraded
                bubbleX = (screenW - bubbleW) / 2
                bubbleY = (screenH - bubbleH) / 2
                degraded = true
                recorder.recordDegraded()
            }
        }
        bubbleX = bubbleX.coerceIn(0, (screenW - bubbleW).coerceAtLeast(0))
        bubbleY = bubbleY.coerceIn(0, (screenH - bubbleH).coerceAtLeast(0))
        arrowX = (centerX - bubbleX).coerceIn(0, bubbleW)
        arrowY = (centerY - bubbleY).coerceIn(0, bubbleH)
    }

    private fun onReset(): TouranchorResult {
        target = null
        screenW = 0
        screenH = 0
        bubbleW = 0
        bubbleH = 0
        placement = TouranchorPlacement.Degraded
        bubbleX = 0
        bubbleY = 0
        arrowX = 0
        arrowY = 0
        degraded = false
        failed = false
        clamped = false
        hasInvalid = false
        return TouranchorResult(state(), TouranchorMark.OK, null)
    }

    private fun refreshStage(): TouranchorStage = when {
        target == null -> TouranchorStage.Empty
        failed -> TouranchorStage.Failed
        degraded || clamped || hasInvalid -> TouranchorStage.Degraded
        else -> TouranchorStage.Ready
    }
}
