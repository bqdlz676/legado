package io.legado.app.core.host.readingcubiculum

import io.legado.app.core.host.readingcubiculum.CubiculumSpec
import io.legado.app.core.host.readingcubiculum.CubiculumState
import io.legado.app.core.host.readingcubiculum.ReadingcubiculumEvent
import io.legado.app.core.host.readingcubiculum.ReadingcubiculumMark
import io.legado.app.core.host.readingcubiculum.ReadingcubiculumStage
import io.legado.app.core.host.readingcubiculum.ReadingcubiculumStats
import kotlin.math.min

/**
 * 阅读卧房状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，榻位 / 窗洞钳制、
 * 静读私密折算与闷气判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① couchCount 钳到 [1, 4]，越界计 clamped。
 * - ② windowCount 钳到 [0, 4]，越界计 clamped。
 * - ③ privacy = min(1, (4−榻位)/3×0.6 + (4−窗洞)/4×0.4)，钳到 [0, 1]。
 * - ④ windowCount == 0 时 stuffy=true，计 stuffy。
 * - ⑤ 同榻同窗幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / stuffy）/ Empty（未设榻位）/ Failed。
 */
class ReadingcubiculumHost {

    private companion object {
        /** 榻位数下限（判据①）。 */
        const val COUCH_MIN = 1

        /** 榻位数上限（判据①）。 */
        const val COUCH_MAX = 4

        /** 榻位折算跨度：4 - 1 = 3（判据③）。 */
        const val COUCH_SPAN = 3f

        /** 榻位项权重（判据③）。 */
        const val COUCH_WEIGHT = 0.6f

        /** 窗洞数下限（判据②）。 */
        const val WINDOW_MIN = 0

        /** 窗洞数上限（判据②）。 */
        const val WINDOW_MAX = 4

        /** 窗洞折算基准：4 洞时窗洞项为 1（判据③）。 */
        const val WINDOW_BASE = 4f

        /** 窗洞项权重（判据③）。 */
        const val WINDOW_WEIGHT = 0.4f

        /** 私密下限（判据③）。 */
        const val PRIVACY_MIN = 0f

        /** 私密上限（判据③）。 */
        const val PRIVACY_MAX = 1f

        /** 闷气闸门：窗洞数等于 0 才计入闷气（判据④）。 */
        const val STUFFY_GATE = 0
    }

    /** 当前阅读卧房快照（不可变，外部只读）。 */
    var state: CubiculumState = CubiculumState(
        spec = CubiculumSpec(couchCount = COUCH_MIN, windowCount = WINDOW_MIN),
        privacy = 0f,
        stuffy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingcubiculumStage = ReadingcubiculumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingcubiculumMark = ReadingcubiculumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingcubiculumStats = ReadingcubiculumStats.Empty
        private set

    /** 当前榻位数（已钳制）。 */
    private var couches: Int = COUCH_MIN

    /** 当前窗洞数（已钳制）。 */
    private var windows: Int = WINDOW_MIN

    /** 是否已设榻位（判据⑥ Empty 口径）。 */
    private var couchesKnown: Boolean = false

    /** 是否已设窗洞；未设前不触发闷气标记，避免空数据误报。 */
    private var windowsKnown: Boolean = false

    /** 当前闷气标记（快照回读）。 */
    private var stuffy: Boolean = false

    /** 当前静读私密（快照回读）。 */
    private var privacy: Float = 0f

    /** 上一条原始榻位数；用于判据⑤幂等比对。 */
    private var rawCouches: Int? = null

    /** 上一条原始窗洞数；用于判据⑤幂等比对。 */
    private var rawWindows: Int? = null

    /** 降级置位：发生过 clamped / stuffy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingcubiculumEvent): CubiculumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingcubiculumEvent.SetCouches -> onSetCouches(event.n)
            is ReadingcubiculumEvent.SetWindows -> onSetWindows(event.n)
            ReadingcubiculumEvent.Reset -> onReset()
        }
    }

    private fun onSetCouches(n: Int): CubiculumState {
        if (stage == ReadingcubiculumStage.Failed) {
            return reject()
        }
        couchesKnown = true

        // 判据⑤：连续同榻同窗幂等，早退不改状态，避免重复累加闷气 / 钳制计数。
        val idempotent = rawCouches != null && rawCouches == n && rawWindows != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcubiculumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < COUCH_MIN || n > COUCH_MAX
        couches = n.coerceIn(COUCH_MIN, COUCH_MAX)
        rawCouches = n

        recomputePrivacy()
        // 闷气由窗洞闸门判定：榻位事件只回读快照标记，不重复累计闷气计数，避免同态双计。
        stuffy = windowsKnown && windows == STUFFY_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcubiculumMark.CLAMPED
            }
            stuffy -> {
                degraded = true
                stats = stats.copy(stuffyCount = stats.stuffyCount + 1)
                lastMark = ReadingcubiculumMark.STUFFY
            }
            else -> lastMark = ReadingcubiculumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWindows(n: Int): CubiculumState {
        if (stage == ReadingcubiculumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设榻位时窗洞上报被拒，快照保持 Empty。
        if (!couchesKnown) {
            return reject()
        }

        // 判据⑤：连续同窗同榻幂等，早退不改状态。
        val idempotent = rawCouches != null && rawWindows != null && rawWindows == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingcubiculumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < WINDOW_MIN || n > WINDOW_MAX
        windows = n.coerceIn(WINDOW_MIN, WINDOW_MAX)
        rawWindows = n

        recomputePrivacy()
        stuffy = windows == STUFFY_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingcubiculumMark.CLAMPED
            }
            stuffy -> {
                degraded = true
                stats = stats.copy(stuffyCount = stats.stuffyCount + 1)
                lastMark = ReadingcubiculumMark.STUFFY
            }
            else -> lastMark = ReadingcubiculumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：私密 = min(1, (4−榻位)/3×0.6 + (4−窗洞)/4×0.4)，再钳到 [0, 1]。 */
    private fun recomputePrivacy() {
        val couchPart = (COUCH_MAX - couches.toFloat()) / COUCH_SPAN * COUCH_WEIGHT
        val windowPart = (WINDOW_MAX - windows.toFloat()) / WINDOW_BASE * WINDOW_WEIGHT
        val rawPrivacy = couchPart + windowPart
        privacy = min(PRIVACY_MAX, rawPrivacy.coerceIn(PRIVACY_MIN, PRIVACY_MAX))
    }

    private fun onReset(): CubiculumState {
        couches = COUCH_MIN
        windows = WINDOW_MIN
        couchesKnown = false
        windowsKnown = false
        stuffy = false
        privacy = 0f
        rawCouches = null
        rawWindows = null
        degraded = false
        stage = ReadingcubiculumStage.Empty
        reason = null
        lastMark = ReadingcubiculumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingcubiculumStage.Failed) {
            return
        }
        stage = when {
            !couchesKnown -> ReadingcubiculumStage.Empty
            degraded -> ReadingcubiculumStage.Degraded
            else -> ReadingcubiculumStage.Ready
        }
    }

    private fun reject(): CubiculumState {
        lastMark = ReadingcubiculumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：本包输入恒为 Int，无非法浮点可进；保留分支与 Failed 态以对齐三包四态契约。
        reason = reasonText
        stage = ReadingcubiculumStage.Failed
        lastMark = ReadingcubiculumMark.INVALID
    }

    private fun publish(): CubiculumState {
        state = CubiculumState(
            spec = CubiculumSpec(couchCount = couches, windowCount = windows),
            privacy = privacy,
            stuffy = stuffy,
        )
        return state
    }
}
