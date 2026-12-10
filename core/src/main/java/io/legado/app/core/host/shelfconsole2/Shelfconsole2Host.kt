package io.legado.app.core.host.shelfconsole2

import kotlin.math.min

/**
 * 涡卷托座状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，深度与卷草数
 * 钳制、卷曲率折算与过卷判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① voluteDepth 钳到 [0, 1]，越界计 clamped。
 * - ② scrollCount 钳到 [1, 6]，越界计 clamped。
 * - ③ curl = min(1, voluteDepth×0.8 + scrolls×0.03)，钳到 [0, 1]。
 * - ④ Curl 后 curl > 0.85 判 Overcurled，否则 Curled。
 * - ⑤ 同深度同卷草重复提交幂等，计 idempotent。
 * - ⑥ 四态 Straight / Curled / Overcurled / Reset 穷尽。
 */
class Shelfconsole2Host(
    initial: Console2Spec = Console2Spec(VOLUTE_DEF, SCROLL_DEF),
) {

    private companion object {
        /** 深度下限（判据①）。 */
        const val VOLUTE_MIN = 0f

        /** 深度上限（判据①）。 */
        const val VOLUTE_MAX = 1f

        /** 卷草数下限（判据②）。 */
        const val SCROLL_MIN = 1

        /** 卷草数上限（判据②）。 */
        const val SCROLL_MAX = 6

        /** 深度权重（判据③）。 */
        const val VOLUTE_WEIGHT = 0.8f

        /** 卷草数权重（判据③）。 */
        const val SCROLL_WEIGHT = 0.03f

        /** 卷曲率归一上限（判据③）。 */
        const val CURL_MAX = 1f

        /** 过卷闸门：卷曲后 curl 严格大于该值判过卷（判据④）。 */
        const val OVERCURL_GATE = 0.85f

        /** 复位 / 缺省深度。 */
        const val VOLUTE_DEF = 0f

        /** 复位 / 缺省卷草数。 */
        const val SCROLL_DEF = SCROLL_MIN
    }

    /** 当前托座快照（不可变，外部只读）；初始默认值由 init 块 publish 回写。 */
    var state: Console2State = Console2State(
        spec = Console2Spec(VOLUTE_DEF, SCROLL_DEF),
        curl = 0f,
        scrolls = SCROLL_DEF,
    )
        private set

    /** 宿主显式状态：Straight / Curled / Overcurled / Reset。 */
    var stage: Console2Stage = Console2Stage.Straight
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Console2Mark = Console2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfconsole2Stats = Shelfconsole2Stats.Empty
        private set

    /** 当前深度（已钳制）。 */
    private var volute: Float = initial.voluteDepth.coerceIn(VOLUTE_MIN, VOLUTE_MAX)

    /** 当前卷草数（已钳制）。 */
    private var scrolls: Int = initial.scrollCount.coerceIn(SCROLL_MIN, SCROLL_MAX)

    /** 当前卷曲率（快照回读）。 */
    private var curl: Float = 0f

    /** 上一条原始深度；用于判据⑤幂等比对。 */
    private var rawVolute: Float? = null

    /** 上一条原始卷草数；用于判据⑤幂等比对。 */
    private var rawScrolls: Int? = null

    init {
        recomputeCurl()
        publish()
    }

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfconsole2Event): Console2State {
        stats = stats.bump(eventTotal = 1)
        return when (event) {
            is Shelfconsole2Event.SetVolute -> onSetVolute(event.d)
            is Shelfconsole2Event.SetScrolls -> onSetScrolls(event.n)
            Shelfconsole2Event.Curl -> onCurl()
            Shelfconsole2Event.Reset -> onReset()
        }
    }

    /** 只读快照回读：与 [state] 同源，供接线侧一次性取走。 */
    fun snapshot(): Console2State = state

    private fun onSetVolute(d: Float): Console2State {
        // 非有限浮点不参与归一计算，直接拒入，避免 NaN 过渡污染快照。
        if (d.isNaN() || d.isInfinite()) {
            return reject()
        }

        val clamped = d < VOLUTE_MIN || d > VOLUTE_MAX
        volute = d.coerceIn(VOLUTE_MIN, VOLUTE_MAX)
        val idempotent = rawVolute != null && rawScrolls != null &&
            rawVolute == d && rawScrolls == scrolls
        rawVolute = d

        recomputeCurl()
        when {
            clamped -> {
                stats = stats.bump(clamped = 1, success = 1)
                lastMark = Console2Mark.CLAMPED
            }
            idempotent -> {
                stats = stats.bump(idempotent = 1)
                lastMark = Console2Mark.IDEMPOTENT
            }
            else -> {
                stats = stats.bump(success = 1)
                lastMark = Console2Mark.PLAIN
            }
        }
        refreshStageAfterSet()
        return publish()
    }

    private fun onSetScrolls(n: Int): Console2State {
        val clamped = n < SCROLL_MIN || n > SCROLL_MAX
        scrolls = n.coerceIn(SCROLL_MIN, SCROLL_MAX)
        val idempotent = rawScrolls != null && rawVolute != null &&
            rawScrolls == n && rawVolute == volute
        rawScrolls = n

        recomputeCurl()
        when {
            clamped -> {
                stats = stats.bump(clamped = 1, success = 1)
                lastMark = Console2Mark.CLAMPED
            }
            idempotent -> {
                stats = stats.bump(idempotent = 1)
                lastMark = Console2Mark.IDEMPOTENT
            }
            else -> {
                stats = stats.bump(success = 1)
                lastMark = Console2Mark.PLAIN
            }
        }
        refreshStageAfterSet()
        return publish()
    }

    private fun onCurl(): Console2State {
        recomputeCurl()
        val overcurled = curl > OVERCURL_GATE
        stage = if (overcurled) Console2Stage.Overcurled else Console2Stage.Curled
        when {
            overcurled -> {
                stats = stats.bump(overcurled = 1, success = 1)
                lastMark = Console2Mark.OVERCURLED
            }
            else -> {
                stats = stats.bump(success = 1)
                lastMark = Console2Mark.PLAIN
            }
        }
        return publish()
    }

    private fun onReset(): Console2State {
        volute = VOLUTE_DEF
        scrolls = SCROLL_DEF
        curl = 0f
        rawVolute = null
        rawScrolls = null
        stage = Console2Stage.Reset
        lastMark = Console2Mark.PLAIN
        return publish()
    }

    /** 判据③：curl = min(1, 深度×0.8 + 卷草×0.03)，再钳到 [0, 1]。 */
    private fun recomputeCurl() {
        val raw = volute * VOLUTE_WEIGHT + scrolls * SCROLL_WEIGHT
        curl = min(CURL_MAX, raw.coerceIn(0f, CURL_MAX))
    }

    /** 复位后再设参回到 Straight；已卷曲 / 过卷态在下次 Curl 前保持粘性。 */
    private fun refreshStageAfterSet() {
        if (stage == Console2Stage.Reset) {
            stage = Console2Stage.Straight
        }
    }

    private fun reject(): Console2State {
        lastMark = Console2Mark.REJECTED
        stats = stats.bump(rejected = 1)
        return publish()
    }

    private fun publish(): Console2State {
        state = Console2State(
            spec = Console2Spec(volute, scrolls),
            curl = curl,
            scrolls = scrolls,
        )
        return state
    }
}
