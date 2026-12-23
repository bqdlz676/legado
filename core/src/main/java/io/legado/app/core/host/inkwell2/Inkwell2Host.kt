package io.legado.app.core.host.inkwell2

import kotlin.math.abs
import kotlin.math.min

/**
 * 墨池边界宿主（纯 JVM 整数参数；为什么这样做：事件进、快照出，画布 / 安全区钳位、
 * 可用矩形折算、到边距离与越界回收标记收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 画布宽 / 高钳到 [SIZE_MIN, SIZE_MAX]，越界计 clamped。
 * - ② 安全边距钳到 [0, min(width, height) / 2]，越界计 clamped。
 * - ③ 可用矩形 = (pad, pad, width − 2·pad, height − 2·pad)。
 * - ④ 到边距离 = min(左, 上, 右, 下) 四条内距；落在矩形外时距离为负。
 * - ⑤ 落点越界可用矩形即打回收标记，计 recycled；界内计 retained。
 * - ⑥ 四态 Ready / Degraded（clamped）/ Empty（未设画布）/ Failed（硬边界非法）。
 */
class Inkwell2Host {

    private companion object {
        /** 画布尺寸下限（判据①）。 */
        const val SIZE_MIN = 1

        /** 画布尺寸上限（判据①）。 */
        const val SIZE_MAX = 4096

        /** 画布尺寸硬边界：超出即 Failed（判据⑥）。 */
        const val HARD_SIZE = 10_000_000
    }

    /** 当前边界快照（不可变，外部只读）。 */
    var state: Well2State = Well2State(
        spec = Well2Spec(width = 0, height = 0, safePad = 0),
        rect = Well2Rect(x = 0, y = 0, w = 0, h = 0),
        edgeDist = 0,
        lastRecycled = false,
        retainedCount = 0,
        recycledCount = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Well2Stage = Well2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Well2Mark = Well2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inkwell2Stats = Inkwell2Stats.Empty
        private set

    /** 是否已设画布；未设落 Empty（判据⑥）。 */
    private var hasCanvas: Boolean = false

    /** 降级置位：发生过 clamped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 上一条原始输入；用于判据幂等比对。 */
    private var hasLast: Boolean = false
    private var lastWidth: Int = 0
    private var lastHeight: Int = 0
    private var lastPad: Int = 0

    /** 当前钳位后规格、可用矩形与落点计数。 */
    private var safeSpec: Well2Spec = Well2Spec(width = 0, height = 0, safePad = 0)
    private var safeRect: Well2Rect = Well2Rect(x = 0, y = 0, w = 0, h = 0)
    private var retained: Int = 0
    private var recycled: Int = 0
    private var lastDist: Int = 0
    private var lastRecycled: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Well2Event): Well2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Well2Event.SetCanvas -> onSetCanvas(event.width, event.height, event.safePad)
            is Well2Event.PlaceParticle -> onPlace(event.x, event.y)
            Well2Event.Reset -> onReset()
        }
    }

    private fun onSetCanvas(width: Int, height: Int, safePad: Int): Well2State {
        if (stage == Well2Stage.Failed) {
            return reject()
        }
        if (abs(width) > HARD_SIZE || abs(height) > HARD_SIZE) {
            return fail("画布尺寸超出硬边界：${width}×$height")
        }

        val sizeClamped = width < SIZE_MIN || width > SIZE_MAX || height < SIZE_MIN || height > SIZE_MAX
        val safeWidth = width.coerceIn(SIZE_MIN, SIZE_MAX)
        val safeHeight = height.coerceIn(SIZE_MIN, SIZE_MAX)
        val padMax = min(safeWidth, safeHeight) / 2
        val padClamped = safePad < 0 || safePad > padMax
        val clamped = sizeClamped || padClamped
        val safePadSafe = safePad.coerceIn(0, padMax)

        val idempotent = hasLast && lastWidth == width && lastHeight == height && lastPad == safePad
        hasLast = true
        lastWidth = width
        lastHeight = height
        lastPad = safePad

        safeSpec = Well2Spec(width = safeWidth, height = safeHeight, safePad = safePadSafe)
        safeRect = Well2Rect(
            x = safePadSafe,
            y = safePadSafe,
            w = safeWidth - safePadSafe * 2,
            h = safeHeight - safePadSafe * 2,
        )
        hasCanvas = true
        degraded = degraded || clamped

        when {
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = Well2Mark.IDEMPOTENT
            }
            clamped -> {
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Well2Mark.CLAMPED
            }
            else -> lastMark = Well2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onPlace(x: Int, y: Int): Well2State {
        if (stage == Well2Stage.Failed) {
            return reject()
        }
        if (!hasCanvas) {
            return reject()
        }

        val inside = x >= safeRect.x && x < safeRect.x + safeRect.w &&
            y >= safeRect.y && y < safeRect.y + safeRect.h
        val distLeft = x - safeRect.x
        val distTop = y - safeRect.y
        val distRight = safeRect.x + safeRect.w - 1 - x
        val distBottom = safeRect.y + safeRect.h - 1 - y
        lastDist = min(min(distLeft, distTop), min(distRight, distBottom))
        lastRecycled = !inside

        if (inside) {
            retained += 1
        } else {
            recycled += 1
        }
        stats = stats.copy(
            successCount = stats.successCount + 1,
            recycledCount = recycled,
            retainedCount = retained,
        )
        refreshStage()
        return publish()
    }

    private fun onReset(): Well2State {
        hasCanvas = false
        degraded = false
        hasLast = false
        retained = 0
        recycled = 0
        lastDist = 0
        lastRecycled = false
        safeSpec = Well2Spec(width = 0, height = 0, safePad = 0)
        safeRect = Well2Rect(x = 0, y = 0, w = 0, h = 0)
        stage = Well2Stage.Empty
        reason = ""
        lastMark = Well2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Well2Stage.Failed) {
            return
        }
        stage = when {
            !hasCanvas -> Well2Stage.Empty
            degraded -> Well2Stage.Degraded
            else -> Well2Stage.Ready
        }
    }

    private fun reject(): Well2State {
        lastMark = Well2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(message: String): Well2State {
        stage = Well2Stage.Failed
        reason = message
        lastMark = Well2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): Well2State {
        state = Well2State(
            spec = safeSpec,
            rect = safeRect,
            edgeDist = lastDist,
            lastRecycled = lastRecycled,
            retainedCount = retained,
            recycledCount = recycled,
        )
        return state
    }
}
