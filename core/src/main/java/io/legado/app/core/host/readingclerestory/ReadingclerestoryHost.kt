package io.legado.app.core.host.readingclerestory

import io.legado.app.core.host.readingclerestory.ClerestorySpec
import io.legado.app.core.host.readingclerestory.ClerestoryState
import io.legado.app.core.host.readingclerestory.ReadingclerestoryEvent
import io.legado.app.core.host.readingclerestory.ReadingclerestoryMark
import io.legado.app.core.host.readingclerestory.ReadingclerestoryStage
import io.legado.app.core.host.readingclerestory.ReadingclerestoryStats
import kotlin.math.min

/**
 * 阅读高侧窗状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，窗带高 / 长钳制、
 * 顶部采光折算与眩目判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bandHeightDp 钳到 [100, 800]，越界计 clamped。
 * - ② bandLengthDp 钳到 [400, 2400]，越界计 clamped。
 * - ③ topLight = min(1, 窗带高/800 × 0.5 + 窗带长/2400 × 0.5)，钳到 [0, 1]。
 * - ④ bandHeightDp > 600 且 bandLengthDp > 2000 时 glaring=true，计 glaring（false→true 跳变计一次，持续眩目不重复计数）。
 * - ⑤ 同高同长幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / glaring）/ Empty（未设窗带高）/ Failed。
 */
class ReadingclerestoryHost {

    private companion object {
        /** 窗带高下限（dp，判据①）。 */
        const val HEIGHT_MIN = 100f

        /** 窗带高上限（dp，判据①）。 */
        const val HEIGHT_MAX = 800f

        /** 窗带长下限（dp，判据②）。 */
        const val LENGTH_MIN = 400f

        /** 窗带长上限（dp，判据②）。 */
        const val LENGTH_MAX = 2400f

        /** 窗带高满档基准（dp，判据③）。 */
        const val HEIGHT_BASE = 800f

        /** 窗带长满档基准（dp，判据③）。 */
        const val LENGTH_BASE = 2400f

        /** 窗带高项权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.5f

        /** 窗带长项权重（判据③）。 */
        const val LENGTH_WEIGHT = 0.5f

        /** 采光下限（判据③）。 */
        const val LIGHT_MIN = 0f

        /** 采光上限（判据③）。 */
        const val LIGHT_MAX = 1f

        /** 眩目高度闸门（判据④）：严格大于 600dp 才计入眩目条件。 */
        const val GLARE_HEIGHT = 600f

        /** 眩目长度闸门（判据④）：严格大于 2000dp 才计入眩目条件。 */
        const val GLARE_LENGTH = 2000f
    }

    /** 当前高侧窗快照（不可变，外部只读）。 */
    var state: ClerestoryState = ClerestoryState(
        spec = ClerestorySpec(bandHeightDp = 0f, bandLengthDp = LENGTH_MIN),
        topLight = 0f,
        glaring = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingclerestoryStage = ReadingclerestoryStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingclerestoryMark = ReadingclerestoryMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingclerestoryStats = ReadingclerestoryStats.Empty
        private set

    /** 窗带高是否已设置；未设置落 Empty（判据⑥）。 */
    private var heightKnown: Boolean = false

    /** 当前窗带高（钳制后）。 */
    private var height: Float = HEIGHT_MIN

    /** 当前窗带长（钳制后）。 */
    private var length: Float = LENGTH_MIN

    /** 上一条原始窗带高；用于判据⑤幂等比对。 */
    private var rawHeight: Float? = null

    /** 上一条原始窗带长；用于判据⑤幂等比对。 */
    private var rawLength: Float? = null

    /** 上一轮眩目标记；false→true 跳变才计 glaring，避免持续眩目重复计数。 */
    private var glareLatched: Boolean = false

    /** 当前采光快照（回读字段；Reset 后归零）。 */
    private var topLight: Float = 0f

    /** 降级置位：发生过 clamped / glaring 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingclerestoryEvent): ClerestoryState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingclerestoryEvent.SetHeight -> onSetHeight(event.h)
            is ReadingclerestoryEvent.SetLength -> onSetLength(event.l)
            ReadingclerestoryEvent.Reset -> onReset()
        }
    }

    private fun onSetHeight(h: Float): ClerestoryState {
        if (stage == ReadingclerestoryStage.Failed) {
            return reject()
        }
        if (!h.isFinite()) {
            fail("窗带高非有限值：$h")
            return state
        }
        heightKnown = true

        // 判据⑤：连续同高同长幂等，早退不改状态，避免重复累加眩目 / 钳制计数。
        val idempotent = rawHeight != null && rawLength != null && rawHeight == h
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingclerestoryMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < HEIGHT_MIN || h > HEIGHT_MAX
        height = h.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        rawHeight = h
        applyChange(clamped)
        return publish()
    }

    private fun onSetLength(l: Float): ClerestoryState {
        if (stage == ReadingclerestoryStage.Failed) {
            return reject()
        }
        // 判据⑥：未设窗带高时窗带长动作被拒，快照保持空态。
        if (!heightKnown) {
            return reject()
        }
        if (!l.isFinite()) {
            fail("窗带长非有限值：$l")
            return state
        }

        // 判据⑤：连续同长同高幂等，早退不改状态。
        val idempotent = rawHeight != null && rawLength != null && rawLength == l
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingclerestoryMark.IDEMPOTENT
            return publish()
        }

        val clamped = l < LENGTH_MIN || l > LENGTH_MAX
        length = l.coerceIn(LENGTH_MIN, LENGTH_MAX)
        rawLength = l
        applyChange(clamped)
        return publish()
    }

    /** 成功路径收口：钳制计数、眩目跳变计数、标记与态刷新统一在此落账。 */
    private fun applyChange(clamped: Boolean) {
        recomputeTopLight()
        val glareNow = glaringNow()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (glareNow && !glareLatched) {
            degraded = true
            stats = stats.copy(glaringCount = stats.glaringCount + 1)
        }
        glareLatched = glareNow
        lastMark = when {
            clamped -> ReadingclerestoryMark.CLAMPED
            glareNow -> ReadingclerestoryMark.GLARING
            else -> ReadingclerestoryMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
    }

    /** 判据③：采光 = min(1, 高度项×0.5 + 长度项×0.5)，再钳到 [0, 1]，回读入快照字段。 */
    private fun recomputeTopLight() {
        val heightPart = height / HEIGHT_BASE * HEIGHT_WEIGHT
        val lengthPart = length / LENGTH_BASE * LENGTH_WEIGHT
        val raw = heightPart + lengthPart
        topLight = min(LIGHT_MAX, raw.coerceIn(LIGHT_MIN, LIGHT_MAX))
    }

    /** 判据④：高度与长度双超闸门才眩目，两条均为严格大于。 */
    private fun glaringNow(): Boolean =
        height > GLARE_HEIGHT && length > GLARE_LENGTH

    private fun onReset(): ClerestoryState {
        height = HEIGHT_MIN
        length = LENGTH_MIN
        heightKnown = false
        rawHeight = null
        rawLength = null
        glareLatched = false
        topLight = 0f
        degraded = false
        stage = ReadingclerestoryStage.Empty
        reason = null
        lastMark = ReadingclerestoryMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingclerestoryStage.Failed) {
            return
        }
        stage = when {
            !heightKnown -> ReadingclerestoryStage.Empty
            degraded -> ReadingclerestoryStage.Degraded
            else -> ReadingclerestoryStage.Ready
        }
    }

    private fun reject(): ClerestoryState {
        lastMark = ReadingclerestoryMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingclerestoryStage.Failed
        lastMark = ReadingclerestoryMark.INVALID
    }

    private fun publish(): ClerestoryState {
        state = ClerestoryState(
            spec = ClerestorySpec(bandHeightDp = height, bandLengthDp = length),
            topLight = topLight,
            glaring = glaringNow(),
        )
        return state
    }
}
