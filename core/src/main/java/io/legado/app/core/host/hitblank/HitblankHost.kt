package io.legado.app.core.host.hitblank

import io.legado.app.core.host.hitblank.BlankCopy
import io.legado.app.core.host.hitblank.BlankEvent
import io.legado.app.core.host.hitblank.BlankHostState
import io.legado.app.core.host.hitblank.BlankKind
import io.legado.app.core.host.hitblank.BlankMark
import io.legado.app.core.host.hitblank.BlankSnapshot
import io.legado.app.core.host.hitblank.BlankStage
import io.legado.app.core.host.hitblank.HitblankStats
import io.legado.app.core.host.hitblank.HitblankStatsRecorder

/** 关键词长度达到该阈值的无命中，落弱化引导（建议换短词）。 */
private const val LONG_KEYWORD: Int = 8

/**
 * 搜索空态文案装配状态机（纯 JVM，无网络、无渲染、不读系统时钟）。
 *
 * 迁移口径：
 * - [BlankEvent.Report] 按场景映射固定文案键与建议键；同场景重复上报覆盖长度与时刻；
 * - [BlankEvent.ReportRaw] 识别登记码；未登记码进入 Failed 并计 rejected；
 * - 无命中且关键词达到 [LONG_KEYWORD] 落 Degraded；其余已知场景落 Ready；
 * - [BlankEvent.Dismiss] / [BlankEvent.Reset] 回到空闲态；Reset 累计统计不清零。
 */
class HitblankHost {

    private var kindCode: String = ""
    private var copyKey: String = ""
    private var suggestKey: String = ""
    private var suggestable: Boolean = false
    private var keywordLength: Int = 0
    private var nowMs: Long = 0L
    private var failed: Boolean = false
    private var failureCode: String = ""
    private var degradedFlag: Boolean = false
    private var state: BlankHostState = BlankHostState.Empty(emptySnapshot())
    private var lastMark: BlankMark = BlankMark.OK
    private var lastReason: String = ""
    private val recorder = HitblankStatsRecorder()

    /**
     * 投递一个空态事件，返回迁移后的状态。
     * 事件先计入累计统计再分流，场景识别与状态收口在本层，视觉层只按态取文案键。
     */
    fun dispatch(event: BlankEvent): BlankHostState {
        recorder.recordEvent()
        return when (event) {
            is BlankEvent.Report -> onReport(event.kind, event.keywordLength, event.nowMs)
            is BlankEvent.ReportRaw -> onReportRaw(event.code, event.keywordLength, event.nowMs)
            BlankEvent.Dismiss -> onIdle()
            BlankEvent.Reset -> onIdle()
        }
    }

    /** 当前状态只读副本。 */
    fun state(): BlankHostState = state

    /** 当前宿主显式状态。 */
    fun stage(): BlankStage = when (state) {
        is BlankHostState.Ready -> BlankStage.Ready
        is BlankHostState.Degraded -> BlankStage.Degraded
        is BlankHostState.Empty -> BlankStage.Empty
        is BlankHostState.Failed -> BlankStage.Failed
    }

    /** 最近一次事件的处置标记。 */
    fun lastMark(): BlankMark = lastMark

    /** 最近一次拦截原因码；正常通过为空串。 */
    fun lastReason(): String = lastReason

    /** 当前累计统计只读快照。 */
    fun stats(): HitblankStats = recorder.snapshot()

    private fun onReport(kind: BlankKind, length: Int, nowMsIn: Long): BlankHostState {
        val copy = copyFor(kind)
        kindCode = codeFor(kind)
        copyKey = copy.copyKey
        suggestKey = copy.suggestKey
        suggestable = copy.suggestable
        keywordLength = length
        nowMs = nowMsIn
        failed = false
        failureCode = ""
        degradedFlag = kind == BlankKind.NoMatch && length >= LONG_KEYWORD
        recordKind(kind)
        if (degradedFlag) {
            recorder.recordDegraded()
        }
        rebuild()
        lastMark = BlankMark.OK
        lastReason = ""
        return state
    }

    private fun onReportRaw(code: String, length: Int, nowMs: Long): BlankHostState {
        val normalized = code.trim()
        val kind = when (normalized) {
            "empty_keyword" -> BlankKind.EmptyKeyword
            "empty_text" -> BlankKind.EmptyText
            "no_match" -> BlankKind.NoMatch
            else -> null
        }
        if (kind == null) {
            recorder.recordRejected()
            failed = true
            failureCode = normalized
            rebuild()
            lastMark = BlankMark.INVALID
            lastReason = "unknownScenario"
            return state
        }
        return onReport(kind, length, nowMs)
    }

    private fun onIdle(): BlankHostState {
        kindCode = ""
        copyKey = ""
        suggestKey = ""
        suggestable = false
        keywordLength = 0
        nowMs = 0L
        failed = false
        failureCode = ""
        degradedFlag = false
        rebuild()
        lastMark = BlankMark.OK
        lastReason = ""
        return state
    }

    private fun copyFor(kind: BlankKind): BlankCopy = when (kind) {
        BlankKind.EmptyKeyword -> BlankCopy(
            copyKey = "hit.blank.empty_keyword",
            suggestKey = "hit.blank.suggest.type_keyword",
            suggestable = true,
        )
        BlankKind.EmptyText -> BlankCopy(
            copyKey = "hit.blank.empty_text",
            suggestKey = "hit.blank.suggest.open_book",
            suggestable = true,
        )
        BlankKind.NoMatch -> BlankCopy(
            copyKey = "hit.blank.no_match",
            suggestKey = "hit.blank.suggest.try_short",
            suggestable = true,
        )
    }

    private fun codeFor(kind: BlankKind): String = when (kind) {
        BlankKind.EmptyKeyword -> "empty_keyword"
        BlankKind.EmptyText -> "empty_text"
        BlankKind.NoMatch -> "no_match"
    }

    private fun recordKind(kind: BlankKind) {
        when (kind) {
            BlankKind.EmptyKeyword -> recorder.recordEmptyKeyword()
            BlankKind.EmptyText -> recorder.recordEmptyText()
            BlankKind.NoMatch -> recorder.recordNoMatch()
        }
    }

    private fun rebuild() {
        val snapshot = BlankSnapshot(kindCode, copyKey, suggestKey, suggestable, keywordLength, nowMs)
        state = when {
            failed -> BlankHostState.Failed(failureCode, snapshot)
            kindCode.isEmpty() -> BlankHostState.Empty(snapshot)
            degradedFlag -> BlankHostState.Degraded(snapshot)
            else -> BlankHostState.Ready(snapshot)
        }
    }

    private fun emptySnapshot(): BlankSnapshot = BlankSnapshot(
        kindCode = "",
        copyKey = "",
        suggestKey = "",
        suggestable = false,
        keywordLength = 0,
        nowMs = 0L,
    )
}
