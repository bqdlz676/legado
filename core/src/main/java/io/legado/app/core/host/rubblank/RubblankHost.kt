package io.legado.app.core.host.rubblank

/**
 * 拓印空态兜底状态机（纯 JVM；事件进结论出）。
 * 判据：① 纸幅或拓包为负判 Failed 脏数据 ② 压印力越出 0–1000 判 ForceIllegal（Failed）
 * ③ 纸幅为零判 PaperZero 空态 ④ 拓包为零判 PadZero 空态 ⑤ 命中空态给出文案键与建议
 * ⑥ Ready/Degraded/Empty/Failed 四态封闭。
 */
class RubblankHost {

    private companion object {
        const val FORCE_MIN = 0
        const val FORCE_MAX = 1000
    }

    var state: RubBlankState = RubBlankState(BlankKind.None, "", "", 0L)
        private set
    var stage: RubblankStage = RubblankStage.Ready
        private set
    var reason: String = ""
        private set
    var lastMark: BlankMark = BlankMark.OK
        private set
    var stats: RubblankStats = RubblankStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RubblankEvent): RubBlankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RubblankEvent.Assess -> onAssess(event.paperWidth, event.padDiameter, event.pressure, event.nowMs)
            is RubblankEvent.Reset -> onReset()
        }
    }

    private fun onAssess(paperWidth: Int, padDiameter: Int, pressure: Int, nowMs: Long): RubBlankState {
        if (stage == RubblankStage.Failed) return reject()
        if (paperWidth < 0 || padDiameter < 0) {
            fail("尺寸为负：paper=$paperWidth pad=$padDiameter")
            return publish(nowMs)
        }
        if (pressure < FORCE_MIN || pressure > FORCE_MAX) {
            publishForceIllegal(pressure, nowMs)
            return state
        }
        when {
            paperWidth == 0 -> publishPaperZero(nowMs)
            padDiameter == 0 -> publishPadZero(nowMs)
            else -> publishOk(nowMs)
        }
        return state
    }

    private fun publishPaperZero(nowMs: Long) {
        state = RubBlankState(
            BlankKind.PaperZero,
            "rub.blank.paper_zero",
            "纸幅为零：请先上纸，宣纸覆于碑面后再施拓",
            nowMs,
        )
        lastMark = BlankMark.PAPER_ZERO
        stage = RubblankStage.Empty
        stats = stats.copy(paperZeroCount = stats.paperZeroCount + 1)
    }

    private fun publishPadZero(nowMs: Long) {
        state = RubBlankState(
            BlankKind.PadZero,
            "rub.blank.pad_zero",
            "拓包为零：请备拓包，蘸墨前确认包体直径有效",
            nowMs,
        )
        lastMark = BlankMark.PAD_ZERO
        stage = RubblankStage.Empty
        stats = stats.copy(padZeroCount = stats.padZeroCount + 1)
    }

    private fun publishForceIllegal(pressure: Int, nowMs: Long) {
        state = RubBlankState(
            BlankKind.ForceIllegal,
            "rub.blank.force_illegal",
            "压印力越界：力度须落在 0–1000 区间，请调整后重试",
            nowMs,
        )
        lastMark = BlankMark.FORCE_ILLEGAL
        stage = RubblankStage.Failed
        reason = "pressure=$pressure 越出 0–1000"
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publishOk(nowMs: Long) {
        state = RubBlankState(BlankKind.None, "", "", nowMs)
        lastMark = BlankMark.OK
        stage = RubblankStage.Ready
        stats = stats.copy(successCount = stats.successCount + 1)
    }

    private fun onReset(): RubBlankState {
        reason = ""
        stage = RubblankStage.Ready
        lastMark = BlankMark.OK
        state = RubBlankState(BlankKind.None, "", "", 0L)
        return publish(0L)
    }

    private fun reject(): RubBlankState {
        lastMark = BlankMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = RubblankStage.Failed
        lastMark = BlankMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): RubBlankState {
        state = state.copy(nowMs = nowMs)
        return state
    }
}
