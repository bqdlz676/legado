package io.legado.app.core.host.readingscriptorium2

import kotlin.math.min

/**
 * 抄写室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，行数累加、锐度钳制
 * 与写满 / 装订判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① lineCap 钳到 [1, 200]，构造入参越界即钳回。
 * - ② quillSharp 钳到 [0, 1]，越界计 clamped。
 * - ③ lines 每次 Write 累加 n；inkFlow = min(1, quillSharp + lines×0.004)，钳到 [0, 1]。
 * - ④ lines >= lineCap 判 CapReached。
 * - ⑤ 同锐度重复削笔 / 零行抄写幂等，计 idempotent。
 * - ⑥ 四态 Idle / Writing / CapReached / Bound 穷尽。
 */
class Readingscriptorium2Host(
    initial: Scriptorium2Spec = Scriptorium2Spec(CAP_DEF, SHARP_DEF),
) {

    private companion object {
        /** 行数上限下限（判据①）。 */
        const val CAP_MIN = 1

        /** 行数上限上限（判据①）。 */
        const val CAP_MAX = 200

        /** 锐度下限（判据②）。 */
        const val SHARP_MIN = 0f

        /** 锐度上限（判据②）。 */
        const val SHARP_MAX = 1f

        /** 墨流归一上限（判据③）。 */
        const val FLOW_MAX = 1f

        /** 每行对墨流的贡献权重（判据③）。 */
        const val LINE_FLOW_WEIGHT = 0.004f

        /** 缺省行数上限。 */
        const val CAP_DEF = CAP_MIN

        /** 缺省锐度。 */
        const val SHARP_DEF = 0f
    }

    /** 当前抄写室快照（不可变，外部只读）；初始默认值由 init 块 publish 回写。 */
    var state: Scriptorium2State = Scriptorium2State(
        spec = Scriptorium2Spec(CAP_DEF, SHARP_DEF),
        lines = 0,
        inkFlow = 0f,
    )
        private set

    /** 宿主显式状态：Idle / Writing / CapReached / Bound。 */
    var stage: Scriptorium2Stage = Scriptorium2Stage.Idle
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Scriptorium2Mark = Scriptorium2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Readingscriptorium2Stats = Readingscriptorium2Stats.Empty
        private set

    /** 行数上限（构造入参已钳制）。 */
    private var lineCap: Int = initial.lineCap.coerceIn(CAP_MIN, CAP_MAX)

    /** 当前笔尖锐度（已钳制）。 */
    private var quill: Float = initial.quillSharp.coerceIn(SHARP_MIN, SHARP_MAX)

    /** 构造时锐度留档：Reset 后回退到初始锐度。 */
    private val initialQuill: Float = quill

    /** 已抄写行数（快照回读）。 */
    private var lines: Int = 0

    /** 当前墨流（快照回读）。 */
    private var inkFlow: Float = 0f

    /** 上一条原始锐度；用于判据⑤幂等比对。 */
    private var rawQuill: Float? = null

    /** 是否已写满过：避免重复累加 capReachedCount。 */
    private var reached: Boolean = false

    init {
        recomputeFlow()
        publish()
    }

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingscriptorium2Event): Scriptorium2State {
        stats = stats.bump(eventTotal = 1)
        return when (event) {
            is Readingscriptorium2Event.Write -> onWrite(event.n)
            is Readingscriptorium2Event.Sharpen -> onSharpen(event.f)
            Readingscriptorium2Event.Done -> onDone()
            Readingscriptorium2Event.Reset -> onReset()
        }
    }

    /** 只读快照回读：与 [state] 同源，供接线侧一次性取走。 */
    fun snapshot(): Scriptorium2State = state

    private fun onWrite(n: Int): Scriptorium2State {
        // 装订终态不再接收抄写；负行数会让行数回退，均拒入。
        if (stage == Scriptorium2Stage.Bound || n < 0) {
            return reject()
        }
        if (n == 0) {
            // 零行抄写不改行数与墨流，按幂等收口。
            stats = stats.bump(idempotent = 1)
            lastMark = Scriptorium2Mark.IDEMPOTENT
            return publish()
        }

        lines += n
        recomputeFlow()
        val capped = lines >= lineCap
        stage = if (capped) Scriptorium2Stage.CapReached else Scriptorium2Stage.Writing
        when {
            capped && !reached -> {
                reached = true
                stats = stats.bump(capReached = 1, success = 1)
                lastMark = Scriptorium2Mark.CAPREACHED
            }
            capped -> {
                stats = stats.bump(success = 1)
                lastMark = Scriptorium2Mark.CAPREACHED
            }
            else -> {
                stats = stats.bump(success = 1)
                lastMark = Scriptorium2Mark.PLAIN
            }
        }
        return publish()
    }

    private fun onSharpen(f: Float): Scriptorium2State {
        if (stage == Scriptorium2Stage.Bound) {
            return reject()
        }
        // 非有限浮点不参与归一计算，直接拒入，避免 NaN 过渡污染快照。
        if (f.isNaN() || f.isInfinite()) {
            return reject()
        }

        val clamped = f < SHARP_MIN || f > SHARP_MAX
        quill = f.coerceIn(SHARP_MIN, SHARP_MAX)
        val idempotent = rawQuill != null && rawQuill == f
        rawQuill = f

        recomputeFlow()
        when {
            clamped -> {
                stats = stats.bump(clamped = 1, success = 1)
                lastMark = Scriptorium2Mark.CLAMPED
            }
            idempotent -> {
                stats = stats.bump(idempotent = 1)
                lastMark = Scriptorium2Mark.IDEMPOTENT
            }
            else -> {
                stats = stats.bump(success = 1)
                lastMark = Scriptorium2Mark.PLAIN
            }
        }
        return publish()
    }

    private fun onDone(): Scriptorium2State {
        stage = Scriptorium2Stage.Bound
        stats = stats.bump(success = 1)
        lastMark = Scriptorium2Mark.PLAIN
        return publish()
    }

    private fun onReset(): Scriptorium2State {
        lines = 0
        inkFlow = 0f
        quill = initialQuill
        rawQuill = null
        reached = false
        stage = Scriptorium2Stage.Idle
        lastMark = Scriptorium2Mark.PLAIN
        return publish()
    }

    /** 判据③：inkFlow = min(1, 锐度 + 行数×0.004)，再钳到 [0, 1]。 */
    private fun recomputeFlow() {
        val raw = quill + lines * LINE_FLOW_WEIGHT
        inkFlow = min(FLOW_MAX, raw.coerceIn(0f, FLOW_MAX))
    }

    private fun reject(): Scriptorium2State {
        lastMark = Scriptorium2Mark.REJECTED
        stats = stats.bump(rejected = 1)
        return publish()
    }

    private fun publish(): Scriptorium2State {
        state = Scriptorium2State(
            spec = Scriptorium2Spec(lineCap, quill),
            lines = lines,
            inkFlow = inkFlow,
        )
        return state
    }
}
