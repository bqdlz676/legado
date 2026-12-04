package io.legado.app.core.text.layout.orphan

/**
 * 孤行寡行链路统计：段落数、各裁决状态计数、被挪 / 被拆段落数、平均挪动行数。
 *
 * 〔记账口径〕计数与裁决分离：规格判级、段首判定、段末判定、整页裁决四处各自回贴结果，
 * 集中由本件收口，避免各处自报口径漂移；对外只暴露只读快照，回执不得就地改计数。
 * 〔空样本口径〕平均挪动行数 = 挪动总行数 / 被挪段落数；无被挪段落记 0，不拿空除。
 */
class OrphanStats {

    private var _paragraphs = 0
    private var _invalid = 0
    private var _clamped = 0
    private var _impossible = 0
    private var _orphan = 0
    private var _tinyPara = 0
    private var _widow = 0
    private var _cannotPull = 0
    private var _moved = 0
    private var _split = 0
    private var _relaxed = 0
    private var _movedParagraphs = 0
    private var _splitParagraphs = 0
    private var _movedLineTotal = 0

    /** 记一条段落裁决链路；四类入参可缺省，缺省不记对应口径。 */
    fun record(
        spec: OrphanSpec,
        widow: WidowResult? = null,
        tail: WidowTailResult? = null,
        decision: Decision? = null,
    ) {
        _paragraphs += 1

        when (spec.status) {
            SpecStatus.INVALID -> _invalid += 1
            SpecStatus.CLAMPED -> _clamped += 1
            SpecStatus.IMPOSSIBLE -> _impossible += 1
            SpecStatus.VALID -> Unit
        }

        when (widow?.status) {
            WidowStatus.ORPHAN -> _orphan += 1
            WidowStatus.TINY_PARA -> _tinyPara += 1
            WidowStatus.OK, null -> Unit
        }

        when (tail?.status) {
            TailStatus.WIDOW -> _widow += 1
            TailStatus.CANNOT_PULL -> _cannotPull += 1
            TailStatus.OK, null -> Unit
        }

        when (decision?.status) {
            DecisionStatus.MOVED -> {
                _moved += 1
                if (decision.affectedLines > 0) {
                    _movedParagraphs += 1
                    _movedLineTotal += decision.affectedLines
                }
            }
            DecisionStatus.SPLIT -> {
                _split += 1
                _splitParagraphs += 1
            }
            DecisionStatus.RELAXED -> _relaxed += 1
            null -> Unit
        }
    }

    /** 只读快照，各口径逐项对齐本类计数。 */
    fun snapshot(): OrphanStatsSnapshot = OrphanStatsSnapshot(
        paragraphCount = _paragraphs,
        invalidCount = _invalid,
        clampedCount = _clamped,
        impossibleCount = _impossible,
        orphanCount = _orphan,
        tinyParaCount = _tinyPara,
        widowCount = _widow,
        cannotPullCount = _cannotPull,
        movedCount = _moved,
        splitCount = _split,
        relaxedCount = _relaxed,
        movedParagraphCount = _movedParagraphs,
        splitParagraphCount = _splitParagraphs,
        averageMovedLines = if (_movedParagraphs == 0) 0f else _movedLineTotal.toFloat() / _movedParagraphs,
    )
}

/**
 * 只读统计快照：十四个口径与 [OrphanStats] 一一对应。
 */
data class OrphanStatsSnapshot(
    val paragraphCount: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val impossibleCount: Int,
    val orphanCount: Int,
    val tinyParaCount: Int,
    val widowCount: Int,
    val cannotPullCount: Int,
    val movedCount: Int,
    val splitCount: Int,
    val relaxedCount: Int,
    val movedParagraphCount: Int,
    val splitParagraphCount: Int,
    val averageMovedLines: Float,
)
