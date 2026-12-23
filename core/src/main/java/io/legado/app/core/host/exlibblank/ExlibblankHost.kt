package io.legado.app.core.host.exlibblank

import io.legado.app.core.host.exlibblank.BlankKind
import io.legado.app.core.host.exlibblank.ExlibblankEvent
import io.legado.app.core.host.exlibblank.ExlibblankMark
import io.legado.app.core.host.exlibblank.ExlibblankStage
import io.legado.app.core.host.exlibblank.ExlibblankState
import io.legado.app.core.host.exlibblank.ExlibblankStats

/**
 * 空态判定状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 票宽或票高为 0 → PLATE_ZERO，文案键与建议收口在本类映射表。
 * - ② 笔迹点数为 0 且票尺寸在场 → SIGN_EMPTY。
 * - ③ 票签均在场而时间戳缺失 → TIME_MISSING。
 * - 优先级：票尺寸为 0 > 签名为空 > 时间缺失；三项齐备判 NONE。
 * - ④ 负宽高 / 负笔迹点数判 Failed；四态 Ready / Degraded / Empty / Failed。
 *
 * Host 不取系统时钟、不碰平台类型，不用 null 兜底。
 */
class ExlibblankHost {

    /** 当前空态判定快照（不可变，外部只读）。 */
    var state: ExlibblankState = ExlibblankState(
        kind = BlankKind.NONE,
        copyKey = COPY_NONE.first,
        suggestion = COPY_NONE.second,
        code = COPY_NONE.third,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ExlibblankStage = ExlibblankStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ExlibblankMark = ExlibblankMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ExlibblankStats = ExlibblankStats.Empty
        private set

    private var kind: BlankKind = BlankKind.NONE
    private var copyKey: String = COPY_NONE.first
    private var suggestion: String = COPY_NONE.second
    private var code: Int = COPY_NONE.third

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ExlibblankEvent): ExlibblankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ExlibblankEvent.Detect -> onDetect(event.plateW, event.plateH, event.signLen, event.hasTime)
            is ExlibblankEvent.Reset -> onReset()
        }
    }

    private fun onDetect(pW: Int, pH: Int, signLen: Int, hasTime: Boolean): ExlibblankState {
        if (stage == ExlibblankStage.Failed) {
            return reject()
        }
        if (pW < 0 || pH < 0 || signLen < 0) {
            stage = ExlibblankStage.Failed
            lastMark = ExlibblankMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return publish()
        }
        kind = when {
            pW == 0 || pH == 0 -> BlankKind.PLATE_ZERO
            signLen == 0 -> BlankKind.SIGN_EMPTY
            !hasTime -> BlankKind.TIME_MISSING
            else -> BlankKind.NONE
        }
        val mapped = copyFor(kind)
        copyKey = mapped.first
        suggestion = mapped.second
        code = mapped.third
        if (kind == BlankKind.NONE) {
            stage = ExlibblankStage.Ready
            lastMark = ExlibblankMark.PLAIN
            stats = stats.copy(readyCount = stats.readyCount + 1)
        } else {
            stage = ExlibblankStage.Empty
            lastMark = ExlibblankMark.BLANK
            stats = stats.copy(blankCount = stats.blankCount + 1)
        }
        return publish()
    }

    private fun onReset(): ExlibblankState {
        kind = BlankKind.NONE
        copyKey = COPY_NONE.first
        suggestion = COPY_NONE.second
        code = COPY_NONE.third
        stage = ExlibblankStage.Empty
        lastMark = ExlibblankMark.PLAIN
        return publish()
    }

    private fun reject(): ExlibblankState {
        lastMark = ExlibblankMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun copyFor(k: BlankKind): Triple<String, String, Int> = when (k) {
        BlankKind.PLATE_ZERO -> COPY_PLATE_ZERO
        BlankKind.SIGN_EMPTY -> COPY_SIGN_EMPTY
        BlankKind.TIME_MISSING -> COPY_TIME_MISSING
        BlankKind.NONE -> COPY_NONE
    }

    private fun publish(): ExlibblankState {
        state = ExlibblankState(
            kind = kind,
            copyKey = copyKey,
            suggestion = suggestion,
            code = code,
        )
        return state
    }

    private companion object {
        val COPY_NONE = Triple("exlib.blank.none", "票面齐备，可贴附", 0)
        val COPY_PLATE_ZERO = Triple("exlib.blank.plate_zero", "重新量取票宽票高后再落框", 1)
        val COPY_SIGN_EMPTY = Triple("exlib.blank.sign_empty", "先签上署名笔迹再封存", 2)
        val COPY_TIME_MISSING = Triple("exlib.blank.time_missing", "补齐封笔时间戳再判效期", 3)
    }
}
