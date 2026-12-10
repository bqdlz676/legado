package io.legado.app.core.host.pressboardblank

/**
 * 纸模兜底状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：六种脏值各落确定分支——全 NaN 最先拦（NaN 与任何数比较都为 false，
 * 不先显式判 NaN 会漏到后面分支）；负值归 NEG_MESH；超 MAX 归 OVER_MAX；
 * 三值全零归 EMPTY_MOLD；帘条为零归 ZERO_STRIP；正值但低于 MIN 归 UNDER_MIN；
 * 其余直通 Ready。任何分支不抛异常、不返回 null，安全值回落常量并留存原始快照。
 * nowMs 仅入参透传，不取系统时钟。
 *
 * 收口取舍：分支顺序 NaN 最先拦，避免脏值漏到比较分支；负值、超上限、全零、帘条零、低于下限各落确定归因；MIN / MAX 按闭区间等号归属，贴线直通、越界才兜底；兜底安全值回落常量并留存原始快照，直通取入参整数部分；不抛异常、不返回 null；nowMs 入参透传，不读系统钟。
 */
class PressboardblankHost {

    /** 当前兜底结论（不可变，外部只读）。 */
    var state: BlankResolution = emptyResolution(0.0, 0.0, 0.0)
        private set

    /** 宿主显式三态：Ready / Fallback / Empty。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.READY
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PressboardblankStats = PressboardblankStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: BlankEvent): BlankResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankResolution {
        val w = e.width
        val s = e.strip
        val m = e.mesh
        val snapshot = snapshotOf(w, s, m)
        return when {
            isAnyNaN(w, s, m) -> settleFallback(
                kind = BlankKind.ALL_NAN,
                mark = BlankMark.ALL_NAN,
                code = CODE_ALL_NAN,
                messageKey = "pressboardblank-all-nan",
                adviceKey = "pressboardblank-advice-refill",
                snapshot = snapshot,
                stage = BlankStage.Fallback,
                counter = stats.allNanCount,
            )
            w < 0.0 || s < 0.0 || m < 0.0 -> settleFallback(
                kind = BlankKind.NEG_MESH,
                mark = BlankMark.NEG_MESH,
                code = CODE_NEG_MESH,
                messageKey = "pressboardblank-negative",
                adviceKey = "pressboardblank-advice-nonnegative",
                snapshot = snapshot,
                stage = BlankStage.Fallback,
                counter = stats.negMeshCount,
            )
            w > MAX_VALUE || s > MAX_VALUE || m > MAX_VALUE -> settleFallback(
                kind = BlankKind.OVER_MAX,
                mark = BlankMark.OVER_MAX,
                code = CODE_OVER_MAX,
                messageKey = "pressboardblank-over-max",
                adviceKey = "pressboardblank-advice-shrink",
                snapshot = snapshot,
                stage = BlankStage.Fallback,
                counter = stats.overMaxCount,
            )
            w == 0.0 && s == 0.0 && m == 0.0 -> settleFallback(
                kind = BlankKind.EMPTY_MOLD,
                mark = BlankMark.EMPTY_MOLD,
                code = CODE_EMPTY_MOLD,
                messageKey = "pressboardblank-empty-mold",
                adviceKey = "pressboardblank-advice-set-mold",
                snapshot = snapshot,
                stage = BlankStage.Empty,
                counter = stats.emptyMoldCount,
            )
            s == 0.0 -> settleFallback(
                kind = BlankKind.ZERO_STRIP,
                mark = BlankMark.ZERO_STRIP,
                code = CODE_ZERO_STRIP,
                messageKey = "pressboardblank-zero-strip",
                adviceKey = "pressboardblank-advice-set-strip",
                snapshot = snapshot,
                stage = BlankStage.Fallback,
                counter = stats.zeroStripCount,
            )
            w < MIN_VALUE || s < MIN_VALUE || m < MIN_VALUE -> settleFallback(
                kind = BlankKind.UNDER_MIN,
                mark = BlankMark.UNDER_MIN,
                code = CODE_UNDER_MIN,
                messageKey = "pressboardblank-under-min",
                adviceKey = "pressboardblank-advice-raise",
                snapshot = snapshot,
                stage = BlankStage.Fallback,
                counter = stats.underMinCount,
            )
            else -> settleReady(w, s, m, snapshot)
        }
    }

    private fun onReset(): BlankResolution {
        state = emptyResolution(0.0, 0.0, 0.0)
        configured = false
        stage = BlankStage.Empty
        lastMark = BlankMark.READY
        return state
    }

    /** 兜底分支收口：安全值取常量，统计分因累加并计入兜底合计。 */
    private fun settleFallback(
        kind: BlankKind,
        mark: BlankMark,
        code: Int,
        messageKey: String,
        adviceKey: String,
        snapshot: String,
        stage: BlankStage,
        counter: Int,
    ): BlankResolution {
        stats = stats.copy(
            fallbackCount = stats.fallbackCount + 1,
        )
        stats = bumpCounter(stats, kind, counter + 1)
        lastMark = mark
        state = BlankResolution(
            kind = kind,
            reasonCode = code,
            messageKey = messageKey,
            adviceKey = adviceKey,
            handled = true,
            safeWidth = SAFE_WIDTH,
            safeStrip = SAFE_STRIP,
            safeMesh = SAFE_MESH,
            rawSnapshot = snapshot,
        )
        configured = true
        this.stage = stage
        return state
    }

    /** 正常直通：安全值取入参整数部分，基准已在前面分支排除 NaN 与越界。 */
    private fun settleReady(w: Double, s: Double, m: Double, snapshot: String): BlankResolution {
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = BlankMark.READY
        state = BlankResolution(
            kind = BlankKind.READY,
            reasonCode = 0,
            messageKey = "pressboardblank-ready",
            adviceKey = "pressboardblank-advice-none",
            handled = false,
            safeWidth = w.toInt(),
            safeStrip = s.toInt(),
            safeMesh = m.toInt(),
            rawSnapshot = snapshot,
        )
        configured = true
        stage = BlankStage.Ready
        return state
    }

    /** 分因计数：按归因写回对应字段，兜底合计在 settleFallback 单列。 */
    private fun bumpCounter(s: PressboardblankStats, kind: BlankKind, value: Int): PressboardblankStats = when (kind) {
        BlankKind.EMPTY_MOLD -> s.copy(emptyMoldCount = value)
        BlankKind.ZERO_STRIP -> s.copy(zeroStripCount = value)
        BlankKind.NEG_MESH -> s.copy(negMeshCount = value)
        BlankKind.ALL_NAN -> s.copy(allNanCount = value)
        BlankKind.OVER_MAX -> s.copy(overMaxCount = value)
        BlankKind.UNDER_MIN -> s.copy(underMinCount = value)
        BlankKind.READY -> s
    }

    /** NaN 判定：任一项为 NaN 即按脏值兜底；单项 NaN 无法参与比较与取整，直通会吐脏整数。 */
    private fun isAnyNaN(w: Double, s: Double, m: Double): Boolean = w.isNaN() || s.isNaN() || m.isNaN()

    /** 快照格式化：NaN 显式落字面值，避免 toString 把脏值写成误导性数字。 */
    private fun snapshotOf(w: Double, s: Double, m: Double): String =
        "w=${fmt(w)};s=${fmt(s)};m=${fmt(m)}"

    private fun fmt(v: Double): String = if (v.isNaN()) "NaN" else v.toString()

    /** 空态结论：安全值取常量，快照记零值。 */
    private fun emptyResolution(w: Double, s: Double, m: Double): BlankResolution = BlankResolution(
        kind = BlankKind.READY,
        reasonCode = 0,
        messageKey = "",
        adviceKey = "pressboardblank-advice-set-mold",
        handled = false,
        safeWidth = SAFE_WIDTH,
        safeStrip = SAFE_STRIP,
        safeMesh = SAFE_MESH,
        rawSnapshot = snapshotOf(w, s, m),
    )

    companion object {
        /** 安全常量：兜底回落的常用帘幅、帘条、帘目档。 */
        const val SAFE_WIDTH = 120
        const val SAFE_STRIP = 24
        const val SAFE_MESH = 24

        /** 极巨上限：超过即判越巨；极微下限：正值低于此值判过细。 */
        const val MAX_VALUE = 1_000_000_000.0
        const val MIN_VALUE = 1.0

        const val CODE_EMPTY_MOLD = 1
        const val CODE_ZERO_STRIP = 2
        const val CODE_NEG_MESH = 3
        const val CODE_ALL_NAN = 4
        const val CODE_OVER_MAX = 5
        const val CODE_UNDER_MIN = 6
    }
}
