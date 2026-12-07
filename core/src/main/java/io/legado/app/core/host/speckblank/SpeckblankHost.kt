package io.legado.app.core.host.speckblank

/**
 * 斑纹压印·空态分诊宿主（纯 JVM，可单测；全程整数，不取系统钟）。
 *
 * 判定口径：
 * - 先判时刻与斑数合法性，非法落 Failed，不抛异常；
 * - 分诊优先级：斑点为 0 先于斑径非法，斑径非法先于面积为 0；
 * - 每类空态给稳定文案键与建议键，壳层只做翻译，不重复写分支；
 * - 面积为正、半径合法、斑数为正，分诊为无空态 Ready。
 */
class SpeckblankHost {

    /** 初始占位面孔：未分诊。 */
    var state: SpeckblankFace = emptyFace()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SpeckblankStage = SpeckblankStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SpeckblankMark = SpeckblankMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SpeckblankStats = SpeckblankStats.Empty
        private set

    /** 是否完成过至少一次合法分诊。 */
    private var diagnosedOnce: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: SpeckblankEvent): SpeckblankFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SpeckblankEvent.Diagnose -> onDiagnose(event.count, event.radius, event.area, event.nowMs)
            SpeckblankEvent.Reset -> onReset()
        }
    }

    /** 一次分诊，装配对应面孔。 */
    fun diagnose(count: Int, radius: Int, area: Long, nowMs: Long): SpeckblankFace {
        if (nowMs < 0L) {
            return markInvalid(
                hint = "negative-time",
                cause = "diagnose time is negative",
                copyKey = KEY_FAILED_TIME,
                suggestion = SUG_CHECK_TIME,
            )
        }
        if (count < 0) {
            return markInvalid(
                hint = "count-illegal",
                cause = "spot count is negative",
                copyKey = KEY_FAILED_COUNT,
                suggestion = SUG_CHECK_COUNT,
            )
        }
        diagnosedOnce = true

        if (count == 0) {
            val face = SpeckblankFace(
                kind = SpeckblankKind.ZERO_SPOTS,
                copyKey = KEY_ZERO_SPOTS,
                suggestion = SUG_ADD_SPOT,
                count = count,
                radius = radius,
                area = area,
            )
            state = face
            stats = stats.copy(zeroSpotsCount = stats.zeroSpotsCount + 1)
            lastMark = SpeckblankMark.EMPTY
            lastHint = "zero-spots"
            stage = SpeckblankStage.Empty
            reason = ""
            return state
        }

        if (radius < 0) {
            val face = SpeckblankFace(
                kind = SpeckblankKind.ILLEGAL_RADIUS,
                copyKey = KEY_ILLEGAL_RADIUS,
                suggestion = SUG_FIX_RADIUS,
                count = count,
                radius = radius,
                area = area,
            )
            state = face
            stats = stats.copy(illegalRadiusCount = stats.illegalRadiusCount + 1)
            lastMark = SpeckblankMark.INVALID
            lastHint = "illegal-radius"
            stage = SpeckblankStage.Failed
            reason = "radius is negative"
            return state
        }

        if (area == 0L) {
            val face = SpeckblankFace(
                kind = SpeckblankKind.ZERO_AREA,
                copyKey = KEY_ZERO_AREA,
                suggestion = SUG_RAISE_RADIUS,
                count = count,
                radius = radius,
                area = area,
            )
            state = face
            stats = stats.copy(zeroAreaCount = stats.zeroAreaCount + 1)
            lastMark = SpeckblankMark.EMPTY
            lastHint = "zero-area"
            stage = SpeckblankStage.Empty
            reason = ""
            return state
        }

        val steady = SpeckblankFace(
            kind = SpeckblankKind.NONE,
            copyKey = KEY_STEADY,
            suggestion = SUG_NONE,
            count = count,
            radius = radius,
            area = area,
        )
        state = steady
        stats = stats.copy(finishedCount = stats.finishedCount + 1)
        lastMark = SpeckblankMark.READY
        lastHint = ""
        stage = SpeckblankStage.Ready
        reason = ""
        return state
    }

    /** 面孔对应文案键：无空态取稳态键，其余取自身键。 */
    fun copyKeyOf(face: SpeckblankFace): String = face.copyKey

    /** 面孔对应建议键：壳层按此渲染动作按钮。 */
    fun suggestionOf(face: SpeckblankFace): String = face.suggestion

    private fun onDiagnose(count: Int, radius: Int, area: Long, nowMs: Long): SpeckblankFace =
        diagnose(count, radius, area, nowMs)

    private fun markInvalid(hint: String, cause: String, copyKey: String, suggestion: String): SpeckblankFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        state = SpeckblankFace(
            kind = SpeckblankKind.NONE,
            copyKey = copyKey,
            suggestion = suggestion,
            count = 0,
            radius = 0,
            area = 0L,
        )
        lastMark = SpeckblankMark.INVALID
        lastHint = hint
        stage = SpeckblankStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): SpeckblankFace {
        state = emptyFace()
        diagnosedOnce = false
        stage = SpeckblankStage.Empty
        reason = ""
        lastMark = SpeckblankMark.PLAIN
        lastHint = ""
        return state
    }

    private fun emptyFace(): SpeckblankFace = SpeckblankFace(
        kind = SpeckblankKind.NONE,
        copyKey = "",
        suggestion = "",
        count = 0,
        radius = 0,
        area = 0L,
    )

    companion object {
        const val KEY_ZERO_SPOTS = "speckblank.zero_spots"
        const val KEY_ILLEGAL_RADIUS = "speckblank.illegal_radius"
        const val KEY_ZERO_AREA = "speckblank.zero_area"
        const val KEY_STEADY = "speckblank.steady"
        const val KEY_FAILED_TIME = "speckblank.failed.time"
        const val KEY_FAILED_COUNT = "speckblank.failed.count"

        const val SUG_ADD_SPOT = "speckblank.sug.add_spot"
        const val SUG_FIX_RADIUS = "speckblank.sug.fix_radius"
        const val SUG_RAISE_RADIUS = "speckblank.sug.raise_radius"
        const val SUG_NONE = "speckblank.sug.none"
        const val SUG_CHECK_TIME = "speckblank.sug.check_time"
        const val SUG_CHECK_COUNT = "speckblank.sug.check_count"
    }
}
