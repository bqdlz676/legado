package io.legado.app.core.host.readingbalcony

import io.legado.app.core.host.readingbalcony.BalconySpec
import io.legado.app.core.host.readingbalcony.BalconyState
import io.legado.app.core.host.readingbalcony.ReadingbalconyEvent
import io.legado.app.core.host.readingbalcony.ReadingbalconyMark
import io.legado.app.core.host.readingbalcony.ReadingbalconyStage
import io.legado.app.core.host.readingbalcony.ReadingbalconyStats
import kotlin.math.min

/**
 * 阅读阳台状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，采光量折算与
 * 安全判定、钳制回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
 * 依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① cantileverDp 钳到 [0,800] dp，越界计 clamped。
 * - ② railHeightDp 钳到 [0,400] dp，越界计 clamped。
 * - ③ daylight = min(1, 出挑深度/800)，钳到 [0,1]。
 * - ④ railHeightDp < 100 时 unsafe = true，计 unsafe。
 * - ⑤ 同一 (cantileverDp, railHeightDp) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / unsafe）/ Empty（未设出挑）/ Failed。
 */
class ReadingbalconyHost {

    private companion object {
        /** 出挑深度下限（dp，判据①）。 */
        const val CANTILEVER_MIN = 0f

        /** 出挑深度上限（dp，判据①）。 */
        const val CANTILEVER_MAX = 800f

        /** 栏高下限（dp，判据②）。 */
        const val RAIL_MIN = 0f

        /** 栏高上限（dp，判据②）。 */
        const val RAIL_MAX = 400f

        /** 出挑深度满档折算分母（判据③）。 */
        const val CANTILEVER_FULL = 800f

        /** 采光量下限（判据③）。 */
        const val DAYLIGHT_MIN = 0f

        /** 采光量上限（判据③）。 */
        const val DAYLIGHT_MAX = 1f

        /** 不安全触发栏高阈值（dp，判据④）。 */
        const val UNSAFE_THRESHOLD = 100f
    }

    /** 当前阅读阳台快照（不可变，外部只读）。 */
    var state: BalconyState = BalconyState(
        spec = BalconySpec(cantileverDp = 0f, railHeightDp = 0f),
        daylight = 0f,
        unsafe = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingbalconyStage = ReadingbalconyStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingbalconyMark = ReadingbalconyMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingbalconyStats = ReadingbalconyStats.Empty
        private set

    /** 出挑深度是否已设置；未设置落 Empty（判据⑥）。 */
    private var cantileverSet: Boolean = false

    /** 是否已设栏高；不安全判定需两维齐套（判据④）。 */
    private var railSet: Boolean = false

    /** 当前归一后的出挑深度（dp）。 */
    private var cantileverDp: Float = 0f

    /** 当前归一后的栏高（dp）。 */
    private var railHeightDp: Float = 0f

    /** 当前采光量。 */
    private var daylight: Float = 0f

    /** 当前是否不安全。 */
    private var unsafe: Boolean = false

    /** 上一条原始出挑深度；判据⑤幂等比对用 raw 入参，不用钳后值。 */
    private var rawCantilever: Float? = null

    /** 上一条原始栏高；判据⑤幂等比对用 raw 入参，不用钳后值。 */
    private var rawRail: Float? = null

    /** 降级置位：发生过 clamped / unsafe 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingbalconyEvent): BalconyState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingbalconyEvent.SetCantilever -> onSetCantilever(event.dp)
            is ReadingbalconyEvent.SetRail -> onSetRail(event.dp)
            ReadingbalconyEvent.Reset -> onReset()
        }
    }

    private fun onSetCantilever(dp: Float): BalconyState {
        if (stage == ReadingbalconyStage.Failed) {
            return reject()
        }
        if (dp.isNaN() || dp.isInfinite()) {
            fail("出挑深度含非有限浮点：$dp")
            return state
        }

        val clamped = dp < CANTILEVER_MIN || dp > CANTILEVER_MAX
        val cantilever = dp.coerceIn(CANTILEVER_MIN, CANTILEVER_MAX)
        // 判据⑤：两维均已设且 raw 入参与上一条一致才幂等；守卫用 raw + 已设标志，
        // 不用钳后值比对，避免首次越界被钳回默认值时被误判幂等而吞掉钳制计数。
        if (cantileverSet && railSet && rawCantilever != null && rawCantilever == dp &&
            rawRail != null && rawRail == railHeightDp
        ) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingbalconyMark.IDEMPOTENT
            return publish()
        }

        cantileverDp = cantilever
        rawCantilever = dp
        cantileverSet = true
        recompute()
        // 判据④：次维栏高未上报时不据默认零值判不安全；齐套后按 false→true 跃迁落账一次。
        val wasUnsafe = unsafe
        val unsafeNow = railSet && railHeightDp < UNSAFE_THRESHOLD
        unsafe = unsafeNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (unsafeNow) {
            degraded = true
            if (!wasUnsafe) {
                stats = stats.copy(unsafeCount = stats.unsafeCount + 1)
            }
        }
        lastMark = when {
            clamped -> ReadingbalconyMark.CLAMPED
            unsafeNow -> ReadingbalconyMark.UNSAFE
            else -> ReadingbalconyMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetRail(dp: Float): BalconyState {
        if (stage == ReadingbalconyStage.Failed) {
            return reject()
        }
        if (dp.isNaN() || dp.isInfinite()) {
            fail("栏高含非有限浮点：$dp")
            return state
        }

        val clamped = dp < RAIL_MIN || dp > RAIL_MAX
        val rail = dp.coerceIn(RAIL_MIN, RAIL_MAX)
        // 判据⑤：两维均已设且 raw 入参与上一条一致才幂等；守卫用 raw + 已设标志，
        // 不用钳后值比对，避免首次越界被钳回默认值时被误判幂等而吞掉钳制计数。
        if (cantileverSet && railSet && rawRail != null && rawRail == dp &&
            rawCantilever != null && rawCantilever == cantileverDp
        ) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingbalconyMark.IDEMPOTENT
            return publish()
        }

        railHeightDp = rail
        rawRail = dp
        railSet = true
        recompute()
        val wasUnsafe = unsafe
        val unsafeNow = railHeightDp < UNSAFE_THRESHOLD
        unsafe = unsafeNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (unsafeNow) {
            degraded = true
            if (!wasUnsafe) {
                stats = stats.copy(unsafeCount = stats.unsafeCount + 1)
            }
        }
        lastMark = when {
            clamped -> ReadingbalconyMark.CLAMPED
            unsafeNow -> ReadingbalconyMark.UNSAFE
            else -> ReadingbalconyMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 采光量 = 出挑深度/800（钳到 [0,1]）；不安全 = 栏高 < 100（判据③④）。 */
    private fun recompute() {
        daylight = min(DAYLIGHT_MAX, (cantileverDp / CANTILEVER_FULL).coerceIn(DAYLIGHT_MIN, DAYLIGHT_MAX))
    }

    private fun onReset(): BalconyState {
        cantileverSet = false
        railSet = false
        cantileverDp = 0f
        railHeightDp = 0f
        daylight = 0f
        unsafe = false
        rawCantilever = null
        rawRail = null
        degraded = false
        stage = ReadingbalconyStage.Empty
        reason = null
        lastMark = ReadingbalconyMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingbalconyStage.Failed) {
            return
        }
        stage = when {
            !cantileverSet -> ReadingbalconyStage.Empty
            degraded -> ReadingbalconyStage.Degraded
            else -> ReadingbalconyStage.Ready
        }
    }

    private fun reject(): BalconyState {
        lastMark = ReadingbalconyMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingbalconyStage.Failed
        lastMark = ReadingbalconyMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): BalconyState {
        state = BalconyState(
            spec = BalconySpec(cantileverDp = cantileverDp, railHeightDp = railHeightDp),
            daylight = daylight,
            unsafe = unsafe,
        )
        return state
    }
}
